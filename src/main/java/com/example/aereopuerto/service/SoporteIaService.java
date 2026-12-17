package com.example.aereopuerto.service;

import com.example.aereopuerto.dto.SoporteIaChatRequest;
import com.example.aereopuerto.dto.SoporteIaChatResponse;
import com.example.aereopuerto.model.AsistenciaAlViajero;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.model.SoporteConocimientoIa;
import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.model.Vuelo;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Asistente conversacional automático de AeroGest respaldado por la API de OpenAI
 * (Chat Completions) con contexto público en tiempo real de la aerolínea y un motor
 * local de respaldo cuando no hay API key configurada o el proveedor externo no responde.
 */
@Service
public class SoporteIaService {

    private static final Logger log = LoggerFactory.getLogger(SoporteIaService.class);
    private static final int MAX_MENSAJE = 1000;
    private static final int MAX_TURNOS_HISTORIAL = 8;

    private final SoporteIaContextoService contextoService;
    private final RestClient restClient;
    private final String openAiApiKey;
    private final String openAiUrl;
    private final String openAiModel;

    @Autowired
    public SoporteIaService(
            SoporteIaContextoService contextoService,
            @Value("${openai.api.key:}") String openAiApiKey,
            @Value("${openai.api.url:https://api.openai.com/v1/chat/completions}") String openAiUrl,
            @Value("${openai.api.model:gpt-4o-mini}") String openAiModel) {
        this(contextoService, RestClient.builder().build(), openAiApiKey, openAiUrl, openAiModel);
    }

    SoporteIaService(
            SoporteIaContextoService contextoService,
            RestClient restClient,
            String openAiApiKey,
            String openAiUrl,
            String openAiModel) {
        this.contextoService = contextoService;
        this.restClient = restClient;
        this.openAiApiKey = openAiApiKey != null ? openAiApiKey.trim() : "";
        this.openAiUrl = openAiUrl;
        this.openAiModel = openAiModel;
    }

    public SoporteIaChatResponse responder(SoporteIaChatRequest request) {
        if (request == null || request.getMensaje() == null || request.getMensaje().trim().isEmpty()) {
            throw new IllegalArgumentException("El mensaje para el asistente es obligatorio.");
        }
        String pregunta = request.getMensaje().trim();
        if (pregunta.length() > MAX_MENSAJE) {
            throw new IllegalArgumentException("El mensaje no puede superar los " + MAX_MENSAJE + " caracteres.");
        }

        SoporteIaContextoService.DatosPublicosAerolinea datos = contextoService.recopilarDatosPublicos();
        String promptSistema = contextoService.construirPromptSistema(datos);

        if (!openAiApiKey.isBlank()) {
            try {
                String respuestaOpenAi = consultarOpenAi(promptSistema, request.getHistorial(), pregunta);
                if (respuestaOpenAi != null && !respuestaOpenAi.isBlank()) {
                    return SoporteIaChatResponse.builder()
                            .respuesta(respuestaOpenAi.trim())
                            .proveedor("OPENAI")
                            .sugerirSoporteHumano(requiereHumano(pregunta))
                            .sugerencias(sugerenciasPublicas(datos))
                            .build();
                }
            } catch (Exception e) {
                log.warn("No se pudo obtener respuesta de OpenAI ({}). Usando asistente local.", e.getMessage());
            }
        }

        return responderLocal(pregunta, datos);
    }

    @SuppressWarnings("unchecked")
    private String consultarOpenAi(
            String promptSistema,
            List<SoporteIaChatRequest.TurnoHistorial> historial,
            String pregunta) {

        List<Map<String, String>> messages = new ArrayList<>();
        messages.add(Map.of("role", "system", "content", promptSistema));

        if (historial != null && !historial.isEmpty()) {
            int inicio = Math.max(0, historial.size() - MAX_TURNOS_HISTORIAL);
            for (int i = inicio; i < historial.size(); i++) {
                SoporteIaChatRequest.TurnoHistorial t = historial.get(i);
                if (t == null || t.getContenido() == null || t.getContenido().isBlank()) continue;
                String rol = "assistant".equalsIgnoreCase(t.getRol()) ? "assistant" : "user";
                String contenido = t.getContenido().trim();
                if (contenido.length() > MAX_MENSAJE) {
                    contenido = contenido.substring(0, MAX_MENSAJE);
                }
                messages.add(Map.of("role", rol, "content", contenido));
            }
        }
        messages.add(Map.of("role", "user", "content", pregunta));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", openAiModel);
        body.put("temperature", 0.3);
        body.put("max_tokens", 500);
        body.put("messages", messages);

        Map<String, Object> response = restClient.post()
                .uri(openAiUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + openAiApiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (response == null) return null;
        Object choicesObj = response.get("choices");
        if (!(choicesObj instanceof List<?> choices) || choices.isEmpty()) return null;
        Object first = choices.get(0);
        if (!(first instanceof Map<?, ?> choiceMap)) return null;
        Object messageObj = choiceMap.get("message");
        if (!(messageObj instanceof Map<?, ?> msgMap)) return null;
        Object content = msgMap.get("content");
        return content != null ? content.toString() : null;
    }

    /** Respaldo inteligente basado en los datos públicos reales de la BDD cuando OpenAI no está configurado. */
    SoporteIaChatResponse responderLocal(String pregunta, SoporteIaContextoService.DatosPublicosAerolinea datos) {
        String norm = normalizar(pregunta);

        // 1. Consultas restringidas a datos privados o acciones administrativas
        if (contieneAlguno(norm, "admin", "base de datos", "sql", "contrasena", "password", "clave", "otro usuario", "todos los usuarios")) {
            return SoporteIaChatResponse.builder()
                    .respuesta("Por seguridad solo puedo ayudarte con información pública de AeroGest (vuelos disponibles, tarifas, equipajes, asistencias y políticas generales). Para gestiones sobre tu cuenta o reservas podés usar tu panel o hablar con nuestro equipo de soporte humano.")
                    .proveedor("ASISTENTE_LOCAL")
                    .sugerirSoporteHumano(true)
                    .sugerencias(sugerenciasPublicas(datos))
                    .build();
        }

        // 2. Búsqueda de vuelos disponibles o promociones
        if (contieneAlguno(norm, "vuelo", "vuelos", "viajar", "destino", "pasaje", "precio", "barato", "promo", "descuento", "oferta")) {
            List<Vuelo> coincidentes = datos.vuelosDisponibles().stream()
                    .filter(v -> coincideConVuelo(norm, v))
                    .limit(5)
                    .toList();
            List<Vuelo> aMostrar = coincidentes.isEmpty()
                    ? datos.vuelosDisponibles().stream().limit(5).toList()
                    : coincidentes;

            if (!aMostrar.isEmpty()) {
                StringBuilder sb = new StringBuilder();
                sb.append(coincidentes.isEmpty()
                        ? "Estos son algunos de los próximos vuelos disponibles en AeroGest:\n"
                        : "Encontré estos vuelos disponibles que coinciden con tu consulta:\n");
                for (Vuelo v : aMostrar) {
                    String orig = v.getAeropuertoOrigen() != null
                            ? v.getAeropuertoOrigen().getCiudad() + " (" + v.getAeropuertoOrigen().getCodigoIata() + ")"
                            : "Origen";
                    String dest = v.getAeropuertoDestino() != null
                            ? v.getAeropuertoDestino().getCiudad() + " (" + v.getAeropuertoDestino().getCodigoIata() + ")"
                            : "Destino";
                    DescuentoVuelo desc = datos.descuentosPorVuelo().get(v.getId());
                    String precioTxt = desc != null
                            ? "$" + desc.calcularPrecioConDescuento(v.getPrecioVuelo()) + " (promo -" + SoporteIaContextoService.formatearPorcentaje(desc.getPorcentaje()) + "% sobre $" + v.getPrecioVuelo() + ")"
                            : "$" + v.getPrecioVuelo();
                    sb.append("• ").append(orig).append(" → ").append(dest)
                            .append(" · ").append(v.getFechaSalida()).append(" ").append(v.getHoraSalida())
                            .append(" · ").append(precioTxt).append("\n");
                }
                sb.append("\nPodés ver todos los horarios y reservar en la sección Vuelos (/vuelos).");
                return SoporteIaChatResponse.builder()
                        .respuesta(sb.toString())
                        .proveedor("ASISTENTE_LOCAL")
                        .sugerirSoporteHumano(false)
                        .sugerencias(sugerenciasPublicas(datos))
                        .build();
            }
        }

        // 3. Equipajes
        if (contieneAlguno(norm, "equipaje", "valija", "maleta", "bodega", "cabina", "kilo", "peso") && !datos.equipajes().isEmpty()) {
            StringBuilder sb = new StringBuilder("Opciones de equipaje disponibles al reservar:\n");
            for (Equipaje e : datos.equipajes()) {
                sb.append("• ").append(e.getTipo()).append(" (").append(e.getPeso()).append(" kg): $").append(e.getPrecio()).append("\n");
            }
            sb.append("\nLa disponibilidad de bodega se valida automáticamente según la capacidad restante del avión en el checkout.");
            return SoporteIaChatResponse.builder()
                    .respuesta(sb.toString())
                    .proveedor("ASISTENTE_LOCAL")
                    .sugerirSoporteHumano(false)
                    .sugerencias(sugerenciasPublicas(datos))
                    .build();
        }

        // 4. Asistencias al viajero
        if (contieneAlguno(norm, "asistencia", "seguro", "medico", "cobertura", "viajero") && !datos.asistencias().isEmpty()) {
            StringBuilder sb = new StringBuilder("Planes de asistencia al viajero disponibles:\n");
            for (AsistenciaAlViajero a : datos.asistencias()) {
                sb.append("• ").append(a.getNombrePlan()).append(" ($").append(a.getPrecio()).append("): ")
                        .append(a.getDescripcion()).append("\n");
            }
            return SoporteIaChatResponse.builder()
                    .respuesta(sb.toString())
                    .proveedor("ASISTENTE_LOCAL")
                    .sugerirSoporteHumano(false)
                    .sugerencias(sugerenciasPublicas(datos))
                    .build();
        }

        // 5. Coincidencia contra conocimiento personalizado cargado por admins
        SoporteConocimientoIa mejorConocimiento = buscarMejorConocimiento(norm, datos.conocimiento());
        if (mejorConocimiento != null) {
            return SoporteIaChatResponse.builder()
                    .respuesta(mejorConocimiento.getTitulo() + ":\n" + mejorConocimiento.getContenido())
                    .proveedor("ASISTENTE_LOCAL")
                    .sugerirSoporteHumano(false)
                    .sugerencias(sugerenciasPublicas(datos))
                    .build();
        }

        // 6. Coincidencia contra FAQs activas de la BDD
        SoporteFaq mejorFaq = buscarMejorFaq(norm, datos.faqs());
        if (mejorFaq != null) {
            return SoporteIaChatResponse.builder()
                    .respuesta(mejorFaq.getRespuesta())
                    .proveedor("ASISTENTE_LOCAL")
                    .sugerirSoporteHumano(requiereHumano(pregunta))
                    .sugerencias(sugerenciasPublicas(datos))
                    .build();
        }

        // 7. Sin coincidencia directa -> sugerir chat humano
        return SoporteIaChatResponse.builder()
                .respuesta("No encontré una respuesta exacta para tu consulta en la información pública de AeroGest. Podés reformular tu pregunta (por ejemplo sobre vuelos disponibles, equipajes, check-in, cancelaciones o millas) o iniciar un chat directo con nuestro equipo de soporte humano.")
                .proveedor("ASISTENTE_LOCAL")
                .sugerirSoporteHumano(true)
                .sugerencias(sugerenciasPublicas(datos))
                .build();
    }

    private static boolean coincideConVuelo(String norm, Vuelo v) {
        if (v.getAeropuertoOrigen() != null) {
            String cOrig = normalizar(v.getAeropuertoOrigen().getCiudad());
            String iataOrig = normalizar(v.getAeropuertoOrigen().getCodigoIata());
            if ((!cOrig.isEmpty() && norm.contains(cOrig)) || (!iataOrig.isEmpty() && norm.contains(iataOrig))) {
                return true;
            }
        }
        if (v.getAeropuertoDestino() != null) {
            String cDest = normalizar(v.getAeropuertoDestino().getCiudad());
            String iataDest = normalizar(v.getAeropuertoDestino().getCodigoIata());
            if ((!cDest.isEmpty() && norm.contains(cDest)) || (!iataDest.isEmpty() && norm.contains(iataDest))) {
                return true;
            }
        }
        return false;
    }

    private static SoporteFaq buscarMejorFaq(String normPregunta, List<SoporteFaq> faqs) {
        String[] tokens = normPregunta.split("\\s+");
        SoporteFaq mejor = null;
        int mejorPuntaje = 0;
        for (SoporteFaq f : faqs) {
            String base = normalizar(f.getPregunta() + " " + f.getCategoria() + " " + (f.getPalabrasClave() != null ? f.getPalabrasClave() : ""));
            int puntaje = 0;
            for (String token : tokens) {
                if (token.length() >= 3 && base.contains(token)) {
                    puntaje++;
                }
            }
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje;
                mejor = f;
            }
        }
        return mejorPuntaje >= 1 ? mejor : null;
    }

    private static SoporteConocimientoIa buscarMejorConocimiento(String normPregunta, List<SoporteConocimientoIa> items) {
        String[] tokens = normPregunta.split("\\s+");
        SoporteConocimientoIa mejor = null;
        int mejorPuntaje = 0;
        for (SoporteConocimientoIa item : items) {
            String base = normalizar(item.getTitulo() + " " + item.getContenido());
            int puntaje = 0;
            for (String token : tokens) {
                if (token.length() >= 4 && base.contains(token)) {
                    puntaje++;
                }
            }
            if (puntaje > mejorPuntaje) {
                mejorPuntaje = puntaje;
                mejor = item;
            }
        }
        return mejorPuntaje >= 2 ? mejor : null;
    }

    private static List<String> sugerenciasPublicas(SoporteIaContextoService.DatosPublicosAerolinea datos) {
        List<String> lista = new ArrayList<>();
        lista.add("¿Qué vuelos disponibles hay próximamente?");
        for (SoporteFaq f : datos.faqs()) {
            if (lista.size() >= 4) break;
            lista.add(f.getPregunta());
        }
        return lista;
    }

    private static boolean requiereHumano(String texto) {
        String norm = normalizar(texto);
        return contieneAlguno(norm, "humano", "agente", "persona", "reclamo", "problema con mi reserva", "hablar con", "staff");
    }

    private static boolean contieneAlguno(String texto, String... claves) {
        for (String c : claves) {
            if (texto.contains(c)) return true;
        }
        return false;
    }

    private static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9\\s]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }
}

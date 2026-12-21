package com.example.aereopuerto.service;

import com.example.aereopuerto.dto.SoporteIaChatRequest;
import com.example.aereopuerto.dto.SoporteIaChatResponse;
import com.example.aereopuerto.model.AsistenciaAlViajero;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.model.SoporteConocimientoIa;
import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.EstadoClaveIa;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Asistente conversacional automático de AeroGest respaldado por la API de OpenRouter
 * (compatible con Chat Completions) con contexto público en tiempo real de la aerolínea
 * y un motor local de respaldo cuando no hay API key configurada o el proveedor externo no responde.
 */
@Service
public class SoporteIaService {

    private static final Logger log = LoggerFactory.getLogger(SoporteIaService.class);
    private static final int MIN_MENSAJE = 3;
    private static final int MAX_MENSAJE = 1000;
    private static final int MAX_TURNOS_HISTORIAL = 8;

    private final SoporteIaContextoService contextoService;
    private final OpenRouterKeyService openRouterKeyService;
    private final RestClient restClient;
    private final String openRouterApiKey;
    private final String openRouterUrl;
    private final String openRouterModel;
    private final String openRouterSiteUrl;
    private final String openRouterAppName;
    private final boolean onlyFree;

    @Autowired
    public SoporteIaService(
            SoporteIaContextoService contextoService,
            OpenRouterKeyService openRouterKeyService,
            @Value("${openrouter.api.key:}") String openRouterApiKey,
            @Value("${openrouter.api.url:https://openrouter.ai/api/v1/chat/completions}") String openRouterUrl,
            @Value("${openrouter.api.model:openrouter/free}") String openRouterModel,
            @Value("${openrouter.site-url:}") String openRouterSiteUrl,
            @Value("${openrouter.app-name:AeroGest}") String openRouterAppName,
            @Value("${openrouter.only-free:true}") boolean onlyFree) {
        this(contextoService, openRouterKeyService, crearRestClientConTimeouts(),
                openRouterApiKey, openRouterUrl, openRouterModel, openRouterSiteUrl, openRouterAppName, onlyFree);
    }

    SoporteIaService(
            SoporteIaContextoService contextoService,
            RestClient restClient,
            String openRouterApiKey,
            String openRouterUrl,
            String openRouterModel,
            String openRouterSiteUrl,
            String openRouterAppName,
            boolean onlyFree) {
        this(contextoService, null, restClient,
                openRouterApiKey, openRouterUrl, openRouterModel, openRouterSiteUrl, openRouterAppName, onlyFree);
    }

    SoporteIaService(
            SoporteIaContextoService contextoService,
            OpenRouterKeyService openRouterKeyService,
            RestClient restClient,
            String openRouterApiKey,
            String openRouterUrl,
            String openRouterModel,
            String openRouterSiteUrl,
            String openRouterAppName,
            boolean onlyFree) {
        this.contextoService = contextoService;
        this.openRouterKeyService = openRouterKeyService;
        this.restClient = restClient;
        this.openRouterApiKey = openRouterApiKey != null ? openRouterApiKey.trim() : "";
        this.openRouterUrl = openRouterUrl;
        this.openRouterModel = openRouterModel != null ? openRouterModel.trim() : "";
        this.openRouterSiteUrl = openRouterSiteUrl != null ? openRouterSiteUrl.trim() : "";
        this.openRouterAppName = openRouterAppName != null ? openRouterAppName.trim() : "";
        this.onlyFree = onlyFree;
    }

    private static RestClient crearRestClientConTimeouts() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(18_000);
        return RestClient.builder().requestFactory(factory).build();
    }

    static boolean esModeloGratuito(String model) {
        if (model == null) return false;
        String m = model.trim().toLowerCase(Locale.ROOT);
        return m.equals("openrouter/free") || m.endsWith(":free");
    }

    public SoporteIaChatResponse responder(SoporteIaChatRequest request) {
        if (request == null || request.getMensaje() == null || request.getMensaje().trim().isEmpty()) {
            throw new IllegalArgumentException("El mensaje para el asistente es obligatorio.");
        }
        String pregunta = request.getMensaje().trim();
        if (pregunta.length() < MIN_MENSAJE) {
            throw new IllegalArgumentException("Tu consulta debe tener al menos " + MIN_MENSAJE + " caracteres.");
        }
        if (pregunta.length() > MAX_MENSAJE) {
            throw new IllegalArgumentException("El mensaje no puede superar los " + MAX_MENSAJE + " caracteres.");
        }

        SoporteIaContextoService.DatosPublicosAerolinea datos = contextoService.recopilarDatosPublicos();
        String promptSistema = contextoService.construirPromptSistema(datos);

        List<OpenRouterKeyService.ClaveCandidata> candidatas = resolverCandidatas();
        if (!candidatas.isEmpty()) {
            if (onlyFree && !esModeloGratuito(openRouterModel)) {
                log.warn("Modelo '{}' bloqueado porque openrouter.only-free=true (solo se permiten 'openrouter/free' o modelos ':free'). Usando asistente local.", openRouterModel);
            } else {
                for (OpenRouterKeyService.ClaveCandidata cand : candidatas) {
                    try {
                        String respuestaIa = consultarOpenRouter(
                                cand.apiKeyPlano(), promptSistema, request.getHistorial(), pregunta);
                        if (respuestaIa != null && !respuestaIa.isBlank()) {
                            if (openRouterKeyService != null) {
                                openRouterKeyService.registrarExito(cand);
                            }
                            return SoporteIaChatResponse.builder()
                                    .respuesta(respuestaIa.trim())
                                    .proveedor("ASISTENTE_IA")
                                    .sugerirSoporteHumano(requiereHumano(pregunta))
                                    .sugerencias(sugerenciasPublicas(datos))
                                    .build();
                        }
                    } catch (RestClientResponseException ex) {
                        EstadoClaveIa estadoError = clasificarErrorHttp(ex.getStatusCode().value());
                        registrarFalloSeguro(cand, estadoError, "HTTP " + ex.getStatusCode().value());
                    } catch (Exception e) {
                        registrarFalloSeguro(cand, EstadoClaveIa.ERROR, e.getMessage());
                    }
                }
            }
        }

        return responderLocal(pregunta, datos);
    }

    private List<OpenRouterKeyService.ClaveCandidata> resolverCandidatas() {
        if (openRouterKeyService != null) {
            return openRouterKeyService.obtenerCandidatasActivas();
        }
        if (!openRouterApiKey.isBlank()) {
            return List.of(new OpenRouterKeyService.ClaveCandidata(null, "default", openRouterApiKey, false));
        }
        return List.of();
    }

    private void registrarFalloSeguro(OpenRouterKeyService.ClaveCandidata cand, EstadoClaveIa estado, String motivo) {
        if (openRouterKeyService != null) {
            openRouterKeyService.registrarFallo(cand, estado, motivo);
        } else {
            log.warn("Error al consultar proveedor IA ({}): {}. Probando siguiente alternativa.", estado, motivo);
        }
    }

    private static EstadoClaveIa clasificarErrorHttp(int status) {
        if (status == 401 || status == 403) return EstadoClaveIa.INVALIDA;
        if (status == 402) return EstadoClaveIa.SIN_CREDITOS;
        if (status == 429) return EstadoClaveIa.RATE_LIMITED;
        return EstadoClaveIa.ERROR;
    }

    @SuppressWarnings("unchecked")
    private String consultarOpenRouter(
            String apiKey,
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
        body.put("model", openRouterModel);
        body.put("temperature", 0.3);
        body.put("max_tokens", 500);
        body.put("messages", messages);

        RestClient.RequestBodySpec spec = restClient.post()
                .uri(openRouterUrl)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON);

        if (!openRouterSiteUrl.isBlank()) {
            spec = spec.header("HTTP-Referer", openRouterSiteUrl);
        }
        if (!openRouterAppName.isBlank()) {
            spec = spec.header("X-Title", openRouterAppName);
        }

        Map<String, Object> response = spec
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
        if (content instanceof String text) {
            return text;
        }
        if (content instanceof List<?> parts) {
            StringBuilder sb = new StringBuilder();
            for (Object part : parts) {
                if (part instanceof Map<?, ?> partMap && partMap.get("text") != null) {
                    sb.append(partMap.get("text"));
                }
            }
            return sb.toString();
        }
        return content != null ? content.toString() : null;
    }

    /** Respaldo inteligente basado en los datos públicos reales de la BDD cuando OpenRouter no está configurado. */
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

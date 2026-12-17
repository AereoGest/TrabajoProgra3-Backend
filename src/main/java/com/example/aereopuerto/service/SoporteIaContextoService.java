package com.example.aereopuerto.service;

import com.example.aereopuerto.model.AsistenciaAlViajero;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.model.SoporteConocimientoIa;
import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AsistenciaRepository;
import com.example.aereopuerto.repository.DescuentoVueloRepository;
import com.example.aereopuerto.repository.EquipajeRepository;
import com.example.aereopuerto.repository.SoporteConocimientoIaRepository;
import com.example.aereopuerto.repository.SoporteFaqRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Construye un contexto de información estrictamente público y visible para cualquier usuario
 * de AeroGest (FAQs activas, conocimiento cargado por admins, vuelos disponibles próximos,
 * promociones vigentes, equipajes y asistencias). Nunca incluye datos privados de usuarios,
 * reservas ajenas, credenciales ni operaciones administrativas.
 */
@Service
@RequiredArgsConstructor
public class SoporteIaContextoService {

    private static final int MAX_VUELOS_CONTEXTO = 25;

    private final SoporteFaqRepository faqRepository;
    private final SoporteConocimientoIaRepository conocimientoRepository;
    private final VueloRepository vueloRepository;
    private final DescuentoVueloRepository descuentoVueloRepository;
    private final EquipajeRepository equipajeRepository;
    private final AsistenciaRepository asistenciaRepository;

    public record DatosPublicosAerolinea(
            List<SoporteFaq> faqs,
            List<SoporteConocimientoIa> conocimiento,
            List<Vuelo> vuelosDisponibles,
            Map<Integer, DescuentoVuelo> descuentosPorVuelo,
            List<Equipaje> equipajes,
            List<AsistenciaAlViajero> asistencias
    ) {}

    public DatosPublicosAerolinea recopilarDatosPublicos() {
        List<SoporteFaq> faqs = faqRepository.findByActivaTrueOrderByOrdenAscIdAsc();
        List<SoporteConocimientoIa> conocimiento = conocimientoRepository.findByActivoTrueOrderByIdAsc();

        LocalDateTime ahora = LocalDateTime.now(ZoneId.of("America/Argentina/Buenos_Aires"));
        List<Vuelo> vuelos = vueloRepository.findByEstadoNot(estadoVuelo.CANCELADO).stream()
                .filter(v -> v.getFechaSalida() != null && v.getHoraSalida() != null)
                .filter(v -> LocalDateTime.of(v.getFechaSalida(), v.getHoraSalida()).isAfter(ahora))
                .sorted(Comparator.comparing(Vuelo::getFechaSalida).thenComparing(Vuelo::getHoraSalida))
                .limit(MAX_VUELOS_CONTEXTO)
                .toList();

        Map<Integer, DescuentoVuelo> descuentos = new HashMap<>();
        for (DescuentoVuelo d : descuentoVueloRepository.findAllVigentes(LocalDate.now())) {
            if (d.getVuelo() != null && d.getVuelo().getId() != null) {
                descuentos.putIfAbsent(d.getVuelo().getId(), d);
            }
        }

        List<Equipaje> equipajes = equipajeRepository.findAll();
        List<AsistenciaAlViajero> asistencias = asistenciaRepository.findAll();

        return new DatosPublicosAerolinea(faqs, conocimiento, vuelos, descuentos, equipajes, asistencias);
    }

    public String construirPromptSistema(DatosPublicosAerolinea datos) {
        StringBuilder sb = new StringBuilder();
        sb.append("""
                Sos el asistente virtual oficial de AeroGest (aerolínea).
                Reglas estrictas de seguridad y comportamiento:
                1. Respondé siempre en el idioma del usuario (español o inglés), de forma clara, amable y concisa.
                2. Usá ÚNICAMENTE la información pública de AeroGest provista abajo (FAQs, conocimiento institucional, vuelos próximos disponibles, promociones vigentes, equipajes y asistencias). Nunca inventes vuelos, precios ni políticas.
                3. Estás estrictamente limitado a lo que un usuario común puede consultar: NO tenés acceso ni debés revelar datos personales de otros usuarios, reservas privadas, facturas, contraseñas, configuraciones internas ni funciones de administración.
                4. No podés ejecutar compras, cancelaciones ni check-ins directamente: orientá al usuario a la sección correspondiente de la web (/vuelos, /carrito, /reservas, /millas, /favoritos, /alertas, /ayuda) o sugerile iniciar un chat con el soporte humano si necesita asistencia personalizada con una reserva.
                
                """);

        if (!datos.conocimiento().isEmpty()) {
            sb.append("=== INFORMACIÓN INSTITUCIONAL DE AEROGEST ===\n");
            for (SoporteConocimientoIa c : datos.conocimiento()) {
                sb.append("- ").append(c.getTitulo()).append(": ").append(c.getContenido()).append("\n");
            }
            sb.append("\n");
        }

        if (!datos.faqs().isEmpty()) {
            sb.append("=== PREGUNTAS FRECUENTES VIGENTES ===\n");
            for (SoporteFaq f : datos.faqs()) {
                sb.append("- [").append(f.getCategoria()).append("] P: ").append(f.getPregunta())
                        .append(" | R: ").append(f.getRespuesta()).append("\n");
            }
            sb.append("\n");
        }

        if (!datos.vuelosDisponibles().isEmpty()) {
            sb.append("=== VUELOS PRÓXIMOS DISPONIBLES (SOLO INFO PÚBLICA) ===\n");
            for (Vuelo v : datos.vuelosDisponibles()) {
                String orig = v.getAeropuertoOrigen() != null
                        ? v.getAeropuertoOrigen().getCiudad() + " (" + v.getAeropuertoOrigen().getCodigoIata() + ")"
                        : "Origen";
                String dest = v.getAeropuertoDestino() != null
                        ? v.getAeropuertoDestino().getCiudad() + " (" + v.getAeropuertoDestino().getCodigoIata() + ")"
                        : "Destino";
                String tipo = Boolean.TRUE.equals(v.getEscala()) ? "Con escala" : "Directo";
                DescuentoVuelo desc = datos.descuentosPorVuelo().get(v.getId());
                String promo = desc != null
                        ? " [PROMO -" + formatearPorcentaje(desc.getPorcentaje()) + "%: $" + desc.calcularPrecioConDescuento(v.getPrecioVuelo()) + "]"
                        : "";
                sb.append("- ").append(orig).append(" → ").append(dest)
                        .append(" | Fecha: ").append(v.getFechaSalida())
                        .append(" ").append(v.getHoraSalida())
                        .append(" | ").append(tipo)
                        .append(" | Precio base: $").append(v.getPrecioVuelo())
                        .append(promo)
                        .append("\n");
            }
            sb.append("\n");
        }

        if (!datos.equipajes().isEmpty()) {
            sb.append("=== CATÁLOGO DE EQUIPAJES ===\n");
            for (Equipaje e : datos.equipajes()) {
                sb.append("- ").append(e.getTipo()).append(" (").append(e.getPeso()).append(" kg): $")
                        .append(e.getPrecio()).append("\n");
            }
            sb.append("\n");
        }

        if (!datos.asistencias().isEmpty()) {
            sb.append("=== PLANES DE ASISTENCIA AL VIAJERO ===\n");
            for (AsistenciaAlViajero a : datos.asistencias()) {
                sb.append("- ").append(a.getNombrePlan()).append(": ").append(a.getDescripcion())
                        .append(" ($").append(a.getPrecio()).append(")\n");
            }
        }

        return sb.toString();
    }

    static String formatearPorcentaje(Double porcentaje) {
        if (porcentaje == null) return "0";
        return porcentaje % 1 == 0 ? String.valueOf(porcentaje.intValue()) : String.valueOf(porcentaje);
    }
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.AeropuertoInvalidoException;
import com.example.aereopuerto.dto.EstimacionDuracionVueloDTO;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.repository.AeropuertoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Objects;
import java.util.Optional;

/**
 * Estima la distancia aérea (fórmula de Haversine) y la duración promedio de un vuelo comercial
 * entre dos aeropuertos a partir de sus coordenadas geográficas.
 */
@Service
@RequiredArgsConstructor
public class EstimacionDuracionVueloService {

    /** Radio medio terrestre en kilómetros. */
    private static final double RADIO_TIERRA_KM = 6371.0;

    /** Velocidad crucero promedio de un avión comercial en km/h. */
    static final double VELOCIDAD_CRUCERO_KMH = 830.0;

    /** Margen promedio de rodaje, despegue, ascenso, descenso y aproximación (minutos). */
    static final int MINUTOS_DESPEGUE_ATERRIZAJE = 30;

    /** Margen adicional estimado cuando el vuelo incluye escala (minutos). */
    static final int MINUTOS_ESCALA_EXTRA = 90;

    /** Duración mínima estimada de un vuelo comercial (minutos). */
    static final int MINUTOS_MINIMOS = 30;

    private final AeropuertoRepository aeropuertoRepository;

    public EstimacionDuracionVueloDTO estimar(
            Integer origenId,
            Integer destinoId,
            boolean escala,
            LocalDate fechaSalida,
            LocalTime horaSalida) {

        if (origenId == null || destinoId == null) {
            throw new IllegalArgumentException("El aeropuerto de origen y destino son obligatorios.");
        }
        if (Objects.equals(origenId, destinoId)) {
            throw new IllegalArgumentException("El aeropuerto de origen y destino deben ser distintos.");
        }

        Aeropuerto origen = aeropuertoRepository.findById(origenId)
                .orElseThrow(() -> new AeropuertoInvalidoException("Aeropuerto origen no encontrado. ID: " + origenId));
        Aeropuerto destino = aeropuertoRepository.findById(destinoId)
                .orElseThrow(() -> new AeropuertoInvalidoException("Aeropuerto destino no encontrado. ID: " + destinoId));

        Optional<CatalogoCoordenadasAeropuertos.Coordenadas> coordOrigen =
                CatalogoCoordenadasAeropuertos.resolverPara(origen);
        Optional<CatalogoCoordenadasAeropuertos.Coordenadas> coordDestino =
                CatalogoCoordenadasAeropuertos.resolverPara(destino);

        if (coordOrigen.isEmpty() || coordDestino.isEmpty()) {
            return EstimacionDuracionVueloDTO.noEstimable(
                    escala,
                    "No hay coordenadas registradas para alguno de los aeropuertos seleccionados. Podés cargarlas en Aeropuertos o ingresar la llegada manualmente."
            );
        }

        double distanciaKm = calcularDistanciaKm(
                coordOrigen.get().latitud(), coordOrigen.get().longitud(),
                coordDestino.get().latitud(), coordDestino.get().longitud());
        double distanciaRedondeada = Math.round(distanciaKm * 10.0) / 10.0;

        int duracionMinutos = estimarDuracionMinutos(distanciaKm, escala);
        String duracionFormateada = formatearDuracion(duracionMinutos);

        LocalDate fechaLlegada = null;
        LocalTime horaLlegada = null;
        if (fechaSalida != null && horaSalida != null) {
            LocalDateTime llegada = LocalDateTime.of(fechaSalida, horaSalida).plusMinutes(duracionMinutos);
            fechaLlegada = llegada.toLocalDate();
            horaLlegada = llegada.toLocalTime();
        }

        return EstimacionDuracionVueloDTO.builder()
                .estimable(true)
                .distanciaKm(distanciaRedondeada)
                .duracionMinutos(duracionMinutos)
                .duracionFormateada(duracionFormateada)
                .fechaLlegadaEstimada(fechaLlegada)
                .horaLlegadaEstimada(horaLlegada)
                .incluyeEscala(escala)
                .build();
    }

    /** Distancia ortodrómica entre dos coordenadas en km mediante la fórmula de Haversine. */
    public static double calcularDistanciaKm(double lat1, double lon1, double lat2, double lon2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double radLat1 = Math.toRadians(lat1);
        double radLat2 = Math.toRadians(lat2);

        double a = Math.sin(dLat / 2.0) * Math.sin(dLat / 2.0)
                + Math.cos(radLat1) * Math.cos(radLat2)
                * Math.sin(dLon / 2.0) * Math.sin(dLon / 2.0);
        double c = 2.0 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0.0, 1.0 - a)));
        return RADIO_TIERRA_KM * c;
    }

    /**
     * Estima los minutos totales promedio de vuelo (redondeado a múltiplos de 5 minutos
     * para coincidir con el selector horario del panel de administración).
     */
    public static int estimarDuracionMinutos(double distanciaKm, boolean escala) {
        double vueloMin = (Math.max(0.0, distanciaKm) / VELOCIDAD_CRUCERO_KMH) * 60.0;
        double bruto = vueloMin + MINUTOS_DESPEGUE_ATERRIZAJE + (escala ? MINUTOS_ESCALA_EXTRA : 0);
        int redondeado = (int) (Math.round(bruto / 5.0) * 5);
        return Math.max(MINUTOS_MINIMOS, redondeado);
    }

    public static String formatearDuracion(int minutos) {
        int total = Math.max(0, minutos);
        int horas = total / 60;
        int resto = total % 60;
        return String.format("%dh %02dm", horas, resto);
    }
}

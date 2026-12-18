package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Resultado de la estimación geodésica (Haversine) de distancia, duración promedio
 * y fecha/hora estimada de llegada para un vuelo entre dos aeropuertos.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EstimacionDuracionVueloDTO {
    private boolean estimable;
    private Double distanciaKm;
    private Integer duracionMinutos;
    private String duracionFormateada;
    private LocalDate fechaLlegadaEstimada;
    private LocalTime horaLlegadaEstimada;
    private boolean incluyeEscala;
    private String mensaje;

    public static EstimacionDuracionVueloDTO noEstimable(boolean incluyeEscala, String mensaje) {
        return EstimacionDuracionVueloDTO.builder()
                .estimable(false)
                .incluyeEscala(incluyeEscala)
                .mensaje(mensaje)
                .build();
    }
}

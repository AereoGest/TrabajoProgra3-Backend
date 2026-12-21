package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.EstadoClaveIa;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/** Vista administrativa segura de una clave IA: jamás devuelve la clave completa. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OpenRouterApiKeyResponse {
    private Integer id;
    private String etiqueta;
    private String claveEnmascarada;
    private Boolean activa;
    private Integer prioridad;
    private EstadoClaveIa estado;
    private String ultimoError;
    private LocalDateTime ultimoUso;
    private LocalDateTime ultimoErrorFecha;
    private LocalDateTime cooldownHasta;
    private Long totalExitos;
    private Long totalErrores;
    private LocalDateTime fechaCreacion;
    private LocalDateTime fechaActualizacion;
}

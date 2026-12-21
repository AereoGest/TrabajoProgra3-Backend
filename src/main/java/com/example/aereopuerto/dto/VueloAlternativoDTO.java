package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalTime;

/** Resumen liviano de un vuelo alternativo disponible con igual origen y destino. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class VueloAlternativoDTO {
    private Integer id;
    private String ruta;
    private LocalDate fechaSalida;
    private LocalTime horaSalida;
    private LocalDate fechaLlegada;
    private LocalTime horaLlegada;
    private Double precioOriginal;
    private Double precioFinal;
    private Double porcentajeDescuento;
    private Boolean escala;
    private Integer asientosDisponibles;
}

package com.example.aereopuerto.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DescuentoVueloRequest {

    @NotNull(message = "El vuelo es obligatorio.")
    private Integer vueloId;

    @NotNull(message = "El porcentaje de descuento es obligatorio.")
    @DecimalMin(value = "1.0", message = "El porcentaje debe ser al menos 1%.")
    @DecimalMax(value = "90.0", message = "El porcentaje no puede superar el 90%.")
    private Double porcentaje;

    @Size(max = 150, message = "La descripción no puede superar los 150 caracteres.")
    private String descripcion;

    @NotNull(message = "La fecha de inicio es obligatoria.")
    private LocalDate fechaInicio;

    @NotNull(message = "La fecha de fin es obligatoria.")
    private LocalDate fechaFin;

    private Boolean activo;
}

package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.estadoAvion;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AvionDTO {
    @NotBlank(message = "El identificador es obligatorio.")
    @Size(max = 20, message = "El identificador no puede superar los 20 caracteres.")
    private String identificador;

    @NotNull(message = "La capacidad de bodega es obligatoria.")
    @DecimalMin(value = "1.0", message = "La capacidad de bodega debe ser de al menos 1 kg.")
    @DecimalMax(value = "500000.0", message = "La capacidad de bodega no puede superar los 500.000 kg.")
    private Double capacidadBodega;

    @NotNull(message = "La capacidad de pasajeros es obligatoria.")
    @Min(value = 1, message = "La capacidad de pasajeros debe ser un número entero mayor a 0.")
    @Max(value = 900, message = "La capacidad de pasajeros no puede superar 900.")
    private Integer capacidadPasajeros;

    @NotBlank(message = "El modelo es obligatorio.")
    @Size(min = 2, max = 100, message = "El modelo debe tener entre 2 y 100 caracteres.")
    private String modelo;

    private estadoAvion estado;
}

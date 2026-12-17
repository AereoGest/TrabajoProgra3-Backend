package com.example.aereopuerto.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class AeropuertoDTO {

    @NotBlank(message = "El nombre es obligatorio.")
    @Pattern(
            regexp = "^(?=(?:.*[a-zA-ZáéíóúÁÉÍÓÚüÜñÑ]){4,})[a-zA-ZáéíóúÁÉÍÓÚüÜñÑ ]+$",
            message = "El nombre solo puede contener letras y espacios, con al menos 4 letras."
    )
    private String nombre;

    @NotBlank(message = "El código IATA es obligatorio.")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "El código IATA debe tener exactamente 3 letras.")
    private String codigoIata;

    @NotBlank(message = "La ciudad es obligatoria.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚüÜñÑ ]+$", message = "La ciudad solo puede contener letras y espacios.")
    private String ciudad;

    @NotBlank(message = "El país es obligatorio.")
    @Pattern(regexp = "^[a-zA-ZáéíóúÁÉÍÓÚüÜñÑ ]+$", message = "El país solo puede contener letras y espacios.")
    private String pais;

    @DecimalMin(value = "-90.0", message = "La latitud debe estar entre -90 y 90.")
    @DecimalMax(value = "90.0", message = "La latitud debe estar entre -90 y 90.")
    private Double latitud;

    @DecimalMin(value = "-180.0", message = "La longitud debe estar entre -180 y 180.")
    @DecimalMax(value = "180.0", message = "La longitud debe estar entre -180 y 180.")
    private Double longitud;
}

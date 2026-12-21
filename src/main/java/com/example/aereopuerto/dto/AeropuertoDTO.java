package com.example.aereopuerto.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AeropuertoDTO {

    @NotBlank(message = "El nombre es obligatorio.")
    @Size(min = 4, max = 150, message = "El nombre debe tener entre 4 y 150 caracteres.")
    @Pattern(
            regexp = "^(?=(?:.*[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ]){4,})[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ ]+$",
            message = "El nombre solo puede contener letras y espacios, con al menos 4 letras."
    )
    private String nombre;

    @NotBlank(message = "El código IATA es obligatorio.")
    @Pattern(regexp = "^[A-Za-z]{3}$", message = "El código IATA debe tener exactamente 3 letras.")
    private String codigoIata;

    @NotBlank(message = "La ciudad es obligatoria.")
    @Size(min = 2, max = 100, message = "La ciudad debe tener entre 2 y 100 caracteres.")
    @Pattern(
            regexp = "^(?=(?:.*[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ]){2,})[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ .\\-']+$",
            message = "La ciudad debe contener al menos 2 letras y solo caracteres válidos."
    )
    private String ciudad;

    @NotBlank(message = "El país es obligatorio.")
    @Size(min = 2, max = 100, message = "El país debe tener entre 2 y 100 caracteres.")
    @Pattern(
            regexp = "^(?=(?:.*[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ]){2,})[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ .\\-']+$",
            message = "El país debe contener al menos 2 letras y solo caracteres válidos."
    )
    private String pais;

    @DecimalMin(value = "-90.0", message = "La latitud debe estar entre -90 y 90.")
    @DecimalMax(value = "90.0", message = "La latitud debe estar entre -90 y 90.")
    private Double latitud;

    @DecimalMin(value = "-180.0", message = "La longitud debe estar entre -180 y 180.")
    @DecimalMax(value = "180.0", message = "La longitud debe estar entre -180 y 180.")
    private Double longitud;
}

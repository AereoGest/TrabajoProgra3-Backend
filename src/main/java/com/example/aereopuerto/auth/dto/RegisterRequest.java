package com.example.aereopuerto.auth.dto;

import jakarta.validation.constraints.*;
import lombok.Data;

@Data
public class RegisterRequest {

    @NotBlank(message = "El email es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.EMAIL, message = ReglasDatosPersonales.MENSAJE_EMAIL)
    @Size(max = 254, message = "El email no puede superar los 150 caracteres")
    private String email;

    @NotBlank(message = "La contraseña es obligatoria")
    @Pattern(
            regexp = ReglasDatosPersonales.PASSWORD,
            message = ReglasDatosPersonales.MENSAJE_PASSWORD
    )
    private String password;

    /** Confirmación explícita de lectura y aceptación de términos y política de privacidad. */
    private Boolean aceptoTerminos;

    private Integer versionTerminos;

    private Integer versionPrivacidad;
}

package com.example.aereopuerto.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ResetPasswordRequest {
    @NotBlank(message = "El enlace de restablecimiento es inválido o está incompleto.")
    private String token;

    @NotBlank(message = "La nueva contraseña es obligatoria")
    @Pattern(
            regexp = ReglasDatosPersonales.PASSWORD,
            message = ReglasDatosPersonales.MENSAJE_PASSWORD
    )
    private String newPassword;
}

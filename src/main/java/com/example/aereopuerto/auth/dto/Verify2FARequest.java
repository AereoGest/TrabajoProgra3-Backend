package com.example.aereopuerto.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class Verify2FARequest {
    @NotBlank(message = "El email es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.EMAIL, message = ReglasDatosPersonales.MENSAJE_EMAIL)
    private String email;

    @NotBlank(message = "El código es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.CODIGO_2FA, message = "El código de verificación debe tener exactamente 6 dígitos")
    private String code;
}

package com.example.aereopuerto.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@AllArgsConstructor
@NoArgsConstructor
public class TotpVerifyRequest {

    @NotBlank(message = "La clave de configuración es requerida")
    private String secret;

    @NotBlank(message = "El código es requerido")
    @Pattern(regexp = ReglasDatosPersonales.CODIGO_2FA, message = "El código debe tener exactamente 6 dígitos")
    private String code;
}

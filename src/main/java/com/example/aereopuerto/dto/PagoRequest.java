package com.example.aereopuerto.dto;

import com.example.aereopuerto.auth.dto.ReglasDatosPersonales;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PagoRequest {
    @NotBlank(message = "Faltan los datos de autorización de la tarjeta")
    @Size(max = 255, message = "Datos de autorización inválidos")
    private String token;

    @NotNull(message = "La cantidad de cuotas es obligatoria")
    @Min(value = 1, message = "La cantidad mínima de cuotas es 1")
    @Max(value = 24, message = "La cantidad máxima de cuotas permitida es 24")
    private Integer installments;

    @NotBlank(message = "Falta el medio de pago")
    @Size(max = 50, message = "Medio de pago inválido")
    private String paymentMethodId;

    @Size(max = 50, message = "Emisor inválido")
    private String issuerId;

    @NotBlank(message = "El correo de facturación es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.EMAIL, message = ReglasDatosPersonales.MENSAJE_EMAIL)
    @Size(max = 254, message = "El correo electrónico no puede superar los 150 caracteres")
    private String payerEmail;

    @NotBlank(message = "El tipo de documento del titular es obligatorio")
    @Size(max = 20, message = "Tipo de documento inválido")
    private String payerDocType;

    @NotBlank(message = "El número de documento del titular es obligatorio")
    @Size(max = 20, message = "Número de documento inválido")
    private String payerDocNumber;

    /** País de facturación: 'AR' (Argentina -> CUIT/CUIL) o 'EXTERIOR' (Pasaporte / ID fiscal). Por defecto 'AR'. */
    @Size(max = 20, message = "País de facturación inválido")
    private String paisFacturacion;

    /** Teléfono de contacto de facturación en formato internacional (+ seguido de 8 a 15 dígitos). */
    @Pattern(regexp = "^$|" + ReglasDatosPersonales.TELEFONO, message = ReglasDatosPersonales.MENSAJE_TELEFONO)
    private String telefono;

    @NotBlank(message = "La identificación fiscal (CUIT/CUIL o ID fiscal) es obligatoria")
    @Size(max = 20, message = "Identificación fiscal demasiado larga")
    private String cuil;

    @NotBlank(message = "La situación fiscal es obligatoria")
    @Size(max = 50, message = "Situación fiscal inválida")
    private String situacionFiscal;

    /** Millas a canjear como descuento (1 milla = $1). Opcional: si no viene, no se usan millas. */
    @Min(value = 0, message = "Las millas a canjear no pueden ser negativas")
    private Integer millasACanjear;
}

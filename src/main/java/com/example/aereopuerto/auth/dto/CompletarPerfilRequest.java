package com.example.aereopuerto.auth.dto;

import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.model.enums.Sexo;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.*;
import lombok.Data;

import java.time.LocalDate;

@Data
public class CompletarPerfilRequest {

    public static final LocalDate FECHA_NACIMIENTO_MINIMA = ReglasDatosPersonales.FECHA_NACIMIENTO_MINIMA;

    @NotBlank(message = "El nombre es obligatorio.")
    @Size(min = 2, max = 100, message = "El nombre debe tener entre 2 y 100 caracteres.")
    @Pattern(regexp = ReglasDatosPersonales.SOLO_LETRAS, message = ReglasDatosPersonales.MENSAJE_NOMBRE)
    private String nombre;

    @NotBlank(message = "El apellido es obligatorio.")
    @Size(min = 2, max = 100, message = "El apellido debe tener entre 2 y 100 caracteres.")
    @Pattern(regexp = ReglasDatosPersonales.SOLO_LETRAS, message = ReglasDatosPersonales.MENSAJE_NOMBRE)
    private String apellido;

    @NotBlank(message = "El número de documento es obligatorio.")
    @Size(max = 20, message = "El número de documento es demasiado largo.")
    private String numeroIdentificador;

    @NotNull(message = "El tipo de identificador es obligatorio.")
    private Identificador identificador;

    @JsonIgnore
    @AssertTrue(message = "El DNI debe tener 7 u 8 dígitos válidos (sin todos ceros) y el pasaporte entre 6 y 9 caracteres alfanuméricos.")
    public boolean isDocumentoValido() {
        return ReglasDatosPersonales.documentoValido(identificador, numeroIdentificador);
    }

    @NotNull(message = "El sexo es obligatorio.")
    private Sexo sexo;

    @NotNull(message = "La fecha de nacimiento es obligatoria.")
    @Past(message = "La fecha de nacimiento debe ser anterior a la fecha actual.")
    private LocalDate fechaNacimiento;

    @JsonIgnore
    @AssertTrue(message = "La fecha de nacimiento no puede ser anterior al 01/01/1900.")
    public boolean isFechaNacimientoMinimaValida() {
        return fechaNacimiento == null || !fechaNacimiento.isBefore(FECHA_NACIMIENTO_MINIMA);
    }

    @JsonIgnore
    @AssertTrue(message = "Debés ser mayor de 18 años para registrar tu perfil.")
    public boolean isMayorDeEdad() {
        return fechaNacimiento == null || ReglasDatosPersonales.esMayorDeEdad(fechaNacimiento);
    }

    @NotBlank(message = "El teléfono es obligatorio.")
    @Pattern(
            regexp = ReglasDatosPersonales.TELEFONO,
            message = ReglasDatosPersonales.MENSAJE_TELEFONO
    )
    private String telefono;
}

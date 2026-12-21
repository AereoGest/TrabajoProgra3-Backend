package com.example.aereopuerto.auth.dto;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.model.enums.Sexo;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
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
public class ActualizarClienteAdminRequest {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(min = 2, max = 100, message = "El nombre debe tener entre 2 y 100 caracteres")
    @Pattern(regexp = ReglasDatosPersonales.SOLO_LETRAS, message = ReglasDatosPersonales.MENSAJE_NOMBRE)
    private String nombre;

    @NotBlank(message = "El apellido es obligatorio")
    @Size(min = 2, max = 100, message = "El apellido debe tener entre 2 y 100 caracteres")
    @Pattern(regexp = ReglasDatosPersonales.SOLO_LETRAS, message = ReglasDatosPersonales.MENSAJE_NOMBRE)
    private String apellido;

    @NotNull(message = "El tipo de identificación es obligatorio")
    private Identificador identificador;

    @NotBlank(message = "El número de documento es obligatorio")
    @Size(max = 20, message = "El documento no puede superar los 20 caracteres")
    private String numeroIdentificador;

    @JsonIgnore
    @AssertTrue(message = "El DNI debe tener 7 u 8 dígitos válidos y el pasaporte entre 6 y 9 caracteres alfanuméricos")
    public boolean isDocumentoValido() {
        return ReglasDatosPersonales.documentoValido(identificador, numeroIdentificador);
    }

    @NotNull(message = "La fecha de nacimiento es obligatoria")
    @Past(message = "La fecha de nacimiento debe ser anterior a hoy")
    private LocalDate fechaNacimiento;

    @JsonIgnore
    @AssertTrue(message = "La fecha de nacimiento no puede ser anterior al 01/01/1900")
    public boolean isFechaNacimientoMinimaValida() {
        return fechaNacimiento == null || !fechaNacimiento.isBefore(CompletarPerfilRequest.FECHA_NACIMIENTO_MINIMA);
    }

    @JsonIgnore
    @AssertTrue(message = "El cliente debe ser mayor de 18 años")
    public boolean isMayorDeEdad() {
        return fechaNacimiento == null || ReglasDatosPersonales.esMayorDeEdad(fechaNacimiento);
    }

    @NotNull(message = "El sexo es obligatorio")
    private Sexo sexo;

    @NotBlank(message = "El email es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.EMAIL, message = ReglasDatosPersonales.MENSAJE_EMAIL)
    @Size(max = 254, message = "El email no puede superar los 150 caracteres")
    private String email;

    @NotBlank(message = "El teléfono es obligatorio")
    @Pattern(regexp = ReglasDatosPersonales.TELEFONO, message = ReglasDatosPersonales.MENSAJE_TELEFONO)
    private String telefono;

    // Opcional: si viene, tiene que cumplir la misma regla que en el registro (permite vacío o null)
    @Pattern(regexp = "^$|" + ReglasDatosPersonales.PASSWORD, message = ReglasDatosPersonales.MENSAJE_PASSWORD)
    private String password;

    @NotNull(message = "El rol es obligatorio")
    private Role role;
}

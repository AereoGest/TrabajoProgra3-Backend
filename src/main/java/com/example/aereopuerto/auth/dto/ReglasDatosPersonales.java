package com.example.aereopuerto.auth.dto;

import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.Identificador;

import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.time.Period;
import java.util.Locale;
import java.util.Set;

/**
 * Reglas centralizadas de formato y validación de datos personales, fiscales y credenciales
 * compartidas por registro, perfil, reservas, pasajes, facturación y panel de administración.
 */
public final class ReglasDatosPersonales {

    private ReglasDatosPersonales() {
    }

    /**
     * Nombres y apellidos reales: permite letras con tildes/diéresis, espacios, guiones y apóstrofes,
     * exige al menos 2 letras significativas y entre 2 y 100 caracteres totales.
     */
    public static final String SOLO_LETRAS =
            "^(?=(?:.*[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ]){2,})[a-zA-ZáéíóúÁÉÍÓÚüÜïÏñÑ' \\-]{2,100}$";
    public static final String MENSAJE_NOMBRE =
            "Debe tener entre 2 y 100 caracteres (al menos 2 letras; admite tildes, diéresis, espacios, guiones y apóstrofes)";

    /**
     * Correo electrónico estricto: sin espacios, con @, dominio válido y extensión de al menos 2 letras (.com, .com.ar, .org, etc.).
     */
    public static final String EMAIL =
            "^[a-zA-Z0-9ñÑ!#$%&'*/=?^_+\\-{|}~]+(?:\\.[a-zA-Z0-9ñÑ!#$%&'*/=?^_+\\-{|}~]+)*@(?:[a-zA-Z0-9](?:[a-zA-Z0-9-]*[a-zA-Z0-9])?\\.)+[a-zA-Z]{2,}$";
    public static final String MENSAJE_EMAIL =
            "Ingresá un correo electrónico válido (por ejemplo: nombre@dominio.com o .com.ar, sin espacios)";

    /**
     * Teléfono en formato internacional: '+' seguido de 8 a 15 dígitos (ej.: +5491112345678).
     */
    public static final String TELEFONO = "^\\+\\d{8,15}$";
    public static final String MENSAJE_TELEFONO =
            "El teléfono debe tener formato internacional: '+' seguido de 8 a 15 dígitos (ej.: +5491112345678)";

    /**
     * Contraseña segura: entre 8 y 64 caracteres ASCII imprimibles (sin espacios ni emojis),
     * con al menos una minúscula, una mayúscula y un carácter especial.
     */
    public static final String PASSWORD =
            "^(?=.*[a-z])(?=.*[A-Z])(?=.*[!@#$%^&*()_+\\-=\\[\\]{};':\"\\\\|,.<>/?`~])[\\x21-\\x7E]{8,64}$";
    public static final String MENSAJE_PASSWORD =
            "La contraseña debe tener entre 8 y 64 caracteres (sin espacios ni emojis), con al menos una mayúscula, una minúscula y un símbolo";

    /** DNI argentino: 7 u 8 dígitos, prohibiendo valores compuestos únicamente por ceros (ej. 00000000). */
    public static final String DNI = "^(?!0+$)\\d{7,8}$";

    /** Pasaporte: entre 6 y 9 caracteres alfanuméricos en mayúscula, sin espacios ni símbolos. */
    public static final String PASAPORTE = "^[A-Z0-9]{6,9}$";

    /** Identificación fiscal / pasaporte del exterior: 6 a 20 caracteres alfanuméricos en mayúscula. */
    public static final String ID_FISCAL_EXTERIOR = "^[A-Z0-9]{6,20}$";

    /** Código numérico de 6 dígitos para 2FA / autenticador. */
    public static final String CODIGO_2FA = "^\\d{6}$";

    public static final LocalDate FECHA_NACIMIENTO_MINIMA = LocalDate.of(1900, 1, 1);

    public static final Set<String> SITUACIONES_FISCALES_VALIDAS = Set.of(
            "Consumidor Final",
            "Responsable Inscripto",
            "Monotributista",
            "Exento"
    );

    private static final Set<String> PREFIJOS_CUIT_VALIDOS = Set.of(
            "20", "23", "24", "27", "30", "33", "34"
    );

    private static final int[] MULTIPLICADORES_CUIT = {5, 4, 3, 2, 7, 6, 5, 4, 3, 2};

    public static String normalizarEmail(String email) {
        return email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean emailValido(String email) {
        if (email == null || email.isEmpty()) return false;
        if (!email.equals(email.trim())) return false;
        if (!email.matches(EMAIL)) return false;

        String[] partes = email.toLowerCase(Locale.ROOT).split("@");
        if (email.getBytes(StandardCharsets.UTF_8).length > 254
                || partes[0].getBytes(StandardCharsets.UTF_8).length > 64) return false;

        // Gmail no permite la ñ
        return !(partes[0].contains("ñ") && partes[1].matches("(gmail|googlemail)\\.com"));
    }

    public static boolean nombreValido(String valor) {
        if (valor == null) return false;
        String limpio = valor.trim();
        return limpio.matches(SOLO_LETRAS);
    }

    public static boolean telefonoValido(String telefono) {
        if (telefono == null) return false;
        return telefono.trim().matches(TELEFONO);
    }

    public static boolean passwordValida(String password) {
        if (password == null) return false;
        return password.matches(PASSWORD);
    }

    /**
     * Valida DNI (7-8 dígitos, no todo ceros) o Pasaporte (6-9 alfanuméricos mayúsculas sin guiones ni espacios).
     * Null/blank se delega a @NotNull/@NotBlank.
     */
    public static boolean documentoValido(Identificador tipo, String numero) {
        if (tipo == null || numero == null || numero.isBlank()) {
            return true;
        }
        String limpio = numero.trim();
        if (tipo == Identificador.DNI) {
            return limpio.matches(DNI);
        }
        return limpio.toUpperCase(Locale.ROOT).matches(PASAPORTE) && !limpio.contains(" ") && !limpio.contains("-");
    }

    public static String normalizarDocumentoEstricto(Identificador tipo, String numero) {
        if (numero == null) return null;
        String trimmed = numero.trim();
        return tipo == Identificador.PASAPORTE ? trimmed.toUpperCase(Locale.ROOT) : trimmed;
    }

    public static boolean esMayorDeEdad(LocalDate fechaNacimiento) {
        if (fechaNacimiento == null || fechaNacimiento.isBefore(FECHA_NACIMIENTO_MINIMA)) {
            return false;
        }
        return Period.between(fechaNacimiento, ZonaHoraria.hoy()).getYears() >= 18;
    }

    /**
     * Valida CUIT/CUIL argentino (11 dígitos exactos o XX-XXXXXXXX-X):
     * comprueba prefijo válido (20/23/24/27/30/33/34) y dígito verificador módulo 11 de AFIP/ARCA.
     */
    public static boolean esCuitCuilValido(String raw) {
        if (raw == null || raw.isBlank()) {
            return false;
        }
        String trimmed = raw.trim();
        String digitos;
        if (trimmed.matches("^\\d{11}$")) {
            digitos = trimmed;
        } else if (trimmed.matches("^\\d{2}-\\d{8}-\\d$")) {
            digitos = trimmed.replace("-", "");
        } else {
            return false;
        }
        String prefijo = digitos.substring(0, 2);
        if (!PREFIJOS_CUIT_VALIDOS.contains(prefijo)) {
            return false;
        }
        int suma = 0;
        for (int i = 0; i < 10; i++) {
            suma += Character.getNumericValue(digitos.charAt(i)) * MULTIPLICADORES_CUIT[i];
        }
        int resto = suma % 11;
        int esperado = (resto == 0) ? 0 : (resto == 1 ? -1 : 11 - resto);
        int digitoVerificador = Character.getNumericValue(digitos.charAt(10));
        return digitoVerificador == esperado;
    }

    public static String normalizarCuitCuil(String raw) {
        if (raw == null) return null;
        return raw.trim().replace("-", "");
    }

    public static boolean esIdFiscalExteriorValido(String raw) {
        if (raw == null || raw.isBlank()) return false;
        String trimmed = raw.trim().toUpperCase(Locale.ROOT);
        return trimmed.matches(ID_FISCAL_EXTERIOR);
    }

    public static boolean situacionFiscalValida(String situacionFiscal) {
        return situacionFiscal != null && SITUACIONES_FISCALES_VALIDAS.contains(situacionFiscal.trim());
    }

    /**
     * Determina el tipo de comprobante fiscal emitido por AeroGest (Responsable Inscripto)
     * según la condición impositiva del comprador (Ley 27.618 / ARCA).
     */
    public static String tipoComprobantePara(String situacionFiscal) {
        if (situacionFiscal == null) return "Factura B";
        return switch (situacionFiscal.trim()) {
            case "Responsable Inscripto", "Monotributista" -> "Factura A";
            default -> "Factura B";
        };
    }
}

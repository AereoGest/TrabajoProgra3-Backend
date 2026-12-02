package com.example.aereopuerto.model;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Reglas de descuento por rol interno (SCRUM-114):
 * los usuarios con rol EMPLEADO o ADMIN obtienen un descuento (por defecto 40%) al comprar un vuelo.
 */
public final class PoliticaDescuentoPersonal {

    public static final BigDecimal TASA_POR_DEFECTO = new BigDecimal("0.40");
    private static final BigDecimal CIEN = new BigDecimal("100");

    private PoliticaDescuentoPersonal() {
    }

    public static boolean aplicaDescuento(User usuario) {
        if (usuario == null || usuario.getRole() == null) {
            return false;
        }
        return usuario.getRole() == Role.ROLE_EMPLEADO || usuario.getRole() == Role.ROLE_ADMIN;
    }

    public static BigDecimal tasaEfectiva(BigDecimal tasaConfigurada) {
        if (tasaConfigurada == null) {
            return TASA_POR_DEFECTO;
        }
        if (tasaConfigurada.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (tasaConfigurada.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE;
        }
        return tasaConfigurada;
    }

    public static BigDecimal calcularDescuento(BigDecimal totalSinDescuento, BigDecimal tasa) {
        if (totalSinDescuento == null || totalSinDescuento.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal tasaValida = tasaEfectiva(tasa);
        if (tasaValida.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return totalSinDescuento.multiply(tasaValida).setScale(0, RoundingMode.HALF_UP);
    }

    public static BigDecimal aplicarDescuento(BigDecimal totalSinDescuento, BigDecimal tasa) {
        if (totalSinDescuento == null || totalSinDescuento.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal descuento = calcularDescuento(totalSinDescuento, tasa);
        return totalSinDescuento.subtract(descuento).max(BigDecimal.ZERO);
    }

    public static BigDecimal porcentajeVisible(BigDecimal tasa) {
        return tasaEfectiva(tasa).multiply(CIEN).setScale(2, RoundingMode.HALF_UP);
    }
}

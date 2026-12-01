package com.example.aereopuerto.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Reglas del programa de millas de AeroGest.
 * <ul>
 *   <li>Se gana 1 milla por cada $100 pagados en dinero (SCRUM-95).</li>
 *   <li>Cada milla canjeada descuenta $1 del total a pagar (SCRUM-58).</li>
 * </ul>
 */
public final class ProgramaMillas {

    /** Pesos pagados que hacen falta para ganar 1 milla. */
    public static final int PESOS_POR_MILLA_GANADA = 100;

    /** Cuántos pesos descuenta cada milla canjeada. */
    public static final int PESOS_POR_MILLA_CANJEADA = 1;

    private ProgramaMillas() {
    }

    /** Millas que se ganan al pagar ese monto (ej. $200.000 -> 2.000 millas). */
    public static int millasGanadasPor(BigDecimal montoPagado) {
        if (montoPagado == null || montoPagado.signum() <= 0) return 0;
        return montoPagado.divide(BigDecimal.valueOf(PESOS_POR_MILLA_GANADA), 0, RoundingMode.FLOOR).intValue();
    }

    /** Cuántos pesos descuentan esas millas. */
    public static BigDecimal descuentoPor(int millas) {
        return BigDecimal.valueOf((long) Math.max(millas, 0) * PESOS_POR_MILLA_CANJEADA);
    }
}

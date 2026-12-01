package com.example.aereopuerto.model.enums;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum MetodosDePago {
    TARJETA_CREDITO,
    TARJETA_DEBITO,
    TRANSFERENCIA,
    MERCADOPAGO,
    /** La reserva se pagó entera con millas (no pasó por Mercado Pago). */
    MILLAS;

    @JsonCreator
    public static MetodosDePago fromString(String value) {
        if (value == null) return null;
        return MetodosDePago.valueOf(value.toUpperCase());
    }
}
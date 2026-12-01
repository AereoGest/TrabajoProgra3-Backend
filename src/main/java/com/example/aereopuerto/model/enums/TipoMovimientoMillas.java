package com.example.aereopuerto.model.enums;

/** Qué pasó con las millas en cada movimiento del historial. */
public enum TipoMovimientoMillas {
    /** Se sumaron millas por una compra pagada (SCRUM-95). */
    ACUMULACION,
    /** Se usaron millas para pagar una reserva (SCRUM-58). */
    CANJE,
    /** Se devolvieron millas canjeadas (reserva cancelada, pago rechazado o reintento de pago). */
    DEVOLUCION_CANJE,
    /** Se restaron las millas que había sumado una reserva que se canceló (SCRUM-96). */
    REVERSION_ACUMULACION
}

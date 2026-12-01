package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.TipoMovimientoMillas;

import java.time.LocalDateTime;

/** Un movimiento del historial de millas, tal como lo ve el usuario. */
public record MovimientoMillasDTO(
        Integer id,
        TipoMovimientoMillas tipo,
        int cantidad,
        int saldoResultante,
        LocalDateTime fecha,
        String codigoReserva,
        String descripcion) {
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.model.enums.MetodosDePago;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Se publica cuando se aprueba el pago de una reserva y se emite su factura (SCRUM-93).
 * El correo con el recibo de pago se envía recién al confirmarse la transacción (ver {@link NotificadorReciboPago}).
 */
public record ReciboPagoEvent(
        String emailDestinatario,
        String nombreTitular,
        String codigoReserva,
        Integer facturaId,
        LocalDateTime fechaEmision,
        String cuil,
        String situacionFiscal,
        MetodosDePago metodoDePago,
        Integer cuotas,
        Long mercadoPagoId,
        String descripcionVuelo,
        List<String> pasajeros,
        BigDecimal valorReserva,
        BigDecimal porcentajeDescuentoPersonal,
        BigDecimal montoDescuentoPersonal,
        Integer millasCanjeadas,
        BigDecimal totalCobradoEnDinero,
        Integer millasGanadas) {
}

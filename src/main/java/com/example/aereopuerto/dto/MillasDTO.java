package com.example.aereopuerto.dto;

import java.util.List;

/**
 * Saldo de millas del usuario y su historial (SCRUM-75).
 *
 * @param saldo                  millas disponibles
 * @param pesosPorMillaGanada    cuántos pesos hay que pagar para ganar 1 milla (100)
 * @param pesosPorMillaCanjeada  cuántos pesos descuenta cada milla al canjearla (1)
 * @param movimientos            historial, del más nuevo al más viejo
 */
public record MillasDTO(
        int saldo,
        int pesosPorMillaGanada,
        int pesosPorMillaCanjeada,
        List<MovimientoMillasDTO> movimientos) {
}

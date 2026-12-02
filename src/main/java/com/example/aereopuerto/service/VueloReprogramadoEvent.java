package com.example.aereopuerto.service;

import com.example.aereopuerto.model.Vuelo;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/**
 * Se publica cuando la aerolínea reprograma un vuelo (pasa a estado REPROGRAMADO o cambia fecha/hora).
 * Los mails se mandan recién cuando la transacción se confirma (ver {@link NotificadorReprogramacionVuelo}).
 */
public record VueloReprogramadoEvent(
        Vuelo vuelo,
        LocalDate fechaSalidaAnterior,
        LocalTime horaSalidaAnterior,
        LocalDate fechaLlegadaAnterior,
        LocalTime horaLlegadaAnterior,
        List<Aviso> avisos) {

    /** Datos para avisarle a un cliente que su vuelo comprado fue reprogramado. */
    public record Aviso(String email, String nombre, String codigoReserva) {
    }
}

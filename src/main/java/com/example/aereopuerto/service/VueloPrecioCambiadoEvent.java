package com.example.aereopuerto.service;

import com.example.aereopuerto.model.Vuelo;

import java.util.List;

/**
 * Evento publicado cuando cambia el precio de un vuelo que tiene usuarios siguiéndolo
 * mediante alertas de precio activas o favoritos.
 */
public record VueloPrecioCambiadoEvent(
        Vuelo vuelo,
        Double precioAnterior,
        Double precioNuevo,
        List<Aviso> avisos
) {
    public record Aviso(String email, String nombre, String motivo) {}
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.model.Vuelo;

import java.util.List;

/**
 * Evento publicado cuando cambia el precio efectivo de un vuelo que tiene usuarios siguiéndolo
 * mediante alertas de precio activas o favoritos.
 */
public record VueloPrecioCambiadoEvent(
        Vuelo vuelo,
        String ruta,
        String salida,
        Double precioAnterior,
        Double precioNuevo,
        List<Aviso> avisos
) {
    /** Constructor compatible con tests y código legado. */
    public VueloPrecioCambiadoEvent(Vuelo vuelo, Double precioAnterior, Double precioNuevo, List<Aviso> avisos) {
        this(vuelo, NotificadorReprogramacionVuelo.describirRuta(vuelo), "", precioAnterior, precioNuevo, avisos);
    }

    public record Aviso(
            String email,
            String nombre,
            String motivo,
            Double precioAnteriorPersonalizado,
            Double precioNuevoPersonalizado
    ) {
        public Aviso(String email, String nombre, String motivo) {
            this(email, nombre, motivo, null, null);
        }
    }
}

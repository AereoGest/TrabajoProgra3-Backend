package com.example.aereopuerto.model;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

/**
 * Fuente única de fecha y hora oficial de AeroGest (Argentina),
 * evitando desfasajes horarios (UTC vs ART) en servidores Docker/cloud.
 */
public final class ZonaHoraria {

    public static final ZoneId ZONA_ARGENTINA = ZoneId.of("America/Argentina/Buenos_Aires");

    private ZonaHoraria() {
    }

    public static LocalDate hoy() {
        return LocalDate.now(ZONA_ARGENTINA);
    }

    public static LocalTime horaActual() {
        return LocalTime.now(ZONA_ARGENTINA);
    }

    public static LocalDateTime ahora() {
        return LocalDateTime.now(ZONA_ARGENTINA);
    }
}

package com.example.aereopuerto.service;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** El check-in abre 48 horas antes de la salida del vuelo y cierra 45 minutos antes. */
public final class VentanaCheckin {

    public static final Duration APERTURA = Duration.ofHours(48);
    public static final Duration CIERRE = Duration.ofMinutes(45);

    private static final DateTimeFormatter FORMATO = DateTimeFormatter.ofPattern("dd/MM 'a las' HH:mm");

    private VentanaCheckin() {
    }

    public static void validar(LocalDateTime salida, LocalDateTime ahora) {
        LocalDateTime abre = salida.minus(APERTURA);
        if (ahora.isBefore(abre)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El check-in se habilita 48 horas antes del vuelo, desde el " + abre.format(FORMATO));
        }
        if (ahora.isAfter(salida.minus(CIERRE))) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "El check-in cierra 45 minutos antes de la salida del vuelo");
        }
    }
}
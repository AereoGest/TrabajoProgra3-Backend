package com.example.aereopuerto.service;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VentanaCheckinTest {

    private static final LocalDateTime SALIDA = LocalDateTime.of(2027, 1, 12, 18, 30);

    @Test
    void rechazaAntesDeLas48Horas() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> VentanaCheckin.validar(SALIDA, SALIDA.minusHours(48).minusMinutes(1)));
        assertTrue(ex.getReason().contains("10/01 a las 18:30"));
    }

    @Test
    void permiteJustoA48Horas() {
        assertDoesNotThrow(() -> VentanaCheckin.validar(SALIDA, SALIDA.minusHours(48)));
    }

    @Test
    void permiteJustoA45Minutos() {
        assertDoesNotThrow(() -> VentanaCheckin.validar(SALIDA, SALIDA.minusMinutes(45)));
    }

    @Test
    void rechazaAMenosDe45Minutos() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> VentanaCheckin.validar(SALIDA, SALIDA.minusMinutes(44)));
        assertTrue(ex.getReason().contains("45 minutos"));
    }

    @Test
    void rechazaSiElVueloYaSalio() {
        assertThrows(ResponseStatusException.class, () -> VentanaCheckin.validar(SALIDA, SALIDA.plusMinutes(1)));
    }
}
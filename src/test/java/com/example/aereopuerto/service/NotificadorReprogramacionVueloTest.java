package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.Vuelo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NotificadorReprogramacionVueloTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private NotificadorReprogramacionVuelo notificador;

    private final Vuelo vuelo = Vuelo.builder()
            .id(10)
            .aeropuertoOrigen(Aeropuerto.builder().ciudad("Buenos Aires").codigoIata("EZE").build())
            .aeropuertoDestino(Aeropuerto.builder().ciudad("Madrid").codigoIata("MAD").build())
            .fechaSalida(LocalDate.of(2026, 12, 16))
            .horaSalida(LocalTime.of(14, 30))
            .fechaLlegada(LocalDate.of(2026, 12, 17))
            .horaLlegada(LocalTime.of(2, 30))
            .build();

    @Test
    @DisplayName("Describe ruta y horarios de reprogramación en formato legible")
    void describirRutaYHorario_armaTextos() {
        assertEquals("Buenos Aires (EZE) → Madrid (MAD)", NotificadorReprogramacionVuelo.describirRuta(vuelo));
        assertEquals("Salida 16/12/2026 14:30 · Llegada 17/12/2026 02:30",
                NotificadorReprogramacionVuelo.describirHorario(
                        vuelo.getFechaSalida(), vuelo.getHoraSalida(),
                        vuelo.getFechaLlegada(), vuelo.getHoraLlegada()));
    }

    @Test
    @DisplayName("Envía un mail por reserva afectada y si uno falla continúa con el resto")
    void notificar_unMailFalla_sigueConElResto() {
        VueloReprogramadoEvent evento = new VueloReprogramadoEvent(
                vuelo,
                LocalDate.of(2026, 12, 15), LocalTime.of(10, 0),
                LocalDate.of(2026, 12, 15), LocalTime.of(22, 0),
                List.of(
                        new VueloReprogramadoEvent.Aviso("falla@mail.com", "Ana", "RES-1"),
                        new VueloReprogramadoEvent.Aviso("ok@mail.com", "Luis", "RES-2")));

        doThrow(new RuntimeException("SMTP caído"))
                .when(emailService)
                .sendVueloReprogramadoEmail(eq("falla@mail.com"), any(), any(), any(), any(), any());

        assertDoesNotThrow(() -> notificador.notificar(evento));

        verify(emailService).sendVueloReprogramadoEmail(
                eq("ok@mail.com"),
                eq("Luis"),
                eq("RES-2"),
                eq("Buenos Aires (EZE) → Madrid (MAD)"),
                eq("Salida 15/12/2026 10:00 · Llegada 15/12/2026 22:00"),
                eq("Salida 16/12/2026 14:30 · Llegada 17/12/2026 02:30"));
    }
}

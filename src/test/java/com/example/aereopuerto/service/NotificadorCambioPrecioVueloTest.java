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

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificadorCambioPrecioVueloTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private NotificadorCambioPrecioVuelo notificador;

    @Test
    @DisplayName("Envía correos a todos los destinatarios y continúa aunque uno falle")
    void notificar_continuaSiFallaUnCorreo() {
        Vuelo vuelo = Vuelo.builder()
                .id(10)
                .aeropuertoOrigen(Aeropuerto.builder().ciudad("Buenos Aires").codigoIata("EZE").build())
                .aeropuertoDestino(Aeropuerto.builder().ciudad("Bariloche").codigoIata("BRC").build())
                .fechaSalida(LocalDate.of(2027, 1, 20))
                .horaSalida(LocalTime.of(9, 15))
                .build();

        VueloPrecioCambiadoEvent evento = new VueloPrecioCambiadoEvent(
                vuelo,
                150000.0,
                120000.0,
                List.of(
                        new VueloPrecioCambiadoEvent.Aviso("falla@test.com", "Ana", "alertas de precio"),
                        new VueloPrecioCambiadoEvent.Aviso("ok@test.com", "Luis", "favoritos")
                )
        );

        doThrow(new RuntimeException("SMTP caído"))
                .when(emailService).sendCambioPrecioVueloEmail(
                        eq("falla@test.com"), any(), any(), any(), any(), any(), any());

        notificador.notificar(evento);

        verify(emailService).sendCambioPrecioVueloEmail(
                eq("falla@test.com"), eq("Ana"), eq("Buenos Aires (EZE) → Bariloche (BRC)"),
                eq("20/01/2027 09:15"), eq(150000.0), eq(120000.0), eq("alertas de precio"));
        verify(emailService).sendCambioPrecioVueloEmail(
                eq("ok@test.com"), eq("Luis"), eq("Buenos Aires (EZE) → Bariloche (BRC)"),
                eq("20/01/2027 09:15"), eq(150000.0), eq(120000.0), eq("favoritos"));
    }
}

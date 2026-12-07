package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.model.enums.MetodosDePago;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificadorReciboPagoTest {

    @Mock
    private EmailService emailService;

    @InjectMocks
    private NotificadorReciboPago notificador;

    private ReciboPagoEvent eventoValido() {
        return new ReciboPagoEvent(
                "cliente@aerogest.com",
                "Juan",
                "AC-2026-REC1",
                42,
                LocalDateTime.of(2026, 12, 7, 15, 30),
                "20351234561",
                "Consumidor Final",
                MetodosDePago.TARJETA_CREDITO,
                3,
                123456789L,
                "Buenos Aires → Madrid (2026-12-20)",
                List.of("Juan Pérez (ECONOMICA) · Asiento 12A"),
                new BigDecimal("125000.00"),
                null,
                null,
                5000,
                new BigDecimal("120000.00"),
                1200);
    }

    @Test
    @DisplayName("Envía el recibo de pago a través de EmailService cuando el evento tiene destinatario válido")
    void notificar_eventoValido_enviaRecibo() {
        ReciboPagoEvent evento = eventoValido();
        notificador.notificar(evento);
        verify(emailService).sendReciboPagoEmail(evento);
    }

    @Test
    @DisplayName("Si falla el envío SMTP no propaga excepción")
    void notificar_smtpCaido_noPropagaExcepcion() {
        ReciboPagoEvent evento = eventoValido();
        doThrow(new RuntimeException("SMTP caído")).when(emailService).sendReciboPagoEmail(evento);

        assertDoesNotThrow(() -> notificador.notificar(evento));
    }

    @Test
    @DisplayName("Ignora eventos sin destinatario válido")
    void notificar_sinEmail_noEnvia() {
        ReciboPagoEvent sinEmail = new ReciboPagoEvent(
                "   ", "Juan", "AC-1", 1, LocalDateTime.now(), "20351234561",
                "Consumidor Final", MetodosDePago.MERCADOPAGO, 1, null,
                "", List.of(), BigDecimal.TEN, null, null, null, BigDecimal.TEN, 0);

        notificador.notificar(sinEmail);
        verifyNoInteractions(emailService);
    }
}

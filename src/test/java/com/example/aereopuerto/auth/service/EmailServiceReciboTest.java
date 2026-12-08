package com.example.aereopuerto.auth.service;

import com.example.aereopuerto.model.enums.MetodosDePago;
import com.example.aereopuerto.service.ReciboPagoEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EmailServiceReciboTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    @Test
    @DisplayName("sendReciboPagoEmail arma asunto y cuerpo con comprobante, CUIL, medio de pago, descuentos y total")
    void sendReciboPagoEmail_armaReciboCompleto() {
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://aereogest.duckdns.org");

        ReciboPagoEvent evento = new ReciboPagoEvent(
                "ana@aerogest.com",
                "Ana",
                "AC-2026-XYZ9",
                75,
                LocalDateTime.of(2026, 12, 7, 14, 15),
                "27345678901",
                "Monotributista",
                MetodosDePago.TARJETA_CREDITO,
                3,
                99887766L,
                "Buenos Aires → Bariloche (2026-12-22)",
                List.of("Ana Gómez (BUSINESS) · Asiento 2A"),
                new BigDecimal("90000"),
                new BigDecimal("40.00"),
                new BigDecimal("60000"),
                10000,
                new BigDecimal("80000"),
                800);

        emailService.sendReciboPagoEmail(evento);

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage msg = captor.getValue();
        assertArrayEquals(new String[]{"ana@aerogest.com"}, msg.getTo());
        assertEquals("Recibo de pago REC-000075 - Reserva AC-2026-XYZ9", msg.getSubject());

        String texto = msg.getText();
        assertNotNull(texto);
        assertTrue(texto.contains("Hola Ana"));
        assertTrue(texto.contains("REC-000075"));
        assertTrue(texto.contains("AC-2026-XYZ9"));
        assertTrue(texto.contains("07/12/2026 14:15"));
        assertTrue(texto.contains("27345678901"));
        assertTrue(texto.contains("Monotributista"));
        assertTrue(texto.contains("Tarjeta de crédito (3 cuotas)"));
        assertTrue(texto.contains("99887766"));
        assertTrue(texto.contains("Ana Gómez (BUSINESS) · Asiento 2A"));
        assertTrue(texto.contains("Descuento personal (40%)"));
        assertTrue(texto.contains("Millas canjeadas: 10000"));
        assertTrue(texto.contains("Millas sumadas por esta compra: 800"));
    }
}

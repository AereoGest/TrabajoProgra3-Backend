package com.example.aereopuerto.auth.service;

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

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class EmailServiceCambioPrecioTest {

    @Mock
    private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    @Test
    @DisplayName("Al bajar el precio envía asunto de oferta con precio anterior, nuevo, porcentaje y enlaces")
    void sendCambioPrecioVueloEmail_baja_armaCorreoCompleto() {
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://aereogest.duckdns.org");

        emailService.sendCambioPrecioVueloEmail(
                "cliente@test.com",
                "Lucía",
                "Buenos Aires (EZE) → Mendoza (MDZ)",
                "20/01/2027 10:00",
                100000.0,
                80000.0,
                "alertas de precio y favoritos"
        );

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage msg = captor.getValue();
        assertArrayEquals(new String[]{"cliente@test.com"}, msg.getTo());
        assertNotNull(msg.getSubject());
        assertTrue(msg.getSubject().contains("Bajó el precio"));
        assertNotNull(msg.getText());
        assertTrue(msg.getText().contains("Hola Lucía"));
        assertTrue(msg.getText().contains("alertas de precio y favoritos"));
        assertTrue(msg.getText().contains("-20%"));
        assertTrue(msg.getText().contains("https://aereogest.duckdns.org/alertas"));
    }

    @Test
    @DisplayName("Al subir el precio envía asunto de actualización de precio con variación positiva")
    void sendCambioPrecioVueloEmail_sube_armaCorreoActualizacion() {
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://aereogest.duckdns.org");

        emailService.sendCambioPrecioVueloEmail(
                "cliente@test.com",
                null,
                "Buenos Aires (EZE) → Córdoba (COR)",
                "25/01/2027 15:00",
                100000.0,
                115000.0,
                "favoritos"
        );

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mailSender).send(captor.capture());

        SimpleMailMessage msg = captor.getValue();
        assertTrue(msg.getSubject().contains("Actualización de precio"));
        assertTrue(msg.getText().contains("+15%"));
        assertTrue(msg.getText().contains("favoritos"));
    }
}

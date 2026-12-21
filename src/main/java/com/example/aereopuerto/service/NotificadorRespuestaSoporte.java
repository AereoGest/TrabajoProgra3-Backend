package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envía el correo electrónico al creador del ticket de soporte cuando el equipo responde,
 * solo después del commit en la base de datos (sin duplicados).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificadorRespuestaSoporte {

    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void notificar(RespuestaSoporteEvent evento) {
        if (evento == null || evento.emailDestinatario() == null || evento.emailDestinatario().isBlank()) {
            return;
        }
        try {
            emailService.sendRespuestaSoporteEmail(
                    evento.emailDestinatario(),
                    evento.nombreUsuario(),
                    evento.ticketId(),
                    evento.asunto(),
                    evento.nombreAgente(),
                    evento.contenidoRespuesta()
            );
        } catch (Exception e) {
            log.warn("No se pudo enviar correo de respuesta del ticket #{} a {}: {}",
                    evento.ticketId(), evento.emailDestinatario(), e.getMessage());
        }
    }
}

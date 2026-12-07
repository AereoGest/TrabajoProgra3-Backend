package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Envía el correo con el recibo de pago recién después de confirmarse la transacción de pago (SCRUM-93).
 * Si el envío de mail falla, la compra y la factura permanecen guardadas y solo se registra un warning.
 */
@Component
@RequiredArgsConstructor
public class NotificadorReciboPago {

    private static final Logger log = LoggerFactory.getLogger(NotificadorReciboPago.class);

    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void notificar(ReciboPagoEvent evento) {
        if (evento == null || evento.emailDestinatario() == null || evento.emailDestinatario().isBlank()) {
            return;
        }
        try {
            emailService.sendReciboPagoEmail(evento);
        } catch (Exception e) {
            log.warn("No se pudo enviar el recibo de pago de la reserva {} a {}: {}",
                    evento.codigoReserva(), evento.emailDestinatario(), e.getMessage());
        }
    }
}

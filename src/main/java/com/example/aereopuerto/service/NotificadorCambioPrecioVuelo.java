package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.model.Vuelo;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.format.DateTimeFormatter;

/**
 * Envía correos automáticos a clientes que siguen un vuelo (en alertas de precio activas o favoritos)
 * después de confirmarse el cambio de precio en la base de datos.
 */
@Component
@RequiredArgsConstructor
public class NotificadorCambioPrecioVuelo {

    private static final Logger log = LoggerFactory.getLogger(NotificadorCambioPrecioVuelo.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void notificar(VueloPrecioCambiadoEvent evento) {
        String ruta = NotificadorReprogramacionVuelo.describirRuta(evento.vuelo());
        String salida = describirSalida(evento.vuelo());

        for (VueloPrecioCambiadoEvent.Aviso aviso : evento.avisos()) {
            try {
                emailService.sendCambioPrecioVueloEmail(
                        aviso.email(),
                        aviso.nombre(),
                        ruta,
                        salida,
                        evento.precioAnterior(),
                        evento.precioNuevo(),
                        aviso.motivo()
                );
            } catch (Exception e) {
                log.warn("No se pudo enviar notificación de cambio de precio del vuelo #{} a {}: {}",
                        evento.vuelo().getId(), aviso.email(), e.getMessage());
            }
        }
    }

    private static String describirSalida(Vuelo vuelo) {
        if (vuelo == null) return "";
        StringBuilder sb = new StringBuilder();
        if (vuelo.getFechaSalida() != null) {
            sb.append(vuelo.getFechaSalida().format(FECHA));
        }
        if (vuelo.getHoraSalida() != null) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(vuelo.getHoraSalida().format(HORA));
        }
        return sb.toString();
    }
}

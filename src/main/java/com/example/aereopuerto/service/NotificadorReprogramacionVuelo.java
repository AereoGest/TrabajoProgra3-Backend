package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.model.Vuelo;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

/**
 * Avisa por mail a los clientes con reservas compradas cuando un vuelo se reprograma.
 * Corre después de que el cambio se guardó: si un mail falla, la reprogramación ya está guardada
 * y el error solo se registra en el log.
 */
@Component
@RequiredArgsConstructor
public class NotificadorReprogramacionVuelo {

    private static final Logger log = LoggerFactory.getLogger(NotificadorReprogramacionVuelo.class);
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EmailService emailService;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void notificar(VueloReprogramadoEvent evento) {
        String ruta = describirRuta(evento.vuelo());
        String horarioAnterior = describirHorario(
                evento.fechaSalidaAnterior(), evento.horaSalidaAnterior(),
                evento.fechaLlegadaAnterior(), evento.horaLlegadaAnterior());
        String horarioNuevo = describirHorario(
                evento.vuelo().getFechaSalida(), evento.vuelo().getHoraSalida(),
                evento.vuelo().getFechaLlegada(), evento.vuelo().getHoraLlegada());

        for (VueloReprogramadoEvent.Aviso aviso : evento.avisos()) {
            try {
                emailService.sendVueloReprogramadoEmail(
                        aviso.email(), aviso.nombre(), aviso.codigoReserva(),
                        ruta, horarioAnterior, horarioNuevo);
            } catch (Exception e) {
                log.warn("No se pudo avisar la reprogramación de la reserva {} a {}: {}",
                        aviso.codigoReserva(), aviso.email(), e.getMessage());
            }
        }
    }

    /** Ej.: "Buenos Aires (EZE) → Madrid (MAD)". */
    static String describirRuta(Vuelo vuelo) {
        if (vuelo.getAeropuertoOrigen() != null && vuelo.getAeropuertoDestino() != null) {
            return vuelo.getAeropuertoOrigen().getCiudad()
                    + " (" + vuelo.getAeropuertoOrigen().getCodigoIata() + ") → "
                    + vuelo.getAeropuertoDestino().getCiudad()
                    + " (" + vuelo.getAeropuertoDestino().getCodigoIata() + ")";
        }
        return "#" + vuelo.getId();
    }

    /** Ej.: "Salida 15/12/2026 10:00 · Llegada 15/12/2026 22:00". */
    static String describirHorario(LocalDate fechaSalida, LocalTime horaSalida,
                                   LocalDate fechaLlegada, LocalTime horaLlegada) {
        StringBuilder sb = new StringBuilder();
        if (fechaSalida != null || horaSalida != null) {
            sb.append("Salida");
            if (fechaSalida != null) sb.append(" ").append(fechaSalida.format(FECHA));
            if (horaSalida != null) sb.append(" ").append(horaSalida.format(HORA));
        }
        if (fechaLlegada != null || horaLlegada != null) {
            if (!sb.isEmpty()) sb.append(" · ");
            sb.append("Llegada");
            if (fechaLlegada != null) sb.append(" ").append(fechaLlegada.format(FECHA));
            if (horaLlegada != null) sb.append(" ").append(horaLlegada.format(HORA));
        }
        return sb.toString();
    }
}

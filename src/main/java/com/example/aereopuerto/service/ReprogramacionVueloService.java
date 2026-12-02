package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.Reserva;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.repository.ReservaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Reúne las reservas compradas (CONFIRMADO / ACTIVO) de un vuelo reprogramado y publica
 * un {@link VueloReprogramadoEvent} para enviar el correo al confirmarse la transacción.
 */
@Service
@RequiredArgsConstructor
public class ReprogramacionVueloService {

    private final ReservaRepository reservaRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public void notificarReprogramacion(Vuelo vuelo,
                                        LocalDate fechaSalidaAnterior,
                                        LocalTime horaSalidaAnterior,
                                        LocalDate fechaLlegadaAnterior,
                                        LocalTime horaLlegadaAnterior) {
        if (vuelo == null || vuelo.getId() == null) {
            return;
        }

        List<Reserva> reservas = reservaRepository.findNoCanceladasPorVuelo(vuelo.getId());
        List<VueloReprogramadoEvent.Aviso> avisos = new ArrayList<>();
        Map<Integer, String> emailsPorPersona = new HashMap<>();

        for (Reserva reserva : reservas) {
            if (!esReservaComprada(reserva)) {
                continue;
            }
            String email = emailDelTitular(reserva, emailsPorPersona);
            if (email != null && !email.isBlank()) {
                String nombre = reserva.getPersona() != null ? reserva.getPersona().getNombre() : null;
                avisos.add(new VueloReprogramadoEvent.Aviso(email, nombre, reserva.getCodigoReserva()));
            }
        }

        if (!avisos.isEmpty()) {
            eventPublisher.publishEvent(new VueloReprogramadoEvent(
                    vuelo,
                    fechaSalidaAnterior,
                    horaSalidaAnterior,
                    fechaLlegadaAnterior,
                    horaLlegadaAnterior,
                    avisos));
        }
    }

    private static boolean esReservaComprada(Reserva reserva) {
        return reserva.getEstadoReserva() == EstadoReserva.CONFIRMADO
                || reserva.getEstadoReserva() == EstadoReserva.ACTIVO;
    }

    private String emailDelTitular(Reserva reserva, Map<Integer, String> cache) {
        if (reserva.getPersona() == null || reserva.getPersona().getId() == null) {
            return null;
        }
        Integer personaId = reserva.getPersona().getId();
        if (cache.containsKey(personaId)) {
            return cache.get(personaId);
        }
        String email = userRepository.findByPersonaId(personaId)
                .map(User::getEmail)
                .orElse(null);
        cache.put(personaId, email);
        return email;
    }
}

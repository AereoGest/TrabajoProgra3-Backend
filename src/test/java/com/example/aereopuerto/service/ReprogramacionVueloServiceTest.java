package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Reserva;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.repository.ReservaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReprogramacionVueloServiceTest {

    @Mock
    private ReservaRepository reservaRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private ReprogramacionVueloService service;

    @Test
    @DisplayName("Notifica únicamente a reservas compradas (CONFIRMADO y ACTIVO) e ignora PROCESANDO")
    void notificarReprogramacion_filtraReservasCompradasYPublicaEvento() {
        Vuelo vuelo = Vuelo.builder().id(5).build();
        Persona ana = Persona.builder().id(1).nombre("Ana").build();
        Persona luis = Persona.builder().id(2).nombre("Luis").build();
        Persona pedro = Persona.builder().id(3).nombre("Pedro").build();

        Reserva confirmada = Reserva.builder().id(10).codigoReserva("RES-CONF").estadoReserva(EstadoReserva.CONFIRMADO).persona(ana).build();
        Reserva activa = Reserva.builder().id(11).codigoReserva("RES-ACT").estadoReserva(EstadoReserva.ACTIVO).persona(luis).build();
        Reserva procesando = Reserva.builder().id(12).codigoReserva("RES-PROC").estadoReserva(EstadoReserva.PROCESANDO).persona(pedro).build();

        when(reservaRepository.findNoCanceladasPorVuelo(5)).thenReturn(List.of(confirmada, activa, procesando));
        when(userRepository.findByPersonaId(1)).thenReturn(Optional.of(User.builder().email("ana@mail.com").build()));
        when(userRepository.findByPersonaId(2)).thenReturn(Optional.of(User.builder().email("luis@mail.com").build()));

        LocalDate fSalAnt = LocalDate.of(2026, 12, 10);
        LocalTime hSalAnt = LocalTime.of(8, 0);
        LocalDate fLlegAnt = LocalDate.of(2026, 12, 10);
        LocalTime hLlegAnt = LocalTime.of(12, 0);

        service.notificarReprogramacion(vuelo, fSalAnt, hSalAnt, fLlegAnt, hLlegAnt);

        ArgumentCaptor<VueloReprogramadoEvent> captor = ArgumentCaptor.forClass(VueloReprogramadoEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());

        VueloReprogramadoEvent evento = captor.getValue();
        assertEquals(vuelo, evento.vuelo());
        assertEquals(fSalAnt, evento.fechaSalidaAnterior());
        assertEquals(hSalAnt, evento.horaSalidaAnterior());
        assertEquals(2, evento.avisos().size());
        assertEquals("ana@mail.com", evento.avisos().get(0).email());
        assertEquals("RES-CONF", evento.avisos().get(0).codigoReserva());
        assertEquals("luis@mail.com", evento.avisos().get(1).email());
        verify(userRepository, never()).findByPersonaId(3);
    }

    @Test
    @DisplayName("Si no hay reservas compradas con email válido no publica evento")
    void notificarReprogramacion_sinAvisos_noPublicaEvento() {
        Vuelo vuelo = Vuelo.builder().id(5).build();
        Reserva soloProcesando = Reserva.builder().id(12).codigoReserva("RES-PROC").estadoReserva(EstadoReserva.PROCESANDO).build();
        when(reservaRepository.findNoCanceladasPorVuelo(5)).thenReturn(List.of(soloProcesando));

        service.notificarReprogramacion(vuelo, LocalDate.now(), LocalTime.NOON, LocalDate.now(), LocalTime.MIDNIGHT);

        verify(eventPublisher, never()).publishEvent(any());
    }
}

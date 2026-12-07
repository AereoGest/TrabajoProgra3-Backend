package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.Favorito;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.FavoritoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificacionPrecioVueloServiceTest {

    @Mock
    private AlertaPrecioRepository alertaPrecioRepository;

    @Mock
    private FavoritoRepository favoritoRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private NotificacionPrecioVueloService service;

    private Vuelo vuelo;
    private Persona personaAmbos;
    private Persona personaSoloAlerta;
    private Persona personaSoloFavorito;

    @BeforeEach
    void setUp() {
        Aeropuerto eze = Aeropuerto.builder().id(1).ciudad("Buenos Aires").codigoIata("EZE").build();
        Aeropuerto mad = Aeropuerto.builder().id(2).ciudad("Madrid").codigoIata("MAD").build();
        vuelo = Vuelo.builder()
                .id(10)
                .aeropuertoOrigen(eze)
                .aeropuertoDestino(mad)
                .fechaSalida(LocalDate.now().plusDays(15))
                .horaSalida(LocalTime.of(14, 30))
                .precioVuelo(750000.0)
                .build();

        personaAmbos = Persona.builder().id(1).nombre("Ana").build();
        personaSoloAlerta = Persona.builder().id(2).nombre("Bruno").build();
        personaSoloFavorito = Persona.builder().id(3).nombre("Carla").build();
    }

    @Test
    @DisplayName("Deduplica destinatarios presentes en alertas activas y favoritos y combina el motivo")
    void notificarCambioPrecio_deduplicaAlertaYFavorito() {
        AlertaPrecio alertaAna = AlertaPrecio.builder()
                .id(1).persona(personaAmbos).vuelo(vuelo).precioReferencia(850000.0).activa(true).build();
        AlertaPrecio alertaBruno = AlertaPrecio.builder()
                .id(2).persona(personaSoloAlerta).vuelo(vuelo).precioReferencia(850000.0)
                .precioObjetivo(760000.0).activa(true).build();
        Favorito favAna = Favorito.builder()
                .id(10).persona(personaAmbos).vuelo(vuelo).fechaAgregado(LocalDateTime.now()).build();
        Favorito favCarla = Favorito.builder()
                .id(11).persona(personaSoloFavorito).vuelo(vuelo).fechaAgregado(LocalDateTime.now()).build();

        when(alertaPrecioRepository.findByVueloIdAndActivaTrue(10)).thenReturn(List.of(alertaAna, alertaBruno));
        when(favoritoRepository.findByVueloId(10)).thenReturn(List.of(favAna, favCarla));
        when(userRepository.findByPersonaId(1)).thenReturn(Optional.of(User.builder().email("ana@test.com").build()));
        when(userRepository.findByPersonaId(2)).thenReturn(Optional.of(User.builder().email("bruno@test.com").build()));
        when(userRepository.findByPersonaId(3)).thenReturn(Optional.of(User.builder().email("carla@test.com").build()));

        service.notificarCambioPrecio(vuelo, 850000.0, 750000.0);

        ArgumentCaptor<VueloPrecioCambiadoEvent> captor = ArgumentCaptor.forClass(VueloPrecioCambiadoEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());

        VueloPrecioCambiadoEvent evento = captor.getValue();
        assertEquals(850000.0, evento.precioAnterior());
        assertEquals(750000.0, evento.precioNuevo());
        assertEquals(3, evento.avisos().size());
        assertEquals("alertas de precio y favoritos", evento.avisos().get(0).motivo());
        assertEquals("alertas de precio", evento.avisos().get(1).motivo());
        assertEquals("favoritos", evento.avisos().get(2).motivo());
    }

    @Test
    @DisplayName("Si la alerta tiene precio objetivo y el nuevo precio sigue por encima, no notifica por alerta")
    void notificarCambioPrecio_noAlcanzaPrecioObjetivo_omiteAlerta() {
        AlertaPrecio alertaConObjetivo = AlertaPrecio.builder()
                .id(2).persona(personaSoloAlerta).vuelo(vuelo).precioReferencia(850000.0)
                .precioObjetivo(700000.0).activa(true).build();

        when(alertaPrecioRepository.findByVueloIdAndActivaTrue(10)).thenReturn(List.of(alertaConObjetivo));
        when(favoritoRepository.findByVueloId(10)).thenReturn(List.of());

        service.notificarCambioPrecio(vuelo, 850000.0, 750000.0);

        verifyNoInteractions(eventPublisher);
    }

    @Test
    @DisplayName("Si el precio no cambió, no consulta repositorios ni publica eventos")
    void notificarCambioPrecio_sinCambio_noHaceNada() {
        service.notificarCambioPrecio(vuelo, 750000.0, 750000.0);

        verifyNoInteractions(alertaPrecioRepository, favoritoRepository, userRepository, eventPublisher);
    }
}

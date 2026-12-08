package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.AlertaPrecioRequest;
import com.example.aereopuerto.dto.AlertaPrecioResponse;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.VueloRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AlertaPrecioServiceTest {

    @Mock
    private AlertaPrecioRepository alertaPrecioRepository;

    @Mock
    private VueloRepository vueloRepository;

    @Mock
    private UsuarioAutenticadoService usuarioAutenticadoService;

    @InjectMocks
    private AlertaPrecioService alertaPrecioService;

    private Persona persona;
    private Persona otraPersona;
    private Vuelo vueloVigente;

    @BeforeEach
    void setUp() {
        persona = Persona.builder().id(1).nombre("Franco").apellido("Rodriguez").build();
        otraPersona = Persona.builder().id(2).nombre("Otro").apellido("Usuario").build();

        Aeropuerto eze = Aeropuerto.builder().id(1).ciudad("Buenos Aires").codigoIata("EZE").build();
        Aeropuerto cor = Aeropuerto.builder().id(2).ciudad("Córdoba").codigoIata("COR").build();

        vueloVigente = Vuelo.builder()
                .id(10)
                .aeropuertoOrigen(eze)
                .aeropuertoDestino(cor)
                .fechaSalida(LocalDate.now().plusDays(10))
                .fechaLlegada(LocalDate.now().plusDays(10))
                .horaSalida(LocalTime.of(10, 0))
                .horaLlegada(LocalTime.of(11, 30))
                .precioVuelo(120000.0)
                .escala(false)
                .estado(estadoVuelo.PROGRAMADO)
                .build();
    }

    @Test
    @DisplayName("Crea una alerta activa registrando el precio actual como precio de referencia")
    void crearOActualizar_nuevaAlerta_creaActiva() {
        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);
        when(vueloRepository.findById(10)).thenReturn(Optional.of(vueloVigente));
        when(alertaPrecioRepository.findByPersonaIdAndVueloId(1, 10)).thenReturn(Optional.empty());
        when(alertaPrecioRepository.save(any(AlertaPrecio.class))).thenAnswer(inv -> {
            AlertaPrecio a = inv.getArgument(0);
            a.setId(55);
            return a;
        });

        AlertaPrecioResponse resp = alertaPrecioService.crearOActualizar(
                "franco@test.com", 10, new AlertaPrecioRequest(95000.0, true));

        assertEquals(55, resp.getId());
        assertEquals(10, resp.getVueloId());
        assertEquals(120000.0, resp.getPrecioReferencia());
        assertEquals(120000.0, resp.getPrecioActual());
        assertEquals(95000.0, resp.getPrecioObjetivo());
        assertEquals(0.0, resp.getDiferenciaPrecio());
        assertTrue(resp.getActiva());
        assertTrue(resp.getRutaVuelo().contains("Buenos Aires (EZE)"));
    }

    @Test
    @DisplayName("Si ya existe una alerta pausada, reactivarla actualiza precio de referencia y objetivo")
    void crearOActualizar_existentePausada_reactivaYActualizaReferencia() {
        vueloVigente.setPrecioVuelo(105000.0);
        AlertaPrecio existente = AlertaPrecio.builder()
                .id(7)
                .persona(persona)
                .vuelo(vueloVigente)
                .precioReferencia(130000.0)
                .precioObjetivo(110000.0)
                .activa(false)
                .fechaCreacion(LocalDateTime.now().minusDays(2))
                .build();

        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);
        when(vueloRepository.findById(10)).thenReturn(Optional.of(vueloVigente));
        when(alertaPrecioRepository.findByPersonaIdAndVueloId(1, 10)).thenReturn(Optional.of(existente));
        when(alertaPrecioRepository.save(any(AlertaPrecio.class))).thenAnswer(inv -> inv.getArgument(0));

        AlertaPrecioResponse resp = alertaPrecioService.crearOActualizar(
                "franco@test.com", 10, new AlertaPrecioRequest(90000.0, true));

        assertTrue(resp.getActiva());
        assertEquals(105000.0, resp.getPrecioReferencia());
        assertEquals(90000.0, resp.getPrecioObjetivo());
    }

    @Test
    @DisplayName("Rechaza crear alerta sobre vuelo cancelado o precio objetivo inválido")
    void crearOActualizar_validaciones_rechazaInvalidos() {
        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);

        Vuelo cancelado = Vuelo.builder()
                .id(11)
                .estado(estadoVuelo.CANCELADO)
                .fechaSalida(LocalDate.now().plusDays(5))
                .fechaLlegada(LocalDate.now().plusDays(5))
                .horaSalida(LocalTime.of(8, 0))
                .horaLlegada(LocalTime.of(10, 0))
                .precioVuelo(50000.0)
                .build();
        when(vueloRepository.findById(11)).thenReturn(Optional.of(cancelado));

        assertThrows(IllegalArgumentException.class,
                () -> alertaPrecioService.crearOActualizar("franco@test.com", 11, null));

        when(vueloRepository.findById(10)).thenReturn(Optional.of(vueloVigente));
        assertThrows(IllegalArgumentException.class,
                () -> alertaPrecioService.crearOActualizar("franco@test.com", 10, new AlertaPrecioRequest(-100.0, true)));

        when(vueloRepository.findById(999)).thenReturn(Optional.empty());
        assertThrows(VueloInvalidoException.class,
                () -> alertaPrecioService.crearOActualizar("franco@test.com", 999, null));
    }

    @Test
    @DisplayName("Impide que otro usuario modifique o elimine una alerta ajena")
    void cambiarEstadoYEliminar_alertaAjena_lanzaAccessDenied() {
        AlertaPrecio ajena = AlertaPrecio.builder()
                .id(20)
                .persona(otraPersona)
                .vuelo(vueloVigente)
                .precioReferencia(120000.0)
                .activa(true)
                .fechaCreacion(LocalDateTime.now())
                .build();

        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);
        when(alertaPrecioRepository.findById(20)).thenReturn(Optional.of(ajena));

        assertThrows(AccessDeniedException.class,
                () -> alertaPrecioService.cambiarEstado("franco@test.com", 20, false));
        assertThrows(AccessDeniedException.class,
                () -> alertaPrecioService.eliminar("franco@test.com", 20));
        verify(alertaPrecioRepository, never()).delete(any());
    }

    @Test
    @DisplayName("Lista solo las alertas activas y calcula diferencia de precio respecto a referencia")
    void obtenerMisAlertasActivas_calculaDiferencia() {
        vueloVigente.setPrecioVuelo(95000.0);
        AlertaPrecio activa = AlertaPrecio.builder()
                .id(3)
                .persona(persona)
                .vuelo(vueloVigente)
                .precioReferencia(120000.0)
                .precioObjetivo(100000.0)
                .activa(true)
                .fechaCreacion(LocalDateTime.now())
                .build();

        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);
        when(alertaPrecioRepository.findByPersonaIdAndActivaTrueOrderByFechaCreacionDesc(1))
                .thenReturn(List.of(activa));

        List<AlertaPrecioResponse> lista = alertaPrecioService.obtenerMisAlertasActivas("franco@test.com");

        assertEquals(1, lista.size());
        assertEquals(-25000.0, lista.get(0).getDiferenciaPrecio());
    }

    @Test
    @DisplayName("Eliminar alerta propia inexistente lanza 404 NOT_FOUND")
    void eliminar_inexistente_lanzaNotFound() {
        when(usuarioAutenticadoService.getPersonaPorEmail("franco@test.com")).thenReturn(persona);
        when(alertaPrecioRepository.findById(404)).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class, () -> alertaPrecioService.eliminar("franco@test.com", 404));
    }
}

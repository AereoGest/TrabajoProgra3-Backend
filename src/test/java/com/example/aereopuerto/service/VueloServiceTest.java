package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.AeropuertoInvalidoException;
import com.example.aereopuerto.Exceptions.AvionInvalidoException;
import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.dto.ValidacionVueloDTO;
import com.example.aereopuerto.dto.VueloDTO;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.Avion;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoAvion;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AeropuertoRepository;
import com.example.aereopuerto.repository.AvionRepository;
import com.example.aereopuerto.repository.PasajeRepository;
import com.example.aereopuerto.repository.VueloRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class VueloServiceTest {

    @Mock
    private VueloRepository vueloRepository;

    @Mock
    private AeropuertoRepository aeropuertoRepository;

    @Mock
    private AvionRepository avionRepository;

    @Mock
    private PasajeRepository pasajeRepository;

    @Mock
    private CancelacionVueloService cancelacionVueloService;

    @Mock
    private ReprogramacionVueloService reprogramacionVueloService;

    @Mock
    private NotificacionPrecioVueloService notificacionPrecioVueloService;

    @Mock
    private AsientoService asientoService;

    @InjectMocks
    private VueloService vueloService;

    private Aeropuerto ezeiza;
    private Aeropuerto madrid;
    private Avion avionDisponible;
    private LocalDate maniana;

    @BeforeEach
    void setUp() {
        maniana = LocalDate.now().plusDays(1);
        ezeiza = Aeropuerto.builder().id(1).nombre("Ezeiza").codigoIata("EZE").ciudad("Buenos Aires").pais("Argentina").build();
        madrid = Aeropuerto.builder().id(2).nombre("Barajas").codigoIata("MAD").ciudad("Madrid").pais("España").build();
        avionDisponible = Avion.builder().id(7).identificador("LV-ABC").modelo("A320")
                .capacidadPasajeros(180).capacidadBodega(5000.0).estado(estadoAvion.DISPONIBLE).build();
    }

    private VueloDTO dtoValido() {
        VueloDTO dto = new VueloDTO();
        dto.setAeropuertoOrigenId(1);
        dto.setAeropuertoDestinoId(2);
        dto.setAvionId(7);
        dto.setFechaSalida(maniana);
        dto.setHoraSalida(LocalTime.of(10, 0));
        dto.setFechaLlegada(maniana);
        dto.setHoraLlegada(LocalTime.of(22, 0));
        dto.setPrecioVuelo(850000.0);
        dto.setEscala(false);
        dto.setAsientosPrimera(8);
        dto.setAsientosEjecutiva(24);
        dto.setAsientosEconomica(148);
        return dto;
    }

    private void mockearReferencias() {
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(ezeiza));
        when(aeropuertoRepository.findById(2)).thenReturn(Optional.of(madrid));
        when(avionRepository.findById(7)).thenReturn(Optional.of(avionDisponible));
    }

    // ───────────────────────── Alta ─────────────────────────

    @Test
    @DisplayName("Alta válida: arma el vuelo desde los IDs y lo crea como PROGRAMADO por defecto")
    void crearVuelo_valido_creaProgramado() {
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(-1))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        Vuelo creado = vueloService.crearVuelo(dtoValido());

        assertEquals(estadoVuelo.PROGRAMADO, creado.getEstado());
        assertEquals(ezeiza, creado.getAeropuertoOrigen());
        assertEquals(madrid, creado.getAeropuertoDestino());
        assertEquals(avionDisponible, creado.getAvion());
        assertEquals(8, creado.getAsientosPrimera());
        assertEquals(24, creado.getAsientosEjecutiva());
        assertEquals(148, creado.getAsientosEconomica());
        verify(vueloRepository).save(any(Vuelo.class));
        verify(asientoService).sincronizarAsientosVuelo(creado);
    }

    @Test
    @DisplayName("Alta con campos obligatorios faltantes lanza excepción")
    void crearVuelo_sinAvion_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAvionId(null);

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con salida en el pasado lanza excepción")
    void crearVuelo_salidaEnElPasado_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setFechaSalida(LocalDate.now().minusDays(1));
        dto.setFechaLlegada(LocalDate.now().minusDays(1));

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta en estado CANCELADO no está permitida")
    void crearVuelo_estadoCancelado_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.CANCELADO);

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con origen igual a destino lanza excepción")
    void crearVuelo_origenIgualDestino_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAeropuertoDestinoId(1);
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(ezeiza));
        when(avionRepository.findById(7)).thenReturn(Optional.of(avionDisponible));

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con precio no positivo lanza excepción")
    void crearVuelo_precioInvalido_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setPrecioVuelo(0.0);
        mockearReferencias();

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con aeropuerto inexistente lanza excepción")
    void crearVuelo_aeropuertoInexistente_lanzaExcepcion() {
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.empty());

        assertThrows(AeropuertoInvalidoException.class, () -> vueloService.crearVuelo(dtoValido()));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con avión en mantenimiento lanza excepción")
    void crearVuelo_avionEnMantenimiento_lanzaExcepcion() {
        avionDisponible.setEstado(estadoAvion.MANTENIMIENTO);
        mockearReferencias();

        assertThrows(AvionInvalidoException.class, () -> vueloService.crearVuelo(dtoValido()));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con el avión ocupado en ese horario lanza excepción")
    void crearVuelo_conflictoHorario_lanzaExcepcion() {
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(-1))).thenReturn(true);

        assertThrows(AvionInvalidoException.class, () -> vueloService.crearVuelo(dtoValido()));
        verify(vueloRepository, never()).save(any());
    }

    // ───────────────────────── Modificación ─────────────────────────

    @Test
    @DisplayName("Modificación válida actualiza los datos del vuelo")
    void actualizarVuelo_valido_actualiza() {
        Vuelo existente = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(3))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.REPROGRAMADO);
        dto.setPrecioVuelo(990000.0);

        Vuelo actualizado = vueloService.actualizarVuelo(3, dto);

        assertEquals(estadoVuelo.REPROGRAMADO, actualizado.getEstado());
        assertEquals(990000.0, actualizado.getPrecioVuelo());
        assertEquals(madrid, actualizado.getAeropuertoDestino());
        verify(cancelacionVueloService, never()).cancelarReservasDelVuelo(any());
        verify(reprogramacionVueloService).notificarReprogramacion(eq(actualizado), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Modificación que cambia fecha u hora de un vuelo notifica reprogramación aunque siga PROGRAMADO")
    void actualizarVuelo_cambioHorario_notificaReprogramacion() {
        LocalTime horaOriginal = LocalTime.of(9, 0);
        Vuelo existente = Vuelo.builder()
                .id(3)
                .estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(maniana)
                .horaSalida(horaOriginal)
                .fechaLlegada(maniana)
                .horaLlegada(LocalTime.of(21, 0))
                .build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(3))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);
        dto.setHoraSalida(LocalTime.of(11, 0));
        dto.setHoraLlegada(LocalTime.of(23, 0));

        Vuelo actualizado = vueloService.actualizarVuelo(3, dto);

        verify(reprogramacionVueloService).notificarReprogramacion(
                eq(actualizado), eq(maniana), eq(horaOriginal), eq(maniana), eq(LocalTime.of(21, 0)));
    }

    @Test
    @DisplayName("Modificación solo de precio sin cambiar horario ni estado REPROGRAMADO no envía notificación")
    void actualizarVuelo_soloPrecio_noNotificaReprogramacion() {
        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);
        dto.setPrecioVuelo(920000.0);

        Vuelo existente = Vuelo.builder()
                .id(3)
                .estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(dto.getFechaSalida())
                .horaSalida(dto.getHoraSalida())
                .fechaLlegada(dto.getFechaLlegada())
                .horaLlegada(dto.getHoraLlegada())
                .build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(3))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        vueloService.actualizarVuelo(3, dto);

        verify(reprogramacionVueloService, never()).notificarReprogramacion(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("Modificación sin estado lanza excepción")
    void actualizarVuelo_sinEstado_lanzaExcepcion() {
        when(vueloRepository.findById(3)).thenReturn(Optional.of(Vuelo.builder().id(3).build()));

        assertThrows(VueloInvalidoException.class, () -> vueloService.actualizarVuelo(3, dtoValido()));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Modificación de un vuelo inexistente lanza excepción")
    void actualizarVuelo_inexistente_lanzaExcepcion() {
        when(vueloRepository.findById(99)).thenReturn(Optional.empty());

        assertThrows(VueloInvalidoException.class, () -> vueloService.actualizarVuelo(99, dtoValido()));
    }

    @Test
    @DisplayName("Modificación a CANCELADO no valida disponibilidad del avión")
    void actualizarVuelo_aCancelado_noValidaAvion() {
        Vuelo existente = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(existente));
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(ezeiza));
        when(aeropuertoRepository.findById(2)).thenReturn(Optional.of(madrid));
        avionDisponible.setEstado(estadoAvion.MANTENIMIENTO);
        when(avionRepository.findById(7)).thenReturn(Optional.of(avionDisponible));
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.CANCELADO);

        Vuelo actualizado = vueloService.actualizarVuelo(3, dto);

        assertEquals(estadoVuelo.CANCELADO, actualizado.getEstado());
        verify(vueloRepository, never()).existeConflictoHorario(anyInt(), any(), any(), any(), any(), anyInt());
        verify(cancelacionVueloService).cancelarReservasDelVuelo(actualizado);
    }

    // ───────────────────────── Baja ─────────────────────────

    @Test
    @DisplayName("Baja lógica: el vuelo pasa a CANCELADO y no se borra")
    void darDeBajaVuelo_programado_quedaCancelado() {
        Vuelo vuelo = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(vuelo));
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        Vuelo resultado = vueloService.darDeBajaVuelo(3);

        assertEquals(estadoVuelo.CANCELADO, resultado.getEstado());
        verify(vueloRepository, never()).deleteById(any());
        verify(cancelacionVueloService).cancelarReservasDelVuelo(resultado);
    }

    @Test
    @DisplayName("Baja de un vuelo ya cancelado lanza excepción")
    void darDeBajaVuelo_yaCancelado_lanzaExcepcion() {
        Vuelo vuelo = Vuelo.builder().id(3).estado(estadoVuelo.CANCELADO).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(vuelo));

        assertThrows(VueloInvalidoException.class, () -> vueloService.darDeBajaVuelo(3));
        verify(vueloRepository, never()).save(any());
        verify(cancelacionVueloService, never()).cancelarReservasDelVuelo(any());
    }

    @Test
    @DisplayName("Baja de un vuelo que ya finalizó lanza excepción")
    void darDeBajaVuelo_finalizado_lanzaExcepcion() {
        LocalDate ayer = LocalDate.now().minusDays(1);
        Vuelo vuelo = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(ayer).horaSalida(LocalTime.of(8, 0))
                .fechaLlegada(ayer).horaLlegada(LocalTime.of(10, 0)).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(vuelo));

        assertThrows(VueloInvalidoException.class, () -> vueloService.darDeBajaVuelo(3));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Modificación de un vuelo que ya finalizó lanza excepción")
    void actualizarVuelo_finalizado_lanzaExcepcion() {
        LocalDate ayer = LocalDate.now().minusDays(1);
        Vuelo vuelo = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(ayer).horaSalida(LocalTime.of(8, 0))
                .fechaLlegada(ayer).horaLlegada(LocalTime.of(10, 0)).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(vuelo));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);

        assertThrows(VueloInvalidoException.class, () -> vueloService.actualizarVuelo(3, dto));
        verify(vueloRepository, never()).save(any());
    }

    // ───────────────────────── Misma ciudad ─────────────────────────

    @Test
    @DisplayName("Alta entre dos aeropuertos de la misma ciudad (EZE → AEP) lanza excepción")
    void crearVuelo_mismaCiudad_lanzaExcepcion() {
        Aeropuerto aeroparque = Aeropuerto.builder().id(3).nombre("Aeroparque").codigoIata("AEP")
                .ciudad("buenos  aires").pais("Argentina").build();
        VueloDTO dto = dtoValido();
        dto.setAeropuertoDestinoId(3);
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(ezeiza));
        when(aeropuertoRepository.findById(3)).thenReturn(Optional.of(aeroparque));
        when(avionRepository.findById(7)).thenReturn(Optional.of(avionDisponible));

        VueloInvalidoException ex = assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        assertTrue(ex.getMessage().contains("misma ciudad"));
        verify(vueloRepository, never()).save(any());
    }

    // ───────────────────────── Validación en vivo ─────────────────────────

    @Test
    @DisplayName("Validar alta: devuelve el error cuando el avión ya tiene un vuelo en ese horario, sin guardar")
    void validarVuelo_conflictoHorario_devuelveError() {
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(-1))).thenReturn(true);

        ValidacionVueloDTO resultado = vueloService.validarVuelo(null, dtoValido());

        assertFalse(resultado.valido());
        assertTrue(resultado.mensaje().contains("ya tiene un vuelo"));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Validar alta con datos correctos devuelve válido, sin guardar")
    void validarVuelo_valido_devuelveOk() {
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(-1))).thenReturn(false);

        ValidacionVueloDTO resultado = vueloService.validarVuelo(null, dtoValido());

        assertTrue(resultado.valido());
        assertNull(resultado.mensaje());
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Validar modificación excluye al propio vuelo del chequeo de horario y no toca la entidad")
    void validarVuelo_modificacion_excluyePropioVuelo() {
        Vuelo existente = Vuelo.builder().id(3).estado(estadoVuelo.PROGRAMADO).precioVuelo(100.0).build();
        when(vueloRepository.findById(3)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(3))).thenReturn(false);

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);

        ValidacionVueloDTO resultado = vueloService.validarVuelo(3, dto);

        assertTrue(resultado.valido());
        assertEquals(100.0, existente.getPrecioVuelo());
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Baja de un vuelo inexistente lanza excepción")
    void darDeBajaVuelo_inexistente_lanzaExcepcion() {
        when(vueloRepository.findById(99)).thenReturn(Optional.empty());

        assertThrows(VueloInvalidoException.class, () -> vueloService.darDeBajaVuelo(99));
    }

    // ───────────────────────── Asientos por categoría ─────────────────────────

    @Test
    @DisplayName("Alta sin cantidades de asientos por categoría lanza excepción")
    void crearVuelo_sinCantidadesAsientos_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAsientosPrimera(null);

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con cantidad negativa de asientos lanza excepción")
    void crearVuelo_asientosNegativos_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAsientosEjecutiva(-1);
        mockearReferencias();

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta con 0 asientos en todas las categorías lanza excepción")
    void crearVuelo_ceroAsientosTotales_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAsientosPrimera(0);
        dto.setAsientosEjecutiva(0);
        dto.setAsientosEconomica(0);
        mockearReferencias();

        assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta cuya suma supera la capacidad del avión lanza excepción")
    void crearVuelo_superaCapacidadAvion_lanzaExcepcion() {
        VueloDTO dto = dtoValido();
        dto.setAsientosPrimera(20);
        dto.setAsientosEjecutiva(40);
        dto.setAsientosEconomica(130); // 190 > 180
        mockearReferencias();

        VueloInvalidoException ex = assertThrows(VueloInvalidoException.class, () -> vueloService.crearVuelo(dto));
        assertTrue(ex.getMessage().contains("supera la capacidad"));
        verify(vueloRepository, never()).save(any());
    }

    @Test
    @DisplayName("Alta permitiendo 0 en alguna categoría y suma menor o igual a capacidad es válida")
    void crearVuelo_conCeroEnUnaCategoriaYSumaMenorACapacidad_creaExitosamente() {
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(-1))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setAsientosPrimera(0);
        dto.setAsientosEjecutiva(20);
        dto.setAsientosEconomica(100); // 120 <= 180

        Vuelo creado = vueloService.crearVuelo(dto);

        assertEquals(0, creado.getAsientosPrimera());
        assertEquals(20, creado.getAsientosEjecutiva());
        assertEquals(100, creado.getAsientosEconomica());
        assertEquals(120, creado.capacidadTotalEfectiva());
        verify(asientoService).sincronizarAsientosVuelo(creado);
    }

    @Test
    @DisplayName("Al modificar el precio de un vuelo operativo se dispara la notificación automática de cambio de precio")
    void actualizarVuelo_cambioPrecio_notificaCambioPrecio() {
        Vuelo existente = Vuelo.builder()
                .id(15)
                .aeropuertoOrigen(ezeiza)
                .aeropuertoDestino(madrid)
                .avion(avionDisponible)
                .fechaSalida(maniana)
                .horaSalida(LocalTime.of(10, 0))
                .fechaLlegada(maniana)
                .horaLlegada(LocalTime.of(22, 0))
                .precioVuelo(900000.0)
                .escala(false)
                .estado(estadoVuelo.PROGRAMADO)
                .asientosPrimera(8)
                .asientosEjecutiva(24)
                .asientosEconomica(148)
                .build();

        when(vueloRepository.findById(15)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(15))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);
        dto.setPrecioVuelo(780000.0);

        Vuelo actualizado = vueloService.actualizarVuelo(15, dto);

        assertEquals(780000.0, actualizado.getPrecioVuelo());
        verify(notificacionPrecioVueloService).notificarCambioPrecio(actualizado, 900000.0, 780000.0);
    }

    @Test
    @DisplayName("Al modificar un vuelo sin cambiar su precio no se dispara notificación de precio")
    void actualizarVuelo_mismoPrecio_noNotificaCambioPrecio() {
        Vuelo existente = Vuelo.builder()
                .id(16)
                .aeropuertoOrigen(ezeiza)
                .aeropuertoDestino(madrid)
                .avion(avionDisponible)
                .fechaSalida(maniana)
                .horaSalida(LocalTime.of(10, 0))
                .fechaLlegada(maniana)
                .horaLlegada(LocalTime.of(22, 0))
                .precioVuelo(850000.0)
                .escala(false)
                .estado(estadoVuelo.PROGRAMADO)
                .asientosPrimera(8)
                .asientosEjecutiva(24)
                .asientosEconomica(148)
                .build();

        when(vueloRepository.findById(16)).thenReturn(Optional.of(existente));
        mockearReferencias();
        when(vueloRepository.existeConflictoHorario(eq(7), any(), any(), any(), any(), eq(16))).thenReturn(false);
        when(vueloRepository.save(any(Vuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        VueloDTO dto = dtoValido();
        dto.setEstado(estadoVuelo.PROGRAMADO);
        dto.setPrecioVuelo(850000.0);

        vueloService.actualizarVuelo(16, dto);

        verifyNoInteractions(notificacionPrecioVueloService);
    }
}

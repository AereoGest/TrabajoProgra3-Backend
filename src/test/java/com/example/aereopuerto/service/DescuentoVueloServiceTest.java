package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.dto.DescuentoVueloRequest;
import com.example.aereopuerto.dto.DescuentoVueloResponse;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.DescuentoVueloRepository;
import com.example.aereopuerto.repository.VueloRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DescuentoVueloServiceTest {

    @Mock
    private DescuentoVueloRepository descuentoRepository;

    @Mock
    private VueloRepository vueloRepository;

    @InjectMocks
    private DescuentoVueloService service;

    private Vuelo vuelo;
    private LocalDate hoy;

    @BeforeEach
    void setUp() {
        hoy = LocalDate.now();
        vuelo = Vuelo.builder()
                .id(10)
                .aeropuertoOrigen(Aeropuerto.builder().ciudad("Buenos Aires").codigoIata("EZE").build())
                .aeropuertoDestino(Aeropuerto.builder().ciudad("Madrid").codigoIata("MAD").build())
                .fechaSalida(hoy.plusDays(20))
                .horaSalida(LocalTime.of(10, 0))
                .fechaLlegada(hoy.plusDays(20))
                .horaLlegada(LocalTime.of(22, 0))
                .precioVuelo(200000.0)
                .estado(estadoVuelo.PROGRAMADO)
                .build();
    }

    @Test
    @DisplayName("Crea un descuento válido y calcula el precio promocional correctamente")
    void crear_valido_guardaYCalculaPrecio() {
        DescuentoVueloRequest req = DescuentoVueloRequest.builder()
                .vueloId(10)
                .porcentaje(25.0)
                .descripcion("Promo verano")
                .fechaInicio(hoy)
                .fechaFin(hoy.plusDays(10))
                .activo(true)
                .build();

        when(vueloRepository.findById(10)).thenReturn(Optional.of(vuelo));
        when(descuentoRepository.existeSolapamientoActivo(10, hoy, hoy.plusDays(10), null)).thenReturn(false);
        when(descuentoRepository.save(any(DescuentoVuelo.class))).thenAnswer(inv -> {
            DescuentoVuelo d = inv.getArgument(0);
            d.setId(5);
            return d;
        });

        DescuentoVueloResponse res = service.crear(req);

        assertEquals(5, res.id());
        assertEquals(10, res.vueloId());
        assertEquals(0, new BigDecimal("150000.00").compareTo(res.precioConDescuento()));
        assertTrue(res.vigente());
    }

    @Test
    @DisplayName("Rechaza crear descuento con porcentaje fuera de rango (1..90) o fechas invertidas")
    void crear_invalido_lanzaExcepcion() {
        DescuentoVueloRequest pctInvalido = DescuentoVueloRequest.builder()
                .vueloId(10).porcentaje(95.0).fechaInicio(hoy).fechaFin(hoy.plusDays(5)).build();
        assertThrows(VueloInvalidoException.class, () -> service.crear(pctInvalido));

        DescuentoVueloRequest fechasInvertidas = DescuentoVueloRequest.builder()
                .vueloId(10).porcentaje(20.0).fechaInicio(hoy.plusDays(5)).fechaFin(hoy).build();
        assertThrows(VueloInvalidoException.class, () -> service.crear(fechasInvertidas));
    }

    @Test
    @DisplayName("Rechaza crear un descuento activo solapado con otro en el mismo vuelo")
    void crear_solapado_lanzaExcepcion() {
        DescuentoVueloRequest req = DescuentoVueloRequest.builder()
                .vueloId(10).porcentaje(15.0).fechaInicio(hoy).fechaFin(hoy.plusDays(5)).activo(true).build();
        when(vueloRepository.findById(10)).thenReturn(Optional.of(vuelo));
        when(descuentoRepository.existeSolapamientoActivo(10, hoy, hoy.plusDays(5), null)).thenReturn(true);

        VueloInvalidoException ex = assertThrows(VueloInvalidoException.class, () -> service.crear(req));
        assertTrue(ex.getMessage().contains("Ya existe un descuento activo"));
        verify(descuentoRepository, never()).save(any());
    }

    @Test
    @DisplayName("Actualiza y elimina descuentos existentes validando existencia")
    void actualizarYEliminar_existente_funciona() {
        DescuentoVuelo existente = DescuentoVuelo.builder()
                .id(7).vuelo(vuelo).porcentaje(10.0).fechaInicio(hoy).fechaFin(hoy.plusDays(3)).activo(true).build();
        when(descuentoRepository.findById(7)).thenReturn(Optional.of(existente));
        when(vueloRepository.findById(10)).thenReturn(Optional.of(vuelo));
        when(descuentoRepository.existeSolapamientoActivo(10, hoy, hoy.plusDays(8), 7)).thenReturn(false);
        when(descuentoRepository.save(any(DescuentoVuelo.class))).thenAnswer(inv -> inv.getArgument(0));

        DescuentoVueloRequest req = DescuentoVueloRequest.builder()
                .vueloId(10).porcentaje(30.0).descripcion("Hot Sale").fechaInicio(hoy).fechaFin(hoy.plusDays(8)).activo(true).build();

        DescuentoVueloResponse actualizado = service.actualizar(7, req);
        assertEquals(30.0, actualizado.porcentaje());
        assertEquals(0, new BigDecimal("140000.00").compareTo(actualizado.precioConDescuento()));

        service.eliminar(7);
        verify(descuentoRepository).delete(existente);
    }

    @Test
    @DisplayName("calcularPrecioEfectivo aplica el mayor descuento vigente del vuelo")
    void calcularPrecioEfectivo_conVigente_aplicaDescuento() {
        DescuentoVuelo promo = DescuentoVuelo.builder()
                .id(1).vuelo(vuelo).porcentaje(20.0).fechaInicio(hoy.minusDays(1)).fechaFin(hoy.plusDays(2)).activo(true).build();
        when(descuentoRepository.findVigentesPorVuelo(eq(10), any(LocalDate.class))).thenReturn(List.of(promo));

        assertEquals(0, new BigDecimal("160000.00").compareTo(service.calcularPrecioEfectivo(vuelo)));
    }
}

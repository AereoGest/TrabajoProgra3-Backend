package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.ReservaInvalidaException;
import com.example.aereopuerto.dto.CapacidadCargaDTO;
import com.example.aereopuerto.model.Avion;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.model.enums.TipoEquipaje;
import com.example.aereopuerto.repository.PasajeRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CapacidadCargaServiceTest {

    @Mock
    private PasajeRepository pasajeRepository;

    @InjectMocks
    private CapacidadCargaService capacidadCargaService;

    private Vuelo vueloConCapacidad(double capacidadBodega) {
        return Vuelo.builder()
                .id(10)
                .avion(Avion.builder().id(1).capacidadBodega(capacidadBodega).build())
                .build();
    }

    @Test
    @DisplayName("Calcula peso total sumando los equipajes válidos")
    void calcularPesoTotal_sumaCorrectamente() {
        List<Equipaje> equipajes = List.of(
                Equipaje.builder().id(1).tipo(TipoEquipaje.CABINA).peso(10.0).build(),
                Equipaje.builder().id(2).tipo(TipoEquipaje.BODEGA).peso(23.5).build());

        assertEquals(33.5, CapacidadCargaService.calcularPesoTotal(equipajes));
    }

    @Test
    @DisplayName("Devuelve capacidad máxima, ocupada y disponible del vuelo")
    void obtenerCapacidadCarga_devuelveResumen() {
        Vuelo vuelo = vueloConCapacidad(500.0);
        when(pasajeRepository.sumPesoEquipajeActivoByVueloId(10, EstadoReserva.CANCELADA)).thenReturn(320.0);

        CapacidadCargaDTO dto = capacidadCargaService.obtenerCapacidadCarga(vuelo);

        assertEquals(500.0, dto.capacidadMaximaKg());
        assertEquals(320.0, dto.pesoOcupadoKg());
        assertEquals(180.0, dto.pesoDisponibleKg());
    }

    @Test
    @DisplayName("Permite vender equipaje exactamente hasta alcanzar la capacidad máxima del avión (500 kg)")
    void validarCargaDisponible_justoEnElLimite_noLanzaExcepcion() {
        Vuelo vuelo = vueloConCapacidad(500.0);
        when(pasajeRepository.sumPesoEquipajeActivoByVueloId(10, EstadoReserva.CANCELADA)).thenReturn(450.0);

        assertDoesNotThrow(() -> capacidadCargaService.validarCargaDisponible(vuelo, 50.0, null));
    }

    @Test
    @DisplayName("Rechaza equipaje que supera la capacidad máxima del avión (ej. 600 kg en avión de 500 kg)")
    void validarCargaDisponible_superaCapacidad_lanzaExcepcion() {
        Vuelo vuelo = vueloConCapacidad(500.0);
        when(pasajeRepository.sumPesoEquipajeActivoByVueloId(10, EstadoReserva.CANCELADA)).thenReturn(450.0);

        ReservaInvalidaException ex = assertThrows(
                ReservaInvalidaException.class,
                () -> capacidadCargaService.validarCargaDisponible(vuelo, 150.0, null));

        assertTrue(ex.getMessage().contains("150 kg"));
        assertTrue(ex.getMessage().contains("50 kg"));
        assertTrue(ex.getMessage().contains("500 kg"));
    }

    @Test
    @DisplayName("Al editar un pasaje excluye su peso previo antes de validar la nueva carga")
    void validarCargaDisponible_edicionExcluyePasajePropio() {
        Vuelo vuelo = vueloConCapacidad(500.0);
        when(pasajeRepository.sumPesoEquipajeActivoByVueloIdExcluyendoPasaje(10, 99, EstadoReserva.CANCELADA))
                .thenReturn(470.0);

        assertDoesNotThrow(() -> capacidadCargaService.validarCargaDisponible(vuelo, 30.0, 99));
        assertThrows(ReservaInvalidaException.class,
                () -> capacidadCargaService.validarCargaDisponible(vuelo, 35.0, 99));
    }
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.AeropuertoInvalidoException;
import com.example.aereopuerto.dto.EstimacionDuracionVueloDTO;
import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.repository.AeropuertoRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EstimacionDuracionVueloServiceTest {

    @Mock
    private AeropuertoRepository aeropuertoRepository;

    @InjectMocks
    private EstimacionDuracionVueloService service;

    @Test
    @DisplayName("Calcula distancia Haversine y duración directa para EZE → COR usando catálogo IATA cuando BD no tiene coordenadas")
    void estimar_ezeACor_resuelveCatalogoYCalculaLlegada() {
        Aeropuerto eze = Aeropuerto.builder().id(1).nombre("Ezeiza").codigoIata("EZE").ciudad("Buenos Aires").pais("Argentina").build();
        Aeropuerto cor = Aeropuerto.builder().id(2).nombre("Ambrosio Taravella").codigoIata("COR").ciudad("Córdoba").pais("Argentina").build();
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(eze));
        when(aeropuertoRepository.findById(2)).thenReturn(Optional.of(cor));

        EstimacionDuracionVueloDTO res = service.estimar(
                1, 2, false, LocalDate.of(2027, 2, 10), LocalTime.of(10, 0));

        assertTrue(res.isEstimable());
        assertNotNull(res.getDistanciaKm());
        assertTrue(res.getDistanciaKm() > 600 && res.getDistanciaKm() < 700, "Distancia EZE-COR esperada ~646 km");
        assertEquals(75, res.getDuracionMinutos());
        assertEquals("1h 15m", res.getDuracionFormateada());
        assertEquals(LocalDate.of(2027, 2, 10), res.getFechaLlegadaEstimada());
        assertEquals(LocalTime.of(11, 15), res.getHoraLlegadaEstimada());
        assertFalse(res.isIncluyeEscala());
    }

    @Test
    @DisplayName("Vuelo largo EZE → MAD calcula cruce de medianoche y suma margen cuando tiene escala")
    void estimar_ezeAMad_cruceMedianocheYEscala() {
        Aeropuerto eze = Aeropuerto.builder().id(1).nombre("Ezeiza").codigoIata("EZE").ciudad("Buenos Aires").pais("Argentina").build();
        Aeropuerto mad = Aeropuerto.builder().id(3).nombre("Barajas").codigoIata("MAD").ciudad("Madrid").pais("España").build();
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(eze));
        when(aeropuertoRepository.findById(3)).thenReturn(Optional.of(mad));

        EstimacionDuracionVueloDTO directo = service.estimar(
                1, 3, false, LocalDate.of(2027, 3, 1), LocalTime.of(22, 0));
        EstimacionDuracionVueloDTO conEscala = service.estimar(
                1, 3, true, LocalDate.of(2027, 3, 1), LocalTime.of(22, 0));

        assertTrue(directo.isEstimable());
        assertTrue(directo.getDistanciaKm() > 9900 && directo.getDistanciaKm() < 10200);
        assertEquals(LocalDate.of(2027, 3, 2), directo.getFechaLlegadaEstimada());
        assertEquals(directo.getDuracionMinutos() + EstimacionDuracionVueloService.MINUTOS_ESCALA_EXTRA,
                conEscala.getDuracionMinutos());
        assertTrue(conEscala.isIncluyeEscala());
    }

    @Test
    @DisplayName("Prioriza coordenadas explícitas guardadas en BD sobre el catálogo estático")
    void estimar_coordenadasExplicitasEnBD_tienePrioridad() {
        Aeropuerto a = Aeropuerto.builder().id(10).nombre("Aero Alfa").codigoIata("AAA").ciudad("Ciudad Alfa").pais("Pais")
                .latitud(0.0).longitud(0.0).build();
        Aeropuerto b = Aeropuerto.builder().id(11).nombre("Aero Beta").codigoIata("BBB").ciudad("Ciudad Beta").pais("Pais")
                .latitud(0.0).longitud(10.0).build(); // ~1111.9 km en el ecuador
        when(aeropuertoRepository.findById(10)).thenReturn(Optional.of(a));
        when(aeropuertoRepository.findById(11)).thenReturn(Optional.of(b));

        EstimacionDuracionVueloDTO res = service.estimar(10, 11, false, null, null);

        assertTrue(res.isEstimable());
        assertTrue(res.getDistanciaKm() > 1100 && res.getDistanciaKm() < 1125);
        assertEquals(110, res.getDuracionMinutos());
        assertNull(res.getFechaLlegadaEstimada());
        assertNull(res.getHoraLlegadaEstimada());
    }

    @Test
    @DisplayName("Si algún aeropuerto no tiene coordenadas ni figura en el catálogo devuelve estimable=false")
    void estimar_sinCoordenadasConocidas_devuelveNoEstimable() {
        Aeropuerto desconocido = Aeropuerto.builder().id(20).nombre("Aero Ficticio").codigoIata("ZZZ")
                .ciudad("Atlantida").pais("Imaginario").build();
        Aeropuerto eze = Aeropuerto.builder().id(1).nombre("Ezeiza").codigoIata("EZE").ciudad("Buenos Aires").pais("Argentina").build();
        when(aeropuertoRepository.findById(20)).thenReturn(Optional.of(desconocido));
        when(aeropuertoRepository.findById(1)).thenReturn(Optional.of(eze));

        EstimacionDuracionVueloDTO res = service.estimar(20, 1, false, LocalDate.of(2027, 1, 1), LocalTime.of(8, 0));

        assertFalse(res.isEstimable());
        assertNotNull(res.getMensaje());
        assertNull(res.getDuracionMinutos());
    }

    @Test
    @DisplayName("Rechaza mismo aeropuerto o aeropuerto inexistente")
    void estimar_parametrosInvalidos_lanzaExcepcion() {
        assertThrows(IllegalArgumentException.class, () -> service.estimar(1, 1, false, null, null));

        when(aeropuertoRepository.findById(99)).thenReturn(Optional.empty());
        assertThrows(AeropuertoInvalidoException.class, () -> service.estimar(99, 1, false, null, null));
    }
}

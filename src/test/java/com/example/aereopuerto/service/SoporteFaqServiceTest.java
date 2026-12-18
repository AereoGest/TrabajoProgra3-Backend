package com.example.aereopuerto.service;

import com.example.aereopuerto.dto.SoporteConocimientoRequest;
import com.example.aereopuerto.dto.SoporteConocimientoResponse;
import com.example.aereopuerto.dto.SoporteFaqRequest;
import com.example.aereopuerto.dto.SoporteFaqResponse;
import com.example.aereopuerto.model.SoporteConocimientoIa;
import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.repository.SoporteConocimientoIaRepository;
import com.example.aereopuerto.repository.SoporteFaqRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SoporteFaqServiceTest {

    @Mock
    private SoporteFaqRepository faqRepository;

    @Mock
    private SoporteConocimientoIaRepository conocimientoRepository;

    @InjectMocks
    private SoporteFaqService service;

    @Test
    @DisplayName("Crea, edita y elimina una FAQ válida en la base de datos")
    void crudFaq_valido() {
        when(faqRepository.save(any(SoporteFaq.class))).thenAnswer(inv -> {
            SoporteFaq f = inv.getArgument(0);
            if (f.getId() == null) f.setId(1);
            return f;
        });

        SoporteFaqResponse creada = service.crearFaq(
                new SoporteFaqRequest("¿Cómo hago check-in?", "Desde Mis reservas.", "Check-in", "checkin, embarque", 1, true));
        assertEquals(1, creada.getId());
        assertEquals("Check-in", creada.getCategoria());
        assertTrue(creada.getActiva());

        SoporteFaq entidad = SoporteFaq.builder()
                .id(1).pregunta("Antigua").respuesta("Vieja").categoria("General")
                .orden(1).activa(true).fechaCreacion(LocalDateTime.now()).build();
        when(faqRepository.findById(1)).thenReturn(Optional.of(entidad));

        SoporteFaqResponse editada = service.actualizarFaq(
                1, new SoporteFaqRequest("¿Cómo hago check-in online?", "Entrando a Mis reservas.", "Check-in", null, 2, false));
        assertEquals("¿Cómo hago check-in online?", editada.getPregunta());
        assertEquals(2, editada.getOrden());
        assertFalse(editada.getActiva());

        service.eliminarFaq(1);
        verify(faqRepository).delete(entidad);
    }

    @Test
    @DisplayName("Rechaza FAQ con campos obligatorios vacíos y lanza 404 si el ID no existe")
    void faq_validacionesYNotFound() {
        assertThrows(IllegalArgumentException.class,
                () -> service.crearFaq(new SoporteFaqRequest("  ", "Resp", "Cat", null, 0, true)));
        assertThrows(IllegalArgumentException.class,
                () -> service.crearFaq(new SoporteFaqRequest("Preg", "", "Cat", null, 0, true)));
        assertThrows(IllegalArgumentException.class,
                () -> service.crearFaq(new SoporteFaqRequest("Preg", "Resp", " ", null, 0, true)));

        when(faqRepository.findById(99)).thenReturn(Optional.empty());
        assertThrows(ResponseStatusException.class, () -> service.eliminarFaq(99));
    }

    @Test
    @DisplayName("Crea y lista entradas de conocimiento personalizado para el asistente IA")
    void conocimientoIa_creaYLista() {
        when(conocimientoRepository.save(any(SoporteConocimientoIa.class))).thenAnswer(inv -> {
            SoporteConocimientoIa c = inv.getArgument(0);
            c.setId(5);
            return c;
        });

        SoporteConocimientoResponse creada = service.crearConocimiento(
                new SoporteConocimientoRequest("Mascotas en cabina", "Se permiten mascotas pequeñas hasta 8 kg.", true));
        assertEquals(5, creada.getId());
        assertTrue(creada.getActivo());

        when(conocimientoRepository.findAllByOrderByIdDesc()).thenReturn(List.of(
                SoporteConocimientoIa.builder().id(5).titulo("Mascotas en cabina")
                        .contenido("Hasta 8 kg").activo(true).fechaCreacion(LocalDateTime.now()).build()));
        assertEquals(1, service.listarConocimiento().size());
    }
}

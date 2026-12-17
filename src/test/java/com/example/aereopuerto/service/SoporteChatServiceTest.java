package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.ConversacionSoporteDetalleResponse;
import com.example.aereopuerto.dto.CrearConversacionSoporteRequest;
import com.example.aereopuerto.dto.MensajeSoporteResponse;
import com.example.aereopuerto.model.ConversacionSoporte;
import com.example.aereopuerto.model.MensajeSoporte;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.model.enums.TipoRemitenteSoporte;
import com.example.aereopuerto.repository.ConversacionSoporteRepository;
import com.example.aereopuerto.repository.MensajeSoporteRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SoporteChatServiceTest {

    @Mock
    private ConversacionSoporteRepository conversacionRepository;

    @Mock
    private MensajeSoporteRepository mensajeRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private SoporteChatService service;

    private User cliente;
    private User otroCliente;
    private User empleado;

    @BeforeEach
    void setUp() {
        cliente = User.builder().id(1).email("cliente@test.com").role(Role.ROLE_USUARIO)
                .persona(Persona.builder().nombre("Ana").apellido("Gomez").build()).build();
        otroCliente = User.builder().id(2).email("otro@test.com").role(Role.ROLE_USUARIO)
                .persona(Persona.builder().nombre("Juan").apellido("Perez").build()).build();
        empleado = User.builder().id(3).email("staff@test.com").role(Role.ROLE_EMPLEADO)
                .persona(Persona.builder().nombre("Sofia").apellido("Staff").build()).build();
    }

    @Test
    @DisplayName("Crea una conversación nueva en estado ABIERTA con mensaje inicial y aviso del sistema")
    void crearConversacion_creaConDosMensajes() {
        when(userRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(cliente));
        when(conversacionRepository.save(any(ConversacionSoporte.class))).thenAnswer(inv -> {
            ConversacionSoporte c = inv.getArgument(0);
            c.setId(10);
            return c;
        });
        when(mensajeRepository.save(any(MensajeSoporte.class))).thenAnswer(inv -> inv.getArgument(0));

        ConversacionSoporteDetalleResponse detalle = service.crearConversacion(
                "cliente@test.com",
                new CrearConversacionSoporteRequest("Problema con equipaje", "No puedo agregar valija en bodega"));

        assertEquals(10, detalle.getId());
        assertEquals(EstadoConversacionSoporte.ABIERTA, detalle.getEstado());
        assertEquals(2, detalle.getMensajes().size());
        assertEquals(TipoRemitenteSoporte.USUARIO, detalle.getMensajes().get(0).getTipoRemitente());
        assertEquals(TipoRemitenteSoporte.SISTEMA, detalle.getMensajes().get(1).getTipoRemitente());
    }

    @Test
    @DisplayName("Impide que otro usuario lea o escriba en una conversación ajena")
    void accesoAjeno_lanzaAccessDenied() {
        ConversacionSoporte conv = ConversacionSoporte.builder()
                .id(10).usuario(cliente).asunto("Ayuda").estado(EstadoConversacionSoporte.ABIERTA)
                .fechaCreacion(LocalDateTime.now()).fechaActualizacion(LocalDateTime.now()).build();

        when(userRepository.findByEmail("otro@test.com")).thenReturn(Optional.of(otroCliente));
        when(conversacionRepository.findById(10)).thenReturn(Optional.of(conv));

        assertThrows(AccessDeniedException.class, () -> service.obtenerDetalle("otro@test.com", 10));
        assertThrows(AccessDeniedException.class, () -> service.enviarMensajeUsuario("otro@test.com", 10, "Hola"));
    }

    @Test
    @DisplayName("Personal autorizado (EMPLEADO) puede responder, asignar la consulta y pasarla a EN_ATENCION")
    void responderComoStaff_asignaYActualizaEstado() {
        ConversacionSoporte conv = ConversacionSoporte.builder()
                .id(10).usuario(cliente).asunto("Ayuda").estado(EstadoConversacionSoporte.ABIERTA)
                .fechaCreacion(LocalDateTime.now()).fechaActualizacion(LocalDateTime.now()).build();

        when(userRepository.findByEmail("staff@test.com")).thenReturn(Optional.of(empleado));
        when(conversacionRepository.findById(10)).thenReturn(Optional.of(conv));
        when(conversacionRepository.save(any(ConversacionSoporte.class))).thenAnswer(inv -> inv.getArgument(0));
        when(mensajeRepository.save(any(MensajeSoporte.class))).thenAnswer(inv -> {
            MensajeSoporte m = inv.getArgument(0);
            m.setId(77);
            return m;
        });

        MensajeSoporteResponse resp = service.responderComoStaff("staff@test.com", 10, "Hola Ana, ya lo revisamos.");

        assertEquals(77, resp.getId());
        assertEquals(TipoRemitenteSoporte.STAFF, resp.getTipoRemitente());
        assertEquals(EstadoConversacionSoporte.EN_ATENCION, conv.getEstado());
        assertEquals(empleado, conv.getAgenteAsignado());
    }

    @Test
    @DisplayName("No permite enviar mensajes en conversaciones cerradas")
    void conversacionCerrada_rechazaMensajes() {
        ConversacionSoporte cerrada = ConversacionSoporte.builder()
                .id(11).usuario(cliente).asunto("Cerrada").estado(EstadoConversacionSoporte.CERRADA)
                .fechaCreacion(LocalDateTime.now()).fechaActualizacion(LocalDateTime.now()).build();

        when(userRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(cliente));
        when(conversacionRepository.findById(11)).thenReturn(Optional.of(cerrada));

        assertThrows(IllegalStateException.class,
                () -> service.enviarMensajeUsuario("cliente@test.com", 11, "Sigo aquí"));
        verify(mensajeRepository, never()).save(any());
    }
}

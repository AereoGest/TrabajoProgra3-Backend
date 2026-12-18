package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.ConversacionSoporteDetalleResponse;
import com.example.aereopuerto.dto.ConversacionSoporteResumenResponse;
import com.example.aereopuerto.dto.CrearConversacionSoporteRequest;
import com.example.aereopuerto.dto.MensajeSoporteResponse;
import com.example.aereopuerto.model.ConversacionSoporte;
import com.example.aereopuerto.model.MensajeSoporte;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.model.enums.TipoRemitenteSoporte;
import com.example.aereopuerto.repository.ConversacionSoporteRepository;
import com.example.aereopuerto.repository.MensajeSoporteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SoporteChatService {

    private static final int MAX_ASUNTO = 200;
    private static final int MAX_MENSAJE = 2000;

    private final ConversacionSoporteRepository conversacionRepository;
    private final MensajeSoporteRepository mensajeRepository;
    private final UserRepository userRepository;

    @Transactional
    public ConversacionSoporteDetalleResponse crearConversacion(String emailUsuario, CrearConversacionSoporteRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos de la consulta son obligatorios.");
        }
        String asunto = limpiarTexto(req.getAsunto(), "El asunto es obligatorio.", MAX_ASUNTO);
        String mensajeInicial = limpiarTexto(req.getMensajeInicial(), "El mensaje inicial es obligatorio.", MAX_MENSAJE);

        User usuario = obtenerUsuarioPorEmail(emailUsuario);
        LocalDateTime ahora = LocalDateTime.now();

        ConversacionSoporte conv = ConversacionSoporte.builder()
                .usuario(usuario)
                .asunto(asunto)
                .estado(EstadoConversacionSoporte.ABIERTA)
                .fechaCreacion(ahora)
                .fechaActualizacion(ahora)
                .build();
        conv = conversacionRepository.save(conv);

        MensajeSoporte m1 = MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(usuario)
                .tipoRemitente(TipoRemitenteSoporte.USUARIO)
                .contenido(mensajeInicial)
                .fechaEnvio(ahora)
                .build();
        MensajeSoporte m2 = MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(null)
                .tipoRemitente(TipoRemitenteSoporte.SISTEMA)
                .contenido("Tu consulta fue registrada. Un integrante del equipo de soporte te responderá a la brevedad.")
                .fechaEnvio(ahora.plusNanos(1_000_000))
                .build();
        mensajeRepository.save(m1);
        mensajeRepository.save(m2);

        return toDetalle(conv, List.of(m1, m2));
    }

    @Transactional(readOnly = true)
    public List<ConversacionSoporteResumenResponse> listarMisConversaciones(String emailUsuario) {
        User usuario = obtenerUsuarioPorEmail(emailUsuario);
        return conversacionRepository.findByUsuarioIdOrderByFechaActualizacionDesc(usuario.getId())
                .stream()
                .map(this::toResumen)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ConversacionSoporteResumenResponse> listarParaStaff(EstadoConversacionSoporte estado) {
        List<ConversacionSoporte> lista = estado != null
                ? conversacionRepository.findByEstadoOrderByFechaActualizacionDesc(estado)
                : conversacionRepository.findAllByOrderByFechaActualizacionDesc();
        return lista.stream().map(this::toResumen).toList();
    }

    @Transactional(readOnly = true)
    public ConversacionSoporteDetalleResponse obtenerDetalle(String email, Integer conversacionId) {
        User solicitante = obtenerUsuarioPorEmail(email);
        ConversacionSoporte conv = buscarConversacion(conversacionId);
        validarAcceso(solicitante, conv);
        List<MensajeSoporte> mensajes = mensajeRepository.findByConversacionIdOrderByFechaEnvioAscIdAsc(conv.getId());
        return toDetalle(conv, mensajes);
    }

    @Transactional
    public MensajeSoporteResponse enviarMensajeUsuario(String emailUsuario, Integer conversacionId, String contenido) {
        String texto = limpiarTexto(contenido, "El mensaje no puede estar vacío.", MAX_MENSAJE);
        User usuario = obtenerUsuarioPorEmail(emailUsuario);
        ConversacionSoporte conv = buscarConversacion(conversacionId);

        if (!Objects.equals(conv.getUsuario().getId(), usuario.getId())) {
            throw new AccessDeniedException("No tenés permisos para escribir en esta conversación.");
        }
        if (conv.getEstado() == EstadoConversacionSoporte.CERRADA) {
            throw new IllegalStateException("La conversación está cerrada. Reabrila o iniciá una nueva consulta.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        MensajeSoporte mensaje = MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(usuario)
                .tipoRemitente(TipoRemitenteSoporte.USUARIO)
                .contenido(texto)
                .fechaEnvio(ahora)
                .build();
        mensaje = mensajeRepository.save(mensaje);

        conv.setFechaActualizacion(ahora);
        conversacionRepository.save(conv);
        return toMensajeResponse(mensaje);
    }

    @Transactional
    public ConversacionSoporteDetalleResponse tomarConversacion(String emailStaff, Integer conversacionId) {
        User staff = obtenerUsuarioPorEmail(emailStaff);
        validarEsStaff(staff);
        ConversacionSoporte conv = buscarConversacion(conversacionId);
        if (conv.getEstado() == EstadoConversacionSoporte.CERRADA) {
            throw new IllegalStateException("No se puede tomar una conversación cerrada.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        conv.setAgenteAsignado(staff);
        conv.setEstado(EstadoConversacionSoporte.EN_ATENCION);
        conv.setFechaActualizacion(ahora);
        conversacionRepository.save(conv);

        MensajeSoporte aviso = MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(null)
                .tipoRemitente(TipoRemitenteSoporte.SISTEMA)
                .contenido(nombreVisible(staff) + " (Soporte) se unió a la conversación.")
                .fechaEnvio(ahora)
                .build();
        mensajeRepository.save(aviso);

        List<MensajeSoporte> mensajes = mensajeRepository.findByConversacionIdOrderByFechaEnvioAscIdAsc(conv.getId());
        return toDetalle(conv, mensajes);
    }

    @Transactional
    public MensajeSoporteResponse responderComoStaff(String emailStaff, Integer conversacionId, String contenido) {
        String texto = limpiarTexto(contenido, "La respuesta no puede estar vacía.", MAX_MENSAJE);
        User staff = obtenerUsuarioPorEmail(emailStaff);
        validarEsStaff(staff);
        ConversacionSoporte conv = buscarConversacion(conversacionId);

        if (conv.getEstado() == EstadoConversacionSoporte.CERRADA) {
            throw new IllegalStateException("No se puede responder en una conversación cerrada.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        if (conv.getAgenteAsignado() == null) {
            conv.setAgenteAsignado(staff);
        }
        if (conv.getEstado() == EstadoConversacionSoporte.ABIERTA) {
            conv.setEstado(EstadoConversacionSoporte.EN_ATENCION);
        }
        conv.setFechaActualizacion(ahora);
        conversacionRepository.save(conv);

        MensajeSoporte mensaje = MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(staff)
                .tipoRemitente(TipoRemitenteSoporte.STAFF)
                .contenido(texto)
                .fechaEnvio(ahora)
                .build();
        return toMensajeResponse(mensajeRepository.save(mensaje));
    }

    @Transactional
    public ConversacionSoporteResumenResponse cambiarEstado(
            String email, Integer conversacionId, EstadoConversacionSoporte nuevoEstado) {
        if (nuevoEstado == null) {
            throw new IllegalArgumentException("El estado es obligatorio.");
        }
        User solicitante = obtenerUsuarioPorEmail(email);
        ConversacionSoporte conv = buscarConversacion(conversacionId);
        validarAcceso(solicitante, conv);

        boolean staff = esStaff(solicitante);
        if (!staff && nuevoEstado == EstadoConversacionSoporte.EN_ATENCION) {
            throw new AccessDeniedException("Solo el personal de soporte puede pasar una consulta a EN_ATENCION.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        conv.setEstado(nuevoEstado);
        conv.setFechaActualizacion(ahora);
        conv.setFechaCierre(nuevoEstado == EstadoConversacionSoporte.CERRADA ? ahora : null);
        conversacionRepository.save(conv);

        String nota = nuevoEstado == EstadoConversacionSoporte.CERRADA
                ? "La conversación fue marcada como cerrada."
                : "La conversación cambió a estado " + nuevoEstado.name() + ".";
        mensajeRepository.save(MensajeSoporte.builder()
                .conversacion(conv)
                .remitente(null)
                .tipoRemitente(TipoRemitenteSoporte.SISTEMA)
                .contenido(nota)
                .fechaEnvio(ahora)
                .build());

        return toResumen(conv);
    }

    private User obtenerUsuarioPorEmail(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado."));
    }

    private ConversacionSoporte buscarConversacion(Integer id) {
        return conversacionRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Conversación de soporte no encontrada. ID: " + id));
    }

    private static boolean esStaff(User user) {
        return user.getRole() == Role.ROLE_EMPLEADO || user.getRole() == Role.ROLE_ADMIN;
    }

    private static void validarEsStaff(User user) {
        if (!esStaff(user)) {
            throw new AccessDeniedException("Esta acción está reservada al personal de soporte.");
        }
    }

    private static void validarAcceso(User solicitante, ConversacionSoporte conv) {
        if (esStaff(solicitante)) {
            return;
        }
        if (conv.getUsuario() == null || !Objects.equals(conv.getUsuario().getId(), solicitante.getId())) {
            throw new AccessDeniedException("No tenés permisos para acceder a esta conversación de soporte.");
        }
    }

    private static String limpiarTexto(String texto, String errorVacio, int max) {
        if (texto == null || texto.trim().isEmpty()) {
            throw new IllegalArgumentException(errorVacio);
        }
        String limpio = texto.trim();
        if (limpio.length() > max) {
            throw new IllegalArgumentException("El texto excede el máximo permitido (" + max + " caracteres).");
        }
        return limpio;
    }

    private static String nombreVisible(User user) {
        if (user == null) return "Sistema";
        Persona p = user.getPersona();
        if (p != null && p.getNombre() != null && !p.getNombre().isBlank() && !"Pendiente".equalsIgnoreCase(p.getNombre())) {
            String apellido = p.getApellido() != null && !p.getApellido().isBlank() && !"Pendiente".equalsIgnoreCase(p.getApellido())
                    ? " " + p.getApellido()
                    : "";
            return (p.getNombre() + apellido).trim();
        }
        return user.getEmail();
    }

    private ConversacionSoporteResumenResponse toResumen(ConversacionSoporte c) {
        return ConversacionSoporteResumenResponse.builder()
                .id(c.getId())
                .asunto(c.getAsunto())
                .estado(c.getEstado())
                .usuarioEmail(c.getUsuario() != null ? c.getUsuario().getEmail() : null)
                .usuarioNombre(nombreVisible(c.getUsuario()))
                .agenteEmail(c.getAgenteAsignado() != null ? c.getAgenteAsignado().getEmail() : null)
                .agenteNombre(c.getAgenteAsignado() != null ? nombreVisible(c.getAgenteAsignado()) : null)
                .fechaCreacion(c.getFechaCreacion())
                .fechaActualizacion(c.getFechaActualizacion())
                .fechaCierre(c.getFechaCierre())
                .build();
    }

    private ConversacionSoporteDetalleResponse toDetalle(ConversacionSoporte c, List<MensajeSoporte> mensajes) {
        return ConversacionSoporteDetalleResponse.builder()
                .id(c.getId())
                .asunto(c.getAsunto())
                .estado(c.getEstado())
                .usuarioEmail(c.getUsuario() != null ? c.getUsuario().getEmail() : null)
                .usuarioNombre(nombreVisible(c.getUsuario()))
                .agenteEmail(c.getAgenteAsignado() != null ? c.getAgenteAsignado().getEmail() : null)
                .agenteNombre(c.getAgenteAsignado() != null ? nombreVisible(c.getAgenteAsignado()) : null)
                .fechaCreacion(c.getFechaCreacion())
                .fechaActualizacion(c.getFechaActualizacion())
                .fechaCierre(c.getFechaCierre())
                .mensajes(mensajes.stream().map(this::toMensajeResponse).toList())
                .build();
    }

    private MensajeSoporteResponse toMensajeResponse(MensajeSoporte m) {
        String remitente = switch (m.getTipoRemitente()) {
            case SISTEMA -> "Sistema";
            case IA -> "Asistente AeroGest";
            case STAFF -> nombreVisible(m.getRemitente()) + " (Soporte)";
            case USUARIO -> nombreVisible(m.getRemitente());
        };
        return MensajeSoporteResponse.builder()
                .id(m.getId())
                .tipoRemitente(m.getTipoRemitente())
                .remitenteNombre(remitente)
                .contenido(m.getContenido())
                .fechaEnvio(m.getFechaEnvio())
                .build();
    }
}

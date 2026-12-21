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
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.model.enums.TipoRemitenteSoporte;
import com.example.aereopuerto.repository.ConversacionSoporteRepository;
import com.example.aereopuerto.repository.MensajeSoporteRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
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

    private static final int MIN_ASUNTO = 5;
    private static final int MAX_ASUNTO = 200;
    private static final int MIN_MENSAJE_INICIAL = 10;
    private static final int MIN_RESPUESTA = 2;
    private static final int MAX_MENSAJE = 2000;

    private final ConversacionSoporteRepository conversacionRepository;
    private final MensajeSoporteRepository mensajeRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public ConversacionSoporteDetalleResponse crearConversacion(String emailUsuario, CrearConversacionSoporteRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos de la consulta son obligatorios.");
        }
        String asunto = limpiarTexto(req.getAsunto(), "El asunto es obligatorio.", MIN_ASUNTO, MAX_ASUNTO, "El asunto");
        String mensajeInicial = limpiarTexto(req.getMensajeInicial(), "El mensaje inicial es obligatorio.", MIN_MENSAJE_INICIAL, MAX_MENSAJE, "La consulta");

        User usuario = obtenerUsuarioPorEmail(emailUsuario);
        LocalDateTime ahora = ZonaHoraria.ahora();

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
        String texto = limpiarTexto(contenido, "El mensaje no puede estar vacío.", MIN_RESPUESTA, MAX_MENSAJE, "El mensaje");
        User usuario = obtenerUsuarioPorEmail(emailUsuario);
        ConversacionSoporte conv = buscarConversacion(conversacionId);

        if (!Objects.equals(conv.getUsuario().getId(), usuario.getId())) {
            throw new AccessDeniedException("No tenés permisos para escribir en esta conversación.");
        }
        if (conv.getEstado() == EstadoConversacionSoporte.CERRADA) {
            throw new IllegalStateException("Esta consulta ya fue cerrada y no puede reabrirse. Podés iniciar una nueva consulta.");
        }

        LocalDateTime ahora = ZonaHoraria.ahora();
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
        String texto = limpiarTexto(contenido, "La respuesta no puede estar vacía.", MIN_RESPUESTA, MAX_MENSAJE, "La respuesta");
        User staff = obtenerUsuarioPorEmail(emailStaff);
        validarEsStaff(staff);
        ConversacionSoporte conv = buscarConversacion(conversacionId);

        if (conv.getEstado() == EstadoConversacionSoporte.CERRADA) {
            throw new IllegalStateException("No se puede responder en una conversación cerrada.");
        }

        LocalDateTime ahora = ZonaHoraria.ahora();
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
        MensajeSoporte guardado = mensajeRepository.save(mensaje);

        // Notificar por correo electrónico al creador del ticket (evitando auto-notificaciones)
        if (eventPublisher != null && conv.getUsuario() != null
                && !Objects.equals(conv.getUsuario().getId(), staff.getId())
                && conv.getUsuario().getEmail() != null
                && !conv.getUsuario().getEmail().isBlank()) {
            String nombreDest = conv.getUsuario().getPersona() != null
                    ? conv.getUsuario().getPersona().getNombre()
                    : null;
            eventPublisher.publishEvent(new RespuestaSoporteEvent(
                    guardado.getId(),
                    conv.getId(),
                    conv.getAsunto(),
                    conv.getUsuario().getEmail().trim(),
                    nombreDest,
                    nombreVisible(staff),
                    texto
            ));
        }
        return toMensajeResponse(guardado);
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

        EstadoConversacionSoporte estadoActual = conv.getEstado();
        if (estadoActual == nuevoEstado) {
            throw new IllegalStateException("La conversación ya se encuentra en estado " + nuevoEstado.name() + ".");
        }

        boolean staff = esStaff(solicitante);
        if (!staff) {
            // Un usuario común solo puede cerrar su propio ticket abierto o en atención; nunca reabrir ni cambiar a otros estados
            if (estadoActual == EstadoConversacionSoporte.CERRADA) {
                throw new AccessDeniedException("No podés reabrir un ticket que ya fue cerrado. Iniciá una nueva consulta.");
            }
            if (nuevoEstado != EstadoConversacionSoporte.CERRADA) {
                throw new AccessDeniedException("Solo el personal autorizado puede modificar el estado del ticket.");
            }
        }

        LocalDateTime ahora = ZonaHoraria.ahora();
        conv.setEstado(nuevoEstado);
        conv.setFechaActualizacion(ahora);
        if (nuevoEstado == EstadoConversacionSoporte.CERRADA) {
            conv.setFechaCierre(ahora);
        } else {
            conv.setFechaCierre(null);
            if (nuevoEstado == EstadoConversacionSoporte.ABIERTA) {
                conv.setAgenteAsignado(null);
            } else if (nuevoEstado == EstadoConversacionSoporte.EN_ATENCION && conv.getAgenteAsignado() == null) {
                conv.setAgenteAsignado(solicitante);
            }
        }
        conversacionRepository.save(conv);

        String nota = switch (nuevoEstado) {
            case CERRADA -> "La conversación fue marcada como cerrada.";
            case ABIERTA -> "La conversación fue reabierta por el equipo de soporte.";
            case EN_ATENCION -> "La conversación pasó a estado en atención.";
        };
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

    private static String limpiarTexto(String texto, String errorVacio, int min, int max, String etiquetaCampo) {
        if (texto == null || texto.trim().isEmpty()) {
            throw new IllegalArgumentException(errorVacio);
        }
        String limpio = texto.trim();
        if (limpio.length() < min) {
            throw new IllegalArgumentException(etiquetaCampo + " debe tener al menos " + min + " caracteres.");
        }
        if (limpio.length() > max) {
            throw new IllegalArgumentException(etiquetaCampo + " no puede superar los " + max + " caracteres.");
        }
        if (!limpio.matches(".*[\\p{L}\\d].*")) {
            throw new IllegalArgumentException(etiquetaCampo + " debe contener texto significativo.");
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

package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.AceptarLegalRequest;
import com.example.aereopuerto.dto.DocumentoLegalRequest;
import com.example.aereopuerto.dto.DocumentoLegalResponse;
import com.example.aereopuerto.dto.EstadoLegalUsuarioResponse;
import com.example.aereopuerto.model.AceptacionLegal;
import com.example.aereopuerto.model.DocumentoLegal;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import com.example.aereopuerto.repository.AceptacionLegalRepository;
import com.example.aereopuerto.repository.DocumentoLegalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class DocumentoLegalService {

    private static final int MIN_TITULO = 3;
    private static final int MAX_TITULO = 200;
    private static final int MIN_CONTENIDO = 20;
    private static final int MAX_CONTENIDO = 50_000;

    private final DocumentoLegalRepository documentoRepository;
    private final AceptacionLegalRepository aceptacionRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<DocumentoLegalResponse> obtenerVigentes() {
        List<DocumentoLegalResponse> vigentes = new ArrayList<>();
        for (TipoDocumentoLegal tipo : TipoDocumentoLegal.values()) {
            documentoRepository.findFirstByTipoAndActivoTrueOrderByVersionDesc(tipo)
                    .map(this::toResponse)
                    .ifPresent(vigentes::add);
        }
        return vigentes;
    }

    @Transactional(readOnly = true)
    public List<DocumentoLegalResponse> listarHistorialAdmin() {
        List<DocumentoLegalResponse> todos = new ArrayList<>();
        for (TipoDocumentoLegal tipo : TipoDocumentoLegal.values()) {
            documentoRepository.findByTipoOrderByVersionDesc(tipo).stream()
                    .map(this::toResponse)
                    .forEach(todos::add);
        }
        return todos;
    }

    @Transactional
    public DocumentoLegalResponse publicarNuevaVersion(
            TipoDocumentoLegal tipo, DocumentoLegalRequest req, String adminEmail) {
        if (tipo == null) {
            throw new IllegalArgumentException("El tipo de documento legal es obligatorio.");
        }
        if (req == null) {
            throw new IllegalArgumentException("Los datos del documento son obligatorios.");
        }
        String titulo = validarTexto(req.getTitulo(), "El título", MIN_TITULO, MAX_TITULO);
        String contenido = validarTexto(req.getContenido(), "El contenido", MIN_CONTENIDO, MAX_CONTENIDO);

        Optional<DocumentoLegal> anterior = documentoRepository.findFirstByTipoOrderByVersionDesc(tipo);
        int nuevaVersion = anterior.map(d -> d.getVersion() + 1).orElse(1);

        // Desactivar versiones previas sin borrar el historial aceptado por los usuarios
        List<DocumentoLegal> existentes = documentoRepository.findByTipoOrderByVersionDesc(tipo);
        for (DocumentoLegal d : existentes) {
            if (Boolean.TRUE.equals(d.getActivo())) {
                d.setActivo(false);
                documentoRepository.save(d);
            }
        }

        DocumentoLegal nuevo = DocumentoLegal.builder()
                .tipo(tipo)
                .version(nuevaVersion)
                .titulo(titulo)
                .contenido(contenido)
                .activo(true)
                .fechaPublicacion(ZonaHoraria.ahora())
                .actualizadoPor(adminEmail)
                .build();

        return toResponse(documentoRepository.save(nuevo));
    }

    @Transactional(readOnly = true)
    public EstadoLegalUsuarioResponse obtenerEstadoUsuario(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado."));
        return evaluarEstado(user);
    }

    @Transactional(readOnly = true)
    public EstadoLegalUsuarioResponse evaluarEstado(User user) {
        List<EstadoLegalUsuarioResponse.AceptacionItem> aceptaciones = new ArrayList<>();
        List<DocumentoLegalResponse> pendientes = new ArrayList<>();

        for (TipoDocumentoLegal tipo : TipoDocumentoLegal.values()) {
            Optional<DocumentoLegal> vigenteOpt = documentoRepository.findFirstByTipoAndActivoTrueOrderByVersionDesc(tipo);
            if (vigenteOpt.isEmpty()) {
                continue;
            }
            DocumentoLegal vigente = vigenteOpt.get();
            Optional<AceptacionLegal> ultima = user != null && user.getId() != null
                    ? aceptacionRepository.findFirstByUsuarioIdAndTipoOrderByVersionAceptadaDesc(user.getId(), tipo)
                    : Optional.empty();

            boolean alDiaDoc = ultima.isPresent()
                    && Objects.equals(ultima.get().getVersionAceptada(), vigente.getVersion());

            aceptaciones.add(EstadoLegalUsuarioResponse.AceptacionItem.builder()
                    .tipo(tipo)
                    .versionAceptada(ultima.map(AceptacionLegal::getVersionAceptada).orElse(null))
                    .versionVigente(vigente.getVersion())
                    .fechaAceptacion(ultima.map(AceptacionLegal::getFechaAceptacion).orElse(null))
                    .actualizada(alDiaDoc)
                    .build());

            if (!alDiaDoc) {
                pendientes.add(toResponse(vigente));
            }
        }

        return EstadoLegalUsuarioResponse.builder()
                .alDia(pendientes.isEmpty())
                .aceptaciones(aceptaciones)
                .pendientes(pendientes)
                .build();
    }

    @Transactional
    public EstadoLegalUsuarioResponse aceptarVigentes(String email, AceptarLegalRequest request) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Usuario no encontrado."));
        registrarAceptacion(user,
                request != null ? request.getVersionTerminos() : null,
                request != null ? request.getVersionPrivacidad() : null);
        return evaluarEstado(user);
    }

    /**
     * Valida que las versiones aceptadas coincidan con los documentos legales vigentes
     * y registra en la base de datos la versión y fecha/hora de aceptación.
     */
    @Transactional
    public void registrarAceptacion(User user, Integer versionTerminos, Integer versionPrivacidad) {
        LocalDateTime ahora = ZonaHoraria.ahora();

        DocumentoLegal terminos = documentoRepository
                .findFirstByTipoAndActivoTrueOrderByVersionDesc(TipoDocumentoLegal.TERMINOS_CONDICIONES)
                .orElse(null);
        DocumentoLegal privacidad = documentoRepository
                .findFirstByTipoAndActivoTrueOrderByVersionDesc(TipoDocumentoLegal.POLITICA_PRIVACIDAD)
                .orElse(null);

        if (terminos != null) {
            if (versionTerminos != null && !Objects.equals(versionTerminos, terminos.getVersion())) {
                throw new IllegalArgumentException(
                        "Los Términos y Condiciones fueron actualizados (versión " + terminos.getVersion()
                                + "). Leé la versión vigente antes de aceptar.");
            }
            guardarSiNoExiste(user, terminos, ahora);
        }

        if (privacidad != null) {
            if (versionPrivacidad != null && !Objects.equals(versionPrivacidad, privacidad.getVersion())) {
                throw new IllegalArgumentException(
                        "La Política de Privacidad fue actualizada (versión " + privacidad.getVersion()
                                + "). Leé la versión vigente antes de aceptar.");
            }
            guardarSiNoExiste(user, privacidad, ahora);
        }
    }

    private void guardarSiNoExiste(User user, DocumentoLegal doc, LocalDateTime ahora) {
        if (user == null || user.getId() == null || doc == null || doc.getId() == null) {
            return;
        }
        if (aceptacionRepository.existsByUsuarioIdAndDocumentoId(user.getId(), doc.getId())) {
            return;
        }
        aceptacionRepository.save(AceptacionLegal.builder()
                .usuario(user)
                .documento(doc)
                .tipo(doc.getTipo())
                .versionAceptada(doc.getVersion())
                .fechaAceptacion(ahora)
                .build());
    }

    private static String validarTexto(String raw, String campo, int min, int max) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new IllegalArgumentException(campo + " es obligatorio.");
        }
        String limpio = raw.trim();
        if (limpio.length() < min) {
            throw new IllegalArgumentException(campo + " debe tener al menos " + min + " caracteres.");
        }
        if (limpio.length() > max) {
            throw new IllegalArgumentException(campo + " no puede superar los " + max + " caracteres.");
        }
        return limpio;
    }

    private DocumentoLegalResponse toResponse(DocumentoLegal d) {
        return DocumentoLegalResponse.builder()
                .id(d.getId())
                .tipo(d.getTipo())
                .version(d.getVersion())
                .titulo(d.getTitulo())
                .contenido(d.getContenido())
                .activo(d.getActivo())
                .fechaPublicacion(d.getFechaPublicacion())
                .actualizadoPor(d.getActualizadoPor())
                .build();
    }
}

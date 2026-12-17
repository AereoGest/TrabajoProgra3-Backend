package com.example.aereopuerto.service;

import com.example.aereopuerto.dto.SoporteConocimientoRequest;
import com.example.aereopuerto.dto.SoporteConocimientoResponse;
import com.example.aereopuerto.dto.SoporteFaqRequest;
import com.example.aereopuerto.dto.SoporteFaqResponse;
import com.example.aereopuerto.model.SoporteConocimientoIa;
import com.example.aereopuerto.model.SoporteFaq;
import com.example.aereopuerto.repository.SoporteConocimientoIaRepository;
import com.example.aereopuerto.repository.SoporteFaqRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SoporteFaqService {

    private final SoporteFaqRepository faqRepository;
    private final SoporteConocimientoIaRepository conocimientoRepository;

    // ───────────────────────── FAQs administrables ─────────────────────────

    @Transactional(readOnly = true)
    public List<SoporteFaqResponse> listarActivas() {
        return faqRepository.findByActivaTrueOrderByOrdenAscIdAsc()
                .stream()
                .map(this::toFaqResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SoporteFaqResponse> listarTodas() {
        return faqRepository.findAllByOrderByOrdenAscIdAsc()
                .stream()
                .map(this::toFaqResponse)
                .toList();
    }

    @Transactional
    public SoporteFaqResponse crearFaq(SoporteFaqRequest req) {
        validarFaq(req);
        LocalDateTime ahora = LocalDateTime.now();
        SoporteFaq faq = SoporteFaq.builder()
                .pregunta(req.getPregunta().trim())
                .respuesta(req.getRespuesta().trim())
                .categoria(req.getCategoria().trim())
                .palabrasClave(normalizarOpcional(req.getPalabrasClave(), 500))
                .orden(req.getOrden() != null ? req.getOrden() : 0)
                .activa(req.getActiva() == null || req.getActiva())
                .fechaCreacion(ahora)
                .fechaActualizacion(ahora)
                .build();
        return toFaqResponse(faqRepository.save(faq));
    }

    @Transactional
    public SoporteFaqResponse actualizarFaq(Integer id, SoporteFaqRequest req) {
        validarFaq(req);
        SoporteFaq faq = faqRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pregunta frecuente no encontrada. ID: " + id));

        faq.setPregunta(req.getPregunta().trim());
        faq.setRespuesta(req.getRespuesta().trim());
        faq.setCategoria(req.getCategoria().trim());
        faq.setPalabrasClave(normalizarOpcional(req.getPalabrasClave(), 500));
        if (req.getOrden() != null) {
            faq.setOrden(req.getOrden());
        }
        if (req.getActiva() != null) {
            faq.setActiva(req.getActiva());
        }
        faq.setFechaActualizacion(LocalDateTime.now());
        return toFaqResponse(faqRepository.save(faq));
    }

    @Transactional
    public void eliminarFaq(Integer id) {
        SoporteFaq faq = faqRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pregunta frecuente no encontrada. ID: " + id));
        faqRepository.delete(faq);
    }

    // ───────────────────────── Conocimiento personalizado para IA ─────────────────────────

    @Transactional(readOnly = true)
    public List<SoporteConocimientoResponse> listarConocimiento() {
        return conocimientoRepository.findAllByOrderByIdDesc()
                .stream()
                .map(this::toConocimientoResponse)
                .toList();
    }

    @Transactional
    public SoporteConocimientoResponse crearConocimiento(SoporteConocimientoRequest req) {
        validarConocimiento(req);
        LocalDateTime ahora = LocalDateTime.now();
        SoporteConocimientoIa item = SoporteConocimientoIa.builder()
                .titulo(req.getTitulo().trim())
                .contenido(req.getContenido().trim())
                .activo(req.getActivo() == null || req.getActivo())
                .fechaCreacion(ahora)
                .fechaActualizacion(ahora)
                .build();
        return toConocimientoResponse(conocimientoRepository.save(item));
    }

    @Transactional
    public SoporteConocimientoResponse actualizarConocimiento(Integer id, SoporteConocimientoRequest req) {
        validarConocimiento(req);
        SoporteConocimientoIa item = conocimientoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entrada de conocimiento no encontrada. ID: " + id));

        item.setTitulo(req.getTitulo().trim());
        item.setContenido(req.getContenido().trim());
        if (req.getActivo() != null) {
            item.setActivo(req.getActivo());
        }
        item.setFechaActualizacion(LocalDateTime.now());
        return toConocimientoResponse(conocimientoRepository.save(item));
    }

    @Transactional
    public void eliminarConocimiento(Integer id) {
        SoporteConocimientoIa item = conocimientoRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Entrada de conocimiento no encontrada. ID: " + id));
        conocimientoRepository.delete(item);
    }

    private void validarFaq(SoporteFaqRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos de la pregunta frecuente son obligatorios.");
        }
        if (req.getPregunta() == null || req.getPregunta().trim().isEmpty()) {
            throw new IllegalArgumentException("La pregunta es obligatoria.");
        }
        if (req.getPregunta().trim().length() > 500) {
            throw new IllegalArgumentException("La pregunta no puede superar los 500 caracteres.");
        }
        if (req.getRespuesta() == null || req.getRespuesta().trim().isEmpty()) {
            throw new IllegalArgumentException("La respuesta es obligatoria.");
        }
        if (req.getCategoria() == null || req.getCategoria().trim().isEmpty()) {
            throw new IllegalArgumentException("La categoría es obligatoria.");
        }
        if (req.getCategoria().trim().length() > 100) {
            throw new IllegalArgumentException("La categoría no puede superar los 100 caracteres.");
        }
    }

    private void validarConocimiento(SoporteConocimientoRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos del conocimiento son obligatorios.");
        }
        if (req.getTitulo() == null || req.getTitulo().trim().isEmpty()) {
            throw new IllegalArgumentException("El título es obligatorio.");
        }
        if (req.getTitulo().trim().length() > 200) {
            throw new IllegalArgumentException("El título no puede superar los 200 caracteres.");
        }
        if (req.getContenido() == null || req.getContenido().trim().isEmpty()) {
            throw new IllegalArgumentException("El contenido es obligatorio.");
        }
    }

    private static String normalizarOpcional(String valor, int max) {
        if (valor == null) return null;
        String limpio = valor.trim();
        if (limpio.isEmpty()) return null;
        return limpio.length() > max ? limpio.substring(0, max) : limpio;
    }

    private SoporteFaqResponse toFaqResponse(SoporteFaq f) {
        return SoporteFaqResponse.builder()
                .id(f.getId())
                .pregunta(f.getPregunta())
                .respuesta(f.getRespuesta())
                .categoria(f.getCategoria())
                .palabrasClave(f.getPalabrasClave())
                .orden(f.getOrden())
                .activa(f.getActiva())
                .fechaCreacion(f.getFechaCreacion())
                .fechaActualizacion(f.getFechaActualizacion())
                .build();
    }

    private SoporteConocimientoResponse toConocimientoResponse(SoporteConocimientoIa c) {
        return SoporteConocimientoResponse.builder()
                .id(c.getId())
                .titulo(c.getTitulo())
                .contenido(c.getContenido())
                .activo(c.getActivo())
                .fechaCreacion(c.getFechaCreacion())
                .fechaActualizacion(c.getFechaActualizacion())
                .build();
    }
}

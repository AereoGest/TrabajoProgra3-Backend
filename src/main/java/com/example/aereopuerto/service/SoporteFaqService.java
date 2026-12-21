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
        String pregunta = req.getPregunta() != null ? req.getPregunta().trim() : "";
        if (pregunta.isEmpty()) {
            throw new IllegalArgumentException("La pregunta es obligatoria.");
        }
        if (pregunta.length() < 5 || pregunta.length() > 500) {
            throw new IllegalArgumentException("La pregunta debe tener entre 5 y 500 caracteres.");
        }
        String respuesta = req.getRespuesta() != null ? req.getRespuesta().trim() : "";
        if (respuesta.isEmpty()) {
            throw new IllegalArgumentException("La respuesta es obligatoria.");
        }
        if (respuesta.length() < 10 || respuesta.length() > 4000) {
            throw new IllegalArgumentException("La respuesta debe tener entre 10 y 4000 caracteres.");
        }
        String categoria = req.getCategoria() != null ? req.getCategoria().trim() : "";
        if (categoria.isEmpty()) {
            throw new IllegalArgumentException("La categoría es obligatoria.");
        }
        if (categoria.length() < 2 || categoria.length() > 100) {
            throw new IllegalArgumentException("La categoría debe tener entre 2 y 100 caracteres.");
        }
        if (req.getPalabrasClave() != null && req.getPalabrasClave().trim().length() > 500) {
            throw new IllegalArgumentException("Las palabras clave no pueden superar los 500 caracteres.");
        }
        if (req.getOrden() != null && req.getOrden() < 0) {
            throw new IllegalArgumentException("El orden de visualización debe ser un número entero mayor o igual a 0.");
        }
    }

    private void validarConocimiento(SoporteConocimientoRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Los datos del conocimiento son obligatorios.");
        }
        String titulo = req.getTitulo() != null ? req.getTitulo().trim() : "";
        if (titulo.isEmpty()) {
            throw new IllegalArgumentException("El título es obligatorio.");
        }
        if (titulo.length() < 3 || titulo.length() > 200) {
            throw new IllegalArgumentException("El título debe tener entre 3 y 200 caracteres.");
        }
        String contenido = req.getContenido() != null ? req.getContenido().trim() : "";
        if (contenido.isEmpty()) {
            throw new IllegalArgumentException("El contenido es obligatorio.");
        }
        if (contenido.length() < 10 || contenido.length() > 4000) {
            throw new IllegalArgumentException("El contenido debe tener entre 10 y 4000 caracteres.");
        }
    }

    private static String normalizarOpcional(String valor, int max) {
        if (valor == null) return null;
        String limpio = valor.trim();
        if (limpio.isEmpty()) return null;
        if (limpio.length() > max) {
            throw new IllegalArgumentException("El campo no puede superar los " + max + " caracteres.");
        }
        return limpio;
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

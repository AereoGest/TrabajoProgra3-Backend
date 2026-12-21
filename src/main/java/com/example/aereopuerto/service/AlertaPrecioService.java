package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.AlertaPrecioRequest;
import com.example.aereopuerto.dto.AlertaPrecioResponse;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.VueloRepository;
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
public class AlertaPrecioService {

    private final AlertaPrecioRepository alertaPrecioRepository;
    private final VueloRepository vueloRepository;
    private final UsuarioAutenticadoService usuarioAutenticadoService;
    private final DescuentoVueloService descuentoVueloService;

    @Transactional(readOnly = true)
    public List<AlertaPrecioResponse> obtenerMisAlertas(String email) {
        Persona persona = usuarioAutenticadoService.getPersonaPorEmail(email);
        return alertaPrecioRepository.findByPersonaIdOrderByFechaCreacionDesc(persona.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AlertaPrecioResponse> obtenerMisAlertasActivas(String email) {
        Persona persona = usuarioAutenticadoService.getPersonaPorEmail(email);
        return alertaPrecioRepository.findByPersonaIdAndActivaTrueOrderByFechaCreacionDesc(persona.getId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public AlertaPrecioResponse crearOActualizar(String email, Integer vueloId, AlertaPrecioRequest request) {
        Persona persona = usuarioAutenticadoService.getPersonaPorEmail(email);
        Vuelo vuelo = vueloRepository.findById(vueloId)
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado con ID: " + vueloId));

        validarVueloMonitoreable(vuelo);

        Double precioObjetivo = request != null ? request.getPrecioObjetivo() : null;
        validarPrecioObjetivo(precioObjetivo);

        boolean activa = request == null || request.getActiva() == null || request.getActiva();
        LocalDateTime ahora = LocalDateTime.now();

        AlertaPrecio alerta = alertaPrecioRepository.findByPersonaIdAndVueloId(persona.getId(), vueloId)
                .map(existente -> {
                    existente.setPrecioObjetivo(precioObjetivo);
                    if (Boolean.FALSE.equals(existente.getActiva()) && activa) {
                        existente.setPrecioReferencia(precioEfectivo(vuelo));
                    }
                    existente.setActiva(activa);
                    existente.setFechaActualizacion(ahora);
                    return existente;
                })
                .orElseGet(() -> AlertaPrecio.builder()
                        .persona(persona)
                        .vuelo(vuelo)
                        .precioReferencia(precioEfectivo(vuelo))
                        .precioObjetivo(precioObjetivo)
                        .activa(activa)
                        .fechaCreacion(ahora)
                        .fechaActualizacion(ahora)
                        .build());

        return toResponse(alertaPrecioRepository.save(alerta));
    }

    @Transactional
    public AlertaPrecioResponse actualizar(String email, Integer alertaId, AlertaPrecioRequest request) {
        AlertaPrecio alerta = obtenerPropia(email, alertaId);

        Double precioObjetivo = request != null ? request.getPrecioObjetivo() : null;
        validarPrecioObjetivo(precioObjetivo);

        if (request != null && Boolean.TRUE.equals(request.getActiva())) {
            validarVueloMonitoreable(alerta.getVuelo());
        }

        alerta.setPrecioObjetivo(precioObjetivo);
        if (request != null && request.getActiva() != null) {
            if (Boolean.FALSE.equals(alerta.getActiva()) && Boolean.TRUE.equals(request.getActiva())) {
                alerta.setPrecioReferencia(precioEfectivo(alerta.getVuelo()));
            }
            alerta.setActiva(request.getActiva());
        }
        alerta.setFechaActualizacion(LocalDateTime.now());
        return toResponse(alertaPrecioRepository.save(alerta));
    }

    @Transactional
    public AlertaPrecioResponse cambiarEstado(String email, Integer alertaId, Boolean activa) {
        if (activa == null) {
            throw new IllegalArgumentException("El estado 'activa' es obligatorio.");
        }
        AlertaPrecio alerta = obtenerPropia(email, alertaId);
        if (Boolean.TRUE.equals(activa)) {
            validarVueloMonitoreable(alerta.getVuelo());
            if (Boolean.FALSE.equals(alerta.getActiva())) {
                alerta.setPrecioReferencia(precioEfectivo(alerta.getVuelo()));
            }
        }
        alerta.setActiva(activa);
        alerta.setFechaActualizacion(LocalDateTime.now());
        return toResponse(alertaPrecioRepository.save(alerta));
    }

    @Transactional
    public void eliminar(String email, Integer alertaId) {
        AlertaPrecio alerta = obtenerPropia(email, alertaId);
        alertaPrecioRepository.delete(alerta);
    }

    private AlertaPrecio obtenerPropia(String email, Integer alertaId) {
        Persona persona = usuarioAutenticadoService.getPersonaPorEmail(email);
        AlertaPrecio alerta = alertaPrecioRepository.findById(alertaId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Alerta de precio no encontrada con ID: " + alertaId));

        if (alerta.getPersona() == null || !Objects.equals(alerta.getPersona().getId(), persona.getId())) {
            throw new AccessDeniedException("No tenés permisos para modificar esta alerta de precio.");
        }
        return alerta;
    }

    private void validarVueloMonitoreable(Vuelo vuelo) {
        if (vuelo.getEstado() == estadoVuelo.CANCELADO) {
            throw new IllegalArgumentException("No se puede crear o activar una alerta sobre un vuelo cancelado.");
        }
        if (VueloService.estaFinalizado(vuelo)) {
            throw new IllegalArgumentException("No se puede crear o activar una alerta sobre un vuelo ya finalizado.");
        }
    }

    private void validarPrecioObjetivo(Double precioObjetivo) {
        if (precioObjetivo != null && (precioObjetivo.isNaN() || precioObjetivo.isInfinite() || precioObjetivo <= 0)) {
            throw new IllegalArgumentException("El precio objetivo debe ser mayor a 0.");
        }
    }
    private Double precioEfectivo(Vuelo v) {
        if (v == null || v.getPrecioVuelo() == null) return null;
        return descuentoVueloService.calcularPrecioEfectivo(v).doubleValue();
    }
    private AlertaPrecioResponse toResponse(AlertaPrecio alerta) {
        Vuelo v = alerta.getVuelo();
        String origenCiudad = v.getAeropuertoOrigen() != null ? v.getAeropuertoOrigen().getCiudad() : "";
        String origenIata = v.getAeropuertoOrigen() != null ? v.getAeropuertoOrigen().getCodigoIata() : "";
        String destinoCiudad = v.getAeropuertoDestino() != null ? v.getAeropuertoDestino().getCiudad() : "";
        String destinoIata = v.getAeropuertoDestino() != null ? v.getAeropuertoDestino().getCodigoIata() : "";
        String ruta = !origenCiudad.isEmpty() && !destinoCiudad.isEmpty()
                ? origenCiudad + " (" + origenIata + ") → " + destinoCiudad + " (" + destinoIata + ")"
                : "Vuelo #" + v.getId();

        Double precioActual = precioEfectivo(v);
        Double precioRef = alerta.getPrecioReferencia();
        Double diferencia = (precioActual != null && precioRef != null)
                ? Math.round((precioActual - precioRef) * 100.0) / 100.0
                : 0.0;

        return AlertaPrecioResponse.builder()
                .id(alerta.getId())
                .vueloId(v.getId())
                .origenCiudad(origenCiudad)
                .origenIata(origenIata)
                .destinoCiudad(destinoCiudad)
                .destinoIata(destinoIata)
                .rutaVuelo(ruta)
                .fechaSalida(v.getFechaSalida())
                .horaSalida(v.getHoraSalida())
                .horaLlegada(v.getHoraLlegada())
                .escala(v.getEscala())
                .estadoVuelo(v.getEstado() != null ? v.getEstado().name() : null)
                .precioActual(precioActual)
                .precioReferencia(precioRef)
                .precioObjetivo(alerta.getPrecioObjetivo())
                .diferenciaPrecio(diferencia)
                .activa(alerta.getActiva())
                .fechaCreacion(alerta.getFechaCreacion())
                .fechaActualizacion(alerta.getFechaActualizacion())
                .build();
    }
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.AlertaPrecioRequest;
import com.example.aereopuerto.dto.AlertaPrecioResponse;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.PoliticaDescuentoPersonal;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class AlertaPrecioService {

    private static final double MAX_PRECIO_OBJETIVO = 100_000_000.0;

    private final AlertaPrecioRepository alertaPrecioRepository;
    private final VueloRepository vueloRepository;
    private final UsuarioAutenticadoService usuarioAutenticadoService;
    private final DescuentoVueloService descuentoVueloService;
    private final AsientoService asientoService;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    @Transactional(readOnly = true)
    public List<AlertaPrecioResponse> obtenerMisAlertas(String email) {
        User usuario = obtenerUsuarioOpcional(email);
        Persona persona = resolverPersona(email, usuario);
        return alertaPrecioRepository.findByPersonaIdOrderByFechaCreacionDesc(persona.getId())
                .stream()
                .map(a -> toResponse(a, usuario))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<AlertaPrecioResponse> obtenerMisAlertasActivas(String email) {
        User usuario = obtenerUsuarioOpcional(email);
        Persona persona = resolverPersona(email, usuario);
        return alertaPrecioRepository.findByPersonaIdAndActivaTrueOrderByFechaCreacionDesc(persona.getId())
                .stream()
                .map(a -> toResponse(a, usuario))
                .toList();
    }

    @Transactional
    public AlertaPrecioResponse crearOActualizar(String email, Integer vueloId, AlertaPrecioRequest request) {
        User usuario = obtenerUsuarioOpcional(email);
        Persona persona = resolverPersona(email, usuario);
        Vuelo vuelo = vueloRepository.findById(vueloId)
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado con ID: " + vueloId));

        validarVueloMonitoreable(vuelo);

        Double precioObjetivo = request != null ? request.getPrecioObjetivo() : null;
        validarPrecioObjetivo(precioObjetivo);

        boolean activa = request == null || request.getActiva() == null || request.getActiva();
        LocalDateTime ahora = ZonaHoraria.ahora();
        Double precioActual = precioEfectivo(vuelo, usuario);

        AlertaPrecio alerta = alertaPrecioRepository.findByPersonaIdAndVueloId(persona.getId(), vueloId)
                .map(existente -> {
                    existente.setPrecioObjetivo(precioObjetivo);
                    if (Boolean.FALSE.equals(existente.getActiva()) && activa) {
                        existente.setPrecioReferencia(precioActual);
                        existente.setUltimoPrecioNotificado(null);
                    }
                    existente.setActiva(activa);
                    existente.setFechaActualizacion(ahora);
                    return existente;
                })
                .orElseGet(() -> AlertaPrecio.builder()
                        .persona(persona)
                        .vuelo(vuelo)
                        .precioReferencia(precioActual)
                        .precioObjetivo(precioObjetivo)
                        .activa(activa)
                        .fechaCreacion(ahora)
                        .fechaActualizacion(ahora)
                        .build());

        return toResponse(alertaPrecioRepository.save(alerta), usuario);
    }

    @Transactional
    public AlertaPrecioResponse actualizar(String email, Integer alertaId, AlertaPrecioRequest request) {
        User usuario = obtenerUsuarioOpcional(email);
        AlertaPrecio alerta = obtenerPropia(email, alertaId, usuario);

        Double precioObjetivo = request != null ? request.getPrecioObjetivo() : null;
        validarPrecioObjetivo(precioObjetivo);

        if (request != null && Boolean.TRUE.equals(request.getActiva())) {
            validarVueloMonitoreable(alerta.getVuelo());
        }

        alerta.setPrecioObjetivo(precioObjetivo);
        if (request != null && request.getActiva() != null) {
            if (Boolean.FALSE.equals(alerta.getActiva()) && Boolean.TRUE.equals(request.getActiva())) {
                alerta.setPrecioReferencia(precioEfectivo(alerta.getVuelo(), usuario));
                alerta.setUltimoPrecioNotificado(null);
            }
            alerta.setActiva(request.getActiva());
        }
        alerta.setFechaActualizacion(ZonaHoraria.ahora());
        return toResponse(alertaPrecioRepository.save(alerta), usuario);
    }

    @Transactional
    public AlertaPrecioResponse cambiarEstado(String email, Integer alertaId, Boolean activa) {
        if (activa == null) {
            throw new IllegalArgumentException("El estado 'activa' es obligatorio.");
        }
        User usuario = obtenerUsuarioOpcional(email);
        AlertaPrecio alerta = obtenerPropia(email, alertaId, usuario);
        if (Boolean.TRUE.equals(activa)) {
            validarVueloMonitoreable(alerta.getVuelo());
            if (Boolean.FALSE.equals(alerta.getActiva())) {
                alerta.setPrecioReferencia(precioEfectivo(alerta.getVuelo(), usuario));
                alerta.setUltimoPrecioNotificado(null);
            }
        }
        alerta.setActiva(activa);
        alerta.setFechaActualizacion(ZonaHoraria.ahora());
        return toResponse(alertaPrecioRepository.save(alerta), usuario);
    }

    @Transactional
    public void eliminar(String email, Integer alertaId) {
        User usuario = obtenerUsuarioOpcional(email);
        AlertaPrecio alerta = obtenerPropia(email, alertaId, usuario);
        alertaPrecioRepository.delete(alerta);
    }

    private User obtenerUsuarioOpcional(String email) {
        try {
            return usuarioAutenticadoService.getUsuarioPorEmail(email);
        } catch (Exception e) {
            return null;
        }
    }

    private Persona resolverPersona(String email, User usuario) {
        if (usuario != null && usuario.getPersona() != null) {
            return usuario.getPersona();
        }
        return usuarioAutenticadoService.getPersonaPorEmail(email);
    }

    private AlertaPrecio obtenerPropia(String email, Integer alertaId, User usuario) {
        Persona persona = resolverPersona(email, usuario);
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
        if (VueloService.estaFinalizado(vuelo) || VueloService.yaSalio(vuelo)) {
            throw new IllegalArgumentException("No se puede crear o activar una alerta sobre un vuelo ya finalizado o vencido.");
        }
        if (!VueloService.esEstadoComprable(vuelo.getEstado())) {
            throw new IllegalArgumentException("No se puede monitorear un vuelo que ya no admite reservas.");
        }
    }

    private void validarPrecioObjetivo(Double precioObjetivo) {
        if (precioObjetivo != null && (precioObjetivo.isNaN() || precioObjetivo.isInfinite() || precioObjetivo < 1.0)) {
            throw new IllegalArgumentException("El precio objetivo debe ser un valor numérico de al menos $1.");
        }
        if (precioObjetivo != null && precioObjetivo > MAX_PRECIO_OBJETIVO) {
            throw new IllegalArgumentException("El precio objetivo excede el máximo permitido.");
        }
    }

    private PoliticaDescuentoPersonal.ResultadoDescuentoUnitario resolverPrecio(Vuelo v, User usuario) {
        if (v == null || v.getPrecioVuelo() == null) {
            return new PoliticaDescuentoPersonal.ResultadoDescuentoUnitario(
                    BigDecimal.ZERO, BigDecimal.ZERO, null,
                    PoliticaDescuentoPersonal.TipoDescuentoAplicado.NINGUNO, null);
        }
        DescuentoVuelo promo = descuentoVueloService != null
                ? descuentoVueloService.obtenerVigentePorVuelo(v.getId()).orElse(null)
                : null;
        return PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                v.getPrecioVuelo(), promo, usuario, tasaDescuentoPersonal);
    }

    private Double precioEfectivo(Vuelo v, User usuario) {
        if (v == null || v.getPrecioVuelo() == null) return null;
        return resolverPrecio(v, usuario).precioFinal().doubleValue();
    }

    private AlertaPrecioResponse toResponse(AlertaPrecio alerta, User usuario) {
        Vuelo v = alerta.getVuelo();
        String origenCiudad = v.getAeropuertoOrigen() != null ? v.getAeropuertoOrigen().getCiudad() : "";
        String origenIata = v.getAeropuertoOrigen() != null ? v.getAeropuertoOrigen().getCodigoIata() : "";
        String destinoCiudad = v.getAeropuertoDestino() != null ? v.getAeropuertoDestino().getCiudad() : "";
        String destinoIata = v.getAeropuertoDestino() != null ? v.getAeropuertoDestino().getCodigoIata() : "";
        String ruta = !origenCiudad.isEmpty() && !destinoCiudad.isEmpty()
                ? origenCiudad + " (" + origenIata + ") → " + destinoCiudad + " (" + destinoIata + ")"
                : "Vuelo #" + v.getId();

        PoliticaDescuentoPersonal.ResultadoDescuentoUnitario resPrecio = resolverPrecio(v, usuario);
        Double precioOriginal = v.getPrecioVuelo();
        Double precioActual = precioOriginal != null ? resPrecio.precioFinal().doubleValue() : null;
        Double precioRef = alerta.getPrecioReferencia();
        Double diferencia = (precioActual != null && precioRef != null)
                ? Math.round((precioActual - precioRef) * 100.0) / 100.0
                : 0.0;

        int libres = (asientoService != null && v.getId() != null)
                ? asientoService.contarAsientosLibres(v.getId())
                : (v.capacidadTotalEfectiva());
        String motivoNoDisp = null;
        if (v.getEstado() == estadoVuelo.CANCELADO) {
            motivoNoDisp = "CANCELADO";
        } else if (VueloService.yaSalio(v)) {
            motivoNoDisp = "EXPIRADO";
        } else if (!VueloService.esEstadoComprable(v.getEstado())) {
            motivoNoDisp = "NO_DISPONIBLE";
        } else if (asientoService != null && libres <= 0) {
            motivoNoDisp = "SIN_ASIENTOS";
        }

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
                .precioOriginal(precioOriginal)
                .precioActual(precioActual)
                .porcentajeDescuento(resPrecio.porcentajeAplicado())
                .tipoDescuento(resPrecio.tipo().name())
                .descripcionDescuento(resPrecio.descripcion())
                .disponible(motivoNoDisp == null)
                .motivoNoDisponible(motivoNoDisp)
                .asientosDisponibles(libres)
                .precioReferencia(precioRef)
                .precioObjetivo(alerta.getPrecioObjetivo())
                .diferenciaPrecio(diferencia)
                .activa(alerta.getActiva())
                .fechaCreacion(alerta.getFechaCreacion())
                .fechaActualizacion(alerta.getFechaActualizacion())
                .build();
    }
}

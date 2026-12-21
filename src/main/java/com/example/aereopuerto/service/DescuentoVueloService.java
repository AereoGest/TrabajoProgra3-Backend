package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.dto.DescuentoVueloRequest;
import com.example.aereopuerto.dto.DescuentoVueloResponse;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.DescuentoVueloRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * ABM administrativo de descuentos promocionales por vuelo específico (SCRUM-101)
 * y resolución del descuento vigente aplicable al precio de un vuelo.
 */
@Service
@RequiredArgsConstructor
public class DescuentoVueloService {

    private final DescuentoVueloRepository descuentoRepository;
    private final VueloRepository vueloRepository;
    private final NotificacionPrecioVueloService notificacionPrecioVueloService;

    public List<DescuentoVueloResponse> obtenerTodos() {
        LocalDate hoy = ZonaHoraria.hoy();
        return descuentoRepository.findAll().stream()
                .sorted(Comparator.comparing(DescuentoVuelo::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(d -> mapear(d, hoy))
                .toList();
    }

    public DescuentoVueloResponse obtenerPorId(Integer id) {
        DescuentoVuelo d = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));
        return mapear(d, ZonaHoraria.hoy());
    }

    public List<DescuentoVueloResponse> obtenerVigentes() {
        LocalDate hoy = ZonaHoraria.hoy();
        return descuentoRepository.findAllVigentes(hoy).stream()
                .filter(d -> d.getVuelo() != null
                        && VueloService.esEstadoComprable(d.getVuelo().getEstado())
                        && !VueloService.yaSalio(d.getVuelo()))
                .map(d -> mapear(d, hoy))
                .toList();
    }

    public Optional<DescuentoVuelo> obtenerVigentePorVuelo(Integer vueloId) {
        if (vueloId == null) {
            return Optional.empty();
        }
        return descuentoRepository.findVigentesPorVuelo(vueloId, ZonaHoraria.hoy()).stream().findFirst();
    }

    public Optional<DescuentoVueloResponse> obtenerVigenteResponsePorVuelo(Integer vueloId) {
        LocalDate hoy = ZonaHoraria.hoy();
        return obtenerVigentePorVuelo(vueloId).map(d -> mapear(d, hoy));
    }

    /** Devuelve el precio unitario del vuelo aplicando su descuento promocional vigente si existe. */
    public BigDecimal calcularPrecioEfectivo(Vuelo vuelo) {
        if (vuelo == null || vuelo.getPrecioVuelo() == null) {
            return BigDecimal.ZERO;
        }
        return obtenerVigentePorVuelo(vuelo.getId())
                .map(d -> d.calcularPrecioConDescuento(vuelo.getPrecioVuelo()))
                .orElseGet(() -> BigDecimal.valueOf(vuelo.getPrecioVuelo()));
    }

    @Transactional
    public DescuentoVueloResponse crear(DescuentoVueloRequest request) {
        LocalDate hoy = ZonaHoraria.hoy();
        Vuelo vuelo = validarYResolverVuelo(request, null, hoy);
        BigDecimal precioAntes = calcularPrecioEfectivo(vuelo);
        boolean activo = request.getActivo() == null || request.getActivo();

        DescuentoVuelo entidad = DescuentoVuelo.builder()
                .vuelo(vuelo)
                .porcentaje(normalizarPorcentaje(request.getPorcentaje()))
                .descripcion(normalizarDescripcion(request.getDescripcion()))
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .activo(activo)
                .notificadoInicio(false)
                .build();

        boolean esVigenteHoy = entidad.esVigente(hoy);
        entidad.setNotificadoInicio(esVigenteHoy);

        DescuentoVuelo guardado = descuentoRepository.save(entidad);
        descuentoRepository.flush();

        BigDecimal precioDespues = esVigenteHoy
                ? guardado.calcularPrecioConDescuento(vuelo.getPrecioVuelo())
                : calcularPrecioEfectivo(vuelo);
        if (notificacionPrecioVueloService != null) {
            notificacionPrecioVueloService.notificarCambioPrecio(vuelo, precioAntes.doubleValue(), precioDespues.doubleValue());
        }
        return mapear(guardado, hoy);
    }

    @Transactional
    public DescuentoVueloResponse actualizar(Integer id, DescuentoVueloRequest request) {
        LocalDate hoy = ZonaHoraria.hoy();
        DescuentoVuelo existente = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));

        Vuelo vueloAnterior = existente.getVuelo();
        Vuelo vuelo = validarYResolverVuelo(request, id, hoy);
        boolean cambioVuelo = vueloAnterior != null && !Objects.equals(vueloAnterior.getId(), vuelo.getId());

        BigDecimal precioAntesVueloNuevo = calcularPrecioEfectivo(vuelo);
        BigDecimal precioAntesVueloAnterior = cambioVuelo ? calcularPrecioEfectivo(vueloAnterior) : null;

        existente.setVuelo(vuelo);
        existente.setPorcentaje(normalizarPorcentaje(request.getPorcentaje()));
        existente.setDescripcion(normalizarDescripcion(request.getDescripcion()));
        existente.setFechaInicio(request.getFechaInicio());
        existente.setFechaFin(request.getFechaFin());
        if (request.getActivo() != null) {
            existente.setActivo(request.getActivo());
        }
        boolean esVigenteHoy = existente.esVigente(hoy);
        existente.setNotificadoInicio(esVigenteHoy);

        DescuentoVuelo guardado = descuentoRepository.save(existente);
        descuentoRepository.flush();

        BigDecimal precioDespues = esVigenteHoy
                ? guardado.calcularPrecioConDescuento(vuelo.getPrecioVuelo())
                : calcularPrecioEfectivo(vuelo);
        if (notificacionPrecioVueloService != null) {
            notificacionPrecioVueloService.notificarCambioPrecio(vuelo, precioAntesVueloNuevo.doubleValue(), precioDespues.doubleValue());
            if (cambioVuelo && precioAntesVueloAnterior != null) {
                BigDecimal precioDespuesAnterior = calcularPrecioEfectivo(vueloAnterior);
                notificacionPrecioVueloService.notificarCambioPrecio(
                        vueloAnterior, precioAntesVueloAnterior.doubleValue(), precioDespuesAnterior.doubleValue());
            }
        }
        return mapear(guardado, hoy);
    }

    @Transactional
    public void eliminar(Integer id) {
        DescuentoVuelo existente = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));
        Vuelo vuelo = existente.getVuelo();
        BigDecimal precioAntes = vuelo != null ? calcularPrecioEfectivo(vuelo) : null;
        descuentoRepository.delete(existente);
        descuentoRepository.flush();
        if (vuelo != null && precioAntes != null && notificacionPrecioVueloService != null) {
            BigDecimal precioDespues = calcularPrecioEfectivo(vuelo);
            notificacionPrecioVueloService.notificarCambioPrecio(
                    vuelo, precioAntes.doubleValue(), precioDespues.doubleValue());
        }
    }

    /**
     * Activa notificaciones para descuentos programados cuya fecha de inicio llega hoy (Argentina).
     */
    @Scheduled(cron = "0 5 0 * * *", zone = "America/Argentina/Buenos_Aires")
    @Transactional
    public void notificarDescuentosQueInicianHoy() {
        LocalDate hoy = ZonaHoraria.hoy();
        List<DescuentoVuelo> iniciando = descuentoRepository.findVigentesSinNotificarInicio(hoy);
        for (DescuentoVuelo d : iniciando) {
            Vuelo vuelo = d.getVuelo();
            if (vuelo != null && VueloService.esEstadoComprable(vuelo.getEstado()) && !VueloService.yaSalio(vuelo)) {
                double precioBase = vuelo.getPrecioVuelo() != null ? vuelo.getPrecioVuelo() : 0.0;
                double precioConDesc = d.calcularPrecioConDescuento(vuelo.getPrecioVuelo()).doubleValue();
                if (notificacionPrecioVueloService != null && precioBase > 0) {
                    notificacionPrecioVueloService.notificarCambioPrecio(vuelo, precioBase, precioConDesc);
                }
            }
            d.setNotificadoInicio(true);
            descuentoRepository.save(d);
        }
    }

    private Vuelo validarYResolverVuelo(DescuentoVueloRequest request, Integer excludeId, LocalDate hoy) {
        if (request == null) {
            throw new VueloInvalidoException("Los datos del descuento son obligatorios.");
        }
        if (request.getVueloId() == null) {
            throw new VueloInvalidoException("El vuelo es obligatorio.");
        }
        if (request.getPorcentaje() == null
                || request.getPorcentaje().isNaN()
                || request.getPorcentaje().isInfinite()
                || request.getPorcentaje() < 1.0
                || request.getPorcentaje() > 90.0) {
            throw new VueloInvalidoException("El porcentaje de descuento debe estar entre 1% y 90%.");
        }
        if (request.getFechaInicio() == null || request.getFechaFin() == null) {
            throw new VueloInvalidoException("Las fechas de vigencia son obligatorias.");
        }
        if (excludeId == null && request.getFechaInicio().isBefore(hoy)) {
            throw new VueloInvalidoException("La fecha de inicio del descuento no puede ser anterior a hoy.");
        }
        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new VueloInvalidoException("La fecha de fin no puede ser anterior a la fecha de inicio.");
        }
        if (request.getDescripcion() != null && !request.getDescripcion().isBlank()) {
            String desc = request.getDescripcion().trim();
            if (desc.length() > 150) {
                throw new VueloInvalidoException("La descripción del descuento no puede superar los 150 caracteres.");
            }
            if (!desc.matches(".*[\\p{L}\\d].*")) {
                throw new VueloInvalidoException("La descripción del descuento debe contener texto válido.");
            }
        }

        Vuelo vuelo = vueloRepository.findById(request.getVueloId())
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado. ID: " + request.getVueloId()));

        if (vuelo.getEstado() == estadoVuelo.CANCELADO) {
            throw new VueloInvalidoException("No se puede aplicar un descuento a un vuelo cancelado.");
        }
        if (VueloService.estaFinalizado(vuelo) || VueloService.yaSalio(vuelo)) {
            throw new VueloInvalidoException("No se puede aplicar un descuento a un vuelo finalizado o vencido.");
        }
        if (vuelo.getFechaSalida() != null && request.getFechaInicio().isAfter(vuelo.getFechaSalida())) {
            throw new VueloInvalidoException("La fecha de inicio del descuento no puede ser posterior a la salida del vuelo.");
        }
        if (vuelo.getFechaSalida() != null && request.getFechaFin().isAfter(vuelo.getFechaSalida())) {
            throw new VueloInvalidoException("La fecha de fin del descuento no puede ser posterior a la salida del vuelo.");
        }

        boolean seraActivo = request.getActivo() == null || request.getActivo();
        if (seraActivo && descuentoRepository.existeSolapamientoActivo(
                vuelo.getId(), request.getFechaInicio(), request.getFechaFin(), excludeId)) {
            throw new VueloInvalidoException(
                    "Ya existe un descuento activo para este vuelo en el rango de fechas indicado.");
        }
        return vuelo;
    }

    private static Double normalizarPorcentaje(Double porcentaje) {
        return BigDecimal.valueOf(porcentaje).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    private static String normalizarDescripcion(String descripcion) {
        if (descripcion == null || descripcion.isBlank()) {
            return null;
        }
        return descripcion.trim();
    }

    static DescuentoVueloResponse mapear(DescuentoVuelo d, LocalDate hoy) {
        Vuelo v = d.getVuelo();
        String ruta = "";
        LocalDate fechaSalida = null;
        Double precioOriginal = null;
        Integer vueloId = null;
        if (v != null) {
            vueloId = v.getId();
            fechaSalida = v.getFechaSalida();
            precioOriginal = v.getPrecioVuelo();
            if (v.getAeropuertoOrigen() != null && v.getAeropuertoDestino() != null) {
                ruta = v.getAeropuertoOrigen().getCiudad() + " (" + v.getAeropuertoOrigen().getCodigoIata() + ") → "
                        + v.getAeropuertoDestino().getCiudad() + " (" + v.getAeropuertoDestino().getCodigoIata() + ")";
            } else {
                ruta = "Vuelo #" + v.getId();
            }
        }
        return new DescuentoVueloResponse(
                d.getId(),
                vueloId,
                ruta,
                fechaSalida,
                precioOriginal,
                d.calcularPrecioConDescuento(precioOriginal),
                d.getPorcentaje(),
                d.getDescripcion(),
                d.getFechaInicio(),
                d.getFechaFin(),
                d.getActivo(),
                d.esVigente(hoy));
    }
}

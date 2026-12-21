package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.dto.DescuentoVueloRequest;
import com.example.aereopuerto.dto.DescuentoVueloResponse;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.DescuentoVueloRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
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
        LocalDate hoy = LocalDate.now();
        return descuentoRepository.findAll().stream()
                .sorted(Comparator.comparing(DescuentoVuelo::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(d -> mapear(d, hoy))
                .toList();
    }

    public DescuentoVueloResponse obtenerPorId(Integer id) {
        DescuentoVuelo d = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));
        return mapear(d, LocalDate.now());
    }

    public List<DescuentoVueloResponse> obtenerVigentes() {
        LocalDate hoy = LocalDate.now();
        return descuentoRepository.findAllVigentes(hoy).stream()
                .filter(d -> d.getVuelo() != null && d.getVuelo().getEstado() != estadoVuelo.CANCELADO)
                .map(d -> mapear(d, hoy))
                .toList();
    }

    public Optional<DescuentoVuelo> obtenerVigentePorVuelo(Integer vueloId) {
        if (vueloId == null) {
            return Optional.empty();
        }
        return descuentoRepository.findVigentesPorVuelo(vueloId, LocalDate.now()).stream().findFirst();
    }

    public Optional<DescuentoVueloResponse> obtenerVigenteResponsePorVuelo(Integer vueloId) {
        LocalDate hoy = LocalDate.now();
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
        Vuelo vuelo = validarYResolverVuelo(request, null);
        BigDecimal precioAntes = calcularPrecioEfectivo(vuelo);
        boolean activo = request.getActivo() == null || request.getActivo();

        DescuentoVuelo entidad = DescuentoVuelo.builder()
                .vuelo(vuelo)
                .porcentaje(request.getPorcentaje())
                .descripcion(normalizarDescripcion(request.getDescripcion()))
                .fechaInicio(request.getFechaInicio())
                .fechaFin(request.getFechaFin())
                .activo(activo)
                .build();

        DescuentoVuelo guardado = descuentoRepository.save(entidad);
        BigDecimal precioDespues = calcularPrecioEfectivo(vuelo);
        notificacionPrecioVueloService.notificarCambioPrecio(vuelo, precioAntes.doubleValue(), precioDespues.doubleValue());
        return mapear(guardado, LocalDate.now());
    }

    @Transactional
    public DescuentoVueloResponse actualizar(Integer id, DescuentoVueloRequest request) {
        DescuentoVuelo existente = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));

        Vuelo vuelo = validarYResolverVuelo(request, id);
        BigDecimal precioAntes = calcularPrecioEfectivo(vuelo);
        existente.setVuelo(vuelo);
        existente.setPorcentaje(request.getPorcentaje());
        existente.setDescripcion(normalizarDescripcion(request.getDescripcion()));
        existente.setFechaInicio(request.getFechaInicio());
        existente.setFechaFin(request.getFechaFin());
        if (request.getActivo() != null) {
            existente.setActivo(request.getActivo());
        }

        DescuentoVuelo guardado = descuentoRepository.save(existente);
        BigDecimal precioDespues = calcularPrecioEfectivo(vuelo);
        notificacionPrecioVueloService.notificarCambioPrecio(vuelo, precioAntes.doubleValue(), precioDespues.doubleValue());
        return mapear(guardado, LocalDate.now());
    }

    @Transactional
    public void eliminar(Integer id) {
        DescuentoVuelo existente = descuentoRepository.findById(id)
                .orElseThrow(() -> new VueloInvalidoException("Descuento no encontrado. ID: " + id));
        descuentoRepository.delete(existente);
    }

    private Vuelo validarYResolverVuelo(DescuentoVueloRequest request, Integer excludeId) {
        if (request == null) {
            throw new VueloInvalidoException("Los datos del descuento son obligatorios.");
        }
        if (request.getVueloId() == null) {
            throw new VueloInvalidoException("El vuelo es obligatorio.");
        }
        if (request.getPorcentaje() == null || request.getPorcentaje() < 1.0 || request.getPorcentaje() > 90.0) {
            throw new VueloInvalidoException("El porcentaje de descuento debe estar entre 1% y 90%.");
        }
        if (request.getFechaInicio() == null || request.getFechaFin() == null) {
            throw new VueloInvalidoException("Las fechas de vigencia son obligatorias.");
        }
        if (request.getFechaFin().isBefore(request.getFechaInicio())) {
            throw new VueloInvalidoException("La fecha de fin no puede ser anterior a la fecha de inicio.");
        }

        Vuelo vuelo = vueloRepository.findById(request.getVueloId())
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado. ID: " + request.getVueloId()));

        if (vuelo.getEstado() == estadoVuelo.CANCELADO) {
            throw new VueloInvalidoException("No se puede aplicar un descuento a un vuelo cancelado.");
        }
        if (VueloService.estaFinalizado(vuelo)) {
            throw new VueloInvalidoException("No se puede aplicar un descuento a un vuelo finalizado.");
        }
        if (vuelo.getFechaSalida() != null && request.getFechaInicio().isAfter(vuelo.getFechaSalida())) {
            throw new VueloInvalidoException("La fecha de inicio del descuento no puede ser posterior a la salida del vuelo.");
        }

        boolean seraActivo = request.getActivo() == null || request.getActivo();
        if (seraActivo && descuentoRepository.existeSolapamientoActivo(
                vuelo.getId(), request.getFechaInicio(), request.getFechaFin(), excludeId)) {
            throw new VueloInvalidoException(
                    "Ya existe un descuento activo para este vuelo en el rango de fechas indicado.");
        }
        return vuelo;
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

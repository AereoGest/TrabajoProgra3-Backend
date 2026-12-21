package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.*;
import com.example.aereopuerto.auth.dto.ReglasDatosPersonales;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.dto.PasajeDTO;
import com.example.aereopuerto.model.*;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.repository.*;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class PasajeService {
    @Autowired
    private final PasajeRepository pasajeRepository;
    private final VueloRepository vueloRepository;
    private final EquipajeRepository equipajeRepository;
    private final ReservaRepository reservaRepository;
    private final AsientoRepository asientoRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final CapacidadCargaService capacidadCargaService;
    private final DescuentoVueloService descuentoVueloService;
    private final MillasService millasService;
    private final UserRepository userRepository;

    @Value("${tarifas.impuesto:0.21}")
    private BigDecimal tasaImpuesto;

    @Value("${tarifas.servicio:0.05}")
    private BigDecimal tasaServicio;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    @Transactional(readOnly = true)
    @Cacheable(value = "pasajes", key = "#id")
    public Pasaje obtenerPasajePorId(Integer id) {
        Pasaje pasaje = pasajeRepository.findById(id)
                .orElseThrow(() -> new PasajeInvalidoException("Pasaje no encontrado. ID: " + id));
        Hibernate.initialize(pasaje.getEquipajes());
        return pasaje;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "pasajes", key = "'todos'")
    public List<Pasaje> obtenerTodasLosPasajes() {
        List<Pasaje> pasajes = pasajeRepository.findAll();
        for (Pasaje p : pasajes) {
            if (p != null) Hibernate.initialize(p.getEquipajes());
        }
        return pasajes;
    }

    @Transactional(readOnly = true)
    public List<Pasaje> obtenerPasajesPorReserva(Integer reservaId) {
        reservaRepository.findById(reservaId)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada. ID: " + reservaId));
        List<Pasaje> pasajes = pasajeRepository.findByReservaId(reservaId);
        for (Pasaje p : pasajes) {
            if (p != null) Hibernate.initialize(p.getEquipajes());
        }
        return pasajes;
    }

    @CachePut(value = "pasajes", key = "#result.id")
    @CacheEvict(value = "pasajes", key = "'todos'")
    public Pasaje crearPasaje(Pasaje pasaje) {
        return pasajeRepository.save(pasaje);
    }

    @Transactional
    @Caching(
            put = @CachePut(value = "pasajes", key = "#result.id"),
            evict = {
                    @CacheEvict(value = "pasajes", key = "'todos'"),
                    @CacheEvict(value = "reservas", allEntries = true)
            })
    public Pasaje editarPasaje(Integer id, PasajeDTO pasajeDTO) {
        if (pasajeDTO == null) {
            throw new ReservaInvalidaException("Los datos del pasaje son obligatorios");
        }

        Pasaje pasajeExistente = pasajeRepository.findById(id)
                .orElseThrow(() -> new PasajeInvalidoException("Pasaje no encontrado. ID: " + id));

        Reserva reserva = pasajeExistente.getReserva();
        if (pasajeDTO.getReservaId() != null) {
            if (reserva == null || !Objects.equals(reserva.getId(), pasajeDTO.getReservaId())) {
                throw new ReservaInvalidaException(
                        "El pasaje " + id + " no pertenece a la reserva indicada (" + pasajeDTO.getReservaId() + ")");
            }
        }
        if (reserva == null) {
            throw new ReservaInvalidaException("El pasaje no tiene una reserva asociada");
        }
        if (reserva.getEstadoReserva() == EstadoReserva.CANCELADA) {
            throw new ReservaInvalidaException("No se puede modificar un pasaje de una reserva cancelada");
        }

        Vuelo vuelo = pasajeExistente.getVuelo();
        if (pasajeDTO.getVueloId() != null && (vuelo == null || !Objects.equals(vuelo.getId(), pasajeDTO.getVueloId()))) {
            vuelo = vueloRepository.findById(pasajeDTO.getVueloId())
                    .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado. ID: " + pasajeDTO.getVueloId()));
        }
        if (vuelo == null) {
            throw new VueloInvalidoException("El pasaje no tiene un vuelo válido asociado");
        }

        validarDatosPasajero(pasajeDTO, pasajeExistente, reserva);

        // Gestión del cambio de asiento
        Asiento asientoAnterior = pasajeExistente.getAsiento();
        Asiento nuevoAsiento = null;

        if (pasajeDTO.getAsientoId() != null) {
            if (asientoAnterior != null && Objects.equals(asientoAnterior.getId(), pasajeDTO.getAsientoId())) {
                nuevoAsiento = asientoAnterior;
            } else {
                nuevoAsiento = asientoRepository.findById(pasajeDTO.getAsientoId())
                        .orElseThrow(() -> new AsientoInvalidoException(
                                "Asiento no encontrado. ID: " + pasajeDTO.getAsientoId()));

                if (nuevoAsiento.getAvion() == null || vuelo.getAvion() == null
                        || !Objects.equals(nuevoAsiento.getAvion().getId(), vuelo.getAvion().getId())) {
                    throw new ReservaInvalidaException(
                            "El asiento " + nuevoAsiento.getCodigo() + " no pertenece al avión de este vuelo");
                }
                if (nuevoAsiento.getVuelo() != null
                        && !Objects.equals(nuevoAsiento.getVuelo().getId(), vuelo.getId())) {
                    throw new ReservaInvalidaException(
                            "El asiento " + nuevoAsiento.getCodigo() + " no pertenece a este vuelo");
                }
                if (Boolean.TRUE.equals(nuevoAsiento.getOcupado())) {
                    throw new ReservaInvalidaException(
                            "El asiento " + nuevoAsiento.getCodigo() + " ya se encuentra ocupado");
                }

                if (asientoAnterior != null) {
                    asientoAnterior.setOcupado(false);
                    asientoRepository.save(asientoAnterior);
                }
                nuevoAsiento.setOcupado(true);
                asientoRepository.save(nuevoAsiento);
            }
        } else if (asientoAnterior != null) {
            asientoAnterior.setOcupado(false);
            asientoRepository.save(asientoAnterior);
        }

        // Gestión de equipajes
        List<Equipaje> equipajes = new ArrayList<>();
        if (pasajeDTO.getEquipajeIds() != null) {
            List<Integer> idsUnicos = pasajeDTO.getEquipajeIds().stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .toList();
            for (Integer eId : idsUnicos) {
                equipajes.add(equipajeRepository.findById(eId)
                        .orElseThrow(() -> new EquipajeInvalidoException("Equipaje no encontrado. ID: " + eId)));
            }
        }
        capacidadCargaService.validarCargaDisponible(
                vuelo, CapacidadCargaService.calcularPesoTotal(equipajes), pasajeExistente.getId());

        // Gestión de asistencia al viajero
        AsistenciaAlViajero asistencia = null;
        if (pasajeDTO.getAsistenciaId() != null) {
            asistencia = asistenciaRepository.findById(pasajeDTO.getAsistenciaId())
                    .orElseThrow(() -> new AsistenciaInvalidaException(
                            "Asistencia no encontrada. ID: " + pasajeDTO.getAsistenciaId()));
        }

        pasajeExistente.setNombre(pasajeDTO.getNombre().trim());
        pasajeExistente.setApellido(pasajeDTO.getApellido().trim());
        if (pasajeDTO.getTipoDocumento() != null) {
            pasajeExistente.setTipoDocumento(pasajeDTO.getTipoDocumento());
        }
        pasajeExistente.setDocumento(ReglasDatosPersonales.normalizarDocumentoEstricto(
                pasajeExistente.getTipoDocumento() != null ? pasajeExistente.getTipoDocumento() : Identificador.DNI,
                pasajeDTO.getDocumento()));
        if (pasajeDTO.getFechaNacimiento() != null) {
            pasajeExistente.setFechaNacimiento(pasajeDTO.getFechaNacimiento());
        }
        pasajeExistente.setEmail(
                pasajeDTO.getEmail() == null || pasajeDTO.getEmail().isBlank()
                        ? null
                        : ReglasDatosPersonales.normalizarEmail(pasajeDTO.getEmail()));

        if (pasajeDTO.getCodigoPasaje() != null && !pasajeDTO.getCodigoPasaje().isBlank()) {
            pasajeExistente.setCodigoPasaje(pasajeDTO.getCodigoPasaje().trim());
        }
        if (pasajeDTO.getClasesVuelo() != null) {
            pasajeExistente.setClasesVuelo(pasajeDTO.getClasesVuelo());
        }
        pasajeExistente.setVuelo(vuelo);
        pasajeExistente.setAsiento(nuevoAsiento);
        pasajeExistente.setEquipajes(equipajes);
        pasajeExistente.setAsistenciaAlViajero(asistencia);

        Pasaje guardado = pasajeRepository.save(pasajeExistente);
        recalcularYGuardarReserva(reserva);
        return guardado;
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "pasajes", key = "#id"),
            @CacheEvict(value = "pasajes", key = "'todos'"),
            @CacheEvict(value = "reservas", allEntries = true)
    })
    public void eliminarPasaje(Integer id) {
        cancelarPasajeDeReserva(id, null);
    }

    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "pasajes", key = "#id"),
            @CacheEvict(value = "pasajes", key = "'todos'"),
            @CacheEvict(value = "reservas", allEntries = true)
    })
    public void cancelarPasajeDeReserva(Integer id, Integer reservaIdEsperada) {
        Pasaje pasaje = pasajeRepository.findById(id)
                .orElseThrow(() -> new PasajeInvalidoException("Pasaje no encontrado. ID: " + id));

        Reserva reserva = pasaje.getReserva();
        if (reserva == null) {
            throw new ReservaInvalidaException("El pasaje no tiene una reserva asociada");
        }
        if (reservaIdEsperada != null && !Objects.equals(reserva.getId(), reservaIdEsperada)) {
            throw new ReservaInvalidaException(
                    "El pasaje " + id + " no pertenece a la reserva indicada (" + reservaIdEsperada + ")");
        }
        if (reserva.getEstadoReserva() == EstadoReserva.CANCELADA) {
            throw new ReservaInvalidaException("No se puede cancelar un pasaje de una reserva que ya está cancelada");
        }

        if (pasaje.getAsiento() != null) {
            Asiento asiento = pasaje.getAsiento();
            asiento.setOcupado(false);
            asientoRepository.save(asiento);
            pasaje.setAsiento(null);
        }

        if (reserva.getPasajes() != null) {
            reserva.getPasajes().removeIf(p -> Objects.equals(p.getId(), pasaje.getId()));
        }
        pasajeRepository.delete(pasaje);

        if (reserva.getPasajes() == null || reserva.getPasajes().isEmpty()) {
            BigDecimal reembolso = (reserva.getEstadoReserva() == EstadoReserva.CONFIRMADO
                    || reserva.getEstadoReserva() == EstadoReserva.ACTIVO)
                    ? reserva.montoPagadoEnDinero()
                    : BigDecimal.ZERO;
            if (millasService != null) {
                millasService.revertirPorCancelacion(reserva);
            }
            reserva.setCantidadPasajes(0);
            reserva.setValor(BigDecimal.ZERO);
            reserva.setMontoReembolso(reembolso);
            reserva.setMotivoCancelacion(ReservaService.MOTIVO_CANCELADA_POR_AEROLINEA);
            reserva.setEstadoReserva(EstadoReserva.CANCELADA);
            reservaRepository.save(reserva);
        } else {
            recalcularYGuardarReserva(reserva);
        }
    }

    private void validarDatosPasajero(PasajeDTO dto, Pasaje pasajeActual, Reserva reserva) {
        if (!ReglasDatosPersonales.nombreValido(dto.getNombre())) {
            throw new ReservaInvalidaException("Nombre inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (!ReglasDatosPersonales.nombreValido(dto.getApellido())) {
            throw new ReservaInvalidaException("Apellido inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (dto.getClasesVuelo() == null) {
            throw new ReservaInvalidaException("La clase de vuelo es obligatoria");
        }
        if (dto.getEmail() != null && !dto.getEmail().isBlank()
                && !ReglasDatosPersonales.emailValido(dto.getEmail())) {
            throw new ReservaInvalidaException(ReglasDatosPersonales.MENSAJE_EMAIL);
        }

        Identificador tipoDoc = dto.getTipoDocumento() != null
                ? dto.getTipoDocumento()
                : (pasajeActual.getTipoDocumento() != null ? pasajeActual.getTipoDocumento() : Identificador.DNI);

        if (dto.getDocumento() == null || dto.getDocumento().isBlank()) {
            throw new ReservaInvalidaException("El número de documento del pasajero es obligatorio");
        }
        String docNorm = ReglasDatosPersonales.normalizarDocumentoEstricto(tipoDoc, dto.getDocumento());
        if (!ReglasDatosPersonales.documentoValido(tipoDoc, docNorm)) {
            String detalle = tipoDoc == Identificador.DNI
                    ? "El DNI debe tener 7 u 8 dígitos válidos (sin letras, espacios ni todos ceros)"
                    : "El pasaporte debe tener entre 6 y 9 caracteres alfanuméricos sin espacios ni guiones";
            throw new ReservaInvalidaException(detalle);
        }

        if (dto.getFechaNacimiento() != null && !dto.getFechaNacimiento().isBefore(ZonaHoraria.hoy())) {
            throw new ReservaInvalidaException("La fecha de nacimiento debe ser anterior a hoy");
        }
        if (dto.getFechaNacimiento() != null && dto.getFechaNacimiento().isBefore(LocalDate.of(1900, 1, 1))) {
            throw new ReservaInvalidaException("La fecha de nacimiento no puede ser anterior al 01/01/1900");
        }

        if (reserva.getPasajes() != null) {
            for (Pasaje otro : reserva.getPasajes()) {
                if (Objects.equals(otro.getId(), pasajeActual.getId())) {
                    continue;
                }
                Identificador otroTipo = otro.getTipoDocumento() != null ? otro.getTipoDocumento() : Identificador.DNI;
                String otroDoc = otro.getDocumento() != null
                        ? ReglasDatosPersonales.normalizarDocumentoEstricto(otroTipo, otro.getDocumento())
                        : "";
                if (otroTipo == tipoDoc && otroDoc.equals(docNorm)) {
                    throw new ReservaInvalidaException(
                            "El documento " + docNorm + " ya pertenece a otro pasajero en la misma reserva");
                }
            }
        }
    }

    private void recalcularYGuardarReserva(Reserva reserva) {
        List<Pasaje> pasajes = reserva.getPasajes() != null ? reserva.getPasajes() : List.of();
        reserva.setCantidadPasajes(pasajes.size());

        if (pasajes.isEmpty()) {
            reserva.setValor(BigDecimal.ZERO);
            reserva.setEstadoReserva(EstadoReserva.CANCELADA);
            reservaRepository.save(reserva);
            return;
        }

        BigDecimal baseOriginal = BigDecimal.ZERO;
        BigDecimal baseConPromo = BigDecimal.ZERO;
        BigDecimal extras = BigDecimal.ZERO;
        DescuentoVuelo promoReferencia = null;

        for (Pasaje p : pasajes) {
            if (p.getVuelo() != null && p.getVuelo().getPrecioVuelo() != null) {
                BigDecimal orig = BigDecimal.valueOf(p.getVuelo().getPrecioVuelo());
                baseOriginal = baseOriginal.add(orig);
                DescuentoVuelo promo = descuentoVueloService != null
                        ? descuentoVueloService.obtenerVigentePorVuelo(p.getVuelo().getId()).orElse(null)
                        : null;
                if (promo != null) {
                    promoReferencia = promo;
                    baseConPromo = baseConPromo.add(promo.calcularPrecioConDescuento(p.getVuelo().getPrecioVuelo()));
                } else {
                    baseConPromo = baseConPromo.add(orig);
                }
            }
            if (p.getAsiento() != null) {
                extras = extras.add(BigDecimal.valueOf(AsientoService.precioExtraEfectivo(p.getAsiento())));
            }
            if (p.getEquipajes() != null) {
                for (Equipaje eq : p.getEquipajes()) {
                    if (eq.getPrecio() != null) {
                        extras = extras.add(BigDecimal.valueOf(eq.getPrecio()));
                    }
                }
            }
            if (p.getAsistenciaAlViajero() != null && p.getAsistenciaAlViajero().getPrecio() != null) {
                extras = extras.add(BigDecimal.valueOf(p.getAsistenciaAlViajero().getPrecio()));
            }
        }

        BigDecimal imp = tasaImpuesto != null ? tasaImpuesto : new BigDecimal("0.21");
        BigDecimal serv = tasaServicio != null ? tasaServicio : new BigDecimal("0.05");

        BigDecimal totalSinDescuento = calcularTotal(baseOriginal, extras, imp, serv);
        BigDecimal totalConPromo = promoReferencia != null
                ? calcularTotal(baseConPromo, extras, imp, serv)
                : totalSinDescuento;

        User usuarioTitular = (reserva.getPersona() != null && reserva.getPersona().getId() != null && userRepository != null)
                ? userRepository.findByPersonaId(reserva.getPersona().getId()).orElse(null)
                : null;
        BigDecimal tasaPersonalEfectiva = (reserva.getPorcentajeDescuentoPersonal() != null
                && reserva.getPorcentajeDescuentoPersonal().signum() > 0)
                ? reserva.getPorcentajeDescuentoPersonal().divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP)
                : tasaDescuentoPersonal;
        boolean aplicaPersonal = PoliticaDescuentoPersonal.aplicaDescuento(usuarioTitular)
                || (reserva.getPorcentajeDescuentoPersonal() != null && reserva.getPorcentajeDescuentoPersonal().signum() > 0);
        User titularParaCalculo = aplicaPersonal && usuarioTitular == null
                ? User.builder().role(com.example.aereopuerto.auth.entity.Role.ROLE_EMPLEADO).build()
                : usuarioTitular;

        PoliticaDescuentoPersonal.ResultadoDescuentoReserva mejor =
                PoliticaDescuentoPersonal.resolverMejorDescuentoReserva(
                        totalSinDescuento, totalConPromo, promoReferencia, titularParaCalculo, tasaPersonalEfectiva);

        reserva.setPorcentajeDescuentoPersonal(mejor.porcentajeDescuentoPersonal());
        reserva.setMontoDescuentoPersonal(mejor.montoDescuentoPersonal());
        reserva.setPorcentajeDescuentoPromocional(mejor.porcentajeDescuentoPromocional());
        reserva.setMontoDescuentoPromocional(mejor.montoDescuentoPromocional());
        reserva.setDescripcionDescuentoPromocional(mejor.descripcionDescuentoPromocional());
        reserva.setValor(mejor.totalFinal());

        reservaRepository.save(reserva);
    }

    private static BigDecimal calcularTotal(BigDecimal base, BigDecimal extras, BigDecimal imp, BigDecimal serv) {
        BigDecimal impuestos = base.multiply(imp).setScale(0, RoundingMode.HALF_UP);
        BigDecimal subtotal = base.add(extras).add(impuestos);
        BigDecimal servicio = subtotal.multiply(serv).setScale(0, RoundingMode.HALF_UP);
        return subtotal.add(servicio);
    }

    @CacheEvict(value = "pasajes", key = "'todos'")
    public void invalidarListaDePasajes() {
    }
}

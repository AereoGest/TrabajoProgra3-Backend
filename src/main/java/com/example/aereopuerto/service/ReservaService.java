package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.PagoException;
import com.example.aereopuerto.Exceptions.PersonaInvalidaException;
import com.example.aereopuerto.Exceptions.ReservaInvalidaException;
import com.example.aereopuerto.Specifications.ReservaSpecification;
import com.example.aereopuerto.auth.dto.ReglasDatosPersonales;
import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.*;
import com.example.aereopuerto.model.*;
import com.example.aereopuerto.model.enums.ClasesVuelo;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.model.enums.MetodosDePago;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.Hibernate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.Year;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class ReservaService {

    // Motivos que se guardan en la reserva al cancelarla (el front los traduce)
    public static final String MOTIVO_CANCELADA_POR_CLIENTE = "Cancelada por el cliente";
    public static final String MOTIVO_CANCELADA_POR_AEROLINEA = "Cancelada por la aerolínea";

    @Autowired
    private final ReservaRepository reservaRepository;
    private final PersonaRepository personaRepository;
    private final PasajeRepository pasajeRepository;
    private final UserRepository userRepository;
    private final PoliticaDevolucionService politicaService;
    private final AsientoService asientoService;
    private final VueloRepository vueloRepository;
    private final AsientoRepository asientoRepository;
    private final EquipajeRepository equipajeRepository;
    private final AsistenciaRepository asistenciaRepository;
    private final MercadoPagoService mercadoPagoService;
    private final FacturaRepository facturaRepository;
    private final CarritoRepository carritoRepository;
    private final CarritoService carritoService;
    private final UsuarioAutenticadoService usuarioAutenticadoService;
    private final EmailService emailService;
    private final MillasService millasService;
    private final CapacidadCargaService capacidadCargaService;
    private final ApplicationEventPublisher eventPublisher;
    private final DescuentoVueloService descuentoVueloService;

    @Value("${tarifas.impuesto}")
    private BigDecimal tasaImpuesto;

    @Value("${tarifas.servicio}")
    private BigDecimal tasaServicio;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    @Transactional(readOnly = true)
    @Cacheable(value = "reservas", key = "#id")
    public Reserva obtenerReservaPorId(Integer id) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada. ID: " + id));
        enriquecerEmailPersona(reserva);
        inicializarRelaciones(reserva);
        return reserva;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "reservas", key = "'todos'")
    public List<Reserva> obtenerTodasLasReservas() {
        List<Reserva> reservas = reservaRepository.findAll();
        enriquecerEmailsEnLote(reservas);
        for (Reserva r : reservas) {
            inicializarRelaciones(r);
        }
        return reservas;
    }

    @Transactional(readOnly = true)
    @Cacheable(value = "reservas", key = "'persona_' + (#usuarioAutenticado != null && #usuarioAutenticado.persona != null ? #usuarioAutenticado.persona.id : 0)")
    public List<Reserva> obtenerMisReservas(User usuarioAutenticado) {
        if (usuarioAutenticado == null || usuarioAutenticado.getPersona() == null) {
            return List.of();
        }
        Persona persona = usuarioAutenticado.getPersona();
        List<Reserva> reservas = reservaRepository.findByPersona(persona);
        for (Reserva r : reservas) {
            inicializarRelaciones(r);
        }
        return reservas;
    }

    @Transactional
    @Caching(
            put = @CachePut(value = "reservas", key = "#result.id"),
            evict = {
                    @CacheEvict(value = "reservas", key = "'todos'"),
                    @CacheEvict(value = "reservas", key = "'persona_' + #request.personaId")
            })
    public Reserva crearReserva(ReservaRequest request) {
        if (request.getPersonaId() == null) {
            throw new PersonaInvalidaException("El id de la persona es obligatorio");
        }
        Persona persona = personaRepository.findById(request.getPersonaId())
                .orElseThrow(() -> new PersonaInvalidaException(
                        "Usuario no encontrado. ID: " + request.getPersonaId()));

        Optional<User> usuarioTitular = userRepository.findByPersonaId(persona.getId());
        usuarioTitular.ifPresent(u -> usuarioAutenticadoService.validarCuentaVerificada(u, "realizar una reserva"));

        Vuelo vuelo = vueloRepository.findByIdForUpdate(request.getVueloId())
                .or(() -> vueloRepository.findById(request.getVueloId()))
                .orElseThrow(() -> new ReservaInvalidaException(
                        "Vuelo no encontrado. ID: " + request.getVueloId()));
        if (vuelo.getEstado() == estadoVuelo.CANCELADO) {
            throw new ReservaInvalidaException("El vuelo " + vuelo.getId() + " está cancelado.");
        }
        if (vuelo.getEstado() != null && !VueloService.esEstadoComprable(vuelo.getEstado())) {
            throw new ReservaInvalidaException("El vuelo " + vuelo.getId() + " ya no admite reservas.");
        }
        if (vuelo.getFechaSalida() != null && vuelo.getHoraSalida() != null && VueloService.yaSalio(vuelo)) {
            throw new ReservaInvalidaException("El vuelo " + vuelo.getId() + " ya partió o su fecha de salida venció.");
        }
        long vendidos = pasajeRepository.countActivosByVueloId(vuelo.getId(), EstadoReserva.CANCELADA);
        if (vendidos + request.getCantidadPasajes() > vuelo.capacidadTotalEfectiva()) {
            throw new ReservaInvalidaException("Sin disponibilidad en el vuelo " + vuelo.getId());
        }
        validarPasajeros(request);

        Reserva reserva = Reserva.builder()
                .persona(persona)
                .codigoReserva(generarCodigoReserva())
                .estadoReserva(EstadoReserva.PROCESANDO)
                .fechaReserva(ZonaHoraria.ahora())
                .valor(BigDecimal.ZERO)
                .cantidadPasajes(0)
                .build();

        BigDecimal baseOriginal = BigDecimal.ZERO;
        BigDecimal baseConPromo = BigDecimal.ZERO;
        BigDecimal extras = BigDecimal.ZERO;
        double pesoTotalEquipaje = 0.0;
        DescuentoVuelo promoVigente = descuentoVueloService != null
                ? descuentoVueloService.obtenerVigentePorVuelo(vuelo.getId()).orElse(null)
                : null;
        BigDecimal precioOriginalUnitario = BigDecimal.valueOf(vuelo.getPrecioVuelo());
        BigDecimal precioPromoUnitario = promoVigente != null
                ? promoVigente.calcularPrecioConDescuento(vuelo.getPrecioVuelo())
                : precioOriginalUnitario;

        Set<Integer> asientosOcupadosEnVuelo = new HashSet<>(
                Optional.ofNullable(pasajeRepository.findAsientosOcupadosPorVuelo(vuelo.getId(), EstadoReserva.CANCELADA))
                        .orElse(List.of()));

        for (int i = 0; i < request.getPasajes().size(); i++) {
            PasajeRequest p = request.getPasajes().get(i);
            int nro = i + 1;
            baseOriginal = baseOriginal.add(precioOriginalUnitario);
            baseConPromo = baseConPromo.add(precioPromoUnitario);
            Asiento asiento = null;
            if (p.getAsientoId() != null) {
                asiento = asientoRepository.findById(p.getAsientoId())
                        .orElseThrow(() -> new ReservaInvalidaException(
                                "Pasajero " + nro + ": asiento no encontrado. ID: " + p.getAsientoId()));
                if (asiento.getAvion() == null || vuelo.getAvion() == null
                        || !Objects.equals(asiento.getAvion().getId(), vuelo.getAvion().getId())) {
                    throw new ReservaInvalidaException(
                            "Pasajero " + nro + ": el asiento " + asiento.getCodigo()
                                    + " no pertenece al avión de este vuelo");
                }
                if (asiento.getVuelo() != null && !Objects.equals(asiento.getVuelo().getId(), vuelo.getId())) {
                    throw new ReservaInvalidaException(
                            "Pasajero " + nro + ": el asiento " + asiento.getCodigo()
                                    + " no pertenece a este vuelo");
                }
                if (Boolean.TRUE.equals(asiento.getOcupado()) || asientosOcupadosEnVuelo.contains(asiento.getId())) {
                    throw new ReservaInvalidaException(
                            "Pasajero " + nro + ": el asiento " + asiento.getCodigo() + " ya está ocupado");
                }
                asiento.setOcupado(true);
                asientoRepository.save(asiento);
                asientosOcupadosEnVuelo.add(asiento.getId());
                extras = extras.add(BigDecimal.valueOf(AsientoService.precioExtraEfectivo(asiento)));
            }

            List<Integer> equipajeIds = p.getEquipajeIds() == null
                    ? List.of()
                    : p.getEquipajeIds().stream().distinct().toList();
            List<Equipaje> equipajes = new ArrayList<>(equipajeRepository.findAllById(equipajeIds));
            if (equipajes.size() != equipajeIds.size()) {
                throw new ReservaInvalidaException("Pasajero " + nro + ": alguno de los equipajes no existe");
            }
            for (Equipaje e : equipajes) {
                extras = extras.add(BigDecimal.valueOf(e.getPrecio() != null ? e.getPrecio() : 0));
            }
            pesoTotalEquipaje += CapacidadCargaService.calcularPesoTotal(equipajes);

            AsistenciaAlViajero asistencia = null;
            if (p.getAsistenciaId() != null) {
                asistencia = asistenciaRepository.findById(p.getAsistenciaId())
                        .orElseThrow(() -> new ReservaInvalidaException(
                                "Pasajero " + nro + ": asistencia no encontrada. ID: " + p.getAsistenciaId()));
                extras = extras.add(BigDecimal.valueOf(asistencia.getPrecio()));
            }

            ClasesVuelo claseEfectiva = asiento != null
                    ? AsientoService.categoriaEfectiva(asiento)
                    : ClasesVuelo.ECONOMICA;

            reserva.agregarPasaje(Pasaje.builder()
                    .codigoPasaje(UUID.randomUUID().toString().substring(0, 8).toUpperCase())
                    .clasesVuelo(claseEfectiva)
                    .vuelo(vuelo)
                    .asiento(asiento)
                    .equipajes(equipajes)
                    .asistenciaAlViajero(asistencia)
                    .nombre(p.getNombre())
                    .apellido(p.getApellido())
                    .tipoDocumento(p.getTipoDocumento())
                    .documento(p.getDocumento())
                    .fechaNacimiento(p.getFechaNacimiento())
                    .email(p.getEmail())
                    .build());
        }

        capacidadCargaService.validarCargaDisponible(vuelo, pesoTotalEquipaje, null);

        BigDecimal totalSinDescuento = calcularTotal(baseOriginal, extras);
        BigDecimal totalConPromocion = promoVigente != null ? calcularTotal(baseConPromo, extras) : totalSinDescuento;
        PoliticaDescuentoPersonal.ResultadoDescuentoReserva mejorDescuento =
                PoliticaDescuentoPersonal.resolverMejorDescuentoReserva(
                        totalSinDescuento,
                        totalConPromocion,
                        promoVigente,
                        usuarioTitular.orElse(null),
                        tasaDescuentoPersonal);

        reserva.setPorcentajeDescuentoPersonal(mejorDescuento.porcentajeDescuentoPersonal());
        reserva.setMontoDescuentoPersonal(mejorDescuento.montoDescuentoPersonal());
        reserva.setPorcentajeDescuentoPromocional(mejorDescuento.porcentajeDescuentoPromocional());
        reserva.setMontoDescuentoPromocional(mejorDescuento.montoDescuentoPromocional());
        reserva.setDescripcionDescuentoPromocional(mejorDescuento.descripcionDescuentoPromocional());
        reserva.setValor(mejorDescuento.totalFinal());
        Reserva guardada = reservaRepository.save(reserva);
        enriquecerEmailPersona(guardada);
        inicializarRelaciones(guardada);
        return guardada;
    }

    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public PagoResponse pagarReserva(Integer id, PagoRequest pago, User usuarioAutenticado) {
        Reserva reserva = reservaRepository.findByIdForUpdate(id)
                .or(() -> reservaRepository.findById(id))
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada. ID: " + id));

        if (!reserva.getPersona().getId().equals(usuarioAutenticado.getPersona().getId())) {
            throw new ReservaInvalidaException("La reserva no pertenece al usuario autenticado.");
        }
        if (reserva.getEstadoReserva() != EstadoReserva.PROCESANDO) {
            throw new ReservaInvalidaException(
                    "La reserva no está pendiente de pago. Estado: " + reserva.getEstadoReserva());
        }

        // Revalidación de disponibilidad bajo bloqueo pesimista antes de cobrar (evita comprar vuelos vencidos/cancelados)
        if (reserva.getPasajes() != null && !reserva.getPasajes().isEmpty()
                && reserva.getPasajes().get(0).getVuelo() != null
                && reserva.getPasajes().get(0).getVuelo().getId() != null) {
            Integer vueloId = reserva.getPasajes().get(0).getVuelo().getId();
            Vuelo vueloActual = vueloRepository.findByIdForUpdate(vueloId)
                    .or(() -> vueloRepository.findById(vueloId))
                    .orElse(reserva.getPasajes().get(0).getVuelo());
            boolean noComprable = (vueloActual.getEstado() != null && !VueloService.esEstadoComprable(vueloActual.getEstado()))
                    || (vueloActual.getFechaSalida() != null && vueloActual.getHoraSalida() != null && VueloService.yaSalio(vueloActual));
            if (noComprable) {
                liberarAsientosYCancelar(reserva);
                throw new ReservaInvalidaException(
                        "El vuelo ya no se encuentra disponible para completar el pago. Tu reserva pendiente fue liberada.");
            }
        }

        // Validación fiscal, identificación dinámica según país y correo/teléfono ANTES de cobrar
        if (!ReglasDatosPersonales.situacionFiscalValida(pago.getSituacionFiscal())) {
            throw new ReservaInvalidaException(
                    "La situación fiscal seleccionada no es válida.");
        }
        if (!ReglasDatosPersonales.emailValido(pago.getPayerEmail())) {
            throw new ReservaInvalidaException(ReglasDatosPersonales.MENSAJE_EMAIL);
        }
        pago.setPayerEmail(ReglasDatosPersonales.normalizarEmail(pago.getPayerEmail()));

        if (pago.getTelefono() != null && !pago.getTelefono().isBlank()
                && !ReglasDatosPersonales.telefonoValido(pago.getTelefono())) {
            throw new ReservaInvalidaException(ReglasDatosPersonales.MENSAJE_TELEFONO);
        }

        String pais = (pago.getPaisFacturacion() == null || pago.getPaisFacturacion().isBlank())
                ? "AR"
                : pago.getPaisFacturacion().trim().toUpperCase(Locale.ROOT);
        String idFiscalNormalizado;
        if ("AR".equals(pais) || "ARGENTINA".equals(pais)) {
            pais = "AR";
            if (!ReglasDatosPersonales.esCuitCuilValido(pago.getCuil())) {
                throw new ReservaInvalidaException(
                        "El CUIT/CUIL ingresado es inválido (verificá los 11 dígitos, el prefijo 20/23/24/27/30/33/34 y el dígito verificador).");
            }
            idFiscalNormalizado = ReglasDatosPersonales.normalizarCuitCuil(pago.getCuil());
        } else {
            pais = "EXTERIOR";
            if (!ReglasDatosPersonales.esIdFiscalExteriorValido(pago.getCuil())) {
                throw new ReservaInvalidaException(
                        "El pasaporte o ID fiscal del exterior debe tener entre 6 y 20 caracteres alfanuméricos.");
            }
            idFiscalNormalizado = pago.getCuil().trim().toUpperCase(Locale.ROOT);
        }

        if (pago.getPayerDocType() != null && pago.getPayerDocNumber() != null) {
            String docTitular = pago.getPayerDocNumber().trim();
            if ("DNI".equalsIgnoreCase(pago.getPayerDocType().trim())) {
                if (!docTitular.matches(ReglasDatosPersonales.DNI)) {
                    throw new ReservaInvalidaException("El DNI del titular de la tarjeta debe tener 7 u 8 dígitos válidos.");
                }
            } else if (!docTitular.toUpperCase(Locale.ROOT).matches("^[A-Z0-9]{5,20}$")) {
                throw new ReservaInvalidaException("El documento del titular de la tarjeta es inválido.");
            }
            pago.setPayerDocNumber(docTitular.toUpperCase(Locale.ROOT));
        }
        String cuil = idFiscalNormalizado;
        final String paisNormalizado = pais;

        // SCRUM-58: si usa millas, se descuentan del saldo y del total a cobrar (1 milla = $1)
        int millasACanjear = pago.getMillasACanjear() != null ? pago.getMillasACanjear() : 0;
        millasService.aplicarCanje(reserva, millasACanjear);
        BigDecimal montoACobrar = reserva.montoPagadoEnDinero();
        boolean pagaTodoConMillas = montoACobrar.signum() == 0;

        // Si las millas cubren todo, no se pasa por Mercado Pago
        Map<String, Object> pagoMp = pagaTodoConMillas
                ? Map.of("status", "approved", "status_detail", "pagado_con_millas")
                : mercadoPagoService.procesarPago(
                pago.getToken(),
                montoACobrar.doubleValue(),
                pago.getInstallments(),
                pago.getPaymentMethodId(),
                pago.getIssuerId(),
                pago.getPayerEmail(),
                pago.getPayerDocType(),
                pago.getPayerDocNumber(),
                "Reserva " + reserva.getCodigoReserva(),
                reserva.getCodigoReserva());

        String status = String.valueOf(pagoMp.get("status"));
        if ("error".equals(status)) {
            // no se sabe si se cobró: la reserva queda PROCESANDO y se puede reintentar
            throw new PagoException(String.valueOf(pagoMp.getOrDefault("error", "No se pudo procesar el pago")));
        }

        String detalle = pagoMp.get("status_detail") != null ? pagoMp.get("status_detail").toString() : null;
        reserva.setMercadoPagoId(pagoMp.get("id") instanceof Number n ? n.longValue() : null);

        switch (status) {
            case "approved" -> {
                reserva.setEstadoReserva(EstadoReserva.CONFIRMADO);
                millasService.acreditarCompra(reserva); // SCRUM-95: suma 1 milla cada $100 pagados
                reservaRepository.save(reserva);
                Factura factura = crearFactura(reserva, pago, cuil, paisNormalizado, montoACobrar, pagaTodoConMillas);
                try {
                    Integer personaId = reserva.getPersona().getId();
                    // Solo se quita el vuelo pagado: si había más vuelos en el carrito, siguen ahí para reservarse aparte.
                    if (reserva.getPasajes() != null && !reserva.getPasajes().isEmpty()
                            && reserva.getPasajes().get(0).getVuelo() != null) {
                        carritoService.removeItemsDeVuelo(personaId, reserva.getPasajes().get(0).getVuelo().getId());
                    }
                } catch (Exception e) {
                    log.warn("No se pudo vaciar el carrito para el usuario {}: {}", reserva.getPersona().getId(), e.getMessage());
                }
                String destinatario = (usuarioAutenticado != null && usuarioAutenticado.getEmail() != null)
                        ? usuarioAutenticado.getEmail()
                        : pago.getPayerEmail();
                String nombreTitular = reserva.getPersona() != null ? reserva.getPersona().getNombre() : "Pasajero";
                String descripcionVuelo = construirDescripcionVuelo(reserva);
                try {
                    if (destinatario != null && !destinatario.isBlank()) {
                        emailService.sendReservaConfirmadaEmail(destinatario, nombreTitular, reserva.getCodigoReserva(), descripcionVuelo, reserva.getValor());
                    }
                } catch (Exception e) {
                    log.error("Error al enviar email de confirmación de reserva {}: {}", reserva.getCodigoReserva(), e.getMessage());
                }
                if (destinatario != null && !destinatario.isBlank()) {
                    eventPublisher.publishEvent(construirEventoRecibo(
                            destinatario, nombreTitular, reserva, factura, descripcionVuelo, montoACobrar));
                }
            }
            case "rejected" -> {
                millasService.devolverCanje(reserva, "Pago rechazado"); // las millas usadas vuelven al saldo
                liberarAsientosYCancelar(reserva);
            }
            default -> reservaRepository.save(reserva); // in_process / pending: queda PROCESANDO
        }

        return new PagoResponse(status, detalle, reserva.getCodigoReserva(), reserva.getEstadoReserva());
    }

    private void liberarAsientosYCancelar(Reserva reserva) {
        for (Pasaje p : reserva.getPasajes()) {
            if (p.getAsiento() != null) {
                p.getAsiento().setOcupado(false);
                asientoRepository.save(p.getAsiento());
                p.setAsiento(null);
            }
        }
        reserva.setEstadoReserva(EstadoReserva.CANCELADA);
        reservaRepository.save(reserva);
    }

    // ---------- helpers de crearReserva ----------
    private BigDecimal calcularTotal(BigDecimal base, BigDecimal extras) {
        BigDecimal impuestos = base.multiply(tasaImpuesto).setScale(0, RoundingMode.HALF_UP);
        BigDecimal subtotal = base.add(extras).add(impuestos);
        BigDecimal servicio = subtotal.multiply(tasaServicio).setScale(0, RoundingMode.HALF_UP);
        return subtotal.add(servicio);
    }

    private void validarPasajeros(ReservaRequest request) {
        List<PasajeRequest> pasajes = request.getPasajes();

        if (pasajes.size() != request.getCantidadPasajes()) {
            throw new ReservaInvalidaException(
                    "Se compraron " + request.getCantidadPasajes() + " pasajes pero se cargaron los datos de "
                            + pasajes.size() + ". Completá los datos de cada pasajero.");
        }

        Set<String> documentos = new HashSet<>();
        Set<Integer> asientos = new HashSet<>();

        for (int i = 0; i < pasajes.size(); i++) {
            PasajeRequest p = pasajes.get(i);
            int nro = i + 1;

            normalizar(p);

            if (!ReglasDatosPersonales.nombreValido(p.getNombre())) {
                throw new ReservaInvalidaException("Pasajero " + nro + " (nombre): " + ReglasDatosPersonales.MENSAJE_NOMBRE);
            }
            if (!ReglasDatosPersonales.nombreValido(p.getApellido())) {
                throw new ReservaInvalidaException("Pasajero " + nro + " (apellido): " + ReglasDatosPersonales.MENSAJE_NOMBRE);
            }

            if (!ReglasDatosPersonales.documentoValido(p.getTipoDocumento(), p.getDocumento())) {
                String detalle = p.getTipoDocumento() == Identificador.DNI
                        ? "el DNI debe tener 7 u 8 dígitos válidos (sin espacios, letras ni todos ceros)"
                        : "el pasaporte debe tener entre 6 y 9 caracteres alfanuméricos sin espacios ni guiones";
                throw new ReservaInvalidaException("Pasajero " + nro + ": " + detalle);
            }

            if (p.getEmail() != null && !ReglasDatosPersonales.emailValido(p.getEmail())) {
                throw new ReservaInvalidaException("Pasajero " + nro + ": " + ReglasDatosPersonales.MENSAJE_EMAIL);
            }

            if (!documentos.add(p.getTipoDocumento() + "-" + p.getDocumento())) {
                throw new ReservaInvalidaException(
                        "Pasajero " + nro + ": el documento " + p.getDocumento() + " está repetido en la reserva");
            }

            if (p.getFechaNacimiento() != null) {
                if (p.getFechaNacimiento().isBefore(LocalDate.of(1900, 1, 1))) {
                    throw new ReservaInvalidaException(
                            "Pasajero " + nro + ": la fecha de nacimiento no puede ser anterior al 01/01/1900");
                }
                if (!p.getFechaNacimiento().isBefore(ZonaHoraria.hoy())) {
                    throw new ReservaInvalidaException(
                            "Pasajero " + nro + ": la fecha de nacimiento debe ser anterior a hoy");
                }
            }

            if (p.getAsientoId() != null && !asientos.add(p.getAsientoId())) {
                throw new ReservaInvalidaException(
                        "Pasajero " + nro + ": el asiento está asignado a más de un pasajero");
            }
        }
    }

    private void normalizar(PasajeRequest p) {
        if (p.getDocumento() == null || p.getDocumento().isBlank() || p.getTipoDocumento() == null) {
            throw new ReservaInvalidaException("El tipo y número de documento son obligatorios");
        }
        p.setNombre(p.getNombre() != null ? p.getNombre().trim() : "");
        p.setApellido(p.getApellido() != null ? p.getApellido().trim() : "");
        p.setDocumento(ReglasDatosPersonales.normalizarDocumentoEstricto(p.getTipoDocumento(), p.getDocumento()));
        p.setEmail(p.getEmail() == null || p.getEmail().isBlank()
                ? null
                : ReglasDatosPersonales.normalizarEmail(p.getEmail()));
    }

    private static final String ALFABETO_CODIGO = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private String generarCodigoReserva() {
        String codigo;
        do {
            StringBuilder sufijo = new StringBuilder();
            for (int i = 0; i < 4; i++) {
                sufijo.append(ALFABETO_CODIGO.charAt(RANDOM.nextInt(ALFABETO_CODIGO.length())));
            }
            codigo = "AC-" + Year.now().getValue() + "-" + sufijo;
        } while (reservaRepository.existsByCodigoReserva(codigo));
        return codigo;
    }

    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public Reserva actualizarReserva(Integer id, ReservaDTO reservaDTO) {
        if (reservaDTO == null) {
            throw new ReservaInvalidaException("Los datos de la reserva son obligatorios");
        }

        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException(
                        "Reserva no encontrada. ID: " + id));

        if (reservaDTO.getClienteId() == null) {
            throw new PersonaInvalidaException("El titular de la reserva es obligatorio");
        }
        Persona persona = personaRepository.findById(reservaDTO.getClienteId())
                .orElseThrow(() -> new PersonaInvalidaException(
                        "Usuario no encontrado. ID: " + reservaDTO.getClienteId()));

        if (reservaDTO.getValor() == null || reservaDTO.getValor() < 0) {
            throw new ReservaInvalidaException("El valor de la reserva debe ser mayor o igual a cero");
        }
        if (reservaDTO.getEstadoReserva() == null) {
            throw new ReservaInvalidaException("El estado de la reserva es obligatorio");
        }

        if (reserva.getEstadoReserva() == EstadoReserva.CANCELADA
                && reservaDTO.getEstadoReserva() != EstadoReserva.CANCELADA) {
            throw new ReservaInvalidaException(
                    "No se puede reactivar una reserva que ya fue cancelada");
        }

        reserva.setPersona(persona);
        reserva.setValor(BigDecimal.valueOf(reservaDTO.getValor()));

        if (reservaDTO.getFechaReserva() != null) {
            reserva.setFechaReserva(reservaDTO.getFechaReserva());
        }

        if (reservaDTO.getEstadoReserva() == EstadoReserva.CANCELADA
                && reserva.getEstadoReserva() != EstadoReserva.CANCELADA) {
            registrarReembolso(reserva, MOTIVO_CANCELADA_POR_AEROLINEA, true);
            millasService.revertirPorCancelacion(reserva); // SCRUM-96
            liberarAsientosYCancelar(reserva);
        } else {
            reserva.setEstadoReserva(reservaDTO.getEstadoReserva());
            if (reserva.getPasajes() != null && !reserva.getPasajes().isEmpty()) {
                reserva.setCantidadPasajes(reserva.getPasajes().size());
            } else if (reservaDTO.getCantidadPasajes() != null && reservaDTO.getCantidadPasajes() >= 0) {
                reserva.setCantidadPasajes(reservaDTO.getCantidadPasajes());
            }
        }

        Reserva guardada = reservaRepository.save(reserva);
        enriquecerEmailPersona(guardada);
        inicializarRelaciones(guardada);
        return guardada;
    }

    private void enriquecerEmailPersona(Reserva r) {
        if (r != null && r.getPersona() != null && r.getPersona().getId() != null) {
            userRepository.findByPersonaId(r.getPersona().getId())
                    .ifPresent(u -> r.getPersona().setEmail(u.getEmail()));
        }
    }

    private void enriquecerEmailsEnLote(List<Reserva> reservas) {
        if (reservas == null || reservas.isEmpty()) return;
        Set<Integer> personaIds = new HashSet<>();
        for (Reserva r : reservas) {
            if (r != null && r.getPersona() != null && r.getPersona().getId() != null) {
                personaIds.add(r.getPersona().getId());
            }
        }
        if (personaIds.isEmpty()) return;
        Map<Integer, String> emailPorPersona = new HashMap<>();
        List<User> usuarios = userRepository.findByPersonaIdIn(personaIds);
        if (usuarios != null) {
            for (User u : usuarios) {
                if (u != null && u.getPersona() != null && u.getPersona().getId() != null) {
                    emailPorPersona.put(u.getPersona().getId(), u.getEmail());
                }
            }
        }
        for (Reserva r : reservas) {
            if (r != null && r.getPersona() != null && r.getPersona().getId() != null) {
                String email = emailPorPersona.get(r.getPersona().getId());
                if (email != null) {
                    r.getPersona().setEmail(email);
                }
            }
        }
    }

    private void inicializarRelaciones(Reserva r) {
        if (r == null) return;
        Hibernate.initialize(r.getPersona());
        Hibernate.initialize(r.getPasajes());
        if (r.getPasajes() != null) {
            for (Pasaje p : r.getPasajes()) {
                if (p == null) continue;
                Hibernate.initialize(p.getEquipajes());
                Hibernate.initialize(p.getVuelo());
                Hibernate.initialize(p.getAsiento());
                Hibernate.initialize(p.getAsistenciaAlViajero());
            }
        }
    }

    /** Cancelación hecha por un admin desde el panel (DELETE /api/reservas/{id}): devuelve el 100%. */
    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public void cancelarReserva(Integer id) {
        cancelarReserva(id, MOTIVO_CANCELADA_POR_AEROLINEA, true);
    }

    /**
     * Cancela la reserva, libera sus asientos y guarda el reembolso y el motivo.
     * devolverTotal = true -> 100% de lo pagado (admin); false -> según la política de días.
     */
    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public void cancelarReserva(Integer id, String motivo, boolean devolverTotal) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada"));

        if (reserva.getEstadoReserva() == EstadoReserva.CANCELADA) {
            throw new ReservaInvalidaException("La reserva ya se encuentra cancelada");
        }

        registrarReembolso(reserva, motivo, devolverTotal);
        millasService.revertirPorCancelacion(reserva); // SCRUM-96: resta las ganadas y devuelve las canjeadas
        liberarAsientosYCancelar(reserva);
    }

    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public void cancelarReservaPorUsuario(Integer id, User usuarioAutenticado) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada"));
        boolean esAdmin = usuarioAutenticado.getRole() == Role.ROLE_ADMIN;
        boolean esPropia = reserva.getPersona().getId().equals(usuarioAutenticado.getPersona().getId());

        if (!esAdmin && !esPropia) {
            throw new ReservaInvalidaException("La reserva no pertenece al usuario autenticado.");
        }
        if (vueloYaSalio(reserva)) {
            throw new ReservaInvalidaException("No se puede cancelar una reserva de un vuelo que ya salió.");
        }

        if (esAdmin && !esPropia) {
            // Admin cancelando una reserva de tercero: cancela la aerolínea y se devuelve el 100%
            cancelarReserva(id, MOTIVO_CANCELADA_POR_AEROLINEA, true);
        } else if (esAdmin) {
            cancelarReserva(id, MOTIVO_CANCELADA_POR_AEROLINEA, true);
        } else {
            // Usuario o empleado cancelando su propia reserva: política de días
            cancelarReserva(id, MOTIVO_CANCELADA_POR_CLIENTE, false);
        }
    }

    /** true si el vuelo de la reserva ya salió (fecha y hora de salida anteriores a ahora). */
    private boolean vueloYaSalio(Reserva reserva) {
        if (reserva.getPasajes() == null) return false;
        return reserva.getPasajes().stream()
                .map(Pasaje::getVuelo)
                .filter(Objects::nonNull)
                .filter(v -> v.getFechaSalida() != null)
                .anyMatch(v -> LocalDateTime.of(
                        v.getFechaSalida(),
                        v.getHoraSalida() != null ? v.getHoraSalida() : LocalTime.MIDNIGHT
                ).isBefore(ZonaHoraria.ahora()));
    }

    /** Cuánto se devolvería si se cancela ahora (no modifica nada). Admin: 100%; resto: política de días. */
    @Transactional
    public ReembolsoDTO simularReembolso(Integer id, User usuarioAutenticado) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada"));
        boolean esAdmin = usuarioAutenticado.getRole() == Role.ROLE_ADMIN;
        if (!esAdmin && !reserva.getPersona().getId().equals(usuarioAutenticado.getPersona().getId())) {
            throw new ReservaInvalidaException("La reserva no pertenece al usuario autenticado.");
        }
        return esAdmin ? politicaService.simularTotal(reserva) : politicaService.simular(reserva);
    }

    /** Libera asientos bloqueados por reservas PROCESANDO abandonadas por más de 30 minutos. */
    @Scheduled(fixedDelay = 300_000)
    @Transactional
    @CacheEvict(value = "reservas", allEntries = true)
    public void expirarReservasProcesandoAbandonadas() {
        LocalDateTime limite = ZonaHoraria.ahora().minusMinutes(30);
        List<Reserva> expiradas = reservaRepository.findByEstadoReservaAndFechaReservaBefore(
                EstadoReserva.PROCESANDO, limite);
        for (Reserva r : expiradas) {
            r.setMotivoCancelacion("Reserva expirada por falta de pago");
            r.setMontoReembolso(BigDecimal.ZERO);
            liberarAsientosYCancelar(r);
        }
    }

    /** Calcula el reembolso y lo deja registrado en la reserva junto al motivo. */
    private void registrarReembolso(Reserva reserva, String motivo, boolean devolverTotal) {
        BigDecimal reembolso = devolverTotal ? totalPagado(reserva) : politicaService.calcular(reserva);
        reserva.setMontoReembolso(reembolso != null ? reembolso : BigDecimal.ZERO);
        reserva.setMotivoCancelacion(motivo);
    }

    /** Todo lo que pagó el cliente en dinero (0 si la reserva no estaba pagada). Las millas vuelven aparte. */
    private static BigDecimal totalPagado(Reserva reserva) {
        boolean pagada = reserva.getEstadoReserva() == EstadoReserva.CONFIRMADO
                || reserva.getEstadoReserva() == EstadoReserva.ACTIVO;
        return pagada ? reserva.montoPagadoEnDinero() : BigDecimal.ZERO;
    }

    /** La factura registra lo que se cobró en dinero (sin la parte que se pagó con millas). */
    private Factura crearFactura(Reserva reserva, PagoRequest pago, String cuil, String paisFacturacion, BigDecimal montoCobrado, boolean pagadoConMillas) {
        String situacion = pago.getSituacionFiscal().trim();
        Factura factura = Factura.builder()
                .reserva(reserva)
                .CUIL(cuil)
                .situacionFiscal(situacion)
                .tipoComprobante(ReglasDatosPersonales.tipoComprobantePara(situacion))
                .paisFacturacion(paisFacturacion)
                .telefonoFacturacion(pago.getTelefono() != null && !pago.getTelefono().isBlank() ? pago.getTelefono().trim() : null)
                .metodoDePago(pagadoConMillas ? MetodosDePago.MILLAS : mapPaymentMethod(pago.getPaymentMethodId()))
                .fechaEmision(ZonaHoraria.ahora())
                .cuotas(pagadoConMillas ? 1 : pago.getInstallments())
                .totalPagado(montoCobrado.doubleValue())
                .build();
        Factura guardada = facturaRepository.save(factura);
        return guardada != null ? guardada : factura;
    }

    private static String construirDescripcionVuelo(Reserva reserva) {
        if (reserva.getPasajes() == null || reserva.getPasajes().isEmpty() || reserva.getPasajes().get(0).getVuelo() == null) {
            return "";
        }
        Vuelo v = reserva.getPasajes().get(0).getVuelo();
        String orig = v.getAeropuertoOrigen() != null ? v.getAeropuertoOrigen().getCiudad() : "";
        String dest = v.getAeropuertoDestino() != null ? v.getAeropuertoDestino().getCiudad() : "";
        return orig + " → " + dest + (v.getFechaSalida() != null ? " (" + v.getFechaSalida() + ")" : "");
    }

    private static ReciboPagoEvent construirEventoRecibo(
            String destinatario,
            String nombreTitular,
            Reserva reserva,
            Factura factura,
            String descripcionVuelo,
            BigDecimal montoCobrado) {
        List<String> pasajeros = reserva.getPasajes() == null ? List.of() : reserva.getPasajes().stream()
                .map(p -> {
                    StringBuilder sb = new StringBuilder();
                    if (p.getNombre() != null) sb.append(p.getNombre()).append(" ");
                    if (p.getApellido() != null) sb.append(p.getApellido());
                    if (p.getClasesVuelo() != null) sb.append(" (").append(p.getClasesVuelo().name()).append(")");
                    if (p.getAsiento() != null && p.getAsiento().getCodigo() != null) {
                        sb.append(" · Asiento ").append(p.getAsiento().getCodigo());
                    }
                    return sb.toString().trim();
                })
                .filter(s -> !s.isBlank())
                .toList();

        return new ReciboPagoEvent(
                destinatario,
                nombreTitular,
                reserva.getCodigoReserva(),
                factura.getId(),
                factura.getFechaEmision(),
                factura.getCUIL(),
                factura.getSituacionFiscal(),
                factura.getMetodoDePago(),
                factura.getCuotas(),
                reserva.getMercadoPagoId(),
                descripcionVuelo,
                pasajeros,
                reserva.getValor(),
                reserva.getPorcentajeDescuentoPersonal(),
                reserva.getMontoDescuentoPersonal(),
                reserva.getMillasCanjeadas(),
                montoCobrado,
                reserva.getMillasGanadas());
    }

    private static final Map<String, MetodosDePago> METODOS_DE_PAGO = Map.of(
            "visa", MetodosDePago.TARJETA_CREDITO,
            "master", MetodosDePago.TARJETA_CREDITO,
            "amex", MetodosDePago.TARJETA_CREDITO,
            "naranja", MetodosDePago.TARJETA_CREDITO,
            "cabal", MetodosDePago.TARJETA_CREDITO,
            "debmaster", MetodosDePago.TARJETA_DEBITO,
            "debvisa", MetodosDePago.TARJETA_DEBITO,
            "debcabal", MetodosDePago.TARJETA_DEBITO,
            "maestro", MetodosDePago.TARJETA_DEBITO);

    private MetodosDePago mapPaymentMethod(String paymentMethodId) {
        if (paymentMethodId == null) return MetodosDePago.MERCADOPAGO;
        return METODOS_DE_PAGO.getOrDefault(paymentMethodId.toLowerCase(), MetodosDePago.MERCADOPAGO);
    }
    @Transactional
    @Caching(evict = {
            @CacheEvict(value = "reservas", key = "#id"),
            @CacheEvict(value = "reservas", key = "'todos'"),
            @CacheEvict(value = "reservas", allEntries = true)
    })
    public void eliminarReserva(Integer id) {
        cancelarReserva(id);
    }

    @Transactional(readOnly = true)
    public List<Reserva> buscarTodasReservasConFiltros(
            String email,
            EstadoReserva estado,
            LocalDateTime fechaDesde,
            LocalDateTime fechaHasta,
            Double valorMinimo,
            Double valorMaximo,
            Integer cantidadPasajes) {

        Integer personaId = null;
        if (email != null && !email.trim().isEmpty()) {
            personaId = usuarioAutenticadoService.getPersonaPorEmail(email).getId();
        }

        return buscarReservasConFiltros(personaId, estado, fechaDesde, fechaHasta,
                valorMinimo, valorMaximo, cantidadPasajes);
    }

    @Transactional(readOnly = true)
    public List<Reserva> buscarMisReservasConFiltros(
            Persona persona,
            EstadoReserva estado,
            LocalDateTime fechaDesde,
            LocalDateTime fechaHasta,
            Double valorMinimo,
            Double valorMaximo,
            Integer cantidadPasajes) {

        return buscarReservasConFiltros(persona.getId(), estado, fechaDesde, fechaHasta,
                valorMinimo, valorMaximo, cantidadPasajes);
    }

    private List<Reserva> buscarReservasConFiltros(
            Integer personaId,
            EstadoReserva estado,
            LocalDateTime fechaDesde,
            LocalDateTime fechaHasta,
            Double valorMinimo,
            Double valorMaximo,
            Integer cantidadPasajes) {

        Specification<Reserva> spec = Specification
                .where(ReservaSpecification.porPersonaId(personaId))
                .and(ReservaSpecification.porEstado(estado))
                .and(ReservaSpecification.porFechaDesde(fechaDesde))
                .and(ReservaSpecification.porFechaHasta(fechaHasta))
                .and(ReservaSpecification.porValorMinimo(valorMinimo))
                .and(ReservaSpecification.porValorMaximo(valorMaximo))
                .and(ReservaSpecification.porCantidadPasajes(cantidadPasajes));

        List<Reserva> reservas = reservaRepository.findAll(spec);
        enriquecerEmailsEnLote(reservas);
        for (Reserva r : reservas) {
            inicializarRelaciones(r);
        }
        return reservas;
    }

    @CacheEvict(value = "reservas", key = "'persona_' + #personaId")
    public void invalidarCachePersona(Integer personaId) {
    }

    @CacheEvict(value = "reservas", allEntries = true)
    public void hacerCheckin(Integer id) {
        Reserva reserva = reservaRepository.findById(id)
                .orElseThrow(() -> new ReservaInvalidaException("Reserva no encontrada"));
        if (reserva.getEstadoReserva() == EstadoReserva.CANCELADA) {
            throw new IllegalArgumentException("No se puede hacer check-in de una reserva cancelada");
        }
        List<Pasaje> pasajes = pasajeRepository.findByReservaId(reserva.getId());
        for (Pasaje p : pasajes) {
            if (p.getAsiento() == null && p.getVuelo() != null && p.getVuelo().getAvion() != null) {
                Asiento asiento = asientoService.asignarAleatorioParaVuelo(p.getVuelo(), p.getClasesVuelo());
                p.setAsiento(asiento);
                pasajeRepository.save(p);
            }
        }
        reserva.setEstadoReserva(EstadoReserva.ACTIVO);
        reservaRepository.save(reserva);
    }
}
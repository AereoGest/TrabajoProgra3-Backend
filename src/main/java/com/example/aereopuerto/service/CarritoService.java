package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.CarritoInvalidoException;
import com.example.aereopuerto.Exceptions.PersonaInvalidaException;
import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.CarritoDTO;
import com.example.aereopuerto.dto.CarritoItemDTO;
import com.example.aereopuerto.dto.VueloAlternativoDTO;
import com.example.aereopuerto.model.Carrito;
import com.example.aereopuerto.model.CarritoItem;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.PoliticaDescuentoPersonal;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.ClasesVuelo;
import com.example.aereopuerto.repository.CarritoItemRepository;
import com.example.aereopuerto.repository.CarritoRepository;
import com.example.aereopuerto.repository.PersonaRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CarritoService {

    private static final int MAX_PASAJES_POR_ITEM = 9;

    private final CarritoRepository carritoRepository;
    private final CarritoItemRepository carritoItemRepository;
    private final PersonaRepository personaRepository;
    private final VueloRepository vueloRepository;
    private final AsientoService asientoService;
    private final UsuarioAutenticadoService usuarioAutenticadoService;
    private final VueloService vueloService;
    private final DescuentoVueloService descuentoVueloService;
    private final UserRepository userRepository;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    @Transactional
    public CarritoDTO getCarritoByPersonaId(Integer personaId) {
        Carrito carrito = createOrFindCarrito(personaId);
        User usuario = obtenerUsuarioPorPersona(personaId);
        return limpiarYMapearCarrito(carrito, usuario);
    }

    @Transactional
    public CarritoItemDTO addItem(Integer personaId, Integer vueloId, Integer cantidad, ClasesVuelo clase) {
        if (vueloId == null) {
            throw new VueloInvalidoException("El vuelo es obligatorio.");
        }
        if (cantidad == null || cantidad <= 0) {
            throw new CarritoInvalidoException("La cantidad de pasajes debe ser un número entero mayor a 0.");
        }
        if (cantidad > MAX_PASAJES_POR_ITEM) {
            throw new CarritoInvalidoException("Podés agregar hasta " + MAX_PASAJES_POR_ITEM + " pasajes por vuelo.");
        }

        Carrito carrito = createOrFindCarrito(personaId);
        Vuelo vuelo = vueloRepository.findById(vueloId)
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado con id: " + vueloId));

        validarVueloDisponibleParaCarrito(vuelo);

        // Pasajes de este vuelo que ya están en el carrito (en cualquier clase) + los nuevos
        int yaEnCarrito = carrito.getItems().stream()
                .filter(i -> i.getVuelo() != null && i.getVuelo().getId().equals(vueloId))
                .mapToInt(CarritoItem::getCantidad)
                .sum();
        if (yaEnCarrito + cantidad > MAX_PASAJES_POR_ITEM) {
            throw new CarritoInvalidoException("Podés llevar hasta " + MAX_PASAJES_POR_ITEM + " pasajes por vuelo en el carrito.");
        }
        validarAsientosDisponibles(vueloId, yaEnCarrito + cantidad);

        User usuario = obtenerUsuarioPorPersona(personaId);
        var existing = carrito.getItems().stream()
                .filter(i -> i.getVuelo() != null && i.getVuelo().getId().equals(vueloId) && i.getClaseVuelo() == clase)
                .findFirst();

        if (existing.isPresent()) {
            CarritoItem item = existing.get();
            item.setCantidad(item.getCantidad() + cantidad);
            return mapItemToDTO(carritoItemRepository.save(item), usuario);
        }

        CarritoItem item = CarritoItem.builder()
                .carrito(carrito)
                .vuelo(vuelo)
                .cantidad(cantidad)
                .claseVuelo(clase != null ? clase : ClasesVuelo.ECONOMICA)
                .build();

        return mapItemToDTO(carritoItemRepository.save(item), usuario);
    }

    @Transactional
    public CarritoItemDTO updateItemQuantity(Integer personaId, Integer itemId, Integer cantidad) {
        if (cantidad == null || cantidad <= 0) {
            throw new CarritoInvalidoException("La cantidad de pasajes debe ser un número entero mayor a 0.");
        }
        if (cantidad > MAX_PASAJES_POR_ITEM) {
            throw new CarritoInvalidoException("Podés llevar hasta " + MAX_PASAJES_POR_ITEM + " pasajes por vuelo.");
        }
        Carrito carrito = createOrFindCarrito(personaId);
        CarritoItem item = carritoItemRepository.findById(itemId)
                .orElseThrow(() -> new CarritoInvalidoException("Item del carrito no encontrado con id: " + itemId));
        if (!item.getCarrito().getPersona().getId().equals(personaId)) {
            throw new CarritoInvalidoException("El item no pertenece al usuario autenticado.");
        }

        Vuelo vuelo = item.getVuelo();
        if (vuelo == null) {
            throw new VueloInvalidoException("El vuelo asociado ya no existe.");
        }
        validarVueloDisponibleParaCarrito(vuelo);

        Integer vueloId = vuelo.getId();
        if (cantidad > item.getCantidad()) {
            int otrosItemsDelVuelo = carrito.getItems().stream()
                    .filter(i -> i.getVuelo() != null && i.getVuelo().getId().equals(vueloId) && !i.getId().equals(itemId))
                    .mapToInt(CarritoItem::getCantidad)
                    .sum();
            if (otrosItemsDelVuelo + cantidad > MAX_PASAJES_POR_ITEM) {
                throw new CarritoInvalidoException("Podés llevar hasta " + MAX_PASAJES_POR_ITEM + " pasajes por vuelo.");
            }
            validarAsientosDisponibles(vueloId, otrosItemsDelVuelo + cantidad);
        } else if (asientoService.contarAsientosLibres(vueloId) <= 0) {
            throw new CarritoInvalidoException("No quedan asientos disponibles en este vuelo.");
        }

        item.setCantidad(cantidad);
        return mapItemToDTO(carritoItemRepository.save(item), obtenerUsuarioPorPersona(personaId));
    }

    @Transactional
    public void removeItem(Integer personaId, Integer itemId) {
        Carrito carrito = createOrFindCarrito(personaId);

        CarritoItem item = carritoItemRepository.findById(itemId)
                .orElseThrow(() -> new CarritoInvalidoException("Item del carrito no encontrado con id: " + itemId));

        if (!carrito.getId().equals(item.getCarrito().getId())) {
            throw new CarritoInvalidoException("El item " + item.getId() + " no se encuentra en el carrito.");
        } else if (!item.getCarrito().getPersona().getId().equals(personaId)) {
            throw new CarritoInvalidoException("El item no pertenece al usuario autenticado.");
        } else {
            carritoItemRepository.delete(item);
        }
    }

    @Transactional
    public void clearCarrito(Integer personaId, Integer carritoId) {
        Carrito carrito = carritoRepository.findById(carritoId)
                .orElseThrow(() -> new CarritoInvalidoException("Carrito no encontrado con id: " + carritoId));
        if (!carrito.getPersona().getId().equals(personaId)) {
            throw new CarritoInvalidoException("El carrito no pertenece al usuario autenticado.");
        }
        carrito.getItems().clear();
        carritoRepository.save(carrito);
    }

    /** Quita del carrito solo los items del vuelo indicado (los demás vuelos quedan para reservarlos aparte). */
    @Transactional
    public void removeItemsDeVuelo(Integer personaId, Integer vueloId) {
        carritoRepository.findByPersonaId(personaId).ifPresent(carrito -> {
            carrito.getItems().removeIf(i -> i.getVuelo() != null && i.getVuelo().getId().equals(vueloId));
            carritoRepository.save(carrito);
        });
    }

    private Carrito createOrFindCarrito(Integer personaId) {
        return carritoRepository.findByPersonaId(personaId).orElseGet(() -> {
            Persona persona = personaRepository.findById(personaId)
                    .orElseThrow(() -> new PersonaInvalidaException("Persona no encontrado con id: " + personaId));
            Carrito newCarrito = Carrito.builder().persona(persona).build();
            return carritoRepository.save(newCarrito);
        });
    }

    @Transactional
    public CarritoDTO getCarritoPorToken(String email) {
        User user = usuarioAutenticadoService.getUsuarioPorEmail(email);
        Persona persona = usuarioAutenticadoService.getPersona(user);
        Carrito carrito = createOrFindCarrito(persona.getId());
        return limpiarYMapearCarrito(carrito, user);
    }

    @Transactional
    public CarritoItemDTO addItemPorToken(String email, Integer vueloId, Integer cantidad, ClasesVuelo clase) {
        User user = usuarioAutenticadoService.getUsuarioPorEmail(email);
        usuarioAutenticadoService.validarCuentaVerificada(user, "reservar vuelos");
        return addItem(usuarioAutenticadoService.getPersona(user).getId(), vueloId, cantidad, clase);
    }

    @Transactional
    public CarritoItemDTO updateItemQuantityPorToken(String email, Integer itemId, Integer cantidad) {
        return updateItemQuantity(obtenerPersonaPorEmail(email).getId(), itemId, cantidad);
    }

    @Transactional
    public void removeItemPorToken(String email, Integer itemId) {
        removeItem(obtenerPersonaPorEmail(email).getId(), itemId);
    }

    @Transactional
    public void clearCarritoPorToken(String email, Integer carritoId) {
        clearCarrito(obtenerPersonaPorEmail(email).getId(), carritoId);
    }

    private Persona obtenerPersonaPorEmail(String email) {
        return usuarioAutenticadoService.getPersonaPorEmail(email);
    }

    private User obtenerUsuarioPorPersona(Integer personaId) {
        if (personaId == null || userRepository == null) return null;
        return userRepository.findByPersonaId(personaId).orElse(null);
    }

    private void validarVueloDisponibleParaCarrito(Vuelo vuelo) {
        if (vueloService != null) {
            vueloService.validarVueloNoVencidoNiCancelado(vuelo);
        } else {
            if (vuelo.getEstado() == com.example.aereopuerto.model.enums.estadoVuelo.CANCELADO) {
                throw new VueloInvalidoException("No se puede agregar un vuelo cancelado al carrito.");
            }
            if (VueloService.yaSalio(vuelo) || !VueloService.esEstadoComprable(vuelo.getEstado())) {
                throw new VueloInvalidoException("El vuelo ya no se encuentra disponible para la compra.");
            }
        }
    }

    private CarritoDTO limpiarYMapearCarrito(Carrito carrito, User usuario) {
        CarritoDTO dto = new CarritoDTO();
        dto.setId(carrito.getId());
        dto.setPersonaId(carrito.getPersona().getId());

        List<CarritoItemDTO> itemsValidos = new ArrayList<>();
        List<CarritoDTO.ItemRemovido> removidos = new ArrayList<>();
        boolean huboCambios = false;

        List<CarritoItem> items = carrito.getItems() != null ? carrito.getItems() : new ArrayList<>();
        Iterator<CarritoItem> it = items.iterator();
        while (it.hasNext()) {
            CarritoItem item = it.next();
            Vuelo vuelo = item.getVuelo();
            String motivo = evaluarMotivoNoDisponible(vuelo);
            if (motivo != null) {
                Integer vId = vuelo != null ? vuelo.getId() : null;
                String ruta = NotificadorReprogramacionVuelo.describirRuta(vuelo);
                List<VueloAlternativoDTO> alternativas = construirAlternativas(vId, usuario);
                removidos.add(CarritoDTO.ItemRemovido.builder()
                        .vueloId(vId)
                        .ruta(ruta)
                        .motivo(motivo)
                        .alternativas(alternativas)
                        .build());
                it.remove();
                if (item.getId() != null) {
                    carritoItemRepository.delete(item);
                }
                huboCambios = true;
                continue;
            }
            itemsValidos.add(mapItemToDTO(item, usuario));
        }

        if (huboCambios) {
            carritoRepository.save(carrito);
        }

        dto.setItems(itemsValidos);
        dto.setItemsRemovidos(removidos);
        return dto;
    }

    private String evaluarMotivoNoDisponible(Vuelo vuelo) {
        if (vuelo == null) return "NO_DISPONIBLE";
        if (vueloService != null) {
            return vueloService.motivoNoDisponible(vuelo);
        }
        if (vuelo.getEstado() == com.example.aereopuerto.model.enums.estadoVuelo.CANCELADO) return "CANCELADO";
        if (VueloService.yaSalio(vuelo)) return "EXPIRADO";
        if (!VueloService.esEstadoComprable(vuelo.getEstado())) return "NO_DISPONIBLE";
        if (vuelo.getId() != null && asientoService.contarAsientosLibres(vuelo.getId()) <= 0) return "SIN_ASIENTOS";
        return null;
    }

    private List<VueloAlternativoDTO> construirAlternativas(Integer vueloId, User usuario) {
        if (vueloService == null || vueloId == null) return List.of();
        return vueloService.buscarAlternativosDisponibles(vueloId, 3).stream()
                .map(alt -> {
                    DescuentoVuelo promo = descuentoVueloService != null
                            ? descuentoVueloService.obtenerVigentePorVuelo(alt.getId()).orElse(null)
                            : null;
                    PoliticaDescuentoPersonal.ResultadoDescuentoUnitario res =
                            PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                                    alt.getPrecioVuelo(), promo, usuario, tasaDescuentoPersonal);
                    return VueloAlternativoDTO.builder()
                            .id(alt.getId())
                            .ruta(NotificadorReprogramacionVuelo.describirRuta(alt))
                            .fechaSalida(alt.getFechaSalida())
                            .horaSalida(alt.getHoraSalida())
                            .fechaLlegada(alt.getFechaLlegada())
                            .horaLlegada(alt.getHoraLlegada())
                            .precioOriginal(alt.getPrecioVuelo())
                            .precioFinal(res.precioFinal().doubleValue())
                            .porcentajeDescuento(res.porcentajeAplicado())
                            .escala(alt.getEscala())
                            .asientosDisponibles(asientoService.contarAsientosLibres(alt.getId()))
                            .build();
                })
                .toList();
    }

    private CarritoItemDTO mapItemToDTO(CarritoItem item, User usuario) {
        CarritoItemDTO dto = new CarritoItemDTO();
        dto.setId(item.getId());
        dto.setCarritoId(item.getCarrito().getId());
        Vuelo vuelo = item.getVuelo();
        dto.setVueloId(vuelo.getId());
        dto.setCantidad(item.getCantidad());
        dto.setClaseVuelo(item.getClaseVuelo());
        int libres = asientoService.contarAsientosLibres(vuelo.getId());
        dto.setAsientosDisponibles(libres);

        DescuentoVuelo promo = descuentoVueloService != null
                ? descuentoVueloService.obtenerVigentePorVuelo(vuelo.getId()).orElse(null)
                : null;
        PoliticaDescuentoPersonal.ResultadoDescuentoUnitario res =
                PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                        vuelo.getPrecioVuelo(), promo, usuario, tasaDescuentoPersonal);
        dto.setPrecioOriginal(vuelo.getPrecioVuelo());
        dto.setPrecioFinal(vuelo.getPrecioVuelo() != null ? res.precioFinal().doubleValue() : null);
        dto.setPorcentajeDescuento(res.porcentajeAplicado());
        dto.setTipoDescuento(res.tipo().name());
        dto.setDescripcionDescuento(res.descripcion());
        String motivo = evaluarMotivoNoDisponible(vuelo);
        dto.setDisponible(motivo == null);
        dto.setMotivoNoDisponible(motivo);
        return dto;
    }

    /** Impide pedir más pasajes que asientos libres quedan en el vuelo. */
    private void validarAsientosDisponibles(Integer vueloId, int pasajesPedidos) {
        int libres = asientoService.contarAsientosLibres(vueloId);
        if (libres == 0) {
            throw new CarritoInvalidoException("No quedan asientos disponibles en este vuelo.");
        }
        if (pasajesPedidos > libres) {
            throw new CarritoInvalidoException(
                    "Solo quedan " + libres + (libres == 1 ? " asiento disponible" : " asientos disponibles")
                            + " en este vuelo.");
        }
    }
}

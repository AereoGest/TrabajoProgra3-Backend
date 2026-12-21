package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.FavoritoInvalidoException;
import com.example.aereopuerto.Exceptions.PersonaInvalidaException;
import com.example.aereopuerto.Exceptions.VueloInvalidoException;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.service.UsuarioAutenticadoService;
import com.example.aereopuerto.dto.FavoritoDTO;
import com.example.aereopuerto.dto.VueloAlternativoDTO;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.Favorito;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.PoliticaDescuentoPersonal;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.FavoritoRepository;
import com.example.aereopuerto.repository.PersonaRepository;
import com.example.aereopuerto.repository.VueloRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;

@Service
@RequiredArgsConstructor
public class FavoritoService {

    private final FavoritoRepository favoritoRepository;
    private final PersonaRepository personaRepository;
    private final VueloRepository vueloRepository;
    private final UsuarioAutenticadoService usuarioAutenticadoService;
    private final VueloService vueloService;
    private final AsientoService asientoService;
    private final DescuentoVueloService descuentoVueloService;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    private FavoritoDTO addFavorito(Integer personaId, Integer vueloId, User usuario) {
        if (favoritoRepository.findByPersonaIdAndVueloId(personaId, vueloId).isPresent()) {
            throw new FavoritoInvalidoException("El vuelo ya se encuentra en favoritos para este usuario.");
        }

        Persona persona = personaRepository.findById(personaId)
                .orElseThrow(() -> new PersonaInvalidaException("Usuario no encontrado con id: " + personaId));

        Vuelo vuelo = vueloRepository.findById(vueloId)
                .orElseThrow(() -> new VueloInvalidoException("Vuelo no encontrado con id: " + vueloId));

        if (vuelo.getEstado() == estadoVuelo.CANCELADO || VueloService.yaSalio(vuelo)) {
            throw new FavoritoInvalidoException("No se puede agregar a favoritos un vuelo cancelado o vencido.");
        }

        Favorito favorito = Favorito.builder()
                .persona(persona)
                .vuelo(vuelo)
                .fechaAgregado(ZonaHoraria.ahora())
                .build();

        return mapToDTO(favoritoRepository.save(favorito), usuario);
    }

    private void removeFavorito(Integer personaId, Integer favoritoId) {
        Favorito favorito = favoritoRepository.findById(favoritoId)
                .orElseThrow(() -> new FavoritoInvalidoException("Favorito no encontrado con id: " + favoritoId));
        if (!favorito.getPersona().getId().equals(personaId)) {
            throw new FavoritoInvalidoException("El favorito no pertenece a esta persona.");
        }

        favoritoRepository.delete(favorito);
    }

    private FavoritoDTO mapToDTO(Favorito favorito, User usuario) {
        FavoritoDTO dto = new FavoritoDTO();
        dto.setId(favorito.getId());
        dto.setPersonaId(favorito.getPersona().getId());
        Vuelo vuelo = favorito.getVuelo();
        dto.setVueloId(vuelo.getId());
        dto.setFechaAgregado(favorito.getFechaAgregado());

        int libres = asientoService != null ? asientoService.contarAsientosLibres(vuelo.getId()) : 0;
        String motivo = vueloService != null ? vueloService.motivoNoDisponible(vuelo) : null;
        boolean disponible = motivo == null;

        dto.setDisponible(disponible);
        dto.setMotivoNoDisponible(motivo);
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

        if (!disponible && vueloService != null) {
            List<VueloAlternativoDTO> alternativas = vueloService.buscarAlternativosDisponibles(vuelo.getId(), 3)
                    .stream()
                    .map(alt -> {
                        DescuentoVuelo altPromo = descuentoVueloService != null
                                ? descuentoVueloService.obtenerVigentePorVuelo(alt.getId()).orElse(null)
                                : null;
                        PoliticaDescuentoPersonal.ResultadoDescuentoUnitario altRes =
                                PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                                        alt.getPrecioVuelo(), altPromo, usuario, tasaDescuentoPersonal);
                        return VueloAlternativoDTO.builder()
                                .id(alt.getId())
                                .ruta(NotificadorReprogramacionVuelo.describirRuta(alt))
                                .fechaSalida(alt.getFechaSalida())
                                .horaSalida(alt.getHoraSalida())
                                .fechaLlegada(alt.getFechaLlegada())
                                .horaLlegada(alt.getHoraLlegada())
                                .precioOriginal(alt.getPrecioVuelo())
                                .precioFinal(altRes.precioFinal().doubleValue())
                                .porcentajeDescuento(altRes.porcentajeAplicado())
                                .escala(alt.getEscala())
                                .asientosDisponibles(asientoService != null ? asientoService.contarAsientosLibres(alt.getId()) : null)
                                .build();
                    })
                    .toList();
            dto.setAlternativas(alternativas);
        }

        return dto;
    }

    @Transactional
    public FavoritoDTO addFavoritoPorToken(String email, Integer vueloId) {
        User user = usuarioAutenticadoService.getUsuarioPorEmail(email);
        return addFavorito(usuarioAutenticadoService.getPersona(user).getId(), vueloId, user);
    }

    @Transactional(readOnly = true)
    public List<FavoritoDTO> getFavoritosPorToken(String email) {
        User user = usuarioAutenticadoService.getUsuarioPorEmail(email);
        Persona persona = usuarioAutenticadoService.getPersona(user);

        return favoritoRepository.findByPersonaId(persona.getId())
                .stream()
                .map(f -> mapToDTO(f, user))
                .toList();
    }

    @Transactional
    public void removeFavoritoPorToken(String email, Integer favoritoId) {
        Persona persona = usuarioAutenticadoService.getPersonaPorEmail(email);
        removeFavorito(persona.getId(), favoritoId);
    }
}

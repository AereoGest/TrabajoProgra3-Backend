package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.Favorito;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.FavoritoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reúne a los usuarios que siguen un vuelo mediante alertas de precio activas o favoritos,
 * deduplicando destinatarios para evitar correos duplicados, y publica un {@link VueloPrecioCambiadoEvent}.
 */
@Service
@RequiredArgsConstructor
public class NotificacionPrecioVueloService {

    private static final double EPSILON = 0.009;

    private final AlertaPrecioRepository alertaPrecioRepository;
    private final FavoritoRepository favoritoRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    public void notificarCambioPrecio(Vuelo vuelo, Double precioAnterior, Double precioNuevo) {
        if (vuelo == null || vuelo.getId() == null || precioAnterior == null || precioNuevo == null) {
            return;
        }
        if (Math.abs(precioAnterior - precioNuevo) <= EPSILON) {
            return;
        }

        Map<Integer, Destinatario> destinatarios = new LinkedHashMap<>();

        List<AlertaPrecio> alertas = alertaPrecioRepository.findByVueloIdAndActivaTrue(vuelo.getId());
        for (AlertaPrecio alerta : alertas) {
            if (alerta.getPersona() == null || alerta.getPersona().getId() == null) {
                continue;
            }
            if (alerta.getPrecioObjetivo() != null && precioNuevo > alerta.getPrecioObjetivo() + EPSILON) {
                continue;
            }
            Integer personaId = alerta.getPersona().getId();
            Destinatario dest = destinatarios.computeIfAbsent(personaId, k -> new Destinatario(alerta.getPersona()));
            dest.porAlerta = true;
        }

        List<Favorito> favoritos = favoritoRepository.findByVueloId(vuelo.getId());
        for (Favorito favorito : favoritos) {
            if (favorito.getPersona() == null || favorito.getPersona().getId() == null) {
                continue;
            }
            Integer personaId = favorito.getPersona().getId();
            Destinatario dest = destinatarios.computeIfAbsent(personaId, k -> new Destinatario(favorito.getPersona()));
            dest.porFavorito = true;
        }

        List<VueloPrecioCambiadoEvent.Aviso> avisos = new ArrayList<>();
        for (Map.Entry<Integer, Destinatario> entry : destinatarios.entrySet()) {
            Integer personaId = entry.getKey();
            Destinatario dest = entry.getValue();
            String email = userRepository.findByPersonaId(personaId)
                    .map(User::getEmail)
                    .orElse(null);
            if (email != null && !email.isBlank()) {
                String nombre = dest.persona != null ? dest.persona.getNombre() : null;
                avisos.add(new VueloPrecioCambiadoEvent.Aviso(email, nombre, dest.motivo()));
            }
        }

        if (!avisos.isEmpty()) {
            eventPublisher.publishEvent(new VueloPrecioCambiadoEvent(vuelo, precioAnterior, precioNuevo, avisos));
        }
    }

    private static final class Destinatario {
        final Persona persona;
        boolean porAlerta;
        boolean porFavorito;

        Destinatario(Persona persona) {
            this.persona = persona;
        }

        String motivo() {
            if (porAlerta && porFavorito) {
                return "alertas de precio y favoritos";
            }
            if (porAlerta) {
                return "alertas de precio";
            }
            return "favoritos";
        }
    }
}

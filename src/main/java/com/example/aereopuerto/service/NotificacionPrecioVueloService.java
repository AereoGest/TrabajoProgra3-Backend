package com.example.aereopuerto.service;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.AlertaPrecio;
import com.example.aereopuerto.model.Favorito;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.PoliticaDescuentoPersonal;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.repository.AlertaPrecioRepository;
import com.example.aereopuerto.repository.FavoritoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reúne a los usuarios que siguen un vuelo mediante alertas de precio activas o favoritos,
 * evalúa el precio efectivo real por usuario (incluyendo mejor descuento aplicable sin acumular),
 * evita notificaciones duplicadas y publica {@link VueloPrecioCambiadoEvent}.
 */
@Service
@RequiredArgsConstructor
public class NotificacionPrecioVueloService {

    private static final double EPSILON = 0.009;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final AlertaPrecioRepository alertaPrecioRepository;
    private final FavoritoRepository favoritoRepository;
    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${tarifas.descuento-personal:0.40}")
    private BigDecimal tasaDescuentoPersonal = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

    public void notificarCambioPrecio(Vuelo vuelo, Double precioAnterior, Double precioNuevo) {
        if (vuelo == null || vuelo.getId() == null || precioAnterior == null || precioNuevo == null) {
            return;
        }
        if (vuelo.getEstado() != null && !VueloService.esEstadoComprable(vuelo.getEstado())) {
            return;
        }
        if (vuelo.getFechaSalida() != null && vuelo.getHoraSalida() != null && VueloService.yaSalio(vuelo)) {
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
            Integer personaId = alerta.getPersona().getId();
            Destinatario dest = destinatarios.computeIfAbsent(personaId, k -> new Destinatario(alerta.getPersona()));
            dest.alerta = alerta;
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

        Double precioBase = vuelo.getPrecioVuelo();
        List<VueloPrecioCambiadoEvent.Aviso> avisos = new ArrayList<>();
        Set<String> emailsEnviados = new HashSet<>();

        for (Map.Entry<Integer, Destinatario> entry : destinatarios.entrySet()) {
            Integer personaId = entry.getKey();
            Destinatario dest = entry.getValue();
            User user = userRepository.findByPersonaId(personaId).orElse(null);
            if (user == null || user.getEmail() == null || user.getEmail().isBlank()) {
                continue;
            }

            // Calcula el precio efectivo real del usuario (si es EMPLEADO/ADMIN elige el menor entre promo y beneficio personal)
            double precioAntUsr = precioEfectivoParaUsuario(precioAnterior, precioBase, user);
            double precioNvoUsr = precioEfectivoParaUsuario(precioNuevo, precioBase, user);
            if (Math.abs(precioAntUsr - precioNvoUsr) <= EPSILON) {
                continue;
            }

            // Si tiene alerta con precio objetivo, solo se incluye por alerta si el precio nuevo cumple el objetivo
            boolean cumpleAlerta = dest.porAlerta && dest.alerta != null
                    && (dest.alerta.getPrecioObjetivo() == null || precioNvoUsr <= dest.alerta.getPrecioObjetivo() + EPSILON);

            // Evita reenviar por alerta el mismo precio ya notificado previamente
            if (cumpleAlerta && dest.alerta.getUltimoPrecioNotificado() != null
                    && Math.abs(dest.alerta.getUltimoPrecioNotificado() - precioNvoUsr) <= EPSILON) {
                cumpleAlerta = false;
            }

            if (!cumpleAlerta && !dest.porFavorito) {
                continue;
            }

            String emailNorm = user.getEmail().trim().toLowerCase(Locale.ROOT);
            if (!emailsEnviados.add(emailNorm)) {
                continue;
            }

            if (cumpleAlerta && dest.alerta != null) {
                dest.alerta.setUltimoPrecioNotificado(precioNvoUsr);
                alertaPrecioRepository.save(dest.alerta);
            }

            String motivo = describirMotivo(cumpleAlerta, dest.porFavorito);
            String nombre = dest.persona != null ? dest.persona.getNombre() : null;
            avisos.add(new VueloPrecioCambiadoEvent.Aviso(
                    user.getEmail().trim(),
                    nombre,
                    motivo,
                    precioAntUsr,
                    precioNvoUsr));
        }

        if (!avisos.isEmpty()) {
            String ruta = NotificadorReprogramacionVuelo.describirRuta(vuelo);
            String salida = describirSalida(vuelo);
            eventPublisher.publishEvent(new VueloPrecioCambiadoEvent(
                    vuelo, ruta, salida, precioAnterior, precioNuevo, avisos));
        }
    }

    private double precioEfectivoParaUsuario(double precioConPromo, Double precioOriginalVuelo, User user) {
        if (!PoliticaDescuentoPersonal.aplicaDescuento(user)) {
            return precioConPromo;
        }
        double base = (precioOriginalVuelo != null && precioOriginalVuelo > 0)
                ? Math.max(precioOriginalVuelo, precioConPromo)
                : precioConPromo;
        BigDecimal tasa = PoliticaDescuentoPersonal.tasaEfectiva(tasaDescuentoPersonal);
        BigDecimal precioPersonal = BigDecimal.valueOf(base)
                .multiply(BigDecimal.ONE.subtract(tasa))
                .setScale(2, RoundingMode.HALF_UP)
                .max(BigDecimal.ZERO);
        return Math.min(precioConPromo, precioPersonal.doubleValue());
    }

    private static String describirMotivo(boolean porAlerta, boolean porFavorito) {
        if (porAlerta && porFavorito) return "alertas de precio y favoritos";
        if (porAlerta) return "alertas de precio";
        return "favoritos";
    }

    private static String describirSalida(Vuelo vuelo) {
        if (vuelo == null) return "";
        StringBuilder sb = new StringBuilder();
        if (vuelo.getFechaSalida() != null) {
            sb.append(vuelo.getFechaSalida().format(FECHA));
        }
        if (vuelo.getHoraSalida() != null) {
            if (!sb.isEmpty()) sb.append(" ");
            sb.append(vuelo.getHoraSalida().format(HORA));
        }
        return sb.toString();
    }

    private static final class Destinatario {
        final Persona persona;
        AlertaPrecio alerta;
        boolean porAlerta;
        boolean porFavorito;

        Destinatario(Persona persona) {
            this.persona = persona;
        }
    }
}

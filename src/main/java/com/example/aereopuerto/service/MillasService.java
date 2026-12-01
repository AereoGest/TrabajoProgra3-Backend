package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.ReservaInvalidaException;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.dto.MillasDTO;
import com.example.aereopuerto.dto.MovimientoMillasDTO;
import com.example.aereopuerto.model.MovimientoMillas;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.ProgramaMillas;
import com.example.aereopuerto.model.Reserva;
import com.example.aereopuerto.model.enums.TipoMovimientoMillas;
import com.example.aereopuerto.repository.MovimientoMillasRepository;
import com.example.aereopuerto.repository.PersonaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Programa de millas:
 * <ul>
 *   <li>SCRUM-58: canjear millas como descuento al pagar una reserva (1 milla = $1).</li>
 *   <li>SCRUM-75: ver el saldo y el historial.</li>
 *   <li>SCRUM-95: sumar millas cuando se confirma el pago (1 milla cada $100 pagados).</li>
 *   <li>SCRUM-96: al cancelar, restar las millas que sumó la reserva y devolver las que se canjearon.</li>
 * </ul>
 * Los métodos que modifican el saldo se llaman desde ReservaService / CancelacionVueloService,
 * dentro de su misma transacción: si algo falla, no queda nada a medias.
 */
@Service
@RequiredArgsConstructor
public class MillasService {

    private final PersonaRepository personaRepository;
    private final MovimientoMillasRepository movimientoRepository;

    // ===================== Consulta (SCRUM-75) =====================

    /** Saldo e historial del usuario logueado. */
    public MillasDTO obtenerMisMillas(User usuario) {
        if (usuario == null || usuario.getPersona() == null || usuario.getPersona().getId() == null) {
            return new MillasDTO(0, ProgramaMillas.PESOS_POR_MILLA_GANADA, ProgramaMillas.PESOS_POR_MILLA_CANJEADA, List.of());
        }
        Integer personaId = usuario.getPersona().getId();
        // Se lee de la base (no del usuario del token) para tener el saldo actualizado
        int saldo = personaRepository.findById(personaId).map(MillasService::saldoDe).orElse(0);
        List<MovimientoMillasDTO> movimientos = movimientoRepository.findByPersona_IdOrderByFechaDescIdDesc(personaId)
                .stream()
                .map(m -> new MovimientoMillasDTO(m.getId(), m.getTipo(), m.getCantidad(), m.getSaldoResultante(),
                        m.getFecha(), m.getCodigoReserva(), m.getDescripcion()))
                .toList();
        return new MillasDTO(saldo, ProgramaMillas.PESOS_POR_MILLA_GANADA, ProgramaMillas.PESOS_POR_MILLA_CANJEADA, movimientos);
    }

    // ===================== Canje al pagar (SCRUM-58) =====================

    /**
     * Aplica el canje de millas de un intento de pago. Si en un intento anterior (que quedó pendiente)
     * ya se habían usado millas, primero se devuelven y después se aplica el canje nuevo.
     */
    public void aplicarCanje(Reserva reserva, int millas) {
        if (millas < 0) {
            throw new ReservaInvalidaException("La cantidad de millas a canjear no puede ser negativa.");
        }
        if (millasCanjeadasDe(reserva) > 0) {
            devolverCanje(reserva, "Reintento de pago");
        }
        reserva.setMillasCanjeadas(0);
        if (millas == 0) return;

        Persona persona = reserva.getPersona();
        int saldo = saldoDe(persona);
        if (millas > saldo) {
            throw new ReservaInvalidaException("No tenés millas suficientes. Saldo disponible: " + saldo + ".");
        }
        if (ProgramaMillas.descuentoPor(millas).compareTo(reserva.getValor()) > 0) {
            throw new ReservaInvalidaException("No podés usar más millas que el total de la reserva.");
        }

        reserva.setMillasCanjeadas(millas);
        registrar(persona, reserva, TipoMovimientoMillas.CANJE, -millas, "Canje en el pago de la reserva");
    }

    /** Devuelve las millas que se canjearon en la reserva (por ejemplo, si el pago se rechazó). */
    public void devolverCanje(Reserva reserva, String motivo) {
        int canjeadas = millasCanjeadasDe(reserva);
        if (canjeadas <= 0) return;
        registrar(reserva.getPersona(), reserva, TipoMovimientoMillas.DEVOLUCION_CANJE, canjeadas, motivo);
    }

    // ===================== Acumulación (SCRUM-95) =====================

    /** Suma las millas de una compra recién pagada: 1 milla cada $100 pagados en dinero. */
    public void acreditarCompra(Reserva reserva) {
        int ganadas = ProgramaMillas.millasGanadasPor(reserva.montoPagadoEnDinero());
        reserva.setMillasGanadas(ganadas);
        if (ganadas > 0) {
            registrar(reserva.getPersona(), reserva, TipoMovimientoMillas.ACUMULACION, ganadas, "Compra de la reserva");
        }
    }

    // ===================== Cancelación (SCRUM-96) =====================

    /**
     * Al cancelar una reserva: se restan las millas que había sumado (sin dejar el saldo en negativo)
     * y se devuelven las millas que se habían usado para pagarla.
     */
    public void revertirPorCancelacion(Reserva reserva) {
        Persona persona = reserva.getPersona();
        int ganadas = reserva.getMillasGanadas() != null ? reserva.getMillasGanadas() : 0;
        if (ganadas > 0) {
            // Si ya gastó esas millas, el saldo queda en 0 (no en negativo)
            int aRestar = Math.min(ganadas, saldoDe(persona));
            if (aRestar > 0) {
                registrar(persona, reserva, TipoMovimientoMillas.REVERSION_ACUMULACION, -aRestar, "Reserva cancelada");
            }
        }
        devolverCanje(reserva, "Reserva cancelada");
    }

    // ===================== Auxiliares =====================

    /** Cambia el saldo de la persona y deja el movimiento en el historial. */
    private void registrar(Persona persona, Reserva reserva, TipoMovimientoMillas tipo, int cantidad, String descripcion) {
        int nuevoSaldo = Math.max(saldoDe(persona) + cantidad, 0);
        persona.setSaldoMillas(nuevoSaldo);
        personaRepository.save(persona);

        movimientoRepository.save(MovimientoMillas.builder()
                .persona(persona)
                .reservaId(reserva != null ? reserva.getId() : null)
                .codigoReserva(reserva != null ? reserva.getCodigoReserva() : null)
                .tipo(tipo)
                .cantidad(cantidad)
                .saldoResultante(nuevoSaldo)
                .fecha(LocalDateTime.now())
                .descripcion(descripcion)
                .build());
    }

    private static int saldoDe(Persona persona) {
        return persona != null && persona.getSaldoMillas() != null ? persona.getSaldoMillas() : 0;
    }

    private static int millasCanjeadasDe(Reserva reserva) {
        return reserva.getMillasCanjeadas() != null ? reserva.getMillasCanjeadas() : 0;
    }
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.ReservaInvalidaException;
import com.example.aereopuerto.model.MovimientoMillas;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.Reserva;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.model.enums.TipoMovimientoMillas;
import com.example.aereopuerto.repository.MovimientoMillasRepository;
import com.example.aereopuerto.repository.PersonaRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MillasServiceTest {

    @Mock
    private PersonaRepository personaRepository;

    @Mock
    private MovimientoMillasRepository movimientoRepository;

    @InjectMocks
    private MillasService millasService;

    private Reserva reserva(String valor, int saldoInicial) {
        Persona persona = Persona.builder().id(1).nombre("Ana").saldoMillas(saldoInicial).build();
        return Reserva.builder()
                .id(50)
                .codigoReserva("AC-MILLAS")
                .persona(persona)
                .estadoReserva(EstadoReserva.PROCESANDO)
                .valor(new BigDecimal(valor))
                .pasajes(new ArrayList<>())
                .build();
    }

    @Test
    @DisplayName("SCRUM-95: al confirmar el pago suma 1 milla cada $100 pagados")
    void acreditarCompra_sumaUnaMillaCadaCienPesos() {
        Reserva reserva = reserva("200000", 0);

        millasService.acreditarCompra(reserva);

        assertThat(reserva.getMillasGanadas()).isEqualTo(2000);
        assertThat(reserva.getPersona().getSaldoMillas()).isEqualTo(2000);
        ArgumentCaptor<MovimientoMillas> captor = ArgumentCaptor.forClass(MovimientoMillas.class);
        verify(movimientoRepository).save(captor.capture());
        assertThat(captor.getValue().getTipo()).isEqualTo(TipoMovimientoMillas.ACUMULACION);
        assertThat(captor.getValue().getCantidad()).isEqualTo(2000);
    }

    @Test
    @DisplayName("SCRUM-95: las millas se calculan sobre lo pagado en dinero, no sobre lo que se cubrió con millas")
    void acreditarCompra_conCanje_cuentaSoloLoPagadoEnDinero() {
        Reserva reserva = reserva("200000", 0);
        reserva.setMillasCanjeadas(50000);

        millasService.acreditarCompra(reserva);

        assertThat(reserva.getMillasGanadas()).isEqualTo(1500); // $150.000 pagados en dinero
    }

    @Test
    @DisplayName("SCRUM-58: el canje descuenta las millas del saldo y las guarda en la reserva")
    void aplicarCanje_descuentaDelSaldo() {
        Reserva reserva = reserva("200000", 5000);

        millasService.aplicarCanje(reserva, 3000);

        assertThat(reserva.getMillasCanjeadas()).isEqualTo(3000);
        assertThat(reserva.getPersona().getSaldoMillas()).isEqualTo(2000);
        assertThat(reserva.montoPagadoEnDinero()).isEqualByComparingTo("197000");
    }

    @Test
    @DisplayName("SCRUM-58: no se pueden canjear más millas que el saldo")
    void aplicarCanje_sinSaldoSuficiente_lanzaExcepcion() {
        Reserva reserva = reserva("200000", 1000);

        assertThatThrownBy(() -> millasService.aplicarCanje(reserva, 3000))
                .isInstanceOf(ReservaInvalidaException.class)
                .hasMessageContaining("No tenés millas suficientes");
        assertThat(reserva.getPersona().getSaldoMillas()).isEqualTo(1000);
        verify(movimientoRepository, never()).save(any());
    }

    @Test
    @DisplayName("SCRUM-58: no se pueden canjear más millas que el total de la reserva")
    void aplicarCanje_masQueElTotal_lanzaExcepcion() {
        Reserva reserva = reserva("1000", 5000);

        assertThatThrownBy(() -> millasService.aplicarCanje(reserva, 1500))
                .isInstanceOf(ReservaInvalidaException.class)
                .hasMessageContaining("total de la reserva");
    }

    @Test
    @DisplayName("SCRUM-58: en un reintento de pago se devuelven las millas del intento anterior antes de canjear de nuevo")
    void aplicarCanje_reintento_devuelveElCanjeAnterior() {
        Reserva reserva = reserva("200000", 5000);
        millasService.aplicarCanje(reserva, 3000); // saldo 2000

        millasService.aplicarCanje(reserva, 1000); // devuelve 3000 (5000) y canjea 1000

        assertThat(reserva.getMillasCanjeadas()).isEqualTo(1000);
        assertThat(reserva.getPersona().getSaldoMillas()).isEqualTo(4000);
    }

    @Test
    @DisplayName("SCRUM-96: al cancelar se restan las millas ganadas y se devuelven las canjeadas")
    void revertirPorCancelacion_restaGanadasYDevuelveCanjeadas() {
        Reserva reserva = reserva("200000", 10000);
        reserva.setMillasCanjeadas(2000);
        reserva.setMillasGanadas(1980);

        millasService.revertirPorCancelacion(reserva);

        assertThat(reserva.getPersona().getSaldoMillas()).isEqualTo(10000 - 1980 + 2000);
        verify(movimientoRepository, times(2)).save(any());
    }

    @Test
    @DisplayName("SCRUM-96: si ya gastó las millas que ganó, el saldo queda en 0 y no en negativo")
    void revertirPorCancelacion_noDejaSaldoNegativo() {
        Reserva reserva = reserva("200000", 500);
        reserva.setMillasGanadas(2000);

        millasService.revertirPorCancelacion(reserva);

        assertThat(reserva.getPersona().getSaldoMillas()).isZero();
    }
}

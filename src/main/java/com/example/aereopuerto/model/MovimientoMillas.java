package com.example.aereopuerto.model;

import com.example.aereopuerto.model.enums.TipoMovimientoMillas;
import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.time.LocalDateTime;

/** Un movimiento del historial de millas de una persona (sumó, canjeó, se le devolvieron, se le restaron). */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "movimiento_millas")
public class MovimientoMillas implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "movimiento_id")
    private Integer id;

    @ManyToOne
    @JoinColumn(name = "persona_id", nullable = false)
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private Persona persona;

    /** Reserva que originó el movimiento (se guarda el id y el código para no depender de la relación). */
    @Column(name = "reserva_id")
    private Integer reservaId;

    @Column(name = "codigo_reserva", length = 20)
    private String codigoReserva;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private TipoMovimientoMillas tipo;

    /** Positivo si suma millas, negativo si resta. */
    @Column(nullable = false)
    private Integer cantidad;

    /** Saldo que quedó después del movimiento. */
    @Column(name = "saldo_resultante", nullable = false)
    private Integer saldoResultante;

    @Column(nullable = false)
    private LocalDateTime fecha;

    @Column(length = 150)
    private String descripcion;
}

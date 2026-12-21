package com.example.aereopuerto.model;

import com.example.aereopuerto.model.enums.EstadoReserva;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "reserva")

public class Reserva implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "reserva_id")
    private Integer id;

    @Column(name = "codigo_reserva", unique = true, length = 20)
    private String codigoReserva;

    @Column(name = "mercado_pago_id")
    private Long mercadoPagoId;

    @ManyToOne
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;

    @Column(nullable = false)
    private BigDecimal valor;

    @Column(nullable = false, name= "cantidad_pasajes")
    private Integer cantidadPasajes;

    @Column(nullable = false, name = "estado", length = 20)
    @Enumerated(EnumType.STRING)
    private EstadoReserva estadoReserva;

    @Column(nullable = false, name="fecha_reserva")
    private LocalDateTime fechaReserva;

    @Column(name = "fecha_check_in")
    private LocalDateTime fechaCheckIn;

    /** Monto a devolver al cliente cuando la reserva se cancela (null si no se canceló). */
    @Column(name = "monto_reembolso", precision = 12, scale = 2)
    private BigDecimal montoReembolso;

    /** Por qué se canceló la reserva (ej. "Vuelo cancelado por la aerolínea"). */
    @Column(name = "motivo_cancelacion", length = 150)
    private String motivoCancelacion;
    /** Millas que sumó el cliente cuando se confirmó el pago (SCRUM-95). */
    @Column(name = "millas_ganadas")
    private Integer millasGanadas;

    /** Millas que usó el cliente para pagar parte de la reserva (SCRUM-58). */
    @Column(name = "millas_canjeadas")
    private Integer millasCanjeadas;

    /** Porcentaje de descuento aplicado por rol EMPLEADO/ADMIN (SCRUM-114). */
    @Column(name = "porcentaje_descuento_personal", precision = 5, scale = 2)
    private BigDecimal porcentajeDescuentoPersonal;

    /** Monto descontado por beneficio de personal (SCRUM-114). */
    @Column(name = "monto_descuento_personal", precision = 12, scale = 2)
    private BigDecimal montoDescuentoPersonal;

    /** Porcentaje de descuento promocional aplicado sobre el vuelo (si resultó mayor que el descuento personal). */
    @Column(name = "porcentaje_descuento_promocional", precision = 5, scale = 2)
    private BigDecimal porcentajeDescuentoPromocional;

    /** Monto ahorrado por descuento promocional del vuelo. */
    @Column(name = "monto_descuento_promocional", precision = 12, scale = 2)
    private BigDecimal montoDescuentoPromocional;

    /** Descripción del descuento promocional aplicado. */
    @Column(name = "descripcion_descuento_promocional", length = 150)
    private String descripcionDescuentoPromocional;

    @OneToMany(mappedBy = "reserva", cascade = CascadeType.ALL, orphanRemoval = true)
    @BatchSize(size = 50)
    @Builder.Default
    @ToString.Exclude
    @EqualsAndHashCode.Exclude
    private List<Pasaje> pasajes = new ArrayList<>();
    /**
     * Lo que el cliente pagó en dinero: el valor menos lo que cubrió con millas.
     * No se llama "get..." a propósito, para que no se agregue al JSON ni a la caché.
     */
    public BigDecimal montoPagadoEnDinero() {
        BigDecimal total = valor != null ? valor : BigDecimal.ZERO;
        int millas = millasCanjeadas != null ? millasCanjeadas : 0;
        return total.subtract(ProgramaMillas.descuentoPor(millas)).max(BigDecimal.ZERO);
    }

    public void agregarPasaje(Pasaje pasaje) {
        pasajes.add(pasaje);
        pasaje.setReserva(this);
        this.cantidadPasajes = pasajes.size();
    }


}
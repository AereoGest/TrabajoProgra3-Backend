package com.example.aereopuerto.model;

import jakarta.persistence.*;
import lombok.*;

import java.io.Serializable;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Descuento promocional administrable sobre un vuelo específico (SCRUM-101).
 */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "descuento_vuelo")
public class DescuentoVuelo implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "descuento_id")
    private Integer id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "vuelo_id", nullable = false)
    private Vuelo vuelo;

    @Column(nullable = false)
    private Double porcentaje;

    @Column(length = 150)
    private String descripcion;

    @Column(name = "fecha_inicio", nullable = false)
    private LocalDate fechaInicio;

    @Column(name = "fecha_fin", nullable = false)
    private LocalDate fechaFin;

    @Column(nullable = false)
    @Builder.Default
    private Boolean activo = true;

    /** Marca si ya se disparó la notificación al entrar en vigencia un descuento programado a futuro. */
    @Column(name = "notificado_inicio")
    @Builder.Default
    private Boolean notificadoInicio = false;

    public boolean esVigente(LocalDate fecha) {
        if (!Boolean.TRUE.equals(activo) || fecha == null) {
            return false;
        }
        boolean desdeOk = fechaInicio == null || !fecha.isBefore(fechaInicio);
        boolean hastaOk = fechaFin == null || !fecha.isAfter(fechaFin);
        return desdeOk && hastaOk;
    }

    public BigDecimal calcularPrecioConDescuento(Double precioOriginal) {
        if (precioOriginal == null || precioOriginal <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal base = BigDecimal.valueOf(precioOriginal);
        if (porcentaje == null || porcentaje <= 0) {
            return base;
        }
        BigDecimal factor = BigDecimal.ONE.subtract(
                BigDecimal.valueOf(porcentaje).divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP));
        return base.multiply(factor).setScale(2, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
    }
}

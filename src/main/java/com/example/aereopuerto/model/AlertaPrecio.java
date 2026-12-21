package com.example.aereopuerto.model;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.time.LocalDateTime;

@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(
        name = "alerta_precio",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_alerta_precio_persona_vuelo",
                columnNames = {"persona_id", "vuelo_id"}
        )
)
public class AlertaPrecio implements Serializable {

    private static final long serialVersionUID = 1L;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "alerta_id")
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "persona_id", nullable = false)
    private Persona persona;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "vuelo_id", nullable = false)
    private Vuelo vuelo;

    @Column(name = "precio_referencia", nullable = false)
    private Double precioReferencia;

    @Column(name = "precio_objetivo")
    private Double precioObjetivo;

    /** Último precio efectivo notificado por correo para evitar duplicados ante re-guardados sin cambio real. */
    @Column(name = "ultimo_precio_notificado")
    private Double ultimoPrecioNotificado;

    @Builder.Default
    @Column(name = "activa", nullable = false)
    private Boolean activa = true;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion")
    private LocalDateTime fechaActualizacion;
}

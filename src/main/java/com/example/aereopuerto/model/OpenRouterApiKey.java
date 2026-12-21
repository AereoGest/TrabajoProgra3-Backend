package com.example.aereopuerto.model;

import com.example.aereopuerto.model.enums.EstadoClaveIa;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Clave de OpenRouter almacenada cifrada (AES-256-GCM) para administración multi-cuenta y failover automático.
 */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "soporte_openrouter_key")
public class OpenRouterApiKey {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 100)
    private String etiqueta;

    @JsonIgnore
    @ToString.Exclude
    @Column(name = "clave_cifrada", nullable = false, length = 1024)
    private String claveCifrada;

    @Column(name = "clave_enmascarada", nullable = false, length = 40)
    private String claveEnmascarada;

    @Builder.Default
    @Column(nullable = false)
    private Boolean activa = true;

    @Builder.Default
    @Column(nullable = false)
    private Integer prioridad = 1;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private EstadoClaveIa estado = EstadoClaveIa.OPERATIVA;

    @Column(name = "ultimo_error", length = 300)
    private String ultimoError;

    @Column(name = "ultimo_uso")
    private LocalDateTime ultimoUso;

    @Column(name = "ultimo_error_fecha")
    private LocalDateTime ultimoErrorFecha;

    @Column(name = "cooldown_hasta")
    private LocalDateTime cooldownHasta;

    @Builder.Default
    @Column(name = "total_exitos", nullable = false)
    private Long totalExitos = 0L;

    @Builder.Default
    @Column(name = "total_errores", nullable = false)
    private Long totalErrores = 0L;

    @Column(name = "fecha_creacion", nullable = false)
    private LocalDateTime fechaCreacion;

    @Column(name = "fecha_actualizacion", nullable = false)
    private LocalDateTime fechaActualizacion;
}

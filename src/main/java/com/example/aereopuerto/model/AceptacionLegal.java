package com.example.aereopuerto.model;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Registro auditable de qué versión de cada documento legal aceptó cada usuario y cuándo.
 */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(
        name = "aceptacion_legal",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_aceptacion_usuario_documento",
                columnNames = {"user_id", "documento_id"}
        )
)
public class AceptacionLegal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User usuario;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "documento_id", nullable = false)
    private DocumentoLegal documento;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 35)
    private TipoDocumentoLegal tipo;

    @Column(name = "version_aceptada", nullable = false)
    private Integer versionAceptada;

    @Column(name = "fecha_aceptacion", nullable = false)
    private LocalDateTime fechaAceptacion;
}

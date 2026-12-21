package com.example.aereopuerto.model;

import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

/**
 * Documento legal versionado y editable desde el panel de administración
 * (Términos y Condiciones / Política de Privacidad).
 */
@Entity
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(
        name = "documento_legal",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_documento_legal_tipo_version",
                columnNames = {"tipo", "version"}
        )
)
public class DocumentoLegal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 35)
    private TipoDocumentoLegal tipo;

    @Column(nullable = false)
    private Integer version;

    @Column(nullable = false, length = 200)
    private String titulo;

    @Column(nullable = false, columnDefinition = "LONGTEXT")
    private String contenido;

    @Builder.Default
    @Column(nullable = false)
    private Boolean activo = true;

    @Column(name = "fecha_publicacion", nullable = false)
    private LocalDateTime fechaPublicacion;

    @Column(name = "actualizado_por", length = 150)
    private String actualizadoPor;
}

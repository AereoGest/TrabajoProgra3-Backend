package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DocumentoLegalResponse {
    private Integer id;
    private TipoDocumentoLegal tipo;
    private Integer version;
    private String titulo;
    private String contenido;
    private Boolean activo;
    private LocalDateTime fechaPublicacion;
    private String actualizadoPor;
}

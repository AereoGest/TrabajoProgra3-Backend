package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class EstadoLegalUsuarioResponse {
    private boolean alDia;
    private List<AceptacionItem> aceptaciones;
    private List<DocumentoLegalResponse> pendientes;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AceptacionItem {
        private TipoDocumentoLegal tipo;
        private Integer versionAceptada;
        private Integer versionVigente;
        private LocalDateTime fechaAceptacion;
        private boolean actualizada;
    }
}

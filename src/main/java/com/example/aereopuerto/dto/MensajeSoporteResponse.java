package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.TipoRemitenteSoporte;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MensajeSoporteResponse {
    private Integer id;
    private TipoRemitenteSoporte tipoRemitente;
    private String remitenteNombre;
    private String contenido;
    private LocalDateTime fechaEnvio;
}

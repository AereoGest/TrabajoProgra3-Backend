package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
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
public class ConversacionSoporteDetalleResponse {
    private Integer id;
    private String asunto;
    private EstadoConversacionSoporte estado;
    private String usuarioEmail;
    private String usuarioNombre;
    private String agenteEmail;
    private String agenteNombre;
    private LocalDateTime fechaCreacion;
    private LocalDateTime fechaActualizacion;
    private LocalDateTime fechaCierre;
    private List<MensajeSoporteResponse> mensajes;
}

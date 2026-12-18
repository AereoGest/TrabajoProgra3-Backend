package com.example.aereopuerto.dto;

import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CambiarEstadoConversacionRequest {
    private EstadoConversacionSoporte estado;
}

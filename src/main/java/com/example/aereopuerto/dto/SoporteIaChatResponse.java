package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SoporteIaChatResponse {
    private String respuesta;
    private String proveedor; // "ASISTENTE_IA" o "ASISTENTE_LOCAL"
    private boolean sugerirSoporteHumano;
    private List<String> sugerencias;
}

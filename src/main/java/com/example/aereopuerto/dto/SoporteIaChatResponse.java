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
    private String proveedor; // "OPENROUTER" o "ASISTENTE_LOCAL"
    private boolean sugerirSoporteHumano;
    private List<String> sugerencias;
}

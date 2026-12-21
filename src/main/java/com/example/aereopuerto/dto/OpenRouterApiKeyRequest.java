package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class OpenRouterApiKeyRequest {
    private String etiqueta;
    private String apiKey;
    private Boolean activa;
    private Integer prioridad;
}

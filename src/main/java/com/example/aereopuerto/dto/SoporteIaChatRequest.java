package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SoporteIaChatRequest {
    private String mensaje;
    private List<TurnoHistorial> historial;

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TurnoHistorial {
        private String rol;
        private String contenido;
    }
}

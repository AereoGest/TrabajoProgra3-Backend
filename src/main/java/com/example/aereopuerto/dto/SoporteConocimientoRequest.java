package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SoporteConocimientoRequest {
    private String titulo;
    private String contenido;
    private Boolean activo;
}

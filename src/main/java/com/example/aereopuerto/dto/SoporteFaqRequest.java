package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class SoporteFaqRequest {
    private String pregunta;
    private String respuesta;
    private String categoria;
    private String palabrasClave;
    private Integer orden;
    private Boolean activa;
}

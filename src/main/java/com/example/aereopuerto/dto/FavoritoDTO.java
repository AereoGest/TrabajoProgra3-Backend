package com.example.aereopuerto.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class FavoritoDTO {
    private Integer id;
    private Integer personaId;
    private Integer vueloId;
    private LocalDateTime fechaAgregado;
    private Boolean disponible;
    private String motivoNoDisponible;
    private Integer asientosDisponibles;
    private Double precioOriginal;
    private Double precioFinal;
    private Double porcentajeDescuento;
    private String tipoDescuento;
    private String descripcionDescuento;
    private List<VueloAlternativoDTO> alternativas = new ArrayList<>();
}

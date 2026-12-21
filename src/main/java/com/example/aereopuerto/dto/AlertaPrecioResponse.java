package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AlertaPrecioResponse {
    private Integer id;
    private Integer vueloId;
    private String origenCiudad;
    private String origenIata;
    private String destinoCiudad;
    private String destinoIata;
    private String rutaVuelo;
    private LocalDate fechaSalida;
    private LocalTime horaSalida;
    private LocalTime horaLlegada;
    private Boolean escala;
    private String estadoVuelo;
    private Double precioOriginal;
    private Double precioActual;
    private Double porcentajeDescuento;
    private String tipoDescuento;
    private String descripcionDescuento;
    private Boolean disponible;
    private String motivoNoDisponible;
    private Integer asientosDisponibles;
    private Double precioReferencia;
    private Double precioObjetivo;
    private Double diferenciaPrecio;
    private Boolean activa;
    private LocalDateTime fechaCreacion;
    private LocalDateTime fechaActualizacion;
}

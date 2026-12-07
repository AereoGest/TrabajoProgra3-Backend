package com.example.aereopuerto.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

public record DescuentoVueloResponse(
        Integer id,
        Integer vueloId,
        String rutaVuelo,
        LocalDate fechaSalidaVuelo,
        Double precioOriginal,
        BigDecimal precioConDescuento,
        Double porcentaje,
        String descripcion,
        LocalDate fechaInicio,
        LocalDate fechaFin,
        Boolean activo,
        boolean vigente) {
}

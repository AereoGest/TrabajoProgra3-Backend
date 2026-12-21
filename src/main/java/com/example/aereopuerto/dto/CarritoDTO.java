package com.example.aereopuerto.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;

@Data
public class CarritoDTO {
    private Integer id;
    private Integer personaId;
    private List<CarritoItemDTO> items = new ArrayList<>();
    /** Vuelos que dejaron de estar disponibles y fueron retirados automáticamente del carrito. */
    private List<ItemRemovido> itemsRemovidos = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ItemRemovido {
        private Integer vueloId;
        private String ruta;
        private String motivo;
        private List<VueloAlternativoDTO> alternativas;
    }
}

package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.ReservaInvalidaException;
import com.example.aereopuerto.dto.CapacidadCargaDTO;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.enums.EstadoReserva;
import com.example.aereopuerto.repository.PasajeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collection;

/**
 * Controla la capacidad de carga (en kg) del avión asignado a cada vuelo para evitar
 * vender equipaje por encima del límite soportado por la aeronave.
 */
@Service
@RequiredArgsConstructor
public class CapacidadCargaService {

    private static final double EPSILON = 1e-6;

    private final PasajeRepository pasajeRepository;

    public static double calcularPesoTotal(Collection<Equipaje> equipajes) {
        if (equipajes == null || equipajes.isEmpty()) {
            return 0.0;
        }
        double total = 0.0;
        for (Equipaje equipaje : equipajes) {
            if (equipaje != null && equipaje.getPeso() != null && equipaje.getPeso() > 0) {
                total += equipaje.getPeso();
            }
        }
        return redondear(total);
    }

    public CapacidadCargaDTO obtenerCapacidadCarga(Vuelo vuelo) {
        double capacidadMaxima = capacidadMaximaDe(vuelo);
        double pesoOcupado = obtenerPesoOcupado(vuelo, null);
        double pesoDisponible = Math.max(0.0, redondear(capacidadMaxima - pesoOcupado));
        return new CapacidadCargaDTO(redondear(capacidadMaxima), redondear(pesoOcupado), pesoDisponible);
    }

    /**
     * Valida que agregar {@code pesoSolicitadoKg} al vuelo no exceda la capacidad de bodega del avión.
     * Si {@code pasajeIdExcluir} no es nulo (edición de pasaje), descuenta el equipaje previo de ese pasaje.
     */
    public void validarCargaDisponible(Vuelo vuelo, double pesoSolicitadoKg, Integer pasajeIdExcluir) {
        if (pesoSolicitadoKg <= EPSILON || vuelo == null || vuelo.getAvion() == null) {
            return;
        }
        Double capacidadBodega = vuelo.getAvion().getCapacidadBodega();
        if (capacidadBodega == null) {
            return;
        }

        double pesoOcupado = obtenerPesoOcupado(vuelo, pasajeIdExcluir);
        double pesoTotalProyectado = pesoOcupado + pesoSolicitadoKg;
        if (pesoTotalProyectado > capacidadBodega + EPSILON) {
            double disponible = Math.max(0.0, redondear(capacidadBodega - pesoOcupado));
            throw new ReservaInvalidaException(
                    "La carga de equipaje solicitada (" + formatearKg(pesoSolicitadoKg)
                            + " kg) supera la capacidad disponible del avión para este vuelo (disponibles: "
                            + formatearKg(disponible) + " kg de " + formatearKg(capacidadBodega) + " kg).");
        }
    }

    private double obtenerPesoOcupado(Vuelo vuelo, Integer pasajeIdExcluir) {
        if (vuelo == null || vuelo.getId() == null) {
            return 0.0;
        }
        Double suma = pasajeIdExcluir == null
                ? pasajeRepository.sumPesoEquipajeActivoByVueloId(vuelo.getId(), EstadoReserva.CANCELADA)
                : pasajeRepository.sumPesoEquipajeActivoByVueloIdExcluyendoPasaje(
                        vuelo.getId(), pasajeIdExcluir, EstadoReserva.CANCELADA);
        return suma != null ? suma : 0.0;
    }

    private static double capacidadMaximaDe(Vuelo vuelo) {
        if (vuelo == null || vuelo.getAvion() == null || vuelo.getAvion().getCapacidadBodega() == null) {
            return 0.0;
        }
        return Math.max(0.0, vuelo.getAvion().getCapacidadBodega());
    }

    private static double redondear(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private static String formatearKg(double valor) {
        double r = redondear(valor);
        return r == Math.floor(r) ? String.valueOf((long) r) : String.valueOf(r);
    }
}

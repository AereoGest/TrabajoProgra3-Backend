package com.example.aereopuerto.service;

import com.example.aereopuerto.Exceptions.AsistenciaInvalidaException;
import com.example.aereopuerto.model.AsistenciaAlViajero;
import com.example.aereopuerto.model.Equipaje;
import com.example.aereopuerto.repository.AsistenciaRepository;
import com.example.aereopuerto.repository.EquipajeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AsistenciaService {

    @Autowired
    private final AsistenciaRepository asistenciaRepository;

    @Cacheable(value = "asistenciaAlViajero", key = "#id")
    public AsistenciaAlViajero obtenerAsistenciaPorId(Integer id) {
        return asistenciaRepository.findById(id).orElseThrow(() -> new AsistenciaInvalidaException("Asistencia al viajero no encontrada. ID: " + id));
    }

    @Cacheable(value = "asistenciasAlViajero", key = "'todos'")
    public List<AsistenciaAlViajero> obtenerTodosLasAsistencias() {
        return asistenciaRepository.findAll();
    }

    @CachePut(value = "asistenciaAlViajero", key = "#result.id")
    @CacheEvict(value = "asistenciasAlViajero", key = "'todos'")
    public AsistenciaAlViajero crearAsistencia(AsistenciaAlViajero asistenciaAlViajero) {
        validarAsistencia(asistenciaAlViajero);
        asistenciaAlViajero.setId(null);
        asistenciaAlViajero.setNombrePlan(asistenciaAlViajero.getNombrePlan().trim());
        asistenciaAlViajero.setDescripcion(asistenciaAlViajero.getDescripcion().trim());
        return asistenciaRepository.save(asistenciaAlViajero);
    }

    @CachePut(value = "asistenciaAlViajero", key = "#result.id")
    @CacheEvict(value = "asistenciasAlViajero", key = "'todos'")
    public AsistenciaAlViajero actualizarAsistencia(Integer id, AsistenciaAlViajero asistenciaAlViajero) {
        validarAsistencia(asistenciaAlViajero);
        AsistenciaAlViajero asistencia = asistenciaRepository.findById(id)
                .orElseThrow(() -> new AsistenciaInvalidaException("Asistencia al viajero no encontrada. ID: " + id));
        asistencia.setDescripcion(asistenciaAlViajero.getDescripcion().trim());
        asistencia.setNombrePlan(asistenciaAlViajero.getNombrePlan().trim());
        asistencia.setPrecio(asistenciaAlViajero.getPrecio());

        return asistenciaRepository.save(asistencia);
    }

    private static void validarAsistencia(AsistenciaAlViajero a) {
        if (a == null || a.getNombrePlan() == null || a.getNombrePlan().trim().length() < 3
                || a.getNombrePlan().trim().length() > 120) {
            throw new IllegalArgumentException("El nombre del plan debe tener entre 3 y 120 caracteres.");
        }
        if (a.getDescripcion() == null || a.getDescripcion().trim().length() < 10
                || a.getDescripcion().trim().length() > 1000) {
            throw new IllegalArgumentException("La descripción del plan debe tener entre 10 y 1000 caracteres.");
        }
        if (a.getPrecio() == null || a.getPrecio().isNaN() || a.getPrecio().isInfinite()
                || a.getPrecio() < 0.0 || a.getPrecio() > 10_000_000.0) {
            throw new IllegalArgumentException("El precio de la asistencia debe ser un monto válido mayor o igual a 0.");
        }
    }


    @Caching(evict = {
            @CacheEvict(value = "asistenciaAlViajero", key = "#id"),
            @CacheEvict(value = "asistenciasAlViajero", key = "'todos'")
    })
    public void eliminarAsistencia(Integer id) {
        asistenciaRepository.deleteById(id);
    }

    @CacheEvict(value = "asistenciasAlViajero", key = "'todos'")
    public void invalidarListaDeAsistenciasAlViajero() {
    }
}

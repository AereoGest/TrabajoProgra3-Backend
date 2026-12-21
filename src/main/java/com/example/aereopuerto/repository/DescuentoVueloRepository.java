package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.DescuentoVuelo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface DescuentoVueloRepository extends JpaRepository<DescuentoVuelo, Integer> {

    List<DescuentoVuelo> findByVueloId(Integer vueloId);

    @Query("""
            SELECT d FROM DescuentoVuelo d
            WHERE d.vuelo.id = :vueloId
              AND d.activo = true
              AND d.fechaInicio <= :hoy
              AND d.fechaFin >= :hoy
            ORDER BY d.porcentaje DESC
            """)
    List<DescuentoVuelo> findVigentesPorVuelo(@Param("vueloId") Integer vueloId, @Param("hoy") LocalDate hoy);

    @Query("""
            SELECT d FROM DescuentoVuelo d
            WHERE d.activo = true
              AND d.fechaInicio <= :hoy
              AND d.fechaFin >= :hoy
            ORDER BY d.porcentaje DESC
            """)
    List<DescuentoVuelo> findAllVigentes(@Param("hoy") LocalDate hoy);

    @Query("""
            SELECT COUNT(d) > 0 FROM DescuentoVuelo d
            WHERE d.vuelo.id = :vueloId
              AND d.activo = true
              AND (:excludeId IS NULL OR d.id <> :excludeId)
              AND d.fechaInicio <= :fechaFin
              AND d.fechaFin >= :fechaInicio
            """)
    boolean existeSolapamientoActivo(@Param("vueloId") Integer vueloId,
                                     @Param("fechaInicio") LocalDate fechaInicio,
                                     @Param("fechaFin") LocalDate fechaFin,
                                     @Param("excludeId") Integer excludeId);

    @Query("""
            SELECT d FROM DescuentoVuelo d
            WHERE d.activo = true
              AND (d.notificadoInicio IS NULL OR d.notificadoInicio = false)
              AND d.fechaInicio <= :hoy
              AND d.fechaFin >= :hoy
            """)
    List<DescuentoVuelo> findVigentesSinNotificarInicio(@Param("hoy") LocalDate hoy);
}

package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.Aeropuerto;
import com.example.aereopuerto.model.Pasaje;
import com.example.aereopuerto.model.enums.EstadoReserva;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public interface PasajeRepository extends JpaRepository<Pasaje, Integer> {
    long countByVueloId(Integer vueloId);

    boolean existsByAsientoId(Integer asientoId);
    List<Pasaje> findByReservaId(Integer reservaId);
    @Query("SELECT p.vuelo.id AS vueloId, COUNT(p) AS cnt FROM Pasaje p WHERE p.vuelo.id IN :ids AND p.reserva.estadoReserva <> com.example.aereopuerto.model.enums.EstadoReserva.CANCELADA GROUP BY p.vuelo.id")
    List<Object[]> countGroupedByVueloIdIn(@Param("ids") List<Integer> ids);

    @Query("""
    SELECT p.asiento.id FROM Pasaje p
    WHERE p.vuelo.id = :vueloId AND p.asiento IS NOT NULL
      AND p.reserva.estadoReserva <> :cancelada
""")
    List<Integer> findAsientosOcupadosPorVuelo(@Param("vueloId") Integer vueloId,
                                               @Param("cancelada") EstadoReserva cancelada);

    @Query("SELECT COUNT(p) FROM Pasaje p WHERE p.vuelo.id = :vueloId AND p.reserva.estadoReserva <> :cancelada")
    long countActivosByVueloId(@Param("vueloId") Integer vueloId,
                               @Param("cancelada") EstadoReserva cancelada);

    @Query("""
    select count(p) > 0
    from Pasaje p
    join p.reserva r
    join p.vuelo v
    where r.persona.id = :personaId
      and r.estadoReserva = :estado
      and v.aeropuertoDestino.id = :aeropuertoId
      and (v.fechaLlegada < :hoy
           or (v.fechaLlegada = :hoy and v.horaLlegada < :ahora))
""")
    boolean haViajadoA(@Param("personaId") Integer personaId,
                       @Param("aeropuertoId") Integer aeropuertoId,
                       @Param("estado") EstadoReserva estado,
                       @Param("hoy") LocalDate hoy,
                       @Param("ahora") LocalTime ahora);

    @Query("""
        select distinct v.aeropuertoDestino
        from Pasaje p
        join p.reserva r
        join p.vuelo v
        where r.persona.id = :personaId
          and r.estadoReserva = :estado
          and (v.fechaLlegada < :hoy
               or (v.fechaLlegada = :hoy and v.horaLlegada < :ahora))
        """)
    List<Aeropuerto> destinosViajados(@Param("personaId") Integer personaId,
                                      @Param("estado") EstadoReserva estado,
                                      @Param("hoy") LocalDate hoy,
                                      @Param("ahora") LocalTime ahora);

    @Query("""
        SELECT COALESCE(SUM(e.peso), 0.0) FROM Pasaje p
        JOIN p.equipajes e
        WHERE p.vuelo.id = :vueloId
          AND p.reserva.estadoReserva <> :cancelada
        """)
    Double sumPesoEquipajeActivoByVueloId(@Param("vueloId") Integer vueloId,
                                          @Param("cancelada") EstadoReserva cancelada);

    @Query("""
        SELECT COALESCE(SUM(e.peso), 0.0) FROM Pasaje p
        JOIN p.equipajes e
        WHERE p.vuelo.id = :vueloId
          AND p.id <> :pasajeIdExcluir
          AND p.reserva.estadoReserva <> :cancelada
        """)
    Double sumPesoEquipajeActivoByVueloIdExcluyendoPasaje(@Param("vueloId") Integer vueloId,
                                                          @Param("pasajeIdExcluir") Integer pasajeIdExcluir,
                                                          @Param("cancelada") EstadoReserva cancelada);
}


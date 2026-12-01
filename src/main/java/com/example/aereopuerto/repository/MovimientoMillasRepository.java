package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.MovimientoMillas;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovimientoMillasRepository extends JpaRepository<MovimientoMillas, Integer> {

    /** Historial de una persona, del más nuevo al más viejo. */
    List<MovimientoMillas> findByPersona_IdOrderByFechaDescIdDesc(Integer personaId);
}

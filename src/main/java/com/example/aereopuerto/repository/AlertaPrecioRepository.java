package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.AlertaPrecio;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AlertaPrecioRepository extends JpaRepository<AlertaPrecio, Integer> {

    List<AlertaPrecio> findByPersonaIdOrderByFechaCreacionDesc(Integer personaId);

    List<AlertaPrecio> findByPersonaIdAndActivaTrueOrderByFechaCreacionDesc(Integer personaId);

    Optional<AlertaPrecio> findByPersonaIdAndVueloId(Integer personaId, Integer vueloId);

    List<AlertaPrecio> findByVueloIdAndActivaTrue(Integer vueloId);
}

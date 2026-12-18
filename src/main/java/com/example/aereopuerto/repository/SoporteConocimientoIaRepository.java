package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.SoporteConocimientoIa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SoporteConocimientoIaRepository extends JpaRepository<SoporteConocimientoIa, Integer> {

    List<SoporteConocimientoIa> findByActivoTrueOrderByIdAsc();

    List<SoporteConocimientoIa> findAllByOrderByIdDesc();
}

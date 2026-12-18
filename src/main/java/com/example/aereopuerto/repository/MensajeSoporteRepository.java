package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.MensajeSoporte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MensajeSoporteRepository extends JpaRepository<MensajeSoporte, Integer> {

    List<MensajeSoporte> findByConversacionIdOrderByFechaEnvioAscIdAsc(Integer conversacionId);
}

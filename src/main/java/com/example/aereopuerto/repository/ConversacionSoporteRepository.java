package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.ConversacionSoporte;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ConversacionSoporteRepository extends JpaRepository<ConversacionSoporte, Integer> {

    List<ConversacionSoporte> findByUsuarioIdOrderByFechaActualizacionDesc(Integer usuarioId);

    List<ConversacionSoporte> findAllByOrderByFechaActualizacionDesc();

    List<ConversacionSoporte> findByEstadoOrderByFechaActualizacionDesc(EstadoConversacionSoporte estado);
}

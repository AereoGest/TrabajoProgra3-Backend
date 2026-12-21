package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.AceptacionLegal;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AceptacionLegalRepository extends JpaRepository<AceptacionLegal, Integer> {
    List<AceptacionLegal> findByUsuarioIdOrderByFechaAceptacionDesc(Integer userId);
    Optional<AceptacionLegal> findFirstByUsuarioIdAndTipoOrderByVersionAceptadaDesc(Integer userId, TipoDocumentoLegal tipo);
    boolean existsByUsuarioIdAndDocumentoId(Integer userId, Integer documentoId);
    void deleteByUsuarioId(Integer userId);
}

package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.DocumentoLegal;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DocumentoLegalRepository extends JpaRepository<DocumentoLegal, Integer> {
    Optional<DocumentoLegal> findFirstByTipoAndActivoTrueOrderByVersionDesc(TipoDocumentoLegal tipo);
    List<DocumentoLegal> findByActivoTrueOrderByTipoAsc();
    List<DocumentoLegal> findByTipoOrderByVersionDesc(TipoDocumentoLegal tipo);
    Optional<DocumentoLegal> findFirstByTipoOrderByVersionDesc(TipoDocumentoLegal tipo);
}

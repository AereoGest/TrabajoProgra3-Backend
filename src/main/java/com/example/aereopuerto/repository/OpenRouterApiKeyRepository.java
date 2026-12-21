package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.OpenRouterApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface OpenRouterApiKeyRepository extends JpaRepository<OpenRouterApiKey, Integer> {
    List<OpenRouterApiKey> findAllByOrderByPrioridadAscIdAsc();
    List<OpenRouterApiKey> findByActivaTrueOrderByPrioridadAscIdAsc();
}

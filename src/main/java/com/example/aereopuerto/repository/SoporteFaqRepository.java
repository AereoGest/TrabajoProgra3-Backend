package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.SoporteFaq;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SoporteFaqRepository extends JpaRepository<SoporteFaq, Integer> {

    List<SoporteFaq> findByActivaTrueOrderByOrdenAscIdAsc();

    List<SoporteFaq> findAllByOrderByOrdenAscIdAsc();
}

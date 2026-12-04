package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.Review;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    @EntityGraph(attributePaths = {"user", "user.persona", "fotos"})
    List<Review> findByDestinoIdOrderByFechaDesc(Integer aeropuertoId);
    Boolean existsByUserIdAndDestinoId(Integer userID, Integer aeropuertoId);
}

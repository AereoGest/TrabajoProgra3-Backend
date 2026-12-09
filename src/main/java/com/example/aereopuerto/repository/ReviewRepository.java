package com.example.aereopuerto.repository;

import com.example.aereopuerto.model.Review;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    @EntityGraph(attributePaths = {"user", "user.persona", "destino", "fotos"})
    List<Review> findByDestinoIdOrderByFechaDesc(Integer aeropuertoId);

    Boolean existsByUserIdAndDestinoId(Integer userID, Integer aeropuertoId);

    @Query("select r.destino.id from Review r where r.user.id = :userId")
    List<Integer> destinosOpinados(@Param("userId") Integer userId);

    List<Review> findAllByOrderByFechaDesc();
}

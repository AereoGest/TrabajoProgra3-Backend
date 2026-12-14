package com.example.aereopuerto.model;

import com.example.aereopuerto.auth.entity.User;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name= "reviews",
            uniqueConstraints = @UniqueConstraint(columnNames = {"user_id", "aeropuerto_id"}))
@Getter @Setter

public class Review {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="aeropuerto_id")
    private Aeropuerto destino;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name="user_id")
    private User user;

    @Column(nullable = false)
    private int puntuacion;

    @Column(length=1000)
    private String comentario;

    @ElementCollection
    @CollectionTable(name = "review_fotos", joinColumns = @JoinColumn(name = "review_id"))
    @Column(name = "url")
    private List<String> fotos = new ArrayList<>();

    @Column(nullable = false)
    private LocalDateTime fecha = LocalDateTime.now();

    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean moderada = false;
}

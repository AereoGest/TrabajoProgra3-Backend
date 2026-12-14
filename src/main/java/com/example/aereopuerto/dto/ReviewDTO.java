package com.example.aereopuerto.dto;

import java.time.LocalDateTime;
import java.util.List;

public record ReviewDTO(Long id, String autor, int puntuacion,
                        String comentario, List<String>fotos, LocalDateTime fecha,
                        Integer destinoId, String destino, boolean moderada) { }

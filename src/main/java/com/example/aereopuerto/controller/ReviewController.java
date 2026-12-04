package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.DestinoDTO;
import com.example.aereopuerto.dto.ReviewDTO;
import com.example.aereopuerto.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class ReviewController {
    private final ReviewService reviewService;

    @GetMapping("/destinos")
    public List<DestinoDTO> destinos() {
        return reviewService.todosLosDestinos();
    }

    @GetMapping("/destinos/{id}/reviews")
    public List<ReviewDTO> listar(@PathVariable Integer id) {
        return reviewService.listar(id);
    }

    @GetMapping("/mis-destinos-viajados")
    @PreAuthorize("isAuthenticated()")
    public List<DestinoDTO> misDestinos(Authentication auth) {
        return reviewService.destinosViajados(auth.getName());
    }

    @PostMapping(value = "/destinos/{id}/reviews", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ReviewDTO crear(@PathVariable Integer id,
                           @RequestParam int puntuacion,
                           @RequestParam(required = false) String comentario,
                           @RequestParam(required = false) List<MultipartFile> fotos,
                           Authentication auth) {
        return reviewService.crear(id, auth.getName(), puntuacion, comentario, fotos);
    }

}

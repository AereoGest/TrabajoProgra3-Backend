package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.DestinoDTO;
import com.example.aereopuerto.dto.DestinoViajadoDTO;
import com.example.aereopuerto.dto.ModeracionRequest;
import com.example.aereopuerto.dto.ReviewDTO;
import com.example.aereopuerto.service.ReviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
@RequestMapping("/api/reviews")
@RestController
@RequiredArgsConstructor
public class ReviewController {
    private final ReviewService reviewService;

    @GetMapping("/todas")
    public List<ReviewDTO> todas() {
        return reviewService.listarTodas();
    }

    @GetMapping("/destinos")
    public List<DestinoDTO> destinos() {
        return reviewService.todosLosDestinos();
    }

    @GetMapping("/destinos/{id}/ver-reviews")
    public List<ReviewDTO> listar(@PathVariable Integer id) {
        return reviewService.listar(id);
    }

    @GetMapping("/mis-destinos-viajados")
    @PreAuthorize("isAuthenticated()")
    public List<DestinoViajadoDTO> misDestinos(Authentication auth) {
        return reviewService.destinosViajados(auth.getName());
    }

    @PostMapping(value = "/destinos/{id}/realizar-review", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("isAuthenticated()")
    public ReviewDTO crear(@PathVariable Integer id,
                           @RequestParam int puntuacion,
                           @RequestParam(required = false) String comentario,
                           @RequestParam(required = false) List<MultipartFile> fotos,
                           Authentication auth) {
        return reviewService.crear(id, auth.getName(), puntuacion, comentario, fotos);
    }

    @PutMapping("/{id}/moderar")
    @PreAuthorize("hasRole('ADMIN')")
    public ReviewDTO moderar(@PathVariable Long id, @RequestBody ModeracionRequest req) {
        return reviewService.moderar(id, req);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> eliminar(@PathVariable Long id) {
        reviewService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

}

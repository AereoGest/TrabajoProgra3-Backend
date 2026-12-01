package com.example.aereopuerto.controller;

import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.dto.MillasDTO;
import com.example.aereopuerto.service.MillasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/millas")
@RequiredArgsConstructor
@Tag(name = "Millas", description = "Programa de millas: saldo e historial")
public class MillasController {

    private final MillasService millasService;

    @Operation(summary = "Ver mis millas (SCRUM-75)",
            description = "Saldo de millas del usuario logueado y el historial de movimientos (sumadas, canjeadas, devueltas, restadas).",
            security = @SecurityRequirement(name = "bearerAuth"))
    @GetMapping("/mi-saldo")
    public ResponseEntity<MillasDTO> miSaldo(@AuthenticationPrincipal User usuarioAutenticado) {
        return ResponseEntity.ok(millasService.obtenerMisMillas(usuarioAutenticado));
    }
}

package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.AceptarLegalRequest;
import com.example.aereopuerto.dto.DocumentoLegalResponse;
import com.example.aereopuerto.dto.EstadoLegalUsuarioResponse;
import com.example.aereopuerto.service.DocumentoLegalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/legal")
@RequiredArgsConstructor
@Tag(name = "Documentos Legales", description = "Términos, condiciones, políticas de privacidad y registro de aceptación por usuario")
public class LegalController {

    private final DocumentoLegalService documentoLegalService;

    @Operation(summary = "Consultar documentos legales vigentes")
    @GetMapping("/vigentes")
    public ResponseEntity<List<DocumentoLegalResponse>> obtenerVigentes() {
        return ResponseEntity.ok(documentoLegalService.obtenerVigentes());
    }

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consultar estado de aceptación legal del usuario autenticado")
    @GetMapping("/estado")
    public ResponseEntity<EstadoLegalUsuarioResponse> obtenerEstado(Authentication authentication) {
        return ResponseEntity.ok(documentoLegalService.obtenerEstadoUsuario(authentication.getName()));
    }

    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Registrar aceptación de las versiones vigentes de Términos y Política de Privacidad")
    @PostMapping("/aceptar")
    public ResponseEntity<EstadoLegalUsuarioResponse> aceptarVigentes(
            Authentication authentication,
            @RequestBody(required = false) AceptarLegalRequest request) {
        return ResponseEntity.ok(documentoLegalService.aceptarVigentes(authentication.getName(), request));
    }
}

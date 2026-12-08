package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.AlertaPrecioEstadoRequest;
import com.example.aereopuerto.dto.AlertaPrecioRequest;
import com.example.aereopuerto.dto.AlertaPrecioResponse;
import com.example.aereopuerto.service.AlertaPrecioService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/alertas-precio")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
@Tag(name = "Alertas de Precio", description = "Gestión y consulta de alertas de precio por vuelo")
public class AlertaPrecioController {

    private final AlertaPrecioService alertaPrecioService;

    @Operation(summary = "Listar todas las alertas de precio del usuario autenticado")
    @GetMapping
    public ResponseEntity<List<AlertaPrecioResponse>> obtenerMisAlertas(Authentication authentication) {
        return ResponseEntity.ok(alertaPrecioService.obtenerMisAlertas(authentication.getName()));
    }

    @Operation(summary = "Listar las alertas de precio activas del usuario autenticado")
    @GetMapping("/activas")
    public ResponseEntity<List<AlertaPrecioResponse>> obtenerMisAlertasActivas(Authentication authentication) {
        return ResponseEntity.ok(alertaPrecioService.obtenerMisAlertasActivas(authentication.getName()));
    }

    @Operation(summary = "Crear o actualizar una alerta de precio para un vuelo específico")
    @PostMapping("/vuelos/{vueloId}")
    public ResponseEntity<AlertaPrecioResponse> crearOActualizar(
            @PathVariable Integer vueloId,
            @RequestBody(required = false) AlertaPrecioRequest request,
            Authentication authentication) {
        AlertaPrecioResponse creada = alertaPrecioService.crearOActualizar(authentication.getName(), vueloId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @Operation(summary = "Actualizar configuración de una alerta de precio propia")
    @PutMapping("/{id}")
    public ResponseEntity<AlertaPrecioResponse> actualizar(
            @PathVariable Integer id,
            @RequestBody AlertaPrecioRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(alertaPrecioService.actualizar(authentication.getName(), id, request));
    }

    @Operation(summary = "Activar o pausar una alerta de precio propia")
    @PatchMapping("/{id}/estado")
    public ResponseEntity<AlertaPrecioResponse> cambiarEstado(
            @PathVariable Integer id,
            @RequestBody AlertaPrecioEstadoRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(alertaPrecioService.cambiarEstado(
                authentication.getName(), id, request != null ? request.getActiva() : null));
    }

    @Operation(summary = "Eliminar una alerta de precio propia")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id, Authentication authentication) {
        alertaPrecioService.eliminar(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}

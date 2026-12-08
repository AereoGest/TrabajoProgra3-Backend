package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.DescuentoVueloRequest;
import com.example.aereopuerto.dto.DescuentoVueloResponse;
import com.example.aereopuerto.service.DescuentoVueloService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/descuentos")
@RequiredArgsConstructor
@Tag(name = "Descuentos de Vuelos", description = "Gestión administrativa de promociones y descuentos sobre vuelos específicos")
public class DescuentoVueloController {

    private final DescuentoVueloService descuentoService;

    @Operation(summary = "Listar descuentos vigentes públicos")
    @GetMapping("/vigentes")
    public ResponseEntity<List<DescuentoVueloResponse>> obtenerVigentes() {
        return ResponseEntity.ok(descuentoService.obtenerVigentes());
    }

    @Operation(summary = "Consultar descuento vigente de un vuelo específico")
    @GetMapping("/vuelo/{vueloId}")
    public ResponseEntity<DescuentoVueloResponse> obtenerVigentePorVuelo(@PathVariable Integer vueloId) {
        return descuentoService.obtenerVigenteResponsePorVuelo(vueloId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar todos los descuentos (Admin)")
    @GetMapping
    public ResponseEntity<List<DescuentoVueloResponse>> obtenerTodos() {
        return ResponseEntity.ok(descuentoService.obtenerTodos());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Obtener descuento por ID (Admin)")
    @GetMapping("/{id}")
    public ResponseEntity<DescuentoVueloResponse> obtenerPorId(@PathVariable Integer id) {
        return ResponseEntity.ok(descuentoService.obtenerPorId(id));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear descuento sobre un vuelo específico (Admin)")
    @PostMapping
    public ResponseEntity<DescuentoVueloResponse> crear(@Valid @RequestBody DescuentoVueloRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(descuentoService.crear(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modificar descuento existente (Admin)")
    @PutMapping("/{id}")
    public ResponseEntity<DescuentoVueloResponse> actualizar(
            @PathVariable Integer id,
            @Valid @RequestBody DescuentoVueloRequest request) {
        return ResponseEntity.ok(descuentoService.actualizar(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar descuento existente (Admin)")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> eliminar(@PathVariable Integer id) {
        descuentoService.eliminar(id);
        return ResponseEntity.noContent().build();
    }
}

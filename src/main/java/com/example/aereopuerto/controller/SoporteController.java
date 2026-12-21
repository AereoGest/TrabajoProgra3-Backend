package com.example.aereopuerto.controller;

import com.example.aereopuerto.dto.CambiarEstadoConversacionRequest;
import com.example.aereopuerto.dto.ConversacionSoporteDetalleResponse;
import com.example.aereopuerto.dto.ConversacionSoporteResumenResponse;
import com.example.aereopuerto.dto.CrearConversacionSoporteRequest;
import com.example.aereopuerto.dto.DocumentoLegalRequest;
import com.example.aereopuerto.dto.DocumentoLegalResponse;
import com.example.aereopuerto.dto.EnviarMensajeSoporteRequest;
import com.example.aereopuerto.dto.MensajeSoporteResponse;
import com.example.aereopuerto.dto.OpenRouterApiKeyRequest;
import com.example.aereopuerto.dto.OpenRouterApiKeyResponse;
import com.example.aereopuerto.dto.SoporteConocimientoRequest;
import com.example.aereopuerto.dto.SoporteConocimientoResponse;
import com.example.aereopuerto.dto.SoporteFaqRequest;
import com.example.aereopuerto.dto.SoporteFaqResponse;
import com.example.aereopuerto.dto.SoporteIaChatRequest;
import com.example.aereopuerto.dto.SoporteIaChatResponse;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import com.example.aereopuerto.service.DocumentoLegalService;
import com.example.aereopuerto.service.OpenRouterKeyService;
import com.example.aereopuerto.service.SoporteChatService;
import com.example.aereopuerto.service.SoporteFaqService;
import com.example.aereopuerto.service.SoporteIaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/soporte")
@RequiredArgsConstructor
@Tag(name = "Soporte", description = "Preguntas frecuentes administrables, asistente automático con IA y chat de soporte con personal autorizado")
public class SoporteController {

    private final SoporteFaqService faqService;
    private final SoporteChatService chatService;
    private final SoporteIaService iaService;
    private final OpenRouterKeyService openRouterKeyService;
    private final DocumentoLegalService documentoLegalService;

    // ───────────────────────── Público: FAQs activas & Asistente IA ─────────────────────────

    @Operation(summary = "Listar preguntas frecuentes activas", description = "Devuelve las preguntas frecuentes activas persistidas en la base de datos.")
    @ApiResponse(responseCode = "200", description = "Lista de FAQs obtenida correctamente")
    @GetMapping("/faqs")
    public ResponseEntity<List<SoporteFaqResponse>> listarFaqsActivas() {
        return ResponseEntity.ok(faqService.listarActivas());
    }

    @Operation(summary = "Consultar al asistente automático con IA", description = "Responde dudas usando OpenRouter (o respaldo local) con contexto estrictamente público de vuelos, promociones, equipajes, asistencias y FAQs.")
    @ApiResponses(value = {
            @ApiResponse(responseCode = "200", description = "Respuesta generada correctamente"),
            @ApiResponse(responseCode = "400", description = "Mensaje vacío o inválido")
    })
    @PostMapping("/ia/chat")
    public ResponseEntity<SoporteIaChatResponse> consultarIa(@RequestBody SoporteIaChatRequest request) {
        return ResponseEntity.ok(iaService.responder(request));
    }

    // ───────────────────────── Usuario autenticado: Chat con soporte humano ─────────────────────────

    @PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
    @Operation(summary = "Crear una conversación de soporte humano")
    @PostMapping("/conversaciones")
    public ResponseEntity<ConversacionSoporteDetalleResponse> crearConversacion(
            @RequestBody CrearConversacionSoporteRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chatService.crearConversacion(authentication.getName(), request));
    }

    @PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
    @Operation(summary = "Listar las conversaciones de soporte del usuario autenticado")
    @GetMapping("/conversaciones/mias")
    public ResponseEntity<List<ConversacionSoporteResumenResponse>> listarMisConversaciones(Authentication authentication) {
        return ResponseEntity.ok(chatService.listarMisConversaciones(authentication.getName()));
    }

    @PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
    @Operation(summary = "Obtener detalle y mensajes de una conversación de soporte")
    @GetMapping("/conversaciones/{id}")
    public ResponseEntity<ConversacionSoporteDetalleResponse> obtenerConversacion(
            @PathVariable Integer id,
            Authentication authentication) {
        return ResponseEntity.ok(chatService.obtenerDetalle(authentication.getName(), id));
    }

    @PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
    @Operation(summary = "Enviar un mensaje como titular de la conversación")
    @PostMapping("/conversaciones/{id}/mensajes")
    public ResponseEntity<MensajeSoporteResponse> enviarMensajeUsuario(
            @PathVariable Integer id,
            @RequestBody EnviarMensajeSoporteRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chatService.enviarMensajeUsuario(
                        authentication.getName(), id, request != null ? request.getContenido() : null));
    }

    @PreAuthorize("hasAnyRole('USUARIO', 'EMPLEADO', 'ADMIN')")
    @Operation(summary = "Cambiar estado de una conversación (cerrar/reabrir o actualizar por staff)")
    @PatchMapping("/conversaciones/{id}/estado")
    public ResponseEntity<ConversacionSoporteResumenResponse> cambiarEstado(
            @PathVariable Integer id,
            @RequestBody CambiarEstadoConversacionRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(chatService.cambiarEstado(
                authentication.getName(), id, request != null ? request.getEstado() : null));
    }

    // ───────────────────────── Staff (EMPLEADO / ADMIN): Bandeja de atención humana ─────────────────────────

    @PreAuthorize("hasAnyRole('EMPLEADO', 'ADMIN')")
    @Operation(summary = "Listar conversaciones de soporte para el personal de atención")
    @GetMapping("/staff/conversaciones")
    public ResponseEntity<List<ConversacionSoporteResumenResponse>> listarConversacionesStaff(
            @RequestParam(required = false) EstadoConversacionSoporte estado) {
        return ResponseEntity.ok(chatService.listarParaStaff(estado));
    }

    @PreAuthorize("hasAnyRole('EMPLEADO', 'ADMIN')")
    @Operation(summary = "Tomar una conversación de soporte como agente asignado")
    @PostMapping("/staff/conversaciones/{id}/tomar")
    public ResponseEntity<ConversacionSoporteDetalleResponse> tomarConversacion(
            @PathVariable Integer id,
            Authentication authentication) {
        return ResponseEntity.ok(chatService.tomarConversacion(authentication.getName(), id));
    }

    @PreAuthorize("hasAnyRole('EMPLEADO', 'ADMIN')")
    @Operation(summary = "Responder una conversación de soporte como personal autorizado")
    @PostMapping("/staff/conversaciones/{id}/responder")
    public ResponseEntity<MensajeSoporteResponse> responderStaff(
            @PathVariable Integer id,
            @RequestBody EnviarMensajeSoporteRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(chatService.responderComoStaff(
                        authentication.getName(), id, request != null ? request.getContenido() : null));
    }

    // ───────────────────────── Admin (ADMIN): ABM de FAQs y Conocimiento para IA ─────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar todas las FAQs (activas e inactivas) para administración")
    @GetMapping("/admin/faqs")
    public ResponseEntity<List<SoporteFaqResponse>> listarTodasFaqs() {
        return ResponseEntity.ok(faqService.listarTodas());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear una pregunta frecuente en la base de datos")
    @PostMapping("/admin/faqs")
    public ResponseEntity<SoporteFaqResponse> crearFaq(@RequestBody SoporteFaqRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(faqService.crearFaq(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Modificar una pregunta frecuente existente")
    @PutMapping("/admin/faqs/{id}")
    public ResponseEntity<SoporteFaqResponse> actualizarFaq(
            @PathVariable Integer id,
            @RequestBody SoporteFaqRequest request) {
        return ResponseEntity.ok(faqService.actualizarFaq(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar una pregunta frecuente")
    @DeleteMapping("/admin/faqs/{id}")
    public ResponseEntity<Void> eliminarFaq(@PathVariable Integer id) {
        faqService.eliminarFaq(id);
        return ResponseEntity.noContent().build();
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar entradas de conocimiento personalizado para el asistente IA")
    @GetMapping("/admin/conocimiento")
    public ResponseEntity<List<SoporteConocimientoResponse>> listarConocimiento() {
        return ResponseEntity.ok(faqService.listarConocimiento());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Crear una entrada de conocimiento personalizado para el asistente IA")
    @PostMapping("/admin/conocimiento")
    public ResponseEntity<SoporteConocimientoResponse> crearConocimiento(@RequestBody SoporteConocimientoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(faqService.crearConocimiento(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar una entrada de conocimiento personalizado para el asistente IA")
    @PutMapping("/admin/conocimiento/{id}")
    public ResponseEntity<SoporteConocimientoResponse> actualizarConocimiento(
            @PathVariable Integer id,
            @RequestBody SoporteConocimientoRequest request) {
        return ResponseEntity.ok(faqService.actualizarConocimiento(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar una entrada de conocimiento personalizado para el asistente IA")
    @DeleteMapping("/admin/conocimiento/{id}")
    public ResponseEntity<Void> eliminarConocimiento(@PathVariable Integer id) {
        faqService.eliminarConocimiento(id);
        return ResponseEntity.noContent().build();
    }

    // ───────────────────────── Admin (ADMIN): Gestión de API Keys de IA ─────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar claves configuradas del asistente IA (enmascaradas)")
    @GetMapping("/admin/ia-keys")
    public ResponseEntity<List<OpenRouterApiKeyResponse>> listarClavesIa() {
        return ResponseEntity.ok(openRouterKeyService.listarTodas());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Registrar una nueva API Key del asistente IA")
    @PostMapping("/admin/ia-keys")
    public ResponseEntity<OpenRouterApiKeyResponse> crearClaveIa(@RequestBody OpenRouterApiKeyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(openRouterKeyService.crear(request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Actualizar etiqueta, prioridad, estado o rotar el valor de una API Key")
    @PutMapping("/admin/ia-keys/{id}")
    public ResponseEntity<OpenRouterApiKeyResponse> actualizarClaveIa(
            @PathVariable Integer id,
            @RequestBody OpenRouterApiKeyRequest request) {
        return ResponseEntity.ok(openRouterKeyService.actualizar(id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Activar o desactivar individualmente una API Key")
    @PatchMapping("/admin/ia-keys/{id}/estado")
    public ResponseEntity<OpenRouterApiKeyResponse> cambiarEstadoClaveIa(
            @PathVariable Integer id,
            @RequestBody java.util.Map<String, Boolean> body) {
        Boolean activa = body != null ? body.get("activa") : null;
        return ResponseEntity.ok(openRouterKeyService.cambiarEstadoActiva(id, activa));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Eliminar una API Key configurada")
    @DeleteMapping("/admin/ia-keys/{id}")
    public ResponseEntity<Void> eliminarClaveIa(@PathVariable Integer id) {
        openRouterKeyService.eliminar(id);
        return ResponseEntity.noContent().build();
    }

    // ───────────────────────── Admin (ADMIN): Términos, Condiciones y Privacidad ─────────────────────────

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Listar documentos legales vigentes e historial de versiones")
    @GetMapping("/admin/legal")
    public ResponseEntity<List<DocumentoLegalResponse>> listarDocumentosLegales() {
        return ResponseEntity.ok(documentoLegalService.listarHistorialAdmin());
    }

    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Publicar una nueva versión de Términos y Condiciones o Política de Privacidad")
    @PutMapping("/admin/legal/{tipo}")
    public ResponseEntity<DocumentoLegalResponse> publicarDocumentoLegal(
            @PathVariable TipoDocumentoLegal tipo,
            @RequestBody DocumentoLegalRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(documentoLegalService.publicarNuevaVersion(
                tipo, request, authentication != null ? authentication.getName() : "admin"));
    }
}

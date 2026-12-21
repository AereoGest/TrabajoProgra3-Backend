package com.example.aereopuerto.config;

import com.example.aereopuerto.auth.service.JwtService;
import com.example.aereopuerto.controller.SoporteController;
import com.example.aereopuerto.dto.ConversacionSoporteDetalleResponse;
import com.example.aereopuerto.dto.SoporteFaqResponse;
import com.example.aereopuerto.dto.SoporteIaChatResponse;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.service.DocumentoLegalService;
import com.example.aereopuerto.service.OpenRouterKeyService;
import com.example.aereopuerto.service.SoporteChatService;
import com.example.aereopuerto.service.SoporteFaqService;
import com.example.aereopuerto.service.SoporteIaService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = SoporteController.class)
@Import({SecurityConfig.class, JwtAuthenticationFilter.class})
class SoporteAuthorizationTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private SoporteFaqService faqService;

    @MockitoBean
    private SoporteChatService chatService;

    @MockitoBean
    private SoporteIaService iaService;

    @MockitoBean
    private OpenRouterKeyService openRouterKeyService;

    @MockitoBean
    private DocumentoLegalService documentoLegalService;

    @MockitoBean
    private JwtService jwtService;

    @MockitoBean
    private UserDetailsService userDetailsService;

    @MockitoBean
    private AuthenticationProvider authenticationProvider;

    @Test
    @DisplayName("GET /api/soporte/faqs y POST /api/soporte/ia/chat son públicos")
    void endpointsPublicos_devuelven200() throws Exception {
        when(faqService.listarActivas()).thenReturn(List.of());
        when(iaService.responder(any())).thenReturn(
                SoporteIaChatResponse.builder().respuesta("Hola").proveedor("ASISTENTE_LOCAL").build());

        mockMvc.perform(get("/api/soporte/faqs")).andExpect(status().isOk());
        mockMvc.perform(post("/api/soporte/ia/chat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"mensaje\":\"Hola\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.respuesta").value("Hola"));
    }

    @Test
    @DisplayName("Chat humano requiere autenticación: 401 sin sesión y 201 con USUARIO")
    void conversaciones_requiereAutenticacion() throws Exception {
        mockMvc.perform(post("/api/soporte/conversaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asunto\":\"Duda\",\"mensajeInicial\":\"Hola\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "cliente@test.com", roles = "USUARIO")
    @DisplayName("USUARIO puede abrir conversación pero no acceder a endpoints de staff ni admin")
    void usuario_permisosAdecuados() throws Exception {
        when(chatService.crearConversacion(eq("cliente@test.com"), any()))
                .thenReturn(ConversacionSoporteDetalleResponse.builder()
                        .id(1).asunto("Duda").estado(EstadoConversacionSoporte.ABIERTA).mensajes(List.of()).build());

        mockMvc.perform(post("/api/soporte/conversaciones")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"asunto\":\"Duda\",\"mensajeInicial\":\"Hola\"}"))
                .andExpect(status().isCreated());

        mockMvc.perform(get("/api/soporte/staff/conversaciones"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/soporte/admin/faqs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"P\",\"respuesta\":\"R\",\"categoria\":\"C\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "emp@test.com", roles = "EMPLEADO")
    @DisplayName("EMPLEADO puede ver bandeja de staff pero no administrar FAQs")
    void empleado_puedeStaffPeroNoAdmin() throws Exception {
        when(chatService.listarParaStaff(any())).thenReturn(List.of());

        mockMvc.perform(get("/api/soporte/staff/conversaciones")).andExpect(status().isOk());
        mockMvc.perform(post("/api/soporte/admin/faqs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"P\",\"respuesta\":\"R\",\"categoria\":\"C\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin@test.com", roles = "ADMIN")
    @DisplayName("ADMIN puede crear FAQs y acceder a bandeja de staff")
    void admin_accesoCompleto() throws Exception {
        when(faqService.crearFaq(any())).thenReturn(SoporteFaqResponse.builder().id(1).pregunta("P").build());
        when(chatService.listarParaStaff(any())).thenReturn(List.of());

        mockMvc.perform(post("/api/soporte/admin/faqs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"P\",\"respuesta\":\"R\",\"categoria\":\"C\"}"))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/soporte/staff/conversaciones")).andExpect(status().isOk());
    }
}

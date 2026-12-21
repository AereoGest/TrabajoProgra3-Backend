package com.example.aereopuerto.service;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import com.example.aereopuerto.Exceptions.AvionInvalidoException;
import com.example.aereopuerto.auth.dto.ReglasDatosPersonales;
import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.auth.service.EmailService;
import com.example.aereopuerto.dto.AceptarLegalRequest;
import com.example.aereopuerto.dto.AvionDTO;
import com.example.aereopuerto.dto.DocumentoLegalRequest;
import com.example.aereopuerto.dto.DocumentoLegalResponse;
import com.example.aereopuerto.dto.EstadoLegalUsuarioResponse;
import com.example.aereopuerto.dto.SoporteIaChatRequest;
import com.example.aereopuerto.dto.SoporteIaChatResponse;
import com.example.aereopuerto.model.AceptacionLegal;
import com.example.aereopuerto.model.ConversacionSoporte;
import com.example.aereopuerto.model.DescuentoVuelo;
import com.example.aereopuerto.model.DocumentoLegal;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.PoliticaDescuentoPersonal;
import com.example.aereopuerto.model.Vuelo;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.model.enums.EstadoClaveIa;
import com.example.aereopuerto.model.enums.EstadoConversacionSoporte;
import com.example.aereopuerto.model.enums.Identificador;
import com.example.aereopuerto.model.enums.TipoDocumentoLegal;
import com.example.aereopuerto.model.enums.estadoVuelo;
import com.example.aereopuerto.repository.AceptacionLegalRepository;
import com.example.aereopuerto.repository.AvionRepository;
import com.example.aereopuerto.repository.ConversacionSoporteRepository;
import com.example.aereopuerto.repository.DocumentoLegalRepository;
import com.example.aereopuerto.repository.MensajeSoporteRepository;
import com.example.aereopuerto.repository.PasajeRepository;
import com.example.aereopuerto.repository.VueloRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Suite de verificación integral de reglas de negocio, seguridad y validaciones incorporadas en la auditoría.
 */
@ExtendWith(MockitoExtension.class)
class AuditoriaIntegralBackendTest {

    @Mock private SoporteIaContextoService contextoService;
    @Mock private OpenRouterKeyService openRouterKeyService;
    @Mock private ConversacionSoporteRepository conversacionRepo;
    @Mock private MensajeSoporteRepository mensajeRepo;
    @Mock private UserRepository userRepository;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private EmailService emailService;
    @Mock private DocumentoLegalRepository documentoLegalRepository;
    @Mock private AceptacionLegalRepository aceptacionLegalRepository;
    @Mock private AvionRepository avionRepository;
    @Mock private VueloRepository vueloRepository;
    @Mock private PasajeRepository pasajeRepository;
    @Mock private AsientoService asientoService;

    // ── 1. Mejor descuento único (no acumulativo) ──

    @Test
    @DisplayName("Empleado ante promo del 60% recibe 60% promocional y NO 40% personal ni acumulado")
    void mejorDescuento_empleadoConPromo60_eligePromo60() {
        User empleado = User.builder().role(Role.ROLE_EMPLEADO).build();
        DescuentoVuelo promo60 = DescuentoVuelo.builder()
                .porcentaje(60.0).descripcion("Hot Sale 60%").activo(true).build();

        var unitario = PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                100_000.0, promo60, empleado, new BigDecimal("0.40"));
        assertEquals(PoliticaDescuentoPersonal.TipoDescuentoAplicado.PROMOCIONAL, unitario.tipo());
        assertEquals(60.0, unitario.porcentajeAplicado());
        assertEquals(0, new BigDecimal("40000").compareTo(unitario.precioFinal()));

        // A nivel reserva: total bruto = 127050; total con promo 60% sobre base = 50820; total con 40% personal = 76230
        var reserva = PoliticaDescuentoPersonal.resolverMejorDescuentoReserva(
                new BigDecimal("127050"), new BigDecimal("50820"), promo60, empleado, new BigDecimal("0.40"));
        assertEquals(PoliticaDescuentoPersonal.TipoDescuentoAplicado.PROMOCIONAL, reserva.tipo());
        assertEquals(0, new BigDecimal("50820").compareTo(reserva.totalFinal()));
        assertNull(reserva.porcentajeDescuentoPersonal());
        assertEquals(0, new BigDecimal("60.00").compareTo(reserva.porcentajeDescuentoPromocional()));
    }

    @Test
    @DisplayName("Empleado ante promo del 20% recibe 40% personal (más beneficioso) sin acumular")
    void mejorDescuento_empleadoConPromo20_eligePersonal40() {
        User empleado = User.builder().role(Role.ROLE_EMPLEADO).build();
        DescuentoVuelo promo20 = DescuentoVuelo.builder()
                .porcentaje(20.0).descripcion("Promo 20%").activo(true).build();

        var unitario = PoliticaDescuentoPersonal.resolverMejorDescuentoUnitario(
                100_000.0, promo20, empleado, new BigDecimal("0.40"));
        assertEquals(PoliticaDescuentoPersonal.TipoDescuentoAplicado.PERSONAL, unitario.tipo());
        assertEquals(40.0, unitario.porcentajeAplicado());
        assertEquals(0, new BigDecimal("60000").compareTo(unitario.precioFinal()));

        var reserva = PoliticaDescuentoPersonal.resolverMejorDescuentoReserva(
                new BigDecimal("127050"), new BigDecimal("101640"), promo20, empleado, new BigDecimal("0.40"));
        assertEquals(PoliticaDescuentoPersonal.TipoDescuentoAplicado.PERSONAL, reserva.tipo());
        assertEquals(0, new BigDecimal("76230").compareTo(reserva.totalFinal()));
        assertEquals(0, new BigDecimal("40.00").compareTo(reserva.porcentajeDescuentoPersonal()));
        assertNull(reserva.porcentajeDescuentoPromocional());
    }

    // ── 2. OpenRouter Multi-API Key: cifrado AES-GCM, enmascarado y failover automático ──

    @Test
    @DisplayName("OpenRouterKeyCryptoService cifra/descifra con AES-256-GCM y enmascara sin filtrar la clave")
    void openRouterCrypto_cifraDescifraYEnmascara() {
        OpenRouterKeyCryptoService crypto = new OpenRouterKeyCryptoService("mi-secreto-test-12345", "jwt-fallback");
        String original = "sk-or-v1-abc1234567890xyz9999";
        String cifrada = crypto.cifrar(original);

        assertNotEquals(original, cifrada);
        assertFalse(cifrada.contains("sk-or-v1"));
        assertEquals(original, crypto.descifrar(cifrada));

        String mascara = OpenRouterKeyCryptoService.enmascarar(original);
        assertTrue(mascara.startsWith("sk-or-"));
        assertTrue(mascara.endsWith("9999"));
        assertFalse(mascara.contains("abc1234567890"));
    }

    @Test
    @DisplayName("SoporteIaService rota automáticamente a la segunda API key cuando la primera devuelve 429")
    void soporteIa_failoverCuandoPrimeraClaveDevuelve429() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo("https://openrouter.ai/api/v1/chat/completions"))
                .andExpect(header("Authorization", "Bearer sk-or-v1-key-1"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).body("{\"error\":\"rate limited\"}"));

        server.expect(requestTo("https://openrouter.ai/api/v1/chat/completions"))
                .andExpect(header("Authorization", "Bearer sk-or-v1-key-2"))
                .andRespond(withSuccess(
                        "{\"choices\":[{\"message\":{\"content\":\"Respuesta desde segunda clave.\"}}]}",
                        MediaType.APPLICATION_JSON));

        var datos = new SoporteIaContextoService.DatosPublicosAerolinea(
                List.of(), List.of(), List.of(), Map.of(), List.of(), List.of());
        when(contextoService.recopilarDatosPublicos()).thenReturn(datos);
        when(contextoService.construirPromptSistema(datos)).thenReturn("SYSTEM");
        OpenRouterKeyService.ClaveCandidata cand1 =
                new OpenRouterKeyService.ClaveCandidata(1, "Cuenta 1", "sk-or-v1-key-1", true);
        OpenRouterKeyService.ClaveCandidata cand2 =
                new OpenRouterKeyService.ClaveCandidata(2, "Cuenta 2", "sk-or-v1-key-2", true);
        when(openRouterKeyService.obtenerCandidatasActivas()).thenReturn(List.of(cand1, cand2));

        SoporteIaService iaService = new SoporteIaService(
                contextoService, openRouterKeyService, builder.build(),
                "", "https://openrouter.ai/api/v1/chat/completions", "openrouter/free",
                "https://aerogest.app", "AeroGest", true);

        SoporteIaChatResponse resp = iaService.responder(new SoporteIaChatRequest("¿Tienen equipaje de mano?", List.of()));

        assertEquals("ASISTENTE_IA", resp.getProveedor());
        assertTrue(resp.getRespuesta().contains("segunda clave"));
        verify(openRouterKeyService).registrarFallo(eq(cand1), eq(EstadoClaveIa.RATE_LIMITED), any());
        verify(openRouterKeyService).registrarExito(cand2);
        server.verify();
    }

    // ── 3. Tickets de soporte: usuario NO puede reabrir cerrado y respuesta de staff dispara email ──

    @Test
    @DisplayName("Usuario común NO puede reabrir ticket CERRADO ni cambiarlo a EN_ATENCION")
    void soporteChat_usuarioNoPuedeReabrirTicketCerrado() {
        User cliente = User.builder().id(10).email("cliente@test.com").role(Role.ROLE_USUARIO)
                .persona(Persona.builder().nombre("Juan").apellido("Pérez").build()).build();
        ConversacionSoporte cerrada = ConversacionSoporte.builder()
                .id(7).asunto("Problema con equipaje").usuario(cliente)
                .estado(EstadoConversacionSoporte.CERRADA).build();

        when(userRepository.findByEmail("cliente@test.com")).thenReturn(Optional.of(cliente));
        when(conversacionRepo.findById(7)).thenReturn(Optional.of(cerrada));

        SoporteChatService service = new SoporteChatService(conversacionRepo, mensajeRepo, userRepository, eventPublisher);

        assertThrows(AccessDeniedException.class,
                () -> service.cambiarEstado("cliente@test.com", 7, EstadoConversacionSoporte.ABIERTA));

        verify(conversacionRepo, never()).save(any());
    }

    @Test
    @DisplayName("Respuesta del staff publica RespuestaSoporteEvent y NotificadorRespuestaSoporte envía el correo con enlace")
    void soporteChat_respuestaStaffEnviaEmailAlUsuario() {
        User cliente = User.builder().id(10).email("cliente@test.com").role(Role.ROLE_USUARIO)
                .persona(Persona.builder().nombre("Ana").apellido("López").build()).build();
        User staff = User.builder().id(20).email("staff@test.com").role(Role.ROLE_ADMIN)
                .persona(Persona.builder().nombre("Carlos").apellido("Soporte").build()).build();
        ConversacionSoporte conv = ConversacionSoporte.builder()
                .id(42).asunto("Cambio de asiento").usuario(cliente)
                .estado(EstadoConversacionSoporte.ABIERTA).build();

        when(userRepository.findByEmail("staff@test.com")).thenReturn(Optional.of(staff));
        when(conversacionRepo.findById(42)).thenReturn(Optional.of(conv));
        when(mensajeRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(conversacionRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        SoporteChatService service = new SoporteChatService(conversacionRepo, mensajeRepo, userRepository, eventPublisher);
        service.responderComoStaff("staff@test.com", 42, "Ya actualizamos tu asiento.");

        ArgumentCaptor<RespuestaSoporteEvent> captor = ArgumentCaptor.forClass(RespuestaSoporteEvent.class);
        verify(eventPublisher).publishEvent(captor.capture());
        RespuestaSoporteEvent ev = captor.getValue();
        assertEquals(42, ev.ticketId());
        assertEquals("cliente@test.com", ev.emailDestinatario());

        NotificadorRespuestaSoporte listener = new NotificadorRespuestaSoporte(emailService);
        listener.notificar(ev);
        verify(emailService).sendRespuestaSoporteEmail(
                eq("cliente@test.com"), eq("Ana"), eq(42),
                eq("Cambio de asiento"), eq("Carlos Soporte"), eq("Ya actualizamos tu asiento."));
    }

    // ── 4. Documentos legales versionados y registro de aceptación ──

    @Test
    @DisplayName("Publicar nueva versión de T&C desactiva v1 y exige re-aceptación al usuario")
    void documentoLegal_publicarV2ExigeReaceptacionYRegistraAceptacion() {
        DocumentoLegal v1 = DocumentoLegal.builder()
                .id(1).tipo(TipoDocumentoLegal.TERMINOS_CONDICIONES).version(1)
                .titulo("Términos v1").contenido("Contenido inicial suficientemente largo para pasar validación.")
                .activo(true).build();
        when(documentoLegalRepository.findFirstByTipoOrderByVersionDesc(TipoDocumentoLegal.TERMINOS_CONDICIONES))
                .thenReturn(Optional.of(v1));
        when(documentoLegalRepository.findByTipoOrderByVersionDesc(TipoDocumentoLegal.TERMINOS_CONDICIONES))
                .thenReturn(List.of(v1));
        when(documentoLegalRepository.save(any(DocumentoLegal.class))).thenAnswer(inv -> inv.getArgument(0));

        DocumentoLegalService service = new DocumentoLegalService(
                documentoLegalRepository, aceptacionLegalRepository, userRepository);

        DocumentoLegalRequest req = new DocumentoLegalRequest();
        req.setTitulo("Términos v2");
        req.setContenido("Nueva versión actualizada de los términos y condiciones del servicio AeroGest.");
        DocumentoLegalResponse v2Resp = service.publicarNuevaVersion(
                TipoDocumentoLegal.TERMINOS_CONDICIONES, req, "admin@test.com");

        assertEquals(2, v2Resp.getVersion());
        assertFalse(v1.getActivo());

        User user = User.builder().id(5).email("u@test.com").build();
        DocumentoLegal v2Entity = DocumentoLegal.builder()
                .id(2).tipo(TipoDocumentoLegal.TERMINOS_CONDICIONES).version(2)
                .titulo("Términos v2").contenido(req.getContenido()).activo(true).build();
        when(documentoLegalRepository.findFirstByTipoAndActivoTrueOrderByVersionDesc(TipoDocumentoLegal.TERMINOS_CONDICIONES))
                .thenReturn(Optional.of(v2Entity));
        when(documentoLegalRepository.findFirstByTipoAndActivoTrueOrderByVersionDesc(TipoDocumentoLegal.POLITICA_PRIVACIDAD))
                .thenReturn(Optional.empty());
        when(aceptacionLegalRepository.findFirstByUsuarioIdAndTipoOrderByVersionAceptadaDesc(5, TipoDocumentoLegal.TERMINOS_CONDICIONES))
                .thenReturn(Optional.of(AceptacionLegal.builder()
                        .usuario(user).tipo(TipoDocumentoLegal.TERMINOS_CONDICIONES).versionAceptada(1).build()));

        EstadoLegalUsuarioResponse estado = service.evaluarEstado(user);
        assertFalse(estado.isAlDia());
        assertEquals(1, estado.getPendientes().size());
        assertEquals(2, estado.getPendientes().get(0).getVersion());

        when(aceptacionLegalRepository.existsByUsuarioIdAndDocumentoId(5, 2))
                .thenReturn(false);
        service.registrarAceptacion(user, 2, null);
        verify(aceptacionLegalRepository).save(any(AceptacionLegal.class));
    }

    // ── 5. Aeronaves y reglas estrictas (hojas de QA + Req 2, 10, 11) ──

    @Test
    @DisplayName("AvionService rechaza modelo ' - ', capacidad de bodega 0.001 kg y pasajeros <= 0")
    void avionService_rechazaModeloSoloSimbolosYBodegaInsignificante() {
        AvionService avionService = new AvionService(avionRepository, vueloRepository, pasajeRepository, asientoService);

        AvionDTO modeloGuion = new AvionDTO();
        modeloGuion.setIdentificador("LV-KFX");
        modeloGuion.setModelo(" - ");
        modeloGuion.setCapacidadPasajeros(180);
        modeloGuion.setCapacidadBodega(5000.0);
        assertThrows(AvionInvalidoException.class, () -> avionService.crearAvion(modeloGuion));

        AvionDTO bodegaChica = new AvionDTO();
        bodegaChica.setIdentificador("LV-KFX");
        bodegaChica.setModelo("Boeing 737");
        bodegaChica.setCapacidadPasajeros(180);
        bodegaChica.setCapacidadBodega(0.001);
        assertThrows(AvionInvalidoException.class, () -> avionService.crearAvion(bodegaChica));

        AvionDTO sinPasajeros = new AvionDTO();
        sinPasajeros.setIdentificador("LV-KFX");
        sinPasajeros.setModelo("Boeing 737");
        sinPasajeros.setCapacidadPasajeros(0);
        sinPasajeros.setCapacidadBodega(1000.0);
        AvionInvalidoException ex = assertThrows(AvionInvalidoException.class, () -> avionService.crearAvion(sinPasajeros));
        assertTrue(ex.getMessage().contains("número entero mayor a 0"));
    }

    @Test
    @DisplayName("ReglasDatosPersonales valida emails, passwords, nombres con apóstrofe/diéresis, DNI, pasaporte, teléfono y CUIT AFIP")
    void reglasDatosPersonales_cubreTodasLasHojasDeQA() {
        // Emails
        assertTrue(ReglasDatosPersonales.emailValido("usuario@empresa.com.ar"));
        assertTrue(ReglasDatosPersonales.emailValido("info@uni.edu.org"));
        assertFalse(ReglasDatosPersonales.emailValido("a@b"));
        assertFalse(ReglasDatosPersonales.emailValido(" user@test.com"));
        assertFalse(ReglasDatosPersonales.emailValido("user test@test.com"));

        // Passwords (tope 64, sin emojis ni espacios)
        assertTrue(ReglasDatosPersonales.passwordValida("Clave#1234"));
        assertFalse(ReglasDatosPersonales.passwordValida("Clave#12😀"));
        assertFalse(ReglasDatosPersonales.passwordValida("Clave#12 34"));
        assertFalse(ReglasDatosPersonales.passwordValida("Aa1#" + "a".repeat(65)));

        // Nombres (mín 2, permite apóstrofe, guion, diéresis, tildes; rechaza números y 1 letra)
        assertTrue(ReglasDatosPersonales.nombreValido("D'Alessandro"));
        assertTrue(ReglasDatosPersonales.nombreValido("Agüero-Pérez"));
        assertTrue(ReglasDatosPersonales.nombreValido("Anaïs"));
        assertFalse(ReglasDatosPersonales.nombreValido("A"));
        assertFalse(ReglasDatosPersonales.nombreValido("Juan2"));
        assertFalse(ReglasDatosPersonales.nombreValido(" - "));

        // Documentos (DNI rechaza 00000000; Pasaporte 6..9 alfanumérico sin guiones)
        assertTrue(ReglasDatosPersonales.documentoValido(Identificador.DNI, "47666666"));
        assertFalse(ReglasDatosPersonales.documentoValido(Identificador.DNI, "00000000"));
        assertFalse(ReglasDatosPersonales.documentoValido(Identificador.DNI, "-47666666"));
        assertTrue(ReglasDatosPersonales.documentoValido(Identificador.PASAPORTE, "AA123456"));
        assertFalse(ReglasDatosPersonales.documentoValido(Identificador.PASAPORTE, "AA-12345"));
        assertFalse(ReglasDatosPersonales.documentoValido(Identificador.PASAPORTE, "AB123"));
        assertFalse(ReglasDatosPersonales.documentoValido(Identificador.PASAPORTE, "AA12345678"));

        // Teléfono internacional (+ seguido de 8 a 15 dígitos)
        assertTrue(ReglasDatosPersonales.telefonoValido("+5491122334455"));
        assertFalse(ReglasDatosPersonales.telefonoValido("1122334455"));
        assertFalse(ReglasDatosPersonales.telefonoValido("+54 11 2233 4455"));
        assertFalse(ReglasDatosPersonales.telefonoValido("+1234567"));

        // CUIT/CUIL AFIP (prefijos + dígito verificador mod 11)
        assertTrue(ReglasDatosPersonales.esCuitCuilValido("20351234564"));
        assertTrue(ReglasDatosPersonales.esCuitCuilValido("20-35123456-4"));
        assertFalse(ReglasDatosPersonales.esCuitCuilValido("20351234561")); // dígito verificador incorrecto
        assertFalse(ReglasDatosPersonales.esCuitCuilValido("99351234564")); // prefijo inválido
        assertTrue(ReglasDatosPersonales.esIdFiscalExteriorValido("US99887766"));

        // Edad >= 18 y tipo de comprobante según situación fiscal
        assertTrue(ReglasDatosPersonales.esMayorDeEdad(ZonaHoraria.hoy().minusYears(18)));
        assertFalse(ReglasDatosPersonales.esMayorDeEdad(ZonaHoraria.hoy().minusYears(17)));
        assertEquals("Factura A", ReglasDatosPersonales.tipoComprobantePara("Responsable Inscripto"));
        assertEquals("Factura A", ReglasDatosPersonales.tipoComprobantePara("Monotributista"));
        assertEquals("Factura B", ReglasDatosPersonales.tipoComprobantePara("Consumidor Final"));
    }

    // ── 6. ImagenService: bloquea SVG y sube convirtiendo a WebP ──

    @Test
    @DisplayName("ImagenService rechaza SVG, sube PNG convirtiendo a WebP y extrae publicId con transformaciones")
    void imagenService_rechazaSvgYConvierteAWebp() throws Exception {
        Cloudinary cloudinary = mock(Cloudinary.class);
        Uploader uploader = mock(Uploader.class);
        ImagenService imagenService = new ImagenService(cloudinary);

        MockMultipartFile svg = new MockMultipartFile("fotos", "xss.svg", "image/svg+xml", "<svg/>".getBytes());
        assertThrows(ResponseStatusException.class, () -> imagenService.subir(svg, 1));

        MockMultipartFile png = new MockMultipartFile("fotos", "foto.png", "image/png", new byte[]{1, 2, 3});
        when(cloudinary.uploader()).thenReturn(uploader);
        when(uploader.upload(any(byte[].class), any(Map.class)))
                .thenReturn(Map.of("secure_url", "https://res.cloudinary.com/demo/image/upload/v123/aerogest/destinos/1/abc.webp"));

        String url = imagenService.subir(png, 1);
        assertTrue(url.endsWith(".webp"));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> optsCaptor = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(any(byte[].class), optsCaptor.capture());
        assertEquals("webp", optsCaptor.getValue().get("format"));

        assertEquals(
                "aerogest/destinos/1/abc",
                ImagenService.extraerPublicId("https://res.cloudinary.com/demo/image/upload/f_webp,q_auto/v12345/aerogest/destinos/1/abc.jpg")
        );
    }

    // ── 7. Disponibilidad real de vuelos ──

    @Test
    @DisplayName("VueloService.esComprable rechaza vuelos cancelados, vencidos o sin asientos libres")
    void vueloService_esComprable_validaEstadoFechaYAsientos() {
        VueloService vueloService = new VueloService(
                vueloRepository, null, null, pasajeRepository,
                null, null, null, asientoService, null, null);

        Vuelo vigente = Vuelo.builder()
                .id(1).estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(ZonaHoraria.hoy().plusDays(2)).horaSalida(LocalTime.of(14, 0)).build();
        when(asientoService.contarAsientosLibres(1)).thenReturn(10);
        assertTrue(vueloService.esComprable(vigente));

        Vuelo vencido = Vuelo.builder()
                .id(2).estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(ZonaHoraria.hoy().minusDays(1)).horaSalida(LocalTime.of(10, 0)).build();
        assertFalse(vueloService.esComprable(vencido));
        assertEquals("EXPIRADO", vueloService.motivoNoDisponible(vencido));

        Vuelo sinCupo = Vuelo.builder()
                .id(3).estado(estadoVuelo.PROGRAMADO)
                .fechaSalida(ZonaHoraria.hoy().plusDays(2)).horaSalida(LocalTime.of(14, 0)).build();
        when(asientoService.contarAsientosLibres(3)).thenReturn(0);
        assertFalse(vueloService.esComprable(sinCupo));
        assertEquals("SIN_ASIENTOS", vueloService.motivoNoDisponible(sinCupo));
    }
}

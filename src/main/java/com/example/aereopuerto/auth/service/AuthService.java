package com.example.aereopuerto.auth.service;

import com.example.aereopuerto.auth.dto.*;
import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import com.example.aereopuerto.auth.repository.UserRepository;
import com.example.aereopuerto.model.Persona;
import com.example.aereopuerto.model.ZonaHoraria;
import com.example.aereopuerto.repository.PersonaRepository;
import com.example.aereopuerto.service.DocumentoLegalService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.security.SecureRandom;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PersonaRepository personaRepository;
    private final JwtService jwtService;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;
    private final TotpService totpService;
    private final DocumentoLegalService documentoLegalService;
    private final SecureRandom secureRandom = new SecureRandom();
    private final Map<String, Integer> intentosFallidos2fa = new ConcurrentHashMap<>();

    private static final int MAX_INTENTOS_2FA = 5;

    public AuthResponse login(LoginRequest request) {
        String emailNorm = ReglasDatosPersonales.normalizarEmail(request.getEmail());
        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(emailNorm, request.getPassword())
        );

        User user = userRepository.findByEmail(emailNorm)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));

        boolean email2fa = Boolean.TRUE.equals(user.getTwoFactorEnabled());
        boolean totp2fa = Boolean.TRUE.equals(user.getTotpEnabled());

        if (email2fa || totp2fa) {
            user.setTwoFactorCodeExpiry(LocalDateTime.now().plusMinutes(10));
            if (email2fa) {
                String code = String.format("%06d", secureRandom.nextInt(1_000_000));
                user.setTwoFactorCode(code);
                emailService.sendTwoFactorCode(user.getEmail(), code);
            } else {
                user.setTwoFactorCode(null);
            }
            userRepository.save(user);
            intentosFallidos2fa.remove(user.getEmail());

            AuthResponse response = new AuthResponse();
            response.setRequires2fa(true);
            response.setEmail(user.getEmail());
            response.setTwoFactorEnabled(email2fa);
            response.setTotpEnabled(totp2fa);
            return response;
        }

        return buildAuthResponse(user, jwtService.generateToken(user, user.getId()));
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (request == null || !ReglasDatosPersonales.emailValido(request.getEmail())) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_EMAIL);
        }
        if (!ReglasDatosPersonales.passwordValida(request.getPassword())) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_PASSWORD);
        }
        if (Boolean.FALSE.equals(request.getAceptoTerminos())) {
            throw new IllegalArgumentException("Debés leer y aceptar los términos, condiciones y políticas de privacidad.");
        }

        String emailNorm = ReglasDatosPersonales.normalizarEmail(request.getEmail());
        if (userRepository.existsByEmail(emailNorm)) {
            throw new IllegalArgumentException("El email ya está registrado");
        }

        Persona persona = new Persona();
        persona.setApellido("Pendiente");
        persona.setSexo(null);
        persona.setIdentificador(null);
        persona.setNombre("Pendiente");
        persona.setNumeroIdentificador(null);
        persona.setFechaNacimiento(null);
        personaRepository.save(persona);

        String verificationToken = UUID.randomUUID().toString();

        User user = User.builder()
                .persona(persona)
                .email(emailNorm)
                .telefono("Pendiente")
                .password(passwordEncoder.encode(request.getPassword()))
                .role(Role.ROLE_INCOMPLETO)
                .perfilCompleto(false)
                .isVerified(false)
                .verificationToken(verificationToken)
                .twoFactorEnabled(false)
                .build();

        user = userRepository.save(user);

        if (documentoLegalService != null) {
            documentoLegalService.registrarAceptacion(user, request.getVersionTerminos(), request.getVersionPrivacidad());
        }

        emailService.sendVerificationEmail(user.getEmail(), verificationToken);

        return buildAuthResponse(user, null);
    }

    public PerfilResponse obtenerPerfil() {

        User user = obtenerUsuarioActual();

        Persona persona = user.getPersona();
        boolean requiereLegal = documentoLegalService != null
                && !documentoLegalService.evaluarEstado(user).isAlDia();

        return PerfilResponse.builder()
                .personaId(persona.getId())
                .nombre(persona.getNombre())
                .apellido(persona.getApellido())
                .email(user.getEmail())
                .telefono(user.getTelefono())
                .numeroIdentificador(persona.getNumeroIdentificador())
                .identificador(persona.getIdentificador())
                .fechaNacimiento(persona.getFechaNacimiento())
                .sexo(persona.getSexo())
                .twoFactorEnabled(user.getTwoFactorEnabled())
                .totpEnabled(user.getTotpEnabled())
                .isVerified(user.getIsVerified())
                .role(user.getRole().name())
                .requiereAceptacionLegal(requiereLegal)
                .build();
    }

    public List<UsuarioResponse> obtenerUsuarios() {

        List<User> usuarios = userRepository.findAll();

        return usuarios.stream()
                .map(this::mapearUsuarioResponse)
                .toList();
    }

    public UsuarioResponse obtenerUsuario (Integer id)
    {
        User user = userRepository.findById(id)
                .orElseThrow(() ->
                        new IllegalArgumentException("Usuario no encontrado"));

        return mapearUsuarioResponse(user);
    }

    public UsuarioResponse mapearUsuarioResponse(User user) {
        Persona persona = user.getPersona();
        return UsuarioResponse.builder()
                .id(user.getId())
                .personaId(persona != null ? persona.getId() : null)
                .nombre(persona != null ? persona.getNombre() : null)
                .apellido(persona != null ? persona.getApellido() : null)
                .email(user.getEmail())
                .telefono(user.getTelefono())
                .role(user.getRole())
                .identificador(persona != null ? persona.getIdentificador() : null)
                .numeroIdentificador(persona != null ? persona.getNumeroIdentificador() : null)
                .fechaNacimiento(persona != null ? persona.getFechaNacimiento() : null)
                .sexo(persona != null ? persona.getSexo() : null)
                .build();
    }


    public ResponseEntity<AuthResponse> completarPerfil(CompletarPerfilRequest request) {
        return guardarPerfil(request);
    }

    public ResponseEntity<AuthResponse> actualizarPerfil(CompletarPerfilRequest request) {
        return guardarPerfil(request);
    }

    private ResponseEntity<AuthResponse> guardarPerfil(CompletarPerfilRequest request) {

        User user = obtenerUsuarioActual();

        validarPerfilRequest(request);

        Persona persona = user.getPersona();

        String docNormalizado = ReglasDatosPersonales.normalizarDocumentoEstricto(
                request.getIdentificador(), request.getNumeroIdentificador());
        personaRepository.findByNumeroIdentificador(docNormalizado)
                .ifPresent(existing -> {
                    if (!existing.getId().equals(persona.getId())) {
                        throw new IllegalArgumentException("El número de documento ya está registrado por otro usuario.");
                    }
                });

        persona.setNombre(request.getNombre().trim());
        persona.setApellido(request.getApellido().trim());
        persona.setNumeroIdentificador(docNormalizado);
        persona.setIdentificador(request.getIdentificador());
        persona.setSexo(request.getSexo());
        persona.setFechaNacimiento(request.getFechaNacimiento());
        user.setTelefono(request.getTelefono().trim());

        user.setPerfilCompleto(true);
        if (user.getRole() == Role.ROLE_INCOMPLETO) {
            user.setRole(Role.ROLE_USUARIO);
        }

        personaRepository.save(persona);
        userRepository.save(user);

        return ResponseEntity.ok(buildAuthResponse(user, jwtService.generateToken(user, user.getId())));
    }

    private void validarPerfilRequest(CompletarPerfilRequest request) {
        if (request == null ||
                request.getNombre() == null || request.getNombre().isBlank() ||
                request.getApellido() == null || request.getApellido().isBlank() ||
                request.getNumeroIdentificador() == null || request.getNumeroIdentificador().isBlank() ||
                request.getIdentificador() == null ||
                request.getSexo() == null ||
                request.getFechaNacimiento() == null ||
                request.getTelefono() == null || request.getTelefono().isBlank()) {

            throw new IllegalArgumentException(
                    "Todos los campos son obligatorios"
            );
        }
        if (!ReglasDatosPersonales.nombreValido(request.getNombre())) {
            throw new IllegalArgumentException("Nombre inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (!ReglasDatosPersonales.nombreValido(request.getApellido())) {
            throw new IllegalArgumentException("Apellido inválido: " + ReglasDatosPersonales.MENSAJE_NOMBRE);
        }
        if (!ReglasDatosPersonales.documentoValido(request.getIdentificador(), request.getNumeroIdentificador())) {
            throw new IllegalArgumentException("El número de documento no es válido para el tipo seleccionado.");
        }
        if (!ReglasDatosPersonales.telefonoValido(request.getTelefono())) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_TELEFONO);
        }
        if (request.getFechaNacimiento().isBefore(CompletarPerfilRequest.FECHA_NACIMIENTO_MINIMA)) {
            throw new IllegalArgumentException("La fecha de nacimiento no puede ser anterior al 01/01/1900.");
        }
        if (!request.getFechaNacimiento().isBefore(ZonaHoraria.hoy())) {
            throw new IllegalArgumentException("La fecha de nacimiento debe ser anterior a la fecha actual.");
        }
        if (!ReglasDatosPersonales.esMayorDeEdad(request.getFechaNacimiento())) {
            throw new IllegalArgumentException("Debés ser mayor de 18 años para registrar tu perfil.");
        }
    }

    public AuthResponse verifyEmail(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw new IllegalArgumentException("El enlace de verificación es inválido o está incompleto.");
        }
        User user = userRepository.findByVerificationToken(token.trim())
                .orElseThrow(() -> new IllegalArgumentException("El enlace de verificación es inválido o ya fue utilizado."));

        user.setIsVerified(true);
        user.setVerificationToken(null);
        userRepository.save(user);

        return buildAuthResponse(user, jwtService.generateToken(user, user.getId()));
    }

    public AuthResponse verify2fa(Verify2FARequest request) {
        String emailNorm = ReglasDatosPersonales.normalizarEmail(request.getEmail());
        User user = userRepository.findByEmail(emailNorm)
                .orElseThrow(() -> new IllegalArgumentException("Código de verificación incorrecto o expirado"));

        int intentos = intentosFallidos2fa.getOrDefault(user.getEmail(), 0);
        if (intentos >= MAX_INTENTOS_2FA) {
            throw new IllegalArgumentException("Demasiados intentos fallidos. Iniciá sesión nuevamente.");
        }

        // Exige una sesión de desafío activa iniciada tras validar la contraseña en login()
        if (user.getTwoFactorCodeExpiry() != null && user.getTwoFactorCodeExpiry().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("El código de verificación ha expirado. Iniciá sesión nuevamente.");
        }

        String inputCode = request.getCode() != null ? request.getCode().trim() : "";
        boolean verified = false;

        // Validar autenticador móvil si está activado
        if (Boolean.TRUE.equals(user.getTotpEnabled()) && user.getTotpSecret() != null) {
            if (totpService.verifyCode(user.getTotpSecret(), inputCode)) {
                verified = true;
            }
        }

        // Si no se validó por autenticador móvil, verificar el código de email generado
        if (!verified && user.getTwoFactorCode() != null) {
            if (user.getTwoFactorCodeExpiry() != null
                    && !user.getTwoFactorCodeExpiry().isBefore(LocalDateTime.now())
                    && inputCode.equals(user.getTwoFactorCode().trim())) {
                verified = true;
            }
        }

        if (!verified) {
            intentosFallidos2fa.put(user.getEmail(), intentos + 1);
            throw new IllegalArgumentException("Código de verificación incorrecto o expirado");
        }

        intentosFallidos2fa.remove(user.getEmail());
        user.setTwoFactorCode(null);
        user.setTwoFactorCodeExpiry(null);
        userRepository.save(user);

        return buildAuthResponse(user, jwtService.generateToken(user, user.getId()));
    }

    public TotpSetupResponse iniciarSetupTotp() {
        User user = obtenerUsuarioActual();
        String secret = totpService.generateSecret();
        String otpauthUrl = totpService.getOtpAuthUri(secret, user.getEmail(), "AeroGest");
        String qrCodeUrl = totpService.getQrCodeUrl(otpauthUrl);

        return TotpSetupResponse.builder()
                .secret(secret)
                .otpauthUrl(otpauthUrl)
                .qrCodeUrl(qrCodeUrl)
                .build();
    }

    public ResponseEntity<String> activarTotp(TotpVerifyRequest request) {
        User user = obtenerUsuarioActual();
        if (request.getSecret() == null || request.getSecret().isBlank() ||
                request.getCode() == null || request.getCode().isBlank()) {
            throw new IllegalArgumentException("El código y la clave secreta son requeridos");
        }

        boolean valid = totpService.verifyCode(request.getSecret().trim(), request.getCode().trim());
        if (!valid) {
            throw new IllegalArgumentException("El código de verificación es inválido. Asegúrate de ingresar el código actual de 6 dígitos que muestra tu app.");
        }

        user.setTotpSecret(request.getSecret().trim());
        user.setTotpEnabled(true);
        userRepository.save(user);

        return ResponseEntity.ok("Autenticador móvil activado exitosamente.");
    }

    public ResponseEntity<String> desactivarTotp() {
        User user = obtenerUsuarioActual();
        user.setTotpEnabled(false);
        user.setTotpSecret(null);
        userRepository.save(user);

        return ResponseEntity.ok("Autenticador móvil desactivado exitosamente.");
    }

    public void resendVerificationEmail(String email) {
        String targetEmail = email;
        if (targetEmail == null || targetEmail.isBlank()) {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            if (auth != null && auth.isAuthenticated() && !"anonymousUser".equals(auth.getName())) {
                targetEmail = auth.getName();
            }
        }
        if (targetEmail == null || targetEmail.isBlank() || !ReglasDatosPersonales.emailValido(targetEmail)) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_EMAIL);
        }

        String emailNorm = ReglasDatosPersonales.normalizarEmail(targetEmail);
        User user = userRepository.findByEmail(emailNorm)
                .orElseThrow(() -> new IllegalArgumentException("No pudimos procesar la solicitud para ese correo."));

        if (Boolean.TRUE.equals(user.getIsVerified())) {
            throw new IllegalArgumentException("La cuenta ya se encuentra verificada.");
        }
        String newToken = UUID.randomUUID().toString();
        user.setVerificationToken(newToken);
        userRepository.save(user);
        emailService.sendVerificationEmail(user.getEmail(), newToken);
    }

    public void forgotPassword(ForgotPasswordRequest request) {
        if (request == null || !ReglasDatosPersonales.emailValido(request.getEmail())) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_EMAIL);
        }
        String emailNorm = ReglasDatosPersonales.normalizarEmail(request.getEmail());
        userRepository.findByEmail(emailNorm).ifPresent(user -> {
            String resetToken = UUID.randomUUID().toString();
            user.setResetToken(resetToken);
            user.setResetTokenExpiry(LocalDateTime.now().plusHours(1));
            userRepository.save(user);

            emailService.sendPasswordResetEmail(user.getEmail(), resetToken);
        });
    }

    public void resetPassword(ResetPasswordRequest request) {
        if (request == null || request.getToken() == null || request.getToken().trim().isEmpty()) {
            throw new IllegalArgumentException("El enlace de restablecimiento es inválido o está incompleto.");
        }
        if (!ReglasDatosPersonales.passwordValida(request.getNewPassword())) {
            throw new IllegalArgumentException(ReglasDatosPersonales.MENSAJE_PASSWORD);
        }
        User user = userRepository.findByResetToken(request.getToken().trim())
                .orElseThrow(() -> new IllegalArgumentException("El enlace de restablecimiento es inválido o expiró."));

        if (user.getResetTokenExpiry() == null || user.getResetTokenExpiry().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("El enlace de restablecimiento expiró. Solicitá uno nuevo.");
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.setResetToken(null);
        user.setResetTokenExpiry(null);
        userRepository.save(user);
    }

    public ResponseEntity<String> toggle2fa() {
        User user = obtenerUsuarioActual();

        boolean currentStatus = Boolean.TRUE.equals(user.getTwoFactorEnabled());
        user.setTwoFactorEnabled(!currentStatus);
        userRepository.save(user);

        String status = !currentStatus ? "habilitado" : "deshabilitado";
        return ResponseEntity.ok("2FA " + status + " exitosamente.");
    }

    private User obtenerUsuarioActual() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalArgumentException("Usuario no encontrado"));
    }

    private AuthResponse buildAuthResponse(User user, String token) {
        return AuthResponse.builder()
                .token(token)
                .email(user.getEmail())
                .userId(user.getId())
                .perfilCompleto(user.getPerfilCompleto())
                .requires2fa(false)
                .role(user.getRole() != null ? user.getRole().name() : null)
                .isVerified(user.getIsVerified())
                .build();
    }
}

package com.example.aereopuerto.config;

import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.http.MediaType;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final AuthenticationProvider authenticationProvider;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http.cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/login", "/api/auth/register", "/api/auth/verify-2fa", "/api/auth/logout", "/api/auth/forgot-password", "/api/auth/reset-password", "/api/auth/resend-verification").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/verify").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/vuelos/estimar-duracion").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/vuelos/disponibles", "/api/vuelos/disponibles/filtrar", "/api/vuelos/{id:\\d+}", "/api/vuelos/{id:\\d+}/capacidad-carga", "/api/vuelos/{id:\\d+}/alternativos").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/legal/vigentes").permitAll()
                        .requestMatchers("/api/legal/**").hasAnyAuthority("ROLE_INCOMPLETO", "ROLE_USUARIO", "ROLE_EMPLEADO", "ROLE_ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/asientos/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/config/**").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/descuentos/vigentes", "/api/descuentos/vuelo/{vueloId}").permitAll()
                        .requestMatchers("/api/descuentos", "/api/descuentos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/soporte/faqs").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/soporte/ia/chat").permitAll()
                        .requestMatchers("/api/soporte/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/soporte/staff/**").hasAnyRole("EMPLEADO", "ADMIN")
                        .requestMatchers("/api/soporte/conversaciones", "/api/soporte/conversaciones/**").hasAnyRole("USUARIO", "EMPLEADO", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/mercadopago/public-key").permitAll()

                        .requestMatchers("/api/auth/completarPerfil", "/api/auth/toggle-2fa", "/api/auth/2fa/**").hasAnyAuthority("ROLE_INCOMPLETO", "ROLE_USUARIO", "ROLE_EMPLEADO", "ROLE_ADMIN")

                        .requestMatchers("/api/admin/**").hasRole("ADMIN")

                        // Rutas propias de reservas del cliente autenticado
                        .requestMatchers(
                                "/api/reservas/mis-reservas",
                                "/api/reservas/mis-reservas/**",
                                "/api/reservas/cancelar/**"
                        ).hasAnyRole("USUARIO", "USER", "EMPLEADO", "ADMIN")

                        // Check-in en mostrador: reservado a empleados y administradores
                        .requestMatchers("/api/reservas/check-in/**").hasAnyRole("EMPLEADO", "ADMIN")

                        .requestMatchers(
                                HttpMethod.GET, "/api/vuelos",
                                                "/api/vuelos/filtrar",
                                                "/api/vuelos/{id}/impacto-cancelacion",
                                                "/api/auth/usuarios",
                                                "/api/auth/usuarios/{id}",
                                                "/api/reservas",
                                                "/api/reservas/{id:\\d+}",
                                                "/api/reservas/filtrar",
                                                "/api/pasajes",
                                                "/api/pasajes/{id:\\d+}",
                                                "/api/pasajes/reserva/{reservaId:\\d+}",
                                                "/api/personas",
                                                "/api/personas/{id:\\d+}",
                                                "/api/personas/filtrar"

                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.POST, "/api/vuelos",
                                                "/api/aviones",
                                                "/api/vuelos/validar",
                                                "/api/reservas",
                                                "/api/personas",
                                                "/api/pasajes",
                                                "/api/equipajes",
                                                "/api/asistenciasAlViajero",
                                                "/api/asignacion"
                        ).hasRole("ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/facturas").hasAnyRole("EMPLEADO", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/facturas/{id}").hasAnyRole("EMPLEADO", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/facturas/{id}").hasAnyRole("EMPLEADO", "ADMIN")

                        .requestMatchers(
                                HttpMethod.PUT, "/api/vuelos/{id}",
                                                "/api/aviones/{id}",
                                                "/api/reservas/{id}",
                                                "/api/personas/{id}",
                                                "/api/pasajes/{id}",
                                                "/api/equipajes/{id}",
                                                "/api/asistenciasAlViajero/{id}",
                                                "/api/asignacion/{id}"
                        ).hasRole("ADMIN")

                        .requestMatchers(
                                HttpMethod.DELETE,"/api/reservas/{id}",
                                                  "/api/asistenciasAlViajero/{id}",
                                                  "/api/equipajes/{id}",
                                                  "/api/vuelos/{id}",
                                                  "/api/aviones/{id}",
                                                  "/api/personas/{id}",
                                                  "/api/pasajes/{id}",
                                                  "/api/asignacion/{id}"

                        ).hasRole("ADMIN")

                        .requestMatchers(
                                "/api/alertas-precio",
                                "/api/alertas-precio/**"
                        ).hasAnyRole("USUARIO", "EMPLEADO", "ADMIN")

                        .requestMatchers(
                                "/api/reservas/**",
                                "/api/pasajes/**",
                                "/api/favoritos/**",
                                "/api/facturas/**",
                                "/api/carrito/**",
                                "/api/asistenciasAlViajero/**",
                                "/api/auth/perfil",
                                "/api/equipajes"
                        ).hasAnyRole("USUARIO", "EMPLEADO", "ADMIN", "INCOMPLETO")
                        .requestMatchers("/api/personas/**").hasRole("ADMIN")

                        // Alta, modificación y baja de aeropuertos: solo administradores
                        .requestMatchers(HttpMethod.POST, "/api/aeropuertos", "/api/aeropuertos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/aeropuertos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/aeropuertos/**").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/aeropuertos/**").hasRole("ADMIN")

                        .requestMatchers(
                                "/api/aviones/**",
                                "/api/aeropuertos/**"
                        ).hasAnyRole("EMPLEADO", "ADMIN")

                        .requestMatchers(
                                "/api/asignacion/mias"
                        ).hasAnyRole("EMPLEADO", "ADMIN")

                        .requestMatchers(
                                "/api/asignacion/**"
                        ).hasRole("ADMIN")

                        .requestMatchers(HttpMethod.GET, "/api/reviews/destinos", "/api/reviews/destinos/*/ver-reviews", "/api/reviews/todas").permitAll()
                        .requestMatchers("/api/reviews/mis-destinos-viajados").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/reviews/destinos/*/realizar-review").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/reviews/*/moderar").hasRole("ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/reviews/*").hasRole("ADMIN")

                        .anyRequest().authenticated()
                )
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authenticationProvider(authenticationProvider)
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()));

        return http.build();
    }

    @Bean
    public AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) -> {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", 401);
            body.put("error", "Unauthorized");
            body.put("message", "No autenticado");
            body.put("path", request.getRequestURI());
            body.put("timestamp", LocalDateTime.now().toString());
            response.getWriter().write(new ObjectMapper().writeValueAsString(body));
        };
    }

    @Bean
    public AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) -> {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("status", 403);
            body.put("error", "Forbidden");
            body.put("message", "No tenés permisos para acceder a este recurso");
            body.put("path", request.getRequestURI());
            body.put("timestamp", LocalDateTime.now().toString());
            response.getWriter().write(new ObjectMapper().writeValueAsString(body));
        };
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();

        configuration.setAllowedOrigins(List.of(
                "https://aereogest.duckdns.org",

                "http://localhost:4200",
                "http://127.0.0.1:4200",
                "http://localhost:62079"
        ));

        configuration.setAllowedMethods(List.of(
                "GET",
                "POST",
                "PUT",
                "PATCH",
                "DELETE",
                "OPTIONS"
        ));

        configuration.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "X-Auth-Token",
                "Accept",
                "Origin"
        ));

        configuration.setExposedHeaders(List.of(
                "X-Auth-Token"
        ));

        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", configuration);

        return source;
    }
}

package com.example.aereopuerto.config;

import org.springframework.boot.jackson.autoconfigure.JsonMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;

/**
 * Rechaza silenciosos truncamientos de decimales a enteros en JSON
 * (por ejemplo, capacidadPasajeros = 12.5 devuelve 400 en lugar de convertirse en 12).
 */
@Configuration
public class JacksonStrictConfig {

    @Bean
    public JsonMapperBuilderCustomizer rejectFloatAsIntCustomizer() {
        return builder -> builder.disable(DeserializationFeature.ACCEPT_FLOAT_AS_INT);
    }
}

package com.example.aereopuerto.model;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class PoliticaDescuentoPersonalTest {

    @Test
    @DisplayName("Aplica descuento solo a ROLE_EMPLEADO y ROLE_ADMIN")
    void aplicaDescuento_segunRol() {
        assertTrue(PoliticaDescuentoPersonal.aplicaDescuento(User.builder().role(Role.ROLE_EMPLEADO).build()));
        assertTrue(PoliticaDescuentoPersonal.aplicaDescuento(User.builder().role(Role.ROLE_ADMIN).build()));
        assertFalse(PoliticaDescuentoPersonal.aplicaDescuento(User.builder().role(Role.ROLE_USUARIO).build()));
        assertFalse(PoliticaDescuentoPersonal.aplicaDescuento(User.builder().role(Role.ROLE_INCOMPLETO).build()));
        assertFalse(PoliticaDescuentoPersonal.aplicaDescuento(null));
    }

    @Test
    @DisplayName("Calcula el 40% de descuento y el monto final correctamente")
    void calcularYAplicarDescuento_cuarentaPorCiento() {
        BigDecimal totalBruto = new BigDecimal("100000");
        BigDecimal tasa = PoliticaDescuentoPersonal.TASA_POR_DEFECTO;

        assertEquals(new BigDecimal("40000"), PoliticaDescuentoPersonal.calcularDescuento(totalBruto, tasa));
        assertEquals(new BigDecimal("60000"), PoliticaDescuentoPersonal.aplicarDescuento(totalBruto, tasa));
        assertEquals(new BigDecimal("40.00"), PoliticaDescuentoPersonal.porcentajeVisible(tasa));
    }

    @Test
    @DisplayName("Limita tasas fuera de rango entre 0 y 1")
    void tasaEfectiva_acotaValoresInvalidos() {
        assertEquals(BigDecimal.ZERO, PoliticaDescuentoPersonal.tasaEfectiva(new BigDecimal("-0.2")));
        assertEquals(BigDecimal.ONE, PoliticaDescuentoPersonal.tasaEfectiva(new BigDecimal("1.5")));
        assertEquals(PoliticaDescuentoPersonal.TASA_POR_DEFECTO, PoliticaDescuentoPersonal.tasaEfectiva(null));
    }
}

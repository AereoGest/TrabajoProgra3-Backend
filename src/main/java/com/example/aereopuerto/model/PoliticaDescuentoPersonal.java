package com.example.aereopuerto.model;

import com.example.aereopuerto.auth.entity.Role;
import com.example.aereopuerto.auth.entity.User;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Reglas de descuento por rol interno (SCRUM-114):
 * los usuarios con rol EMPLEADO o ADMIN obtienen un descuento (por defecto 40%) al comprar un vuelo.
 */
public final class PoliticaDescuentoPersonal {

    public static final BigDecimal TASA_POR_DEFECTO = new BigDecimal("0.40");
    private static final BigDecimal CIEN = new BigDecimal("100");

    private PoliticaDescuentoPersonal() {
    }

    public static boolean aplicaDescuento(User usuario) {
        if (usuario == null || usuario.getRole() == null) {
            return false;
        }
        return usuario.getRole() == Role.ROLE_EMPLEADO || usuario.getRole() == Role.ROLE_ADMIN;
    }

    public static BigDecimal tasaEfectiva(BigDecimal tasaConfigurada) {
        if (tasaConfigurada == null) {
            return TASA_POR_DEFECTO;
        }
        if (tasaConfigurada.compareTo(BigDecimal.ZERO) < 0) {
            return BigDecimal.ZERO;
        }
        if (tasaConfigurada.compareTo(BigDecimal.ONE) > 0) {
            return BigDecimal.ONE;
        }
        return tasaConfigurada;
    }

    public static BigDecimal calcularDescuento(BigDecimal totalSinDescuento, BigDecimal tasa) {
        if (totalSinDescuento == null || totalSinDescuento.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal tasaValida = tasaEfectiva(tasa);
        if (tasaValida.signum() == 0) {
            return BigDecimal.ZERO;
        }
        return totalSinDescuento.multiply(tasaValida).setScale(0, RoundingMode.HALF_UP);
    }

    public static BigDecimal aplicarDescuento(BigDecimal totalSinDescuento, BigDecimal tasa) {
        if (totalSinDescuento == null || totalSinDescuento.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal descuento = calcularDescuento(totalSinDescuento, tasa);
        return totalSinDescuento.subtract(descuento).max(BigDecimal.ZERO);
    }

    public static BigDecimal porcentajeVisible(BigDecimal tasa) {
        return tasaEfectiva(tasa).multiply(CIEN).setScale(2, RoundingMode.HALF_UP);
    }

    public enum TipoDescuentoAplicado {
        NINGUNO,
        PROMOCIONAL,
        PERSONAL
    }

    public record ResultadoDescuentoUnitario(
            BigDecimal precioOriginal,
            BigDecimal precioFinal,
            Double porcentajeAplicado,
            TipoDescuentoAplicado tipo,
            String descripcion
    ) {}

    public record ResultadoDescuentoReserva(
            BigDecimal totalFinal,
            TipoDescuentoAplicado tipo,
            BigDecimal porcentajeDescuentoPersonal,
            BigDecimal montoDescuentoPersonal,
            BigDecimal porcentajeDescuentoPromocional,
            BigDecimal montoDescuentoPromocional,
            String descripcionDescuentoPromocional
    ) {}

    /**
     * Selecciona un único descuento (sin acumular) eligiendo el mayor ahorro disponible
     * para el precio unitario de un vuelo (promocional vs beneficio de personal).
     */
    public static ResultadoDescuentoUnitario resolverMejorDescuentoUnitario(
            Double precioOriginal,
            DescuentoVuelo promoVigente,
            User usuario,
            BigDecimal tasaPersonalConfigurada) {
        if (precioOriginal == null || precioOriginal <= 0) {
            return new ResultadoDescuentoUnitario(
                    BigDecimal.ZERO, BigDecimal.ZERO, null, TipoDescuentoAplicado.NINGUNO, null);
        }
        BigDecimal base = BigDecimal.valueOf(precioOriginal).setScale(2, RoundingMode.HALF_UP);
        BigDecimal precioPromo = base;
        double pctPromo = 0.0;
        if (promoVigente != null && promoVigente.getPorcentaje() != null && promoVigente.getPorcentaje() > 0) {
            precioPromo = promoVigente.calcularPrecioConDescuento(precioOriginal);
            pctPromo = promoVigente.getPorcentaje();
        }

        boolean esPersonal = aplicaDescuento(usuario);
        BigDecimal tasaPersonal = esPersonal ? tasaEfectiva(tasaPersonalConfigurada) : BigDecimal.ZERO;
        BigDecimal precioPersonal = base;
        double pctPersonal = 0.0;
        if (esPersonal && tasaPersonal.signum() > 0) {
            BigDecimal factor = BigDecimal.ONE.subtract(tasaPersonal);
            precioPersonal = base.multiply(factor).setScale(2, RoundingMode.HALF_UP).max(BigDecimal.ZERO);
            pctPersonal = porcentajeVisible(tasaPersonal).doubleValue();
        }

        if (pctPromo <= 0 && pctPersonal <= 0) {
            return new ResultadoDescuentoUnitario(base, base, null, TipoDescuentoAplicado.NINGUNO, null);
        }
        if (pctPromo > 0 && (pctPersonal <= 0 || precioPromo.compareTo(precioPersonal) <= 0)) {
            return new ResultadoDescuentoUnitario(
                    base,
                    precioPromo,
                    pctPromo,
                    TipoDescuentoAplicado.PROMOCIONAL,
                    promoVigente.getDescripcion());
        }
        return new ResultadoDescuentoUnitario(
                base,
                precioPersonal,
                pctPersonal,
                TipoDescuentoAplicado.PERSONAL,
                "Beneficio de personal");
    }

    /**
     * Calcula el total final de una reserva eligiendo el mayor descuento válido sin acumular
     * (descuento promocional del vuelo vs descuento de personal).
     */
    public static ResultadoDescuentoReserva resolverMejorDescuentoReserva(
            BigDecimal totalSinDescuento,
            BigDecimal totalConPromocion,
            DescuentoVuelo promoVigente,
            User usuario,
            BigDecimal tasaPersonalConfigurada) {
        BigDecimal sinDesc = totalSinDescuento != null ? totalSinDescuento.max(BigDecimal.ZERO) : BigDecimal.ZERO;
        boolean tienePromo = promoVigente != null
                && promoVigente.getPorcentaje() != null
                && promoVigente.getPorcentaje() > 0
                && totalConPromocion != null
                && totalConPromocion.compareTo(sinDesc) < 0;
        BigDecimal candPromo = tienePromo ? totalConPromocion.max(BigDecimal.ZERO) : sinDesc;

        boolean esPersonal = aplicaDescuento(usuario);
        BigDecimal tasa = esPersonal ? tasaEfectiva(tasaPersonalConfigurada) : BigDecimal.ZERO;
        BigDecimal montoPersonal = (esPersonal && tasa.signum() > 0)
                ? calcularDescuento(sinDesc, tasa)
                : BigDecimal.ZERO;
        BigDecimal candPersonal = sinDesc.subtract(montoPersonal).max(BigDecimal.ZERO);
        boolean tienePersonal = esPersonal && montoPersonal.signum() > 0;

        if (!tienePromo && !tienePersonal) {
            return new ResultadoDescuentoReserva(
                    sinDesc, TipoDescuentoAplicado.NINGUNO, null, null, null, null, null);
        }

        // Gana la opción con menor total final (mayor ahorro para el usuario)
        if (tienePromo && (!tienePersonal || candPromo.compareTo(candPersonal) <= 0)) {
            BigDecimal ahorroPromo = sinDesc.subtract(candPromo).max(BigDecimal.ZERO);
            BigDecimal pctPromo = BigDecimal.valueOf(promoVigente.getPorcentaje()).setScale(2, RoundingMode.HALF_UP);
            return new ResultadoDescuentoReserva(
                    candPromo,
                    TipoDescuentoAplicado.PROMOCIONAL,
                    null,
                    null,
                    pctPromo,
                    ahorroPromo,
                    promoVigente.getDescripcion());
        }

        return new ResultadoDescuentoReserva(
                candPersonal,
                TipoDescuentoAplicado.PERSONAL,
                porcentajeVisible(tasa),
                montoPersonal,
                null,
                null,
                null);
    }
}

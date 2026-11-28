package com.hoteles.gestion.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Cotización de una estancia: noches × tarifa = subtotal; impuestos = IVA + ISH (impuesto sobre hospedaje);
 * total = subtotal + impuestos. Las tasas se configuran en application.properties (app.impuestos.*).
 */
@Component
public class CalculadoraTarifas {

    public record Cotizacion(BigDecimal precioNoche, int noches, BigDecimal subtotal, BigDecimal iva, BigDecimal ish,
                             BigDecimal impuestos, BigDecimal total, BigDecimal tasaIva, BigDecimal tasaIsh) {
    }

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);

    private final BigDecimal tasaIva;
    private final BigDecimal tasaIsh;

    public CalculadoraTarifas(@Value("${app.impuestos.iva:16}") BigDecimal tasaIva,
                              @Value("${app.impuestos.ish:3}") BigDecimal tasaIsh) {
        this.tasaIva = tasaIva;
        this.tasaIsh = tasaIsh;
    }

    public Cotizacion cotizar(BigDecimal precioNoche, int noches) {
        BigDecimal subtotal = precioNoche.multiply(BigDecimal.valueOf(noches)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal iva = porcentaje(subtotal, tasaIva);
        BigDecimal ish = porcentaje(subtotal, tasaIsh);
        BigDecimal impuestos = iva.add(ish);
        return new Cotizacion(precioNoche, noches, subtotal, iva, ish, impuestos, subtotal.add(impuestos), tasaIva, tasaIsh);
    }

    public BigDecimal getTasaIva() {
        return tasaIva;
    }

    public BigDecimal getTasaIsh() {
        return tasaIsh;
    }

    private static BigDecimal porcentaje(BigDecimal base, BigDecimal tasa) {
        return base.multiply(tasa).divide(CIEN, 2, RoundingMode.HALF_UP);
    }
}

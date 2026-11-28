package com.hoteles.gestion.pagos.dto;

import com.hoteles.gestion.pagos.TarjetasPrueba;

import java.math.BigDecimal;
import java.util.List;

/**
 * Configuración pública del checkout. modo: "stripe" (Stripe en modo de prueba, se usa Stripe Elements con la llave
 * publicable pk_test_...) o "simulacion" (sin llaves: formulario local que solo acepta tarjetas de prueba).
 */
public record ConfigPago(String modo, String publishableKey, String moneda, int minutosRetencion,
                         BigDecimal tasaIva, BigDecimal tasaIsh, List<TarjetasPrueba.Tarjeta> tarjetasPrueba) {
}

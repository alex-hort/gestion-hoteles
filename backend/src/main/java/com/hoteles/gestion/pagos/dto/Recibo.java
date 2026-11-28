package com.hoteles.gestion.pagos.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** Comprobante digital del pago de una estancia. */
public record Recibo(
        String numeroRecibo,
        LocalDateTime fechaPago,
        String estadoPago,
        String folio,
        String codigoConfirmacion,
        String estadoReservacion,
        String huesped,
        String correo,
        String hotel,
        String direccionHotel,
        String ciudad,
        String habitacion,
        String tipo,
        Integer huespedes,
        LocalDate entrada,
        LocalDate salida,
        Integer noches,
        BigDecimal precioNoche,
        BigDecimal subtotal,
        BigDecimal impuestos,
        BigDecimal tasaIva,
        BigDecimal tasaIsh,
        BigDecimal total,
        String moneda,
        String metodoPago,
        String proveedor,
        String referencia,
        boolean modoPrueba
) {
}

package com.hoteles.gestion.pagos.dto;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;

/**
 * resultado: "aprobado" (reservación Confirmada, con código y recibo) · "rechazado" (habitación liberada) ·
 * "pendiente" (Stripe aún procesa o falta autenticación).
 */
public record ResultadoPago(String resultado, String mensaje, ReservacionResponse reservacion, Recibo recibo) {
}

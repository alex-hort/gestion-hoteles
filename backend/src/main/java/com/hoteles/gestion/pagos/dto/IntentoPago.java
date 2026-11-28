package com.hoteles.gestion.pagos.dto;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** Respuesta al iniciar el cobro: lo necesario para mostrar Stripe Elements (clientSecret) o el formulario simulado. */
public record IntentoPago(String modo, String publishableKey, String clientSecret, String referencia,
                          BigDecimal monto, String moneda, LocalDateTime retencionExpira, ReservacionResponse reservacion) {
}

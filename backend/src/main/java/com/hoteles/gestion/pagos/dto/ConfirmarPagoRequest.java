package com.hoteles.gestion.pagos.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * referencia: id del PaymentIntent (pi_...) o de la simulación (sim_...).
 * tarjeta: SOLO en modo simulación, el número de una tarjeta de prueba de Stripe (en modo Stripe la tarjeta nunca
 * pasa por este servidor: la captura Stripe Elements).
 */
public record ConfirmarPagoRequest(
        @NotBlank(message = "Falta la referencia del pago")
        @Size(max = 80, message = "La referencia no es válida")
        String referencia,
        @Size(max = 25, message = "El número de tarjeta no es válido")
        String tarjeta
) {
}

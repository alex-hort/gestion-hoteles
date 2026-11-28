package com.hoteles.gestion.pagos;

import java.util.List;
import java.util.Map;

/**
 * Tarjetas de prueba oficiales de Stripe (https://docs.stripe.com/testing) y la traducción al español de los motivos
 * de rechazo. Se usan en la simulación local (sin llaves) y para explicar los rechazos que devuelve Stripe.
 */
public final class TarjetasPrueba {

    private TarjetasPrueba() {
    }

    public record Tarjeta(String numero, String marca, String resultado, String codigo, String descripcion) {
    }

    public static final List<Tarjeta> TODAS = List.of(
            new Tarjeta("4242424242424242", "visa", "aprobada", null, "Visa · pago aprobado"),
            new Tarjeta("5555555555554444", "mastercard", "aprobada", null, "Mastercard · pago aprobado"),
            new Tarjeta("378282246310005", "amex", "aprobada", null, "American Express · pago aprobado"),
            new Tarjeta("4000000000000002", "visa", "rechazada", "generic_decline", "Rechazo genérico"),
            new Tarjeta("4000000000009995", "visa", "rechazada", "insufficient_funds", "Fondos insuficientes"),
            new Tarjeta("4000000000009987", "visa", "rechazada", "lost_card", "Tarjeta reportada como extraviada"),
            new Tarjeta("4000000000000069", "visa", "rechazada", "expired_card", "Tarjeta vencida"),
            new Tarjeta("4000000000000127", "visa", "rechazada", "incorrect_cvc", "CVC incorrecto"),
            new Tarjeta("4000000000000119", "visa", "rechazada", "processing_error", "Error de procesamiento"));

    private static final Map<String, String> MENSAJES = Map.ofEntries(
            Map.entry("generic_decline", "La tarjeta fue rechazada. Use otra tarjeta o comuníquese con su banco."),
            Map.entry("card_declined", "La tarjeta fue rechazada. Use otra tarjeta o comuníquese con su banco."),
            Map.entry("insufficient_funds", "La tarjeta no tiene fondos suficientes."),
            Map.entry("lost_card", "La tarjeta fue reportada como extraviada. Use otra tarjeta."),
            Map.entry("stolen_card", "La tarjeta fue reportada como robada. Use otra tarjeta."),
            Map.entry("expired_card", "La tarjeta está vencida."),
            Map.entry("incorrect_cvc", "El código de seguridad (CVC) es incorrecto."),
            Map.entry("processing_error", "Ocurrió un error al procesar la tarjeta. Intente de nuevo."),
            Map.entry("incorrect_number", "El número de tarjeta es incorrecto."),
            Map.entry("authentication_required", "El banco solicitó una autenticación que no se completó."),
            Map.entry("payment_intent_authentication_failure", "No se completó la autenticación de la tarjeta."));

    public static Tarjeta buscar(String numero) {
        String digitos = numero == null ? "" : numero.replaceAll("\\D", "");
        return TODAS.stream().filter(t -> t.numero().equals(digitos)).findFirst().orElse(null);
    }

    /** Mensaje en español para un código de Stripe (decline_code o code); si no se conoce, el original o uno genérico. */
    public static String mensaje(String codigoDeclinacion, String codigo, String original) {
        if (codigoDeclinacion != null && MENSAJES.containsKey(codigoDeclinacion)) return MENSAJES.get(codigoDeclinacion);
        if (codigo != null && MENSAJES.containsKey(codigo)) return MENSAJES.get(codigo);
        return original != null && !original.isBlank() ? original : "El pago fue rechazado.";
    }
}

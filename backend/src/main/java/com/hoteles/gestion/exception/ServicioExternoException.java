package com.hoteles.gestion.exception;

/** Un servicio externo (Stripe, síntesis de voz) no respondió como se esperaba. Se responde 502 con el mensaje. */
public class ServicioExternoException extends RuntimeException {
    public ServicioExternoException(String mensaje) {
        super(mensaje);
    }

    public ServicioExternoException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}

package com.hoteles.gestion.auth.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

/** Respuesta simple con mensaje para mostrar al usuario. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MensajeResponse(
        String mensaje,
        String correo,
        Boolean correoEnviado
) {
    public static MensajeResponse de(String mensaje) {
        return new MensajeResponse(mensaje, null, null);
    }
}

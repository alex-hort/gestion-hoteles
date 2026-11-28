package com.hoteles.gestion.auth.dto;

import java.time.Instant;

/** Respuesta de un inicio de sesión exitoso: el JWT para la cabecera Authorization y los datos del usuario. */
public record SesionResponse(
        String token,
        String tipo,
        Instant expira,
        UsuarioResponse usuario
) {
}

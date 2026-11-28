package com.hoteles.gestion.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** identificador: correo electrónico o teléfono registrado. */
public record LoginRequest(
        @NotBlank(message = "Escriba su correo electrónico o teléfono")
        @Size(max = 120, message = "El correo o teléfono no es válido")
        String identificador,

        @NotBlank(message = "Escriba su contraseña")
        @Size(max = 64, message = "La contraseña no es válida")
        String password,

        Boolean recordarme
) {
}

package com.hoteles.gestion.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CorreoRequest(
        @NotBlank(message = "El correo electrónico es obligatorio")
        @Size(max = 120, message = "El correo no es válido")
        String correo
) {
}

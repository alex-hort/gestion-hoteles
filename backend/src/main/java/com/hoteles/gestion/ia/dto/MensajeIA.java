package com.hoteles.gestion.ia.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Un mensaje anterior de la conversación. rol: "usuario" o "asistente". */
public record MensajeIA(
        @NotBlank @Pattern(regexp = "usuario|asistente", message = "El rol debe ser usuario o asistente.") String rol,
        @NotBlank @Size(max = 4000, message = "Un mensaje del historial no puede exceder 4000 caracteres.") String texto
) {
}

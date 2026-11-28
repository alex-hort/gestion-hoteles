package com.hoteles.gestion.ia.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * proveedor es opcional: "ollama" o "claude" (si no se envía se usa app.ia.proveedor).
 * historial es opcional: mensajes anteriores de la conversación (necesario para que la IA pida los datos
 * que faltan de una reservación y luego la registre).
 * voz es opcional: true cuando el mensaje se dictó por micrófono y la respuesta se leerá en voz alta.
 */
public record PreguntaIA(
        @NotBlank(message = "Escriba una pregunta.")
        @Size(max = 500, message = "La pregunta no puede exceder 500 caracteres.")
        String pregunta,
        String proveedor,
        @Valid
        @Size(max = 20, message = "El historial no puede tener más de 20 mensajes.")
        List<MensajeIA> historial,
        Boolean voz
) {
}

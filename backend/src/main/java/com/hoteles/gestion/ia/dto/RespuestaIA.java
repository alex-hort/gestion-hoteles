package com.hoteles.gestion.ia.dto;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;

import java.util.List;

/** reservaciones: las que la IA creó o canceló durante esta respuesta (vacía si solo consultó). */
public record RespuestaIA(
        String pregunta,
        String respuesta,
        String proveedor,
        String modelo,
        List<LlamadaHerramienta> herramientas,
        List<ReservacionResponse> reservaciones,
        long milisegundos
) {
}

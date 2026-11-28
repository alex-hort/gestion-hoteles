package com.hoteles.gestion.entity;

import com.fasterxml.jackson.annotation.JsonValue;

/** Quién registró la reservación: formulario, asistente de IA o la recepción (huésped que llegó sin reservar). */
public enum OrigenReservacion {
    MANUAL("Manual"),
    IA("Asistente IA"),
    RECEPCION("Recepción");

    private final String etiqueta;

    OrigenReservacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    @JsonValue
    public String getEtiqueta() {
        return etiqueta;
    }

    public static OrigenReservacion desdeTexto(String texto) {
        for (OrigenReservacion o : values()) {
            if (o.etiqueta.equalsIgnoreCase(texto) || o.name().equalsIgnoreCase(texto)) {
                return o;
            }
        }
        throw new IllegalArgumentException("Origen no permitido: " + texto);
    }
}

package com.hoteles.gestion.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Estado físico de una habitación. En la BD y en el JSON se usa la etiqueta ("Disponible", etc.).
 * <pre>
 *  Disponible (limpia y lista) ──asignar en recepción──▶ Reservada ──check-in──▶ Ocupada ──check-out──▶ Limpieza
 *        ▲                                  │ (cancelar / expira)                                          │
 *        └──────────────────────────────────┴───────────────────── limpieza terminada ◀────────────────────┘
 *  Disponible / Limpieza ◀──▶ Mantenimiento (manual)
 * </pre>
 * Las transiciones se validan en {@link com.hoteles.gestion.service.MaquinaEstados}.
 */
public enum EstadoHabitacion {
    DISPONIBLE("Disponible"),
    RESERVADA("Reservada"),
    OCUPADA("Ocupada"),
    LIMPIEZA("Limpieza"),
    MANTENIMIENTO("Mantenimiento");

    /** Estados en los que la habitación NO puede venderse para hoy (ya hay alguien o está asignada). */
    public static final java.util.Set<EstadoHabitacion> NO_VENDIBLES_HOY = java.util.EnumSet.of(RESERVADA, OCUPADA, MANTENIMIENTO);

    private final String etiqueta;

    EstadoHabitacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    @JsonValue
    public String getEtiqueta() {
        return etiqueta;
    }

    @JsonCreator
    public static EstadoHabitacion desdeTexto(String texto) {
        if (texto == null) {
            return null;
        }
        String valor = texto.trim();
        for (EstadoHabitacion e : values()) {
            if (e.etiqueta.equalsIgnoreCase(valor) || e.name().equalsIgnoreCase(valor)) {
                return e;
            }
        }
        throw new IllegalArgumentException("Estado no permitido: " + texto);
    }
}

package com.hoteles.gestion.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.EnumSet;
import java.util.Set;

/**
 * Ciclo de vida de una reservación (modelo estándar de la industria hotelera):
 * <pre>
 *  Huésped en línea:  Pendiente de pago ──pago aprobado──▶ Confirmada ──check-in──▶ Hospedada ──check-out──▶ Finalizada
 *                          │  └─pago rechazado──▶ Pago rechazado (se libera la habitación)
 *                          └─tiempo agotado / abandono──▶ Expirada (se libera la habitación)
 *  Administrador:     Confirmada (pago en recepción) ── … igual que arriba
 *  Confirmada u Hospedada ──cancelar──▶ Cancelada
 * </pre>
 */
public enum EstadoReservacion {
    PENDIENTE_PAGO("Pendiente de pago"),
    CONFIRMADA("Confirmada"),
    HOSPEDADA("Hospedada"),
    FINALIZADA("Finalizada"),
    CANCELADA("Cancelada"),
    PAGO_RECHAZADO("Pago rechazado"),
    EXPIRADA("Expirada");

    /** Estados que ocupan la habitación en sus fechas (además de las retenciones vigentes en Pendiente de pago). */
    public static final Set<EstadoReservacion> BLOQUEAN_FECHAS = EnumSet.of(CONFIRMADA, HOSPEDADA);

    /** Estados que cuentan como venta (noches vendidas e ingresos en los reportes). */
    public static final Set<EstadoReservacion> VENDIDAS = EnumSet.of(CONFIRMADA, HOSPEDADA, FINALIZADA);

    private final String etiqueta;

    EstadoReservacion(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    @JsonValue
    public String getEtiqueta() {
        return etiqueta;
    }

    @JsonCreator
    public static EstadoReservacion desdeTexto(String texto) {
        if (texto == null) {
            return null;
        }
        String valor = texto.trim();
        for (EstadoReservacion e : values()) {
            if (e.etiqueta.equalsIgnoreCase(valor) || e.name().equalsIgnoreCase(valor)) {
                return e;
            }
        }
        throw new IllegalArgumentException("Estado de reservación no permitido: " + texto);
    }
}

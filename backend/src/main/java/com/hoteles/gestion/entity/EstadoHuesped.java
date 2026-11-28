package com.hoteles.gestion.entity;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.EnumSet;
import java.util.Set;

/**
 * Estado del huésped en su registro de llegada (flujo de recepción).
 * <pre>
 *  Registro (huésped o recepción) ─▶ Pendiente de pago ─pago en mostrador o en línea─▶ Pagado ─check-in─▶ Hospedado ─check-out─▶ Finalizado
 *                                         │                                              │
 *                                         ├── sin pago dentro del límite ─▶ Expirado      └── cancelar ─▶ Cancelado
 *                                         └── cancelar ─▶ Cancelado
 * </pre>
 * El tiempo de estancia empieza a contar en el momento del registro (fecha_registro). Las transiciones permitidas se
 * validan en {@link com.hoteles.gestion.service.MaquinaEstados}.
 */
public enum EstadoHuesped {
    PENDIENTE_PAGO("Pendiente de pago"),
    PAGADO("Pagado"),
    HOSPEDADO("Hospedado"),
    FINALIZADO("Finalizado"),
    CANCELADO("Cancelado"),
    EXPIRADO("Expirado");

    /** Registros "vivos": aparecen en la cola de recepción. */
    public static final Set<EstadoHuesped> ACTIVOS = EnumSet.of(PENDIENTE_PAGO, PAGADO, HOSPEDADO);

    private final String etiqueta;

    EstadoHuesped(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    @JsonValue
    public String getEtiqueta() {
        return etiqueta;
    }

    @JsonCreator
    public static EstadoHuesped desdeTexto(String texto) {
        if (texto == null) {
            return null;
        }
        String valor = texto.trim();
        for (EstadoHuesped e : values()) {
            if (e.etiqueta.equalsIgnoreCase(valor) || e.name().equalsIgnoreCase(valor)) {
                return e;
            }
        }
        throw new IllegalArgumentException("Estado de huésped no permitido: " + texto);
    }
}

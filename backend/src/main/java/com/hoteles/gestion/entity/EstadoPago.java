package com.hoteles.gestion.entity;

/** Estado de un cobro en línea (refleja el PaymentIntent de Stripe o la simulación local). */
public enum EstadoPago {
    PENDIENTE("Pendiente"),
    APROBADO("Pagado"),
    RECHAZADO("Rechazado"),
    CANCELADO("Cancelado"),
    REEMBOLSADO("Reembolsado");

    private final String etiqueta;

    EstadoPago(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    public String getEtiqueta() {
        return etiqueta;
    }
}

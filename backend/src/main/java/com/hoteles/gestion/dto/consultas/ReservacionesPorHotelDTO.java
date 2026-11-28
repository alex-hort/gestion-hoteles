package com.hoteles.gestion.dto.consultas;

import java.math.BigDecimal;

/** Reservaciones vendidas (Confirmada, Hospedada, Finalizada) por hotel: cantidad, noches vendidas e ingreso (con impuestos). */
public record ReservacionesPorHotelDTO(
        String hotel,
        Long reservaciones,
        Long noches,
        BigDecimal ingresos
) {
}

package com.hoteles.gestion.dto.reservaciones;

import java.math.BigDecimal;

/**
 * Habitación que puede reservarse en un rango de fechas, con la cotización ya calculada:
 * subtotal = tarifa × noches, impuestos = IVA + ISH, total = precio final.
 */
public record HabitacionLibreDTO(
        Long idHabitacion,
        Long idHotel,
        String hotel,
        String ciudad,
        String numero,
        Integer piso,
        Long idTipo,
        String tipo,
        Integer capacidad,
        String descripcion,
        BigDecimal precioNoche,
        Integer noches,
        BigDecimal subtotal,
        BigDecimal impuestos,
        BigDecimal total,
        String imagenUrl
) {
}

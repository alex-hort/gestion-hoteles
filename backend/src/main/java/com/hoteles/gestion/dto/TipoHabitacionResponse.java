package com.hoteles.gestion.dto;

import java.math.BigDecimal;

public record TipoHabitacionResponse(
        Long id,
        String nombre,
        Integer capacidad,
        String descripcion,
        BigDecimal precioBase,
        long habitacionesAsociadas
) {
}

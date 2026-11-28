package com.hoteles.gestion.dto.consultas;

import java.math.BigDecimal;

public record HabitacionDisponibleDTO(
        Long idHabitacion,
        String hotel,
        String habitacion,
        Integer piso,
        String tipo,
        Integer capacidad,
        BigDecimal precioBase
) {
}

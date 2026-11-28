package com.hoteles.gestion.dto.consultas;

import com.hoteles.gestion.entity.EstadoHabitacion;

import java.math.BigDecimal;

public record HabitacionPorHotelTipoDTO(
        String hotel,
        String habitacion,
        Integer piso,
        EstadoHabitacion estado,
        String tipo,
        Integer capacidad,
        BigDecimal precioBase
) {
}

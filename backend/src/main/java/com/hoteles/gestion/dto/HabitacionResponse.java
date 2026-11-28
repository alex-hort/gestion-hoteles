package com.hoteles.gestion.dto;

import com.hoteles.gestion.entity.EstadoHabitacion;

import java.math.BigDecimal;

/**
 * capacidad, precioBase y descripcion son los valores EFECTIVOS (personalizados o, si no hay, los del tipo).
 * Los campos *Personalizado/a traen solo lo que el administrador fijó para esta habitación (null = hereda del tipo).
 */
public record HabitacionResponse(
        Long id,
        Long idHotel,
        String hotel,
        boolean hotelActivo,
        Long idTipo,
        String tipo,
        Integer capacidad,
        BigDecimal precioBase,
        String numero,
        Integer piso,
        EstadoHabitacion estado,
        String descripcion,
        BigDecimal precioPersonalizado,
        Integer capacidadPersonalizada,
        String descripcionPersonalizada,
        BigDecimal precioTipo,
        Integer capacidadTipo,
        String imagenUrl
) {
}

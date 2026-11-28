package com.hoteles.gestion.dto;

public record HotelResponse(
        Long id,
        String nombre,
        String direccion,
        String ciudad,
        String telefono,
        String correo,
        boolean activo,
        long totalHabitaciones
) {
}

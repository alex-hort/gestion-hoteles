package com.hoteles.gestion.dto.reservaciones;

import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.OrigenReservacion;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Reservación tal como la ve la interfaz. total = subtotal + impuestos (precio final).
 * codigoConfirmacion solo existe cuando la reservación quedó Confirmada; retencionExpira solo en Pendiente de pago.
 * estadoPago: "Pagado" | "Pendiente" | "Rechazado" | "Reembolsado" | "En recepción" (sin pago en línea).
 */
public record ReservacionResponse(
        Long id,
        String folio,
        Long idHabitacion,
        String numeroHabitacion,
        Integer piso,
        Long idHotel,
        String hotel,
        String ciudad,
        String tipo,
        Integer capacidad,
        String nombreHuesped,
        String correoHuesped,
        String telefonoHuesped,
        Integer huespedes,
        LocalDate fechaEntrada,
        LocalDate fechaSalida,
        Integer noches,
        BigDecimal precioNoche,
        BigDecimal total,
        EstadoReservacion estado,
        OrigenReservacion origen,
        String notas,
        LocalDateTime fechaRegistro,
        BigDecimal subtotal,
        BigDecimal impuestos,
        String codigoConfirmacion,
        LocalDateTime retencionExpira,
        String estadoPago,
        String metodoPago,
        String imagenUrl
) {
}

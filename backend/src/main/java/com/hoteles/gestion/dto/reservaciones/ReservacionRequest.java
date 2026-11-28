package com.hoteles.gestion.dto.reservaciones;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.*;

import java.time.LocalDate;

/** Datos para registrar una reservación (formulario manual o asistente de IA). */
public record ReservacionRequest(
        @NotNull(message = "Debe seleccionar una habitación")
        Long idHabitacion,

        @NotBlank(message = "El nombre del huésped es obligatorio")
        @Size(max = 120, message = "El nombre no puede exceder 120 caracteres")
        String nombreHuesped,

        @NotBlank(message = "El correo del huésped es obligatorio")
        @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$",
                message = "El correo electrónico tiene un formato incorrecto")
        String correoHuesped,

        /** Opcional. Si se envía, debe tener de 10 a 15 dígitos. */
        @Pattern(regexp = "^$|^(?=(?:\\D*\\d){10,15}\\D*$)\\+?[0-9\\s\\-()]+$",
                message = "El teléfono no es válido (use de 10 a 15 dígitos)")
        String telefonoHuesped,

        @NotNull(message = "Indique el número de huéspedes")
        @Min(value = 1, message = "Debe haber al menos 1 huésped")
        @Max(value = 50, message = "El número de huéspedes no es válido")
        Integer huespedes,

        @NotNull(message = "La fecha de entrada es obligatoria")
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate fechaEntrada,

        @NotNull(message = "La fecha de salida es obligatoria")
        @JsonFormat(pattern = "yyyy-MM-dd")
        LocalDate fechaSalida,

        @Size(max = 300, message = "Las notas no pueden exceder 300 caracteres")
        String notas
) {
}

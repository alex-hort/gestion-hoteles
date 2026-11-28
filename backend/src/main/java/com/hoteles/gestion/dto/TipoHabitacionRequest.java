package com.hoteles.gestion.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;

public record TipoHabitacionRequest(
        @NotBlank(message = "El nombre del tipo de habitación es obligatorio")
        @Size(max = 80, message = "El nombre no puede exceder 80 caracteres")
        String nombre,

        @NotNull(message = "La capacidad es obligatoria")
        @Min(value = 1, message = "La capacidad debe ser mayor que cero")
        @Max(value = 50, message = "La capacidad no puede ser mayor a 50 personas")
        Integer capacidad,

        @NotBlank(message = "La descripción es obligatoria")
        @Size(max = 500, message = "La descripción no puede exceder 500 caracteres")
        String descripcion,

        @NotNull(message = "El precio base es obligatorio")
        @DecimalMin(value = "0.00", message = "El precio base no puede ser negativo")
        @Digits(integer = 8, fraction = 2, message = "El precio base admite hasta 8 enteros y 2 decimales")
        BigDecimal precioBase
) {
}

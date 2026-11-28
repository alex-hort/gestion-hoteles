package com.hoteles.gestion.dto;

import com.hoteles.gestion.entity.EstadoHabitacion;
import jakarta.validation.constraints.*;

import java.math.BigDecimal;

/**
 * Alta / edición de una habitación. precioNoche, capacidad y descripcion son opcionales:
 * si se dejan vacíos se usan los del tipo de habitación. La fotografía se sube aparte (multipart).
 */
public record HabitacionRequest(
        @NotNull(message = "Debe seleccionar un hotel")
        Long idHotel,

        @NotNull(message = "Debe seleccionar un tipo de habitación")
        Long idTipo,

        @NotBlank(message = "El número de habitación es obligatorio")
        @Size(max = 10, message = "El número de habitación no puede exceder 10 caracteres")
        String numero,

        @NotNull(message = "El piso es obligatorio")
        @Min(value = 0, message = "El piso no es válido (debe ser 0 o mayor)")
        @Max(value = 100, message = "El piso no es válido (máximo 100)")
        Integer piso,

        @NotNull(message = "El estado es obligatorio")
        EstadoHabitacion estado,

        @DecimalMin(value = "0.0", message = "El precio no puede ser negativo")
        @Digits(integer = 8, fraction = 2, message = "El precio no es válido (máximo 2 decimales)")
        BigDecimal precioNoche,

        @Min(value = 1, message = "La capacidad debe ser de al menos 1 persona")
        @Max(value = 20, message = "La capacidad máxima es de 20 personas")
        Integer capacidad,

        @Size(max = 500, message = "La descripción no puede exceder 500 caracteres")
        String descripcion
) {
}

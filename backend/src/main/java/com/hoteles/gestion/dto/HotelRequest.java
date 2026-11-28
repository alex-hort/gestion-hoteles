package com.hoteles.gestion.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record HotelRequest(
        @NotBlank(message = "El nombre del hotel es obligatorio")
        @Size(max = 120, message = "El nombre no puede exceder 120 caracteres")
        String nombre,

        @NotBlank(message = "La dirección es obligatoria")
        @Size(max = 200, message = "La dirección no puede exceder 200 caracteres")
        String direccion,

        @NotBlank(message = "La ciudad es obligatoria")
        @Size(max = 100, message = "La ciudad no puede exceder 100 caracteres")
        String ciudad,

        @NotBlank(message = "El teléfono es obligatorio")
        @Pattern(regexp = "^(?=(?:\\D*\\d){10,15}\\D*$)\\+?[0-9\\s\\-()]+$",
                message = "El teléfono no es válido (use de 10 a 15 dígitos)")
        String telefono,

        @NotBlank(message = "El correo electrónico es obligatorio")
        @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$",
                message = "El correo electrónico tiene un formato incorrecto")
        String correo,

        /** Si no se envía: en alta se asume true; en modificación se conserva el valor actual. */
        Boolean activo
) {
}

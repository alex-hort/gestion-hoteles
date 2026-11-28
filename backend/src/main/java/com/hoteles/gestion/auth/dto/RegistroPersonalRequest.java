package com.hoteles.gestion.auth.dto;

import com.hoteles.gestion.entity.RolUsuario;
import jakarta.validation.constraints.*;

/** Alta de personal del hotel (Administrador, Gerente o Recepcionista) por un administrador. La cuenta queda verificada. */
public record RegistroPersonalRequest(
        @NotBlank(message = "El nombre es obligatorio")
        @Size(max = 80, message = "El nombre no puede exceder 80 caracteres")
        String nombre,

        @NotBlank(message = "Los apellidos son obligatorios")
        @Size(max = 80, message = "Los apellidos no pueden exceder 80 caracteres")
        String apellidos,

        @NotBlank(message = "El correo electrónico es obligatorio")
        @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
        @Pattern(regexp = "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$",
                message = "El correo electrónico tiene un formato incorrecto")
        String correo,

        @Pattern(regexp = "^$|^(?=(?:\\D*\\d){10,15}\\D*$)\\+?[0-9\\s\\-()]+$",
                message = "El teléfono no es válido (use de 10 a 15 dígitos)")
        String telefono,

        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 64, message = "La contraseña debe tener entre 8 y 64 caracteres")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).*$",
                message = "La contraseña debe incluir mayúscula, minúscula, número y un símbolo")
        String password,

        @NotNull(message = "Elija el rol: Administrador, Gerente o Recepcionista")
        RolUsuario rol
) {
}

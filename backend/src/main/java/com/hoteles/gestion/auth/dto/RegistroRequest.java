package com.hoteles.gestion.auth.dto;

import jakarta.validation.constraints.*;

/** Datos del formulario de registro. La contraseña debe ser segura y se guarda como hash BCrypt. */
public record RegistroRequest(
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

        /** Opcional; si se registra, también sirve para iniciar sesión. */
        @Pattern(regexp = "^$|^(?=(?:\\D*\\d){10,15}\\D*$)\\+?[0-9\\s\\-()]+$",
                message = "El teléfono no es válido (use de 10 a 15 dígitos)")
        String telefono,

        @NotBlank(message = "La contraseña es obligatoria")
        @Size(min = 8, max = 64, message = "La contraseña debe tener entre 8 y 64 caracteres")
        @Pattern(regexp = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9]).*$",
                message = "La contraseña debe incluir mayúscula, minúscula, número y un símbolo")
        String password,

        @NotBlank(message = "Confirme la contraseña")
        String confirmarPassword,

        @NotNull(message = "Debe aceptar los términos y el aviso de privacidad")
        @AssertTrue(message = "Debe aceptar los términos y el aviso de privacidad")
        Boolean aceptaTerminos
) {
}

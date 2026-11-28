package com.hoteles.gestion.auth.dto;

import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;

import java.time.LocalDateTime;

/** Datos públicos de una cuenta (nunca incluye el hash de la contraseña ni tokens). */
public record UsuarioResponse(
        Long id,
        String nombre,
        String apellidos,
        String nombreCompleto,
        String correo,
        String telefono,
        RolUsuario rol,
        String rolEtiqueta,
        boolean verificado,
        boolean activo,
        boolean bloqueado,
        LocalDateTime fechaRegistro,
        LocalDateTime ultimoAcceso
) {
    public static UsuarioResponse de(Usuario u, LocalDateTime ahora) {
        boolean bloqueado = u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora);
        return new UsuarioResponse(u.getId(), u.getNombre(), u.getApellidos(), u.getNombreCompleto(), u.getCorreo(),
                u.getTelefono(), u.getRol(), u.getRol().getEtiqueta(), u.isVerificado(), u.isActivo(), bloqueado,
                u.getFechaRegistro(), u.getUltimoAcceso());
    }
}

package com.hoteles.gestion.security;

import com.hoteles.gestion.entity.RolUsuario;

/** Datos del usuario de la petición en curso (se obtienen del JWT y se validan contra la base de datos). */
public record UsuarioAutenticado(Long id, String nombre, String correo, RolUsuario rol) {
}

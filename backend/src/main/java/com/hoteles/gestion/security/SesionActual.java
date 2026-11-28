package com.hoteles.gestion.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.Optional;

/**
 * Acceso cómodo al usuario autenticado y a sus permisos desde los servicios.
 * <pre>
 *                     esAdmin  esOperativo  esAnalista  veTodo
 *  ADMIN                 ✓          ✓            ✓         ✓
 *  RECEPCIONISTA                    ✓                      ✓
 *  GERENTE                                       ✓         ✓  (solo lectura)
 *  HUESPED                                                    (solo lo propio)
 * </pre>
 */
@Component
public class SesionActual {

    public Optional<UsuarioAutenticado> usuario() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.getPrincipal() instanceof UsuarioAutenticado u) {
            return Optional.of(u);
        }
        return Optional.empty();
    }

    public boolean tieneRol(String... roles) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a == null || !a.isAuthenticated()) return false;
        return a.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                .anyMatch(x -> Arrays.stream(roles).anyMatch(r -> x.equals("ROLE_" + r)));
    }

    /** Administrador: control total del sistema. */
    public boolean esAdmin() {
        return tieneRol("ADMIN");
    }

    public boolean esRecepcionista() {
        return tieneRol("RECEPCIONISTA");
    }

    public boolean esGerente() {
        return tieneRol("GERENTE");
    }

    /** Personal del hotel (cualquier rol distinto de huésped). */
    public boolean esPersonal() {
        return tieneRol("ADMIN", "RECEPCIONISTA", "GERENTE");
    }

    /** Puede OPERAR reservaciones y registros de llegada (confirmar, cobrar en mostrador, check-in, check-out, cancelar). */
    public boolean esOperativo() {
        return tieneRol("ADMIN", "RECEPCIONISTA");
    }

    /** Puede VER las reservaciones de todos los huéspedes (el gerente solo lectura). */
    public boolean veTodo() {
        return esPersonal();
    }

    /** Acceso a reportes, analítica y Machine Learning. */
    public boolean esAnalista() {
        return tieneRol("ADMIN", "GERENTE");
    }
}

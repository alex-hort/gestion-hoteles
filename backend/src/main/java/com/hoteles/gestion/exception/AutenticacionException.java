package com.hoteles.gestion.exception;

import org.springframework.http.HttpStatus;

/**
 * Errores de acceso con un código que el frontend puede interpretar:
 * CREDENCIALES_INVALIDAS (401), CUENTA_NO_VERIFICADA (403), CUENTA_DESACTIVADA (403), CUENTA_BLOQUEADA (423),
 * ENLACE_INVALIDO (400), ENLACE_EXPIRADO (410).
 */
public class AutenticacionException extends RuntimeException {

    private final HttpStatus estado;
    private final String codigo;

    public AutenticacionException(HttpStatus estado, String codigo, String mensaje) {
        super(mensaje);
        this.estado = estado;
        this.codigo = codigo;
    }

    public HttpStatus getEstado() {
        return estado;
    }

    public String getCodigo() {
        return codigo;
    }
}

package com.hoteles.gestion.exception;

import java.util.Map;

/** 400: los datos enviados no son válidos (por ejemplo, un hotel o tipo inexistente en el formulario). */
public class SolicitudInvalidaException extends RuntimeException {

    private final Map<String, String> errores;

    public SolicitudInvalidaException(String campo, String mensaje) {
        super(mensaje);
        this.errores = Map.of(campo, mensaje);
    }

    public Map<String, String> getErrores() {
        return errores;
    }
}

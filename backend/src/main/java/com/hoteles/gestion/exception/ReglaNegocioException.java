package com.hoteles.gestion.exception;

/** 409: la operación viola una regla de negocio (duplicados, registros asociados, etc.). */
public class ReglaNegocioException extends RuntimeException {
    public ReglaNegocioException(String mensaje) {
        super(mensaje);
    }
}

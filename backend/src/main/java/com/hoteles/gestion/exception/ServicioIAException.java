package com.hoteles.gestion.exception;

/** 503: el modelo de lenguaje no respondió (Ollama apagado, API key inválida, etc.). */
public class ServicioIAException extends RuntimeException {
    public ServicioIAException(String mensaje, Throwable causa) {
        super(mensaje, causa);
    }
}

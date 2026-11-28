package com.hoteles.gestion.entity;

import com.fasterxml.jackson.annotation.JsonValue;

/** Quién capturó el registro de llegada: el propio huésped (desde su cuenta, en su celular o kiosco) o la recepción. */
public enum OrigenRegistro {
    AUTORREGISTRO("Autorregistro"),
    RECEPCION("Recepción");

    private final String etiqueta;

    OrigenRegistro(String etiqueta) {
        this.etiqueta = etiqueta;
    }

    @JsonValue
    public String getEtiqueta() {
        return etiqueta;
    }
}

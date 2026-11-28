package com.hoteles.gestion.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda el origen en la BD como 'Manual' o 'Asistente IA'. */
@Converter
public class OrigenReservacionConverter implements AttributeConverter<OrigenReservacion, String> {

    @Override
    public String convertToDatabaseColumn(OrigenReservacion origen) {
        return origen == null ? null : origen.getEtiqueta();
    }

    @Override
    public OrigenReservacion convertToEntityAttribute(String valor) {
        return valor == null ? null : OrigenReservacion.desdeTexto(valor);
    }
}

package com.hoteles.gestion.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda el estado del huésped con su etiqueta ('Pendiente de pago', 'Pagado', 'Hospedado'…). */
@Converter
public class EstadoHuespedConverter implements AttributeConverter<EstadoHuesped, String> {

    @Override
    public String convertToDatabaseColumn(EstadoHuesped estado) {
        return estado == null ? null : estado.getEtiqueta();
    }

    @Override
    public EstadoHuesped convertToEntityAttribute(String valor) {
        return valor == null ? null : EstadoHuesped.desdeTexto(valor);
    }
}

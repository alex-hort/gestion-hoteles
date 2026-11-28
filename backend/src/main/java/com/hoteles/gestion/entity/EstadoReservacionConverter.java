package com.hoteles.gestion.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda el estado en la BD con su etiqueta: 'Pendiente de pago', 'Confirmada', 'Hospedada', 'Finalizada', 'Cancelada'… */
@Converter
public class EstadoReservacionConverter implements AttributeConverter<EstadoReservacion, String> {

    @Override
    public String convertToDatabaseColumn(EstadoReservacion estado) {
        return estado == null ? null : estado.getEtiqueta();
    }

    @Override
    public EstadoReservacion convertToEntityAttribute(String valor) {
        return valor == null ? null : EstadoReservacion.desdeTexto(valor);
    }
}

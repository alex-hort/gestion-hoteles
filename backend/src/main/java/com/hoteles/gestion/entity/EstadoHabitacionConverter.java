package com.hoteles.gestion.entity;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Guarda el estado en la BD como 'Disponible', 'Reservada', 'Ocupada', 'Limpieza' o 'Mantenimiento'. */
@Converter
public class EstadoHabitacionConverter implements AttributeConverter<EstadoHabitacion, String> {

    @Override
    public String convertToDatabaseColumn(EstadoHabitacion estado) {
        return estado == null ? null : estado.getEtiqueta();
    }

    @Override
    public EstadoHabitacion convertToEntityAttribute(String valor) {
        return valor == null ? null : EstadoHabitacion.desdeTexto(valor);
    }
}

package com.hoteles.gestion.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.time.LocalDateTime;
import java.util.Map;

/** Formato uniforme de error que recibe el frontend. codigo solo se envía en errores de autenticación/permisos. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiError(
        LocalDateTime fecha,
        int estado,
        String error,
        String mensaje,
        Map<String, String> errores,
        String codigo
) {
    public ApiError(LocalDateTime fecha, int estado, String error, String mensaje, Map<String, String> errores) {
        this(fecha, estado, error, mensaje, errores, null);
    }
}

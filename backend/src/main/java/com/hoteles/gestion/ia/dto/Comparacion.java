package com.hoteles.gestion.ia.dto;

import java.util.List;

/** Comparación aproximada entre la respuesta de la IA y el resultado de la base de datos. */
public record Comparacion(boolean coincide, int esperados, int encontrados, List<String> faltantes, String detalle) {
}

package com.hoteles.gestion.ia.dto;

/** Lo que una Tool devuelve al modelo: un mensaje claro y los datos reales (nunca inventados). */
public record ResultadoHerramienta(String mensaje, Object datos) {
}

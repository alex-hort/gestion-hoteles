package com.hoteles.gestion.ia.dto;

import java.util.Map;

/** Registro de una invocación de Tool (para comprobar que la IA realmente consultó la base de datos). */
public record LlamadaHerramienta(String herramienta, Map<String, Object> argumentos, String resultado, long milisegundos) {
}

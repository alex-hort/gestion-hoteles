package com.hoteles.gestion.ia.dto;

import java.util.List;

/** Resultado "esperado" tal como lo devuelve la base de datos (se usa para comparar con la IA). */
public record TablaResultado(List<String> columnas, List<List<String>> filas) {
}

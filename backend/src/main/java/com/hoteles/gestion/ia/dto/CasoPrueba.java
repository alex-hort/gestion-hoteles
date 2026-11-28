package com.hoteles.gestion.ia.dto;

public record CasoPrueba(Integer id, String pregunta, String origen, String sql, TablaResultado esperado) {
}

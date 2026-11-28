package com.hoteles.gestion.ia.dto;

import jakarta.validation.constraints.NotNull;

public record VerificacionIA(@NotNull(message = "Indique el caso de prueba.") Integer idCaso, String proveedor) {
}

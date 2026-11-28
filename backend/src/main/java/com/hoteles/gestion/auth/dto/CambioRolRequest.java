package com.hoteles.gestion.auth.dto;

import com.hoteles.gestion.entity.RolUsuario;
import jakarta.validation.constraints.NotNull;

public record CambioRolRequest(@NotNull(message = "Indique el rol") RolUsuario rol) {
}

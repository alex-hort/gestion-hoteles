package com.hoteles.gestion.auth.dto;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;

import java.math.BigDecimal;
import java.util.List;

/** Directorio de huéspedes: datos de la cuenta + historial de estancias. */
public record HistorialHuesped(UsuarioResponse usuario, int reservaciones, int estanciasFinalizadas, int proximas,
                               int canceladas, long nochesHospedado, BigDecimal totalPagado,
                               List<ReservacionResponse> historial) {
}

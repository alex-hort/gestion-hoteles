package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.reservaciones.HabitacionLibreDTO;
import com.hoteles.gestion.dto.reservaciones.ReservacionRequest;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.OrigenReservacion;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.service.ReservacionService;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

/**
 * Reservaciones. Un huésped que reserva queda "Pendiente de pago" (con la habitación retenida) y paga en /api/pagos;
 * el administrador registra reservaciones ya confirmadas y actualiza su estado (confirmar, check-in, check-out, cancelar).
 */
@RestController
@RequestMapping("/api/reservaciones")
public class ReservacionController {

    private final ReservacionService servicio;

    public ReservacionController(ReservacionService servicio) {
        this.servicio = servicio;
    }

    /**
     * Filtros opcionales: ?idHotel=1&estado=Confirmada&q=RES-AB12&desde=2026-11-01&hasta=2026-11-30
     * q busca por folio, código de confirmación, nombre o correo del huésped; desde/hasta, estancias que tocan ese rango.
     * El huésped solo recibe sus propias reservaciones.
     */
    @GetMapping
    public List<ReservacionResponse> listar(@RequestParam(required = false) Long idHotel,
                                            @RequestParam(required = false) String estado,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        EstadoReservacion filtro = null;
        if (estado != null && !estado.isBlank()) {
            try {
                filtro = EstadoReservacion.desdeTexto(estado);
            } catch (IllegalArgumentException e) {
                throw new SolicitudInvalidaException("estado", "Estado no permitido. Valores válidos: Pendiente de pago, Confirmada, "
                        + "Hospedada, Finalizada, Cancelada, Pago rechazado, Expirada.");
            }
        }
        if (desde != null && hasta != null && hasta.isBefore(desde)) {
            throw new SolicitudInvalidaException("hasta", "La fecha final del rango debe ser posterior a la inicial.");
        }
        return servicio.listar(idHotel, filtro, q, desde, hasta);
    }

    @GetMapping("/{id}")
    public ReservacionResponse obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @GetMapping("/folio/{folio}")
    public ReservacionResponse porFolio(@PathVariable String folio) {
        return servicio.obtenerPorFolio(folio);
    }

    /** Habitaciones libres para un rango de fechas: ?entrada=2026-11-02&salida=2026-11-05&huespedes=2&idHotel=1&idTipo=2 */
    @GetMapping("/disponibilidad")
    public List<HabitacionLibreDTO> disponibilidad(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate entrada,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate salida,
            @RequestParam(required = false) Integer huespedes,
            @RequestParam(required = false) Long idHotel,
            @RequestParam(required = false) Long idTipo) {
        return servicio.disponibilidad(idHotel, idTipo, huespedes, entrada, salida);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ReservacionResponse crear(@Valid @RequestBody ReservacionRequest req) {
        return servicio.crear(req, OrigenReservacion.MANUAL);
    }

    @PatchMapping("/{id}/cancelar")
    public ReservacionResponse cancelar(@PathVariable Long id) {
        return servicio.cancelar(id);
    }

    /** ADMIN: confirma una reservación pendiente (por ejemplo, pago en recepción). */
    @PatchMapping("/{id}/confirmar")
    public ReservacionResponse confirmar(@PathVariable Long id) {
        return servicio.confirmar(id);
    }

    /** ADMIN: llegada del huésped (la habitación pasa a Ocupada). */
    @PatchMapping("/{id}/check-in")
    public ReservacionResponse checkIn(@PathVariable Long id) {
        return servicio.checkIn(id);
    }

    /** ADMIN: check-out del huésped (la habitación vuelve a Disponible). */
    @PatchMapping({"/{id}/finalizar", "/{id}/check-out"})
    public ReservacionResponse finalizar(@PathVariable Long id) {
        return servicio.finalizar(id);
    }
}

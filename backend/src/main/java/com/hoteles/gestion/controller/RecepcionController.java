package com.hoteles.gestion.controller;

import com.hoteles.gestion.recepcion.RecepcionDtos.*;
import com.hoteles.gestion.recepcion.RecepcionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Recepción (ADMIN y RECEPCIONISTA, ver SecurityConfig): cola de llegadas con control de tiempos, validación de códigos,
 * asignación de habitaciones disponibles y listas, cobro en mostrador, check-in / check-out y estado de limpieza.
 */
@RestController
@RequestMapping("/api/recepcion")
public class RecepcionController {

    private final RecepcionService servicio;

    public RecepcionController(RecepcionService servicio) {
        this.servicio = servicio;
    }

    /** Cola de recepción: pendientes de pago (con semáforo), pagados por ingresar, hospedados e indicadores. */
    @GetMapping("/tablero")
    public TableroRecepcion tablero(@RequestParam(required = false) Long idHotel) {
        return servicio.tablero(idHotel);
    }

    /** ?codigo=LLG-7K2M9 (registro de llegada) o RES-… / HP-… (reservación en línea). */
    @GetMapping("/buscar")
    public BusquedaCodigo buscar(@RequestParam String codigo) {
        return servicio.buscarCodigo(codigo);
    }

    /** Recepción captura la llegada de un huésped (sin cuenta o en mostrador): nace «Pendiente de pago». */
    @PostMapping("/registros")
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroResponse registrar(@Valid @RequestBody RegistroLlegadaRequest req) {
        return servicio.registrar(req);
    }

    @GetMapping("/registros/{id}")
    public RegistroResponse obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @GetMapping("/registros/{id}/habitaciones")
    public HabitacionesParaAsignar opciones(@PathVariable Long id) {
        return servicio.opcionesHabitacion(id);
    }

    @PatchMapping("/registros/{id}/asignar")
    public RegistroResponse asignar(@PathVariable Long id, @Valid @RequestBody AsignarHabitacionRequest req) {
        return servicio.asignarHabitacion(id, req.idHabitacion());
    }

    @PatchMapping("/registros/{id}/liberar")
    public RegistroResponse liberar(@PathVariable Long id) {
        return servicio.liberarHabitacion(id);
    }

    @PatchMapping("/registros/{id}/pago")
    public RegistroResponse pagar(@PathVariable Long id, @Valid @RequestBody PagoMostradorRequest req) {
        return servicio.registrarPago(id, req);
    }

    @PatchMapping("/registros/{id}/check-in")
    public RegistroResponse checkIn(@PathVariable Long id) {
        return servicio.checkIn(id);
    }

    @PatchMapping("/registros/{id}/check-out")
    public RegistroResponse checkOut(@PathVariable Long id) {
        return servicio.checkOut(id);
    }

    @PatchMapping("/registros/{id}/cancelar")
    public RegistroResponse cancelar(@PathVariable Long id, @Valid @RequestBody(required = false) CancelarRequest req) {
        return servicio.cancelar(id, req == null ? null : req.motivo());
    }

    /** Tablero de habitaciones con quién las ocupa y los cambios manuales permitidos. */
    @GetMapping("/habitaciones")
    public List<HabitacionTablero> habitaciones(@RequestParam(required = false) Long idHotel) {
        return servicio.habitaciones(idHotel);
    }

    /** Cambio manual (por ejemplo, Limpieza → Disponible cuando la habitación queda lista). */
    @PatchMapping("/habitaciones/{id}/estado")
    public HabitacionTablero cambiarEstado(@PathVariable Long id, @Valid @RequestBody CambioEstadoHabitacionRequest req) {
        return servicio.cambiarEstadoHabitacion(id, req.estado());
    }
}

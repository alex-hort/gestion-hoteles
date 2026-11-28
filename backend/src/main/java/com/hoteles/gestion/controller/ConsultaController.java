package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.consultas.DisponiblesPorHotelDTO;
import com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO;
import com.hoteles.gestion.dto.consultas.HabitacionPorHotelTipoDTO;
import com.hoteles.gestion.dto.consultas.ReservacionesPorHotelDTO;
import com.hoteles.gestion.service.ConsultaService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/consultas")
public class ConsultaController {

    private final ConsultaService servicio;

    public ConsultaController(ConsultaService servicio) {
        this.servicio = servicio;
    }

    /** Historia 4. Filtros opcionales: ?idHotel=1&idTipo=2&capacidad=2 */
    @GetMapping("/habitaciones-disponibles")
    public List<HabitacionDisponibleDTO> habitacionesDisponibles(@RequestParam(required = false) Long idHotel,
                                                                 @RequestParam(required = false) Long idTipo,
                                                                 @RequestParam(required = false) Integer capacidad) {
        return servicio.habitacionesDisponibles(idHotel, idTipo, capacidad);
    }

    /** Historia 5. */
    @GetMapping("/habitaciones-por-hotel-y-tipo")
    public List<HabitacionPorHotelTipoDTO> habitacionesPorHotelYTipo() {
        return servicio.habitacionesPorHotelYTipo();
    }

    /** Consulta opcional (COUNT + GROUP BY). */
    @GetMapping("/disponibles-por-hotel")
    public List<DisponiblesPorHotelDTO> disponiblesPorHotel() {
        return servicio.disponiblesPorHotel();
    }

    /** Consulta nueva: reservaciones vigentes, noches e ingresos por hotel. */
    @GetMapping("/reservaciones-por-hotel")
    public List<ReservacionesPorHotelDTO> reservacionesPorHotel() {
        return servicio.reservacionesPorHotel();
    }
}

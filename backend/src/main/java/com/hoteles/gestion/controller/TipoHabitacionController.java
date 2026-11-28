package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.TipoHabitacionRequest;
import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.service.TipoHabitacionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/tipos-habitacion")
public class TipoHabitacionController {

    private final TipoHabitacionService servicio;

    public TipoHabitacionController(TipoHabitacionService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<TipoHabitacionResponse> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public TipoHabitacionResponse obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TipoHabitacionResponse crear(@Valid @RequestBody TipoHabitacionRequest req) {
        return servicio.crear(req);
    }

    @PutMapping("/{id}")
    public TipoHabitacionResponse actualizar(@PathVariable Long id, @Valid @RequestBody TipoHabitacionRequest req) {
        return servicio.actualizar(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        servicio.eliminar(id);
    }
}

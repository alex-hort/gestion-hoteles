package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.HotelRequest;
import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.service.HotelService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/hoteles")
public class HotelController {

    private final HotelService servicio;

    public HotelController(HotelService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<HotelResponse> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public HotelResponse obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HotelResponse crear(@Valid @RequestBody HotelRequest req) {
        return servicio.crear(req);
    }

    @PutMapping("/{id}")
    public HotelResponse actualizar(@PathVariable Long id, @Valid @RequestBody HotelRequest req) {
        return servicio.actualizar(id, req);
    }

    /** Activa o desactiva un hotel: PATCH /api/hoteles/{id}/activo?valor=false */
    @PatchMapping("/{id}/activo")
    public HotelResponse cambiarActivo(@PathVariable Long id, @RequestParam boolean valor) {
        return servicio.cambiarActivo(id, valor);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        servicio.eliminar(id);
    }
}

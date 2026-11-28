package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.HabitacionRequest;
import com.hoteles.gestion.dto.HabitacionResponse;
import com.hoteles.gestion.service.HabitacionService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.Duration;

import java.util.List;

@RestController
@RequestMapping("/api/habitaciones")
public class HabitacionController {

    private final HabitacionService servicio;

    public HabitacionController(HabitacionService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<HabitacionResponse> listar() {
        return servicio.listar();
    }

    @GetMapping("/{id}")
    public HabitacionResponse obtener(@PathVariable Long id) {
        return servicio.obtener(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public HabitacionResponse crear(@Valid @RequestBody HabitacionRequest req) {
        return servicio.crear(req);
    }

    @PutMapping("/{id}")
    public HabitacionResponse actualizar(@PathVariable Long id, @Valid @RequestBody HabitacionRequest req) {
        return servicio.actualizar(id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void eliminar(@PathVariable Long id) {
        servicio.eliminar(id);
    }

    /** Fotografía de la habitación (pública, para la portada y "Ver disponibles"). */
    @GetMapping("/{id}/imagen")
    public ResponseEntity<byte[]> imagen(@PathVariable Long id) {
        HabitacionService.Foto foto = servicio.imagen(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(foto.tipoContenido()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(7)).cachePublic())
                .body(foto.bytes());
    }

    /** Subir o reemplazar la fotografía (multipart, campo "archivo"). Solo ADMIN. */
    @PostMapping(value = "/{id}/imagen", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public HabitacionResponse subirImagen(@PathVariable Long id, @RequestParam("archivo") MultipartFile archivo) {
        return servicio.cambiarImagen(id, archivo);
    }

    @DeleteMapping("/{id}/imagen")
    public HabitacionResponse quitarImagen(@PathVariable Long id) {
        return servicio.quitarImagen(id);
    }
}

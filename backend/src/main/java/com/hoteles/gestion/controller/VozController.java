package com.hoteles.gestion.controller;

import com.hoteles.gestion.voz.VozService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/** Configuración de voz (pública) y síntesis opcional con la voz femenina es-MX-DaliaNeural (requiere sesión). */
@RestController
@RequestMapping("/api/voz")
public class VozController {

    public record TextoVoz(@NotBlank(message = "No hay texto para leer.")
                           @Size(max = 4000, message = "El texto es demasiado largo.") String texto) {
    }

    private final VozService servicio;

    public VozController(VozService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/config")
    public Map<String, Object> config() {
        return servicio.config();
    }

    @PostMapping("/sintetizar")
    public ResponseEntity<byte[]> sintetizar(@Valid @RequestBody TextoVoz cuerpo) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/mpeg")).body(servicio.sintetizar(cuerpo.texto()));
    }
}

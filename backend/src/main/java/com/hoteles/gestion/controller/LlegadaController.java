package com.hoteles.gestion.controller;

import com.hoteles.gestion.recepcion.RecepcionDtos.CancelarRequest;
import com.hoteles.gestion.recepcion.RecepcionDtos.RegistroLlegadaRequest;
import com.hoteles.gestion.recepcion.RecepcionDtos.RegistroResponse;
import com.hoteles.gestion.recepcion.RecepcionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Registro de llegada del HUÉSPED desde su cuenta (celular o kiosco): queda «Pendiente de pago», recibe su código LLG-…
 * y pasa a recepción. Requiere sesión; el huésped solo ve y cancela los suyos.
 */
@RestController
@RequestMapping("/api/llegadas")
public class LlegadaController {

    private final RecepcionService servicio;

    public LlegadaController(RecepcionService servicio) {
        this.servicio = servicio;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RegistroResponse registrar(@Valid @RequestBody RegistroLlegadaRequest req) {
        return servicio.registrar(req);
    }

    @GetMapping("/mias")
    public List<RegistroResponse> mias() {
        return servicio.misRegistros();
    }

    @GetMapping("/{codigo}")
    public RegistroResponse porCodigo(@PathVariable String codigo) {
        return servicio.obtenerPorCodigo(codigo);
    }

    @PatchMapping("/{id}/cancelar")
    public RegistroResponse cancelar(@PathVariable Long id, @Valid @RequestBody(required = false) CancelarRequest req) {
        return servicio.cancelar(id, req == null ? null : req.motivo());
    }
}

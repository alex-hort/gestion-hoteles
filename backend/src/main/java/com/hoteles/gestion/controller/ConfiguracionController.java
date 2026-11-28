package com.hoteles.gestion.controller;

import com.hoteles.gestion.configuracion.ConfiguracionService;
import com.hoteles.gestion.service.MaquinaEstados;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Configuración del sistema (solo ADMIN: la ruta /api/admin/** lo exige en SecurityConfig). */
@RestController
@RequestMapping("/api/admin/configuracion")
public class ConfiguracionController {

    public record CambioParametro(String valor) {
    }

    private final ConfiguracionService servicio;

    public ConfiguracionController(ConfiguracionService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<ConfiguracionService.Parametro> listar() {
        return servicio.listar();
    }

    /** PUT /api/admin/configuracion/recepcion.minutos-tolerancia-pago  {"valor":"20"} */
    @PutMapping("/{clave:.+}")
    public ConfiguracionService.Parametro actualizar(@PathVariable String clave, @RequestBody CambioParametro cambio) {
        return servicio.actualizar(clave, cambio == null ? null : cambio.valor());
    }

    @DeleteMapping("/{clave:.+}")
    public ConfiguracionService.Parametro restablecer(@PathVariable String clave) {
        return servicio.restablecer(clave);
    }

    /** Transiciones de estado permitidas (huésped y habitación), para documentación y pruebas. */
    @GetMapping("/estados")
    public Map<String, Object> estados() {
        return MaquinaEstados.describir();
    }
}

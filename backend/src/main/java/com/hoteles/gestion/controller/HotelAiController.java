package com.hoteles.gestion.controller;

import com.hoteles.gestion.ia.HotelAssistantService;
import com.hoteles.gestion.ia.VerificacionService;
import com.hoteles.gestion.ia.dto.CasoPrueba;
import com.hoteles.gestion.ia.dto.PreguntaIA;
import com.hoteles.gestion.ia.dto.RespuestaIA;
import com.hoteles.gestion.ia.dto.ResultadoVerificacion;
import com.hoteles.gestion.ia.dto.VerificacionIA;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/** Asistente de IA (Spring AI + Tools) sobre los datos reales de hoteles, tipos y habitaciones. */
@RestController
@RequestMapping("/api/hotel-ai")
public class HotelAiController {

    private final HotelAssistantService asistente;
    private final VerificacionService verificacion;

    public HotelAiController(HotelAssistantService asistente, VerificacionService verificacion) {
        this.asistente = asistente;
        this.verificacion = verificacion;
    }

    /** Pregunta libre en lenguaje natural (texto o voz). Las herramientas disponibles dependen del rol del usuario. */
    @PostMapping("/ask")
    public RespuestaIA preguntar(@Valid @RequestBody PreguntaIA cuerpo) {
        return asistente.preguntar(cuerpo.pregunta().trim(), cuerpo.proveedor(), cuerpo.historial(), Boolean.TRUE.equals(cuerpo.voz()));
    }

    /** Proveedores configurados (ollama / claude) y cuál se usa por defecto. */
    @GetMapping("/proveedores")
    public Map<String, Object> proveedores() {
        return Map.of("disponibles", asistente.proveedoresDisponibles(), "porDefecto", asistente.proveedorPorDefecto());
    }

    /** Casos de prueba con el resultado esperado según la base de datos (no usa IA). */
    @GetMapping("/casos")
    public List<CasoPrueba> casos() {
        return verificacion.casos();
    }

    /** Ejecuta un caso: pregunta a la IA y compara su respuesta con el resultado de la base de datos. */
    @PostMapping("/verificar")
    public ResultadoVerificacion verificar(@Valid @RequestBody VerificacionIA cuerpo) {
        return verificacion.verificar(cuerpo.idCaso(), cuerpo.proveedor());
    }
}

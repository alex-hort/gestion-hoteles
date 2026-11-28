package com.hoteles.gestion.controller;

import com.hoteles.gestion.gerencia.GerenciaService;
import com.hoteles.gestion.gerencia.SegmentacionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Gerencia (ADMIN y GERENTE, ver SecurityConfig): analítica histórica y segmentación de clientes con K-Means. */
@RestController
@RequestMapping("/api/gerencia")
public class GerenciaController {

    private final GerenciaService analitica;
    private final SegmentacionService segmentacion;

    public GerenciaController(GerenciaService analitica, SegmentacionService segmentacion) {
        this.analitica = analitica;
        this.segmentacion = segmentacion;
    }

    /** Evolución anual 2020–hoy, estacionalidad, canales, tipos, sucursales, día de llegada y espera en recepción. */
    @GetMapping("/analitica")
    public GerenciaService.Analitica analitica(@RequestParam(required = false) Long idHotel) {
        return analitica.analitica(idHotel);
    }

    /** Última segmentación (se recalcula si cambiaron los datos o k). ?k=5 (2 a 8; por defecto el de la configuración). */
    @GetMapping("/segmentacion")
    public SegmentacionService.SegmentacionResponse segmentacion(@RequestParam(required = false) Integer k) {
        return segmentacion.consultar(k);
    }

    /** Vuelve a entrenar el modelo y actualiza el segmento de cada cliente. */
    @PostMapping("/segmentacion/entrenar")
    public SegmentacionService.SegmentacionResponse entrenar(@RequestParam(required = false) Integer k) {
        return segmentacion.entrenar(k);
    }
}

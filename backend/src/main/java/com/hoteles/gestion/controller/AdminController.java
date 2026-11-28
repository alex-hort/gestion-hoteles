package com.hoteles.gestion.controller;

import com.hoteles.gestion.admin.AdminDtos;
import com.hoteles.gestion.admin.AdminService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

/** Dashboard y Reportes e Indicadores. Toda la ruta /api/admin exige rol ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminService servicio;

    public AdminController(AdminService servicio) {
        this.servicio = servicio;
    }

    /** ?idHotel=1 (opcional, filtro por sucursal) &desde=&hasta= (periodo de ingresos; por defecto el mes en curso). */
    @GetMapping("/dashboard")
    public AdminDtos.Dashboard dashboard(@RequestParam(required = false) Long idHotel,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                         @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return servicio.dashboard(idHotel, desde, hasta);
    }

    /** Ocupación, ADR, RevPAR, ingresos comparativos por sucursal y tasa de cancelación (por defecto, últimos 30 días). */
    @GetMapping("/reportes")
    public AdminDtos.Reporte reportes(@RequestParam(required = false) Long idHotel,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate desde,
                                      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate hasta) {
        return servicio.reporte(idHotel, desde, hasta);
    }
}

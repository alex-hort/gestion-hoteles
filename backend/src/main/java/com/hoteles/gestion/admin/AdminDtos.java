package com.hoteles.gestion.admin;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Respuestas del Dashboard y de Reportes e Indicadores (solo ADMIN). */
public final class AdminDtos {

    private AdminDtos() {
    }

    /** Ocupación de una sucursal para la noche de hoy. */
    public record OcupacionSucursal(Long idHotel, String hotel, String ciudad, int habitaciones, int enMantenimiento,
                                    int ocupadasHoy, int disponiblesHoy, BigDecimal porcentajeOcupacion) {
    }

    public record PuntoDia(LocalDate fecha, BigDecimal ingresos, BigDecimal ocupacion) {
    }

    public record Dashboard(
            LocalDate hoy,
            Long idHotel,
            LocalDate desde,
            LocalDate hasta,
            int reservacionesDelDia,
            int llegadasHoy,
            int llegadasPendientes,
            int salidasHoy,
            int salidasPendientes,
            int hospedadosAhora,
            int retencionesActivas,
            BigDecimal ocupacionGeneral,
            List<OcupacionSucursal> ocupacion,
            BigDecimal ingresosPeriodo,
            BigDecimal ingresosConImpuestos,
            BigDecimal cobradoEnLinea,
            int reservacionesPeriodo,
            Map<String, Long> porEstado,
            List<PuntoDia> serie,
            List<ReservacionResponse> llegadas,
            List<ReservacionResponse> salidas,
            List<ReservacionResponse> nuevasHoy
    ) {
    }

    /** Indicadores de una sucursal (o del total) en el periodo. */
    public record Indicadores(Long idHotel, String hotel, int habitaciones, long nochesDisponibles, long nochesVendidas,
                              BigDecimal ocupacion, BigDecimal ingresoHabitaciones, BigDecimal adr, BigDecimal revpar,
                              BigDecimal ingresosConImpuestos, int reservaciones, int canceladas, BigDecimal tasaCancelacion) {
    }

    public record ResumenCobros(int aprobados, BigDecimal montoAprobado, int rechazados, BigDecimal montoRechazado,
                                int reembolsados, BigDecimal montoReembolsado, int pendientes, String proveedor) {
    }

    public record Reporte(LocalDate desde, LocalDate hasta, int dias, Long idHotel, Indicadores total,
                          List<Indicadores> porSucursal, ResumenCobros cobros, List<PuntoDia> serie) {
    }
}

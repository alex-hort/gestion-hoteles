package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.admin.AdminDtos;
import com.hoteles.gestion.admin.AdminService;
import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.security.SesionActual;
import com.hoteles.gestion.service.ReservacionService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Herramientas OPERATIVAS del asistente, solo para el ADMIN: métricas globales de ambas sucursales, reservaciones de
 * cualquier huésped, historial de clientes y estado de los cobros con Stripe.
 * Doble protección: HotelAssistantService no se las ofrece al modelo cuando habla con un huésped y, además,
 * cada método vuelve a comprobar el rol en el servidor.
 */
@Component
public class AdminOperacionTool {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final int MAX_FILAS = 25;

    public record ReservacionAdminIA(String folio, String codigoConfirmacion, String estado, String estadoPago, String huesped,
                                     String correo, String hotel, String habitacion, String entrada, String salida,
                                     Integer noches, BigDecimal total) {
    }

    private final AdminService admin;
    private final ReservacionService reservaciones;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;
    private final SesionActual sesion;

    public AdminOperacionTool(AdminService admin, ReservacionService reservaciones, CatalogoIA catalogo,
                              RegistroHerramientas registro, SesionActual sesion) {
        this.admin = admin;
        this.reservaciones = reservaciones;
        this.catalogo = catalogo;
        this.registro = registro;
        this.sesion = sesion;
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Resumen operativo de HOY: reservaciones del día, llegadas (check-ins) y salidas "
            + "(check-outs) programadas y pendientes, huéspedes hospedados, porcentaje de ocupación por sucursal, ingresos del mes "
            + "en curso, cobrado en línea con Stripe y reservaciones por estado.")
    public ResultadoHerramienta resumenOperativo(
            @ToolParam(description = "Nombre de la sucursal. Vacío para ambas.", required = false) String nombreHotel) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        return protegido("resumenOperativo", args, () -> {
            AdminDtos.Dashboard d = admin.dashboard(idHotel(nombreHotel), null, null);
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("fecha", d.hoy().format(FECHA));
            datos.put("reservacionesRegistradasHoy", d.reservacionesDelDia());
            datos.put("llegadasHoy", d.llegadasHoy());
            datos.put("checkInsPendientes", d.llegadasPendientes());
            datos.put("salidasHoy", d.salidasHoy());
            datos.put("checkOutsPendientes", d.salidasPendientes());
            datos.put("huespedesHospedados", d.hospedadosAhora());
            datos.put("retencionesDePagoActivas", d.retencionesActivas());
            datos.put("ocupacionGeneralPorcentaje", d.ocupacionGeneral());
            datos.put("ocupacionPorSucursal", d.ocupacion());
            datos.put("periodoIngresos", d.desde().format(FECHA) + " a " + d.hasta().format(FECHA));
            datos.put("ingresosHospedajeSinImpuestosMXN", d.ingresosPeriodo());
            datos.put("cobradoEnLineaMXN", d.cobradoEnLinea());
            datos.put("reservacionesPorEstado", d.porEstado());
            datos.put("llegadas", d.llegadas().stream().map(this::aIA).toList());
            datos.put("salidas", d.salidas().stream().map(this::aIA).toList());
            return new ResultadoHerramienta("Resumen operativo del " + d.hoy().format(FECHA) + ".", datos);
        });
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Indicadores de un periodo por sucursal y en total: porcentaje de ocupación, "
            + "noches vendidas y disponibles, ingreso por habitaciones, ADR (tarifa promedio diaria), RevPAR (ingreso por "
            + "habitación disponible), tasa de cancelación y resumen de cobros con Stripe. Por defecto los últimos 30 días.")
    public ResultadoHerramienta indicadoresDelPeriodo(
            @ToolParam(description = "Fecha inicial AAAA-MM-DD. Vacío = hace 29 días.", required = false) String fechaInicio,
            @ToolParam(description = "Fecha final AAAA-MM-DD. Vacío = hoy.", required = false) String fechaFin,
            @ToolParam(description = "Nombre de la sucursal. Vacío para comparar ambas.", required = false) String nombreHotel) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("fechaInicio", fechaInicio);
        args.put("fechaFin", fechaFin);
        args.put("nombreHotel", nombreHotel);
        return protegido("indicadoresDelPeriodo", args, () -> {
            AdminDtos.Reporte r = admin.reporte(idHotel(nombreHotel), fecha(fechaInicio), fecha(fechaFin));
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("periodo", r.desde().format(FECHA) + " a " + r.hasta().format(FECHA) + " (" + r.dias() + " días)");
            datos.put("total", r.total());
            datos.put("porSucursal", r.porSucursal());
            datos.put("cobros", r.cobros());
            return new ResultadoHerramienta("Indicadores calculados. Montos en MXN; ingreso, ADR y RevPAR sin impuestos.", datos);
        });
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Busca reservaciones de CUALQUIER huésped por folio, código de confirmación, "
            + "nombre o correo, por rango de fechas de estancia, estado o sucursal. Devuelve como máximo 25.")
    public ResultadoHerramienta buscarReservaciones(
            @ToolParam(description = "Folio, código de confirmación, nombre o correo. Vacío para no filtrar.", required = false) String texto,
            @ToolParam(description = "Inicio del rango de estancia AAAA-MM-DD.", required = false) String fechaInicio,
            @ToolParam(description = "Fin del rango de estancia AAAA-MM-DD.", required = false) String fechaFin,
            @ToolParam(description = "Estado: Pendiente de pago, Confirmada, Hospedada, Finalizada, Cancelada, Pago rechazado o Expirada.",
                    required = false) String estado,
            @ToolParam(description = "Nombre de la sucursal.", required = false) String nombreHotel) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("texto", texto);
        args.put("fechaInicio", fechaInicio);
        args.put("fechaFin", fechaFin);
        args.put("estado", estado);
        args.put("nombreHotel", nombreHotel);
        return protegido("buscarReservaciones", args, () -> {
            EstadoReservacion e = null;
            if (CatalogoIA.limpiar(estado) != null) {
                try {
                    e = EstadoReservacion.desdeTexto(estado);
                } catch (IllegalArgumentException ex) {
                    return new ResultadoHerramienta("Estado no válido: " + estado + ".", List.of());
                }
            }
            List<ReservacionResponse> lista = reservaciones.listar(idHotel(nombreHotel), e, CatalogoIA.limpiar(texto),
                    fecha(fechaInicio), fecha(fechaFin));
            List<ReservacionAdminIA> datos = lista.stream().limit(MAX_FILAS).map(this::aIA).toList();
            return new ResultadoHerramienta(lista.isEmpty() ? "No hay reservaciones con esos filtros."
                    : lista.size() + " reservación(es) encontradas" + (lista.size() > MAX_FILAS ? " (se muestran " + MAX_FILAS + ")" : "") + ".",
                    datos);
        });
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Historial de estancias de un cliente buscado por nombre o correo: número de "
            + "reservaciones, estancias finalizadas, noches, total pagado y detalle.")
    public ResultadoHerramienta historialDeCliente(
            @ToolParam(description = "Nombre o correo del cliente.") String nombreOCorreo) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreOCorreo", nombreOCorreo);
        return protegido("historialDeCliente", args, () -> {
            String q = CatalogoIA.limpiar(nombreOCorreo);
            if (q == null) return new ResultadoHerramienta("Indica el nombre o el correo del cliente.", List.of());
            List<ReservacionResponse> lista = reservaciones.listar(null, null, q, null, null);
            long noches = lista.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.estado())).mapToLong(ReservacionResponse::noches).sum();
            BigDecimal total = lista.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.estado()))
                    .map(ReservacionResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("reservaciones", lista.size());
            datos.put("estanciasFinalizadas", lista.stream().filter(r -> r.estado() == EstadoReservacion.FINALIZADA).count());
            datos.put("nochesVendidas", noches);
            datos.put("totalMXN", total);
            datos.put("detalle", lista.stream().limit(MAX_FILAS).map(this::aIA).toList());
            return new ResultadoHerramienta(lista.isEmpty() ? "No hay reservaciones de '" + q + "'." : "Historial de '" + q + "'.", datos);
        });
    }

    // ------------------------------------------------------------------ apoyo

    private ResultadoHerramienta protegido(String nombre, Map<String, Object> args, Supplier<ResultadoHerramienta> logica) {
        return registro.ejecutar(nombre, args, () -> {
            if (!sesion.esPersonal()) {
                return new ResultadoHerramienta("ACCESO DENEGADO: esta información es exclusiva del personal del hotel. "
                        + "No reveles métricas, ingresos ni datos de otros huéspedes.", List.of());
            }
            try {
                return logica.get();
            } catch (FiltroInvalido | SolicitudInvalidaException e) {
                return new ResultadoHerramienta(e.getMessage(), List.of());
            }
        });
    }

    private static class FiltroInvalido extends RuntimeException {
        FiltroInvalido(String mensaje) {
            super(mensaje);
        }
    }

    private Long idHotel(String nombre) {
        String h = CatalogoIA.limpiar(nombre);
        if (h == null) return null;
        List<HotelResponse> c = catalogo.hotelesQueCoinciden(h);
        if (c.size() != 1) {
            throw new FiltroInvalido((c.isEmpty() ? "No existe la sucursal '" : "Hay varias sucursales que coinciden con '") + h
                    + "'. Sucursales: " + catalogo.nombresDeHoteles() + ".");
        }
        return c.get(0).id();
    }

    private static LocalDate fecha(String texto) {
        String t = CatalogoIA.limpiar(texto);
        if (t == null) return null;
        try {
            return LocalDate.parse(t.trim());
        } catch (DateTimeParseException e) {
            throw new FiltroInvalido("La fecha '" + t + "' no es válida. Usa AAAA-MM-DD.");
        }
    }

    private ReservacionAdminIA aIA(ReservacionResponse r) {
        return new ReservacionAdminIA(r.folio(), r.codigoConfirmacion(), r.estado().getEtiqueta(), r.estadoPago(),
                r.nombreHuesped(), r.correoHuesped(), r.hotel(), r.numeroHabitacion(), r.fechaEntrada().format(FECHA),
                r.fechaSalida().format(FECHA), r.noches(), r.total());
    }
}

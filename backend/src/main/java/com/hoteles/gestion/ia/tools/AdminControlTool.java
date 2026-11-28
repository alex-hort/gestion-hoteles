package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.dto.HabitacionResponse;
import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Pago;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.repository.PagoRepository;
import com.hoteles.gestion.security.SesionActual;
import com.hoteles.gestion.service.HabitacionService;
import com.hoteles.gestion.service.ReservacionService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Herramientas de CONTROL para el administrador (solo ADMIN, doble verificación como AdminOperacionTool):
 * consultar movimientos de cualquier día, el estado de cada habitación y los cobros recientes, y EJECUTAR operaciones
 * del día (check-in, check-out, confirmar, cambiar el estado de una habitación).
 * Las operaciones que modifican datos exigen {@code confirmado = true}: el modelo debe pedir confirmación explícita
 * al administrador antes de ejecutarlas, y todas pasan por los mismos servicios (mismas reglas) que la interfaz.
 */
@Component
public class AdminControlTool {

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FECHA_HORA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    public record MovimientoIA(String folio, String huesped, String hotel, String habitacion, String entrada, String salida,
                               String estado, String estadoPago, BigDecimal total) {
    }

    public record HabitacionEstadoIA(String hotel, String habitacion, Integer piso, String tipo, String estado,
                                     BigDecimal tarifa, String huespedActual, String salidaHuesped) {
    }

    public record CobroIA(String fecha, String folio, String huesped, String hotel, BigDecimal monto, String estado,
                          String tarjeta, String proveedor, String motivo) {
    }

    private final ReservacionService reservaciones;
    private final HabitacionService habitaciones;
    private final PagoRepository pagos;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;
    private final SesionActual sesion;
    private final Clock reloj;

    public AdminControlTool(ReservacionService reservaciones, HabitacionService habitaciones, PagoRepository pagos,
                            CatalogoIA catalogo, RegistroHerramientas registro, SesionActual sesion, Clock reloj) {
        this.reservaciones = reservaciones;
        this.habitaciones = habitaciones;
        this.pagos = pagos;
        this.catalogo = catalogo;
        this.registro = registro;
        this.sesion = sesion;
        this.reloj = reloj;
    }

    // ------------------------------------------------------------------ consultas

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Llegadas (check-ins), salidas (check-outs) y huéspedes en casa de CUALQUIER fecha "
            + "(hoy, mañana, el viernes…), por sucursal. Úsala para «¿quién llega mañana?», «salidas del sábado», «¿quién está hospedado?».")
    public ResultadoHerramienta movimientosDelDia(
            @ToolParam(description = "Fecha AAAA-MM-DD. Vacío = hoy.", required = false) String fecha,
            @ToolParam(description = "Nombre de la sucursal. Vacío = ambas.", required = false) String nombreHotel) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("fecha", fecha);
        args.put("nombreHotel", nombreHotel);
        return protegido("movimientosDelDia", args, () -> {
            LocalDate dia = fecha(fecha) == null ? LocalDate.now(reloj) : fecha(fecha);
            List<ReservacionResponse> todas = reservaciones.listar(idHotel(nombreHotel), null, null, dia.minusDays(31), dia.plusDays(1));
            List<MovimientoIA> llegadas = todas.stream().filter(r -> r.fechaEntrada().equals(dia))
                    .filter(r -> List.of(EstadoReservacion.CONFIRMADA, EstadoReservacion.HOSPEDADA, EstadoReservacion.FINALIZADA,
                            EstadoReservacion.PENDIENTE_PAGO).contains(r.estado())).map(this::mov).toList();
            List<MovimientoIA> salidas = todas.stream().filter(r -> r.fechaSalida().equals(dia))
                    .filter(r -> EstadoReservacion.VENDIDAS.contains(r.estado())).map(this::mov).toList();
            List<MovimientoIA> enCasa = todas.stream()
                    .filter(r -> !r.fechaEntrada().isAfter(dia) && r.fechaSalida().isAfter(dia))
                    .filter(r -> r.estado() == EstadoReservacion.HOSPEDADA || r.estado() == EstadoReservacion.CONFIRMADA)
                    .map(this::mov).toList();
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("fecha", dia.format(FECHA));
            datos.put("llegadas", llegadas);
            datos.put("checkInsPendientes", llegadas.stream().filter(m -> m.estado().equals("Confirmada")).count());
            datos.put("salidas", salidas);
            datos.put("checkOutsPendientes", salidas.stream().filter(m -> !m.estado().equals("Finalizada")).count());
            datos.put("huespedesEnCasaEsaNoche", enCasa);
            return new ResultadoHerramienta(llegadas.size() + " llegada(s), " + salidas.size() + " salida(s) y " + enCasa.size()
                    + " habitación(es) ocupada(s) el " + dia.format(FECHA) + ".", datos);
        });
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Estado actual de las habitaciones (Disponible, Reservada, Ocupada, Limpieza, Mantenimiento) por sucursal, "
            + "con el huésped hospedado en cada habitación ocupada y su fecha de salida, más el conteo por estado.")
    public ResultadoHerramienta estadoHabitaciones(
            @ToolParam(description = "Nombre de la sucursal. Vacío = ambas.", required = false) String nombreHotel,
            @ToolParam(description = "Filtrar por estado: Disponible, Reservada, Ocupada, Limpieza o Mantenimiento. Vacío = todos.", required = false) String estado) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        args.put("estado", estado);
        return protegido("estadoHabitaciones", args, () -> {
            Long idHotel = idHotel(nombreHotel);
            EstadoHabitacion filtro = CatalogoIA.limpiar(estado) == null ? null : EstadoHabitacion.desdeTexto(estado.trim());
            Map<Long, ReservacionResponse> hospedados = reservaciones.listar(idHotel, EstadoReservacion.HOSPEDADA).stream()
                    .collect(Collectors.toMap(ReservacionResponse::idHabitacion, r -> r, (a, b) -> a));
            List<HabitacionResponse> lista = habitaciones.listar().stream()
                    .filter(h -> h.hotelActivo())
                    .filter(h -> idHotel == null || h.idHotel().equals(idHotel))
                    .toList();
            Map<String, Long> conteo = new LinkedHashMap<>();
            for (EstadoHabitacion e : EstadoHabitacion.values()) {
                conteo.put(e.getEtiqueta(), lista.stream().filter(h -> h.estado() == e).count());
            }
            List<HabitacionEstadoIA> detalle = lista.stream().filter(h -> filtro == null || h.estado() == filtro)
                    .map(h -> {
                        ReservacionResponse r = hospedados.get(h.id());
                        return new HabitacionEstadoIA(h.hotel(), h.numero(), h.piso(), h.tipo(), h.estado().getEtiqueta(), h.precioBase(),
                                r == null ? null : r.nombreHuesped() + " (" + r.folio() + ")", r == null ? null : r.fechaSalida().format(FECHA));
                    }).toList();
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("conteoPorEstado", conteo);
            datos.put("habitaciones", detalle);
            return new ResultadoHerramienta(lista.size() + " habitación(es) en sucursales activas.", datos);
        });
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Cobros en línea recientes (Stripe o simulación) de los últimos días: aprobados, "
            + "rechazados (con el motivo), reembolsados y pendientes, con folio, huésped, monto y tarjeta (solo últimos 4 dígitos).")
    public ResultadoHerramienta cobrosRecientes(
            @ToolParam(description = "Estado: Pagado, Rechazado, Reembolsado, Pendiente o Cancelado. Vacío = todos.", required = false) String estado,
            @ToolParam(description = "Días hacia atrás (1 a 90). Vacío = 7.", required = false) Integer dias) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("estado", estado);
        args.put("dias", dias);
        return protegido("cobrosRecientes", args, () -> {
            int n = dias == null ? 7 : Math.max(1, Math.min(90, dias));
            String e = CatalogoIA.limpiar(estado);
            LocalDateTime ahora = LocalDateTime.now(reloj);
            List<CobroIA> lista = pagos.delPeriodo(ahora.minusDays(n), ahora.plusMinutes(1)).stream()
                    .filter(p -> e == null || p.getEstado().getEtiqueta().equalsIgnoreCase(e) || p.getEstado().name().equalsIgnoreCase(e))
                    .sorted(Comparator.comparing(Pago::getFechaCreacion).reversed())
                    .limit(30)
                    .map(p -> new CobroIA(p.getFechaCreacion().format(FECHA_HORA), p.getReservacion().getFolio(),
                            p.getReservacion().getNombreHuesped(), p.getReservacion().getHabitacion().getHotel().getNombre(), p.getMonto(),
                            p.getEstado().getEtiqueta(), p.descripcionTarjeta(), p.getProveedor(), p.getMensaje()))
                    .toList();
            BigDecimal aprobado = lista.stream().filter(c -> c.estado().equals(EstadoPago.APROBADO.getEtiqueta()))
                    .map(CobroIA::monto).reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<String, Object> datos = new LinkedHashMap<>();
            datos.put("periodo", "últimos " + n + " días");
            datos.put("totalAprobadoMXN", aprobado);
            datos.put("cobros", lista);
            return new ResultadoHerramienta(lista.isEmpty() ? "No hay cobros en los últimos " + n + " días con ese filtro."
                    : lista.size() + " cobro(s) en los últimos " + n + " días.", datos);
        });
    }

    // ------------------------------------------------------------------ acciones (requieren confirmación)

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Registra el CHECK-IN (llegada) de una reservación confirmada. ANTES de llamarla con "
            + "confirmado=true pregunta al usuario «¿Confirma el check-in de <huésped>, folio <folio>?» y espera un sí.")
    public ResultadoHerramienta registrarCheckIn(
            @ToolParam(description = "Folio (RES-…) o código de confirmación (HP-…).") String folio,
            @ToolParam(description = "true solo si el usuario ya confirmó explícitamente esta acción.", required = false) Boolean confirmado) {
        return accion("registrarCheckIn", folio, confirmado, "el check-in", id -> reservaciones.checkIn(id));
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Registra el CHECK-OUT (salida) de un huésped hospedado; la habitación pasa a Limpieza (después se marca Disponible). "
            + "Pide confirmación explícita antes de llamarla con confirmado=true.")
    public ResultadoHerramienta registrarCheckOut(
            @ToolParam(description = "Folio (RES-…) o código de confirmación (HP-…).") String folio,
            @ToolParam(description = "true solo si el usuario ya confirmó explícitamente esta acción.", required = false) Boolean confirmado) {
        return accion("registrarCheckOut", folio, confirmado, "el check-out", id -> reservaciones.finalizar(id));
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Confirma manualmente una reservación pendiente de pago (por ejemplo, pagó en recepción) "
            + "y genera su código de confirmación. Pide confirmación explícita antes de llamarla con confirmado=true.")
    public ResultadoHerramienta confirmarReservacion(
            @ToolParam(description = "Folio de la reservación (RES-…).") String folio,
            @ToolParam(description = "true solo si el usuario ya confirmó explícitamente esta acción.", required = false) Boolean confirmado) {
        return accion("confirmarReservacion", folio, confirmado, "la confirmación", id -> reservaciones.confirmar(id));
    }

    @Tool(description = "SOLO PERSONAL DEL HOTEL. Cambia el estado de una habitación a Disponible, Limpieza o Mantenimiento (por ejemplo, "
            + "mandarla a mantenimiento). Pide confirmación explícita antes de llamarla con confirmado=true.")
    public ResultadoHerramienta cambiarEstadoHabitacion(
            @ToolParam(description = "Nombre de la sucursal (obligatorio si el número existe en varias).", required = false) String nombreHotel,
            @ToolParam(description = "Número de habitación, por ejemplo 202.") String numeroHabitacion,
            @ToolParam(description = "Nuevo estado: Disponible, Limpieza o Mantenimiento (Reservada y Ocupada las pone el sistema).") String estado,
            @ToolParam(description = "true solo si el usuario ya confirmó explícitamente esta acción.", required = false) Boolean confirmado) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        args.put("numeroHabitacion", numeroHabitacion);
        args.put("estado", estado);
        args.put("confirmado", confirmado);
        return protegido("cambiarEstadoHabitacion", args, () -> {
            String numero = CatalogoIA.limpiar(numeroHabitacion);
            if (numero == null || CatalogoIA.limpiar(estado) == null) {
                return new ResultadoHerramienta("Falta el número de habitación o el nuevo estado.", List.of());
            }
            EstadoHabitacion nuevo = EstadoHabitacion.desdeTexto(estado.trim());
            Long idHotel = idHotel(nombreHotel);
            List<HabitacionResponse> c = habitaciones.listar().stream()
                    .filter(h -> h.numero().equalsIgnoreCase(numero.trim()))
                    .filter(h -> idHotel == null || h.idHotel().equals(idHotel)).toList();
            if (c.isEmpty()) return new ResultadoHerramienta("No existe la habitación " + numero + ".", List.of());
            if (c.size() > 1) {
                return new ResultadoHerramienta("La habitación " + numero + " existe en: "
                        + c.stream().map(HabitacionResponse::hotel).collect(Collectors.joining(", ")) + ". Pregunta en cuál sucursal.", List.of());
            }
            HabitacionResponse h = c.get(0);
            if (!sesion.esOperativo()) {
                return new ResultadoHerramienta("NO SE PUDO: su rol solo puede consultar; el estado de las habitaciones lo cambia recepción.", List.of());
            }
            if (!sesion.esAdmin()) {
                com.hoteles.gestion.service.MaquinaEstados.validarManual(h.estado(), nuevo, h.numero());
            }
            if (!Boolean.TRUE.equals(confirmado)) {
                return new ResultadoHerramienta("CONFIRMACIÓN REQUERIDA: pregunta al usuario «¿Cambio la habitación " + h.numero()
                        + " de " + h.hotel() + " de " + h.estado().getEtiqueta() + " a " + nuevo.getEtiqueta() + "?» y espera un sí.", List.of());
            }
            HabitacionResponse r = habitaciones.cambiarEstado(h.id(), nuevo);
            return new ResultadoHerramienta("HECHO: la habitación " + r.numero() + " de " + r.hotel() + " ahora está " + r.estado().getEtiqueta() + ".",
                    Map.of("habitacion", r.numero(), "hotel", r.hotel(), "estado", r.estado().getEtiqueta()));
        });
    }

    // ------------------------------------------------------------------ apoyo

    private interface Operacion {
        ReservacionResponse aplicar(Long id);
    }

    private ResultadoHerramienta accion(String nombre, String folio, Boolean confirmado, String que, Operacion op) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("folio", folio);
        args.put("confirmado", confirmado);
        return protegido(nombre, args, () -> {
            String f = CatalogoIA.limpiar(folio);
            if (f == null) return new ResultadoHerramienta("Falta el folio o el código de confirmación.", List.of());
            ReservacionResponse r = reservaciones.obtenerPorFolio(f);
            if (!Boolean.TRUE.equals(confirmado)) {
                return new ResultadoHerramienta("CONFIRMACIÓN REQUERIDA: pregunta al usuario «¿Confirma " + que + " de "
                        + r.nombreHuesped() + " (folio " + r.folio() + ", " + r.hotel() + " hab. " + r.numeroHabitacion() + ")?» y espera un sí.",
                        mov(r));
            }
            ReservacionResponse hecho = op.aplicar(r.id());
            registro.registrarReservacion(hecho);
            return new ResultadoHerramienta("HECHO: " + que + " de " + hecho.nombreHuesped() + " (folio " + hecho.folio()
                    + ") quedó registrado. Estado actual: " + hecho.estado().getEtiqueta() + ".", mov(hecho));
        });
    }

    private ResultadoHerramienta protegido(String nombre, Map<String, Object> args, Supplier<ResultadoHerramienta> logica) {
        return registro.ejecutar(nombre, args, () -> {
            if (!sesion.esPersonal()) {
                return new ResultadoHerramienta("ACCESO DENEGADO: función exclusiva del personal del hotel.", List.of());
            }
            try {
                return logica.get();
            } catch (FiltroInvalido | SolicitudInvalidaException | ReglaNegocioException | RecursoNoEncontradoException
                     | AccessDeniedException | IllegalArgumentException e) {
                return new ResultadoHerramienta("NO SE PUDO: " + e.getMessage(), List.of());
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
            throw new FiltroInvalido((c.isEmpty() ? "No existe la sucursal '" : "Varias sucursales coinciden con '") + h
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

    private MovimientoIA mov(ReservacionResponse r) {
        return new MovimientoIA(r.folio(), r.nombreHuesped(), r.hotel(), r.numeroHabitacion(), r.fechaEntrada().format(FECHA),
                r.fechaSalida().format(FECHA), r.estado().getEtiqueta(), r.estadoPago(), r.total());
    }
}

package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.dto.HabitacionResponse;
import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.dto.reservaciones.HabitacionLibreDTO;
import com.hoteles.gestion.dto.reservaciones.ReservacionRequest;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.OrigenReservacion;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.service.HabitacionService;
import com.hoteles.gestion.service.ReservacionService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reservaciones hechas por el asistente. Es la ÚNICA herramienta que escribe en la base de datos y lo hace a través de
 * {@link ReservacionService}, el mismo servicio del formulario manual, así que se aplican exactamente las mismas reglas
 * (fechas, capacidad, traslapes, hotel activo, mantenimiento). Si una regla se incumple, el motivo se devuelve al modelo
 * como mensaje para que se lo explique al usuario; nunca se registra nada inválido.
 */
@Component
public class ReservationTool {

    public record HabitacionLibreIA(String hotel, String habitacion, Integer piso, String tipo, Integer capacidad,
                                    BigDecimal precioPorNoche, Integer noches, BigDecimal subtotal, BigDecimal impuestos,
                                    BigDecimal totalConImpuestos) {
    }

    public record ReservacionIA(String folio, String codigoConfirmacion, String estado, String estadoPago, String origen,
                                String hotel, String habitacion, String tipo, String huesped, String correo, Integer huespedes,
                                String entrada, String salida, Integer noches, BigDecimal precioPorNoche, BigDecimal subtotal,
                                BigDecimal impuestos, BigDecimal total, String pagarAntesDe) {
    }

    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final List<DateTimeFormatter> FORMATOS = List.of(
            DateTimeFormatter.ISO_LOCAL_DATE, DateTimeFormatter.ofPattern("d/M/yyyy"), DateTimeFormatter.ofPattern("d-M-yyyy"));
    /** Datos de relleno que algunos modelos inventan cuando el usuario no los dio. */
    private static final List<String> RELLENO = List.of("ejemplo", "example", "test@", "prueba@", "usuario@", "correo@",
            "cliente@", "huesped@", "email@", "nombre@", "xxx", "sin correo", "desconocido", "no proporcionado", "n/a");

    private final ReservacionService reservacionService;
    private final HabitacionService habitacionService;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;
    private final Validator validador;

    public ReservationTool(ReservacionService reservacionService, HabitacionService habitacionService, CatalogoIA catalogo,
                           RegistroHerramientas registro, Validator validador) {
        this.reservacionService = reservacionService;
        this.habitacionService = habitacionService;
        this.catalogo = catalogo;
        this.registro = registro;
        this.validador = validador;
    }

    // ------------------------------------------------------------------ disponibilidad por fechas

    @Tool(description = "Busca habitaciones que se pueden RESERVAR en un rango de fechas (revisa reservaciones existentes, "
            + "mantenimiento, hoteles activos y capacidad). Devuelve el precio por noche y el total de la estancia. "
            + "Úsala cuando el usuario quiera reservar o pregunte qué hay libre para ciertas fechas.")
    public ResultadoHerramienta consultarDisponibilidadPorFechas(
            @ToolParam(description = "Fecha de entrada en formato AAAA-MM-DD.") String fechaEntrada,
            @ToolParam(description = "Fecha de salida en formato AAAA-MM-DD (posterior a la entrada).") String fechaSalida,
            @ToolParam(description = "Número de personas que se hospedarán. Déjalo vacío si no se sabe.", required = false) Integer huespedes,
            @ToolParam(description = "Nombre del hotel, por ejemplo: Hotel Paraíso. Vacío para todos.", required = false) String nombreHotel,
            @ToolParam(description = "Tipo de habitación, por ejemplo: Suite. Vacío para todos.", required = false) String nombreTipo) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("fechaEntrada", fechaEntrada);
        args.put("fechaSalida", fechaSalida);
        args.put("huespedes", huespedes);
        args.put("nombreHotel", nombreHotel);
        args.put("nombreTipo", nombreTipo);
        return registro.ejecutar("consultarDisponibilidadPorFechas", args, () -> {
            try {
                LocalDate entrada = fecha(fechaEntrada, "entrada");
                LocalDate salida = fecha(fechaSalida, "salida");
                Long idHotel = idHotel(nombreHotel);
                Long idTipo = idTipo(nombreTipo);
                List<HabitacionLibreIA> datos = reservacionService.disponibilidad(idHotel, idTipo, huespedes, entrada, salida)
                        .stream().map(this::aIA).toList();
                String rango = "del " + entrada.format(FECHA) + " al " + salida.format(FECHA);
                return new ResultadoHerramienta(datos.isEmpty()
                        ? "No hay habitaciones libres " + rango + " con esos filtros."
                        : datos.size() + " habitación(es) libre(s) " + rango + " (ordenadas de la más económica a la más cara).", datos);
            } catch (FiltroInvalido | ReglaNegocioException | SolicitudInvalidaException e) {
                return new ResultadoHerramienta(e.getMessage(), List.of());
            }
        });
    }

    // ------------------------------------------------------------------ crear

    @Tool(description = "REGISTRA una reservación en el sistema y devuelve su folio. Requiere fechas, número de huéspedes, "
            + "nombre completo y correo del huésped, dados por el usuario. Si no se indica número de habitación, el sistema "
            + "asigna automáticamente la más económica que cumpla con el hotel, el tipo y la capacidad. "
            + "Nunca inventes el nombre ni el correo del huésped.")
    public ResultadoHerramienta crearReservacion(
            @ToolParam(description = "Fecha de entrada en formato AAAA-MM-DD.") String fechaEntrada,
            @ToolParam(description = "Fecha de salida en formato AAAA-MM-DD.") String fechaSalida,
            @ToolParam(description = "Número de personas que se hospedarán.") Integer huespedes,
            @ToolParam(description = "Nombre completo del huésped, tal como lo dio el usuario.") String nombreHuesped,
            @ToolParam(description = "Correo electrónico del huésped, tal como lo dio el usuario.") String correoHuesped,
            @ToolParam(description = "Nombre del hotel. Vacío si al usuario le da igual.", required = false) String nombreHotel,
            @ToolParam(description = "Tipo de habitación (Sencilla, Doble, Familiar, Suite...). Vacío si le da igual.", required = false) String nombreTipo,
            @ToolParam(description = "Número de habitación específico, por ejemplo 201. Vacío para asignar automáticamente.", required = false) String numeroHabitacion,
            @ToolParam(description = "Teléfono del huésped (opcional).", required = false) String telefonoHuesped) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("fechaEntrada", fechaEntrada);
        args.put("fechaSalida", fechaSalida);
        args.put("huespedes", huespedes);
        args.put("nombreHuesped", nombreHuesped);
        args.put("correoHuesped", correoHuesped);
        args.put("nombreHotel", nombreHotel);
        args.put("nombreTipo", nombreTipo);
        args.put("numeroHabitacion", numeroHabitacion);
        args.put("telefonoHuesped", telefonoHuesped);
        return registro.ejecutar("crearReservacion", args, () -> {
            try {
                String nombre = CatalogoIA.limpiar(nombreHuesped);
                String correo = CatalogoIA.limpiar(correoHuesped);
                if (nombre == null || pareceRelleno(nombre)) {
                    return faltaDato("el nombre completo del huésped");
                }
                if (correo == null || pareceRelleno(correo)) {
                    return faltaDato("el correo electrónico del huésped");
                }
                if (huespedes == null || huespedes < 1) {
                    return faltaDato("cuántas personas se hospedarán");
                }
                LocalDate entrada = fecha(fechaEntrada, "entrada");
                LocalDate salida = fecha(fechaSalida, "salida");
                Long idHotel = idHotel(nombreHotel);
                Long idTipo = idTipo(nombreTipo);

                Long idHabitacion;
                String numero = CatalogoIA.limpiar(numeroHabitacion);
                if (numero != null) {
                    idHabitacion = habitacionPorNumero(numero, idHotel);
                } else {
                    List<HabitacionLibreDTO> libres = reservacionService.disponibilidad(idHotel, idTipo, huespedes, entrada, salida);
                    if (libres.isEmpty()) {
                        return new ResultadoHerramienta("NO SE REGISTRÓ: no hay habitaciones libres del " + entrada.format(FECHA)
                                + " al " + salida.format(FECHA) + " para " + huespedes + " persona(s) con esos filtros. "
                                + "Sugiere otras fechas, otro hotel u otro tipo.", List.of());
                    }
                    idHabitacion = libres.get(0).idHabitacion();
                }

                ReservacionRequest req = new ReservacionRequest(idHabitacion, nombre, correo, CatalogoIA.limpiar(telefonoHuesped),
                        huespedes, entrada, salida, "Registrada por el asistente de IA");
                Set<ConstraintViolation<ReservacionRequest>> errores = validador.validate(req);
                if (!errores.isEmpty()) {
                    return new ResultadoHerramienta("NO SE REGISTRÓ: " + errores.stream().map(ConstraintViolation::getMessage)
                            .collect(Collectors.joining("; ")) + ". Pide al usuario el dato correcto.", List.of());
                }
                ReservacionResponse r = reservacionService.crear(req, OrigenReservacion.IA);
                registro.registrarReservacion(r);
                if (r.estado() == EstadoReservacion.PENDIENTE_PAGO) {
                    return new ResultadoHerramienta("RESERVACIÓN RETENIDA (PENDIENTE DE PAGO) con folio " + r.folio()
                            + ". La habitación queda apartada hasta las " + r.retencionExpira().format(HORA)
                            + " h. Comunica el folio, hotel, habitación, fechas, noches, subtotal, impuestos y total, y di que debe "
                            + "pagar en línea con el botón «Pagar ahora» de la tarjeta para confirmarla. NO digas que está confirmada.",
                            aIA(r));
                }
                return new ResultadoHerramienta("RESERVACIÓN REGISTRADA Y CONFIRMADA con folio " + r.folio() + " y código de confirmación "
                        + r.codigoConfirmacion() + ". Comunica el folio, el código, el hotel, la habitación, las fechas, las noches y el total.",
                        aIA(r));
            } catch (FiltroInvalido | ReglaNegocioException | SolicitudInvalidaException e) {
                return new ResultadoHerramienta("NO SE REGISTRÓ: " + e.getMessage(), List.of());
            }
        });
    }

    // ------------------------------------------------------------------ consultar / cancelar

    @Tool(description = "Consulta reservaciones existentes por folio (por ejemplo RES-AB12CD), por código de confirmación "
            + "(HP-XXXXXXXX) o por el correo del huésped. Un huésped solo puede consultar las suyas.")
    public ResultadoHerramienta consultarReservacion(
            @ToolParam(description = "Folio o código de confirmación. Vacío si se busca por correo.", required = false) String folio,
            @ToolParam(description = "Correo del huésped. Vacío si se busca por folio.", required = false) String correoHuesped) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("folio", folio);
        args.put("correoHuesped", correoHuesped);
        return registro.ejecutar("consultarReservacion", args, () -> {
            String f = CatalogoIA.limpiar(folio);
            String c = CatalogoIA.limpiar(correoHuesped);
            try {
                if (f != null) {
                    return new ResultadoHerramienta("Reservación encontrada.", List.of(aIA(reservacionService.obtenerPorFolio(f))));
                }
                if (c != null) {
                    List<ReservacionIA> datos = reservacionService.buscarPorCorreo(c).stream().map(this::aIA).toList();
                    return new ResultadoHerramienta(datos.isEmpty() ? "No hay reservaciones con el correo " + c + "."
                            : datos.size() + " reservación(es) encontrada(s).", datos);
                }
                return faltaDato("el folio de la reservación o el correo del huésped");
            } catch (RecursoNoEncontradoException | AccessDeniedException e) {
                return new ResultadoHerramienta(e.getMessage(), List.of());
            }
        });
    }

    @Tool(description = "Lista las reservaciones de la cuenta del usuario en sesión (solo las suyas): folio, código de "
            + "confirmación, estado de la reservación, estado del pago, fechas, habitación y montos. Úsala cuando el usuario "
            + "pregunte por «mis reservaciones», «mi reserva», «mi pago» o «mi comprobante».")
    public ResultadoHerramienta consultarMisReservaciones() {
        return registro.ejecutar("consultarMisReservaciones", new LinkedHashMap<>(), () -> {
            try {
                List<ReservacionIA> datos = reservacionService.listarPropias().stream().map(this::aIA).toList();
                return new ResultadoHerramienta(datos.isEmpty() ? "La cuenta no tiene reservaciones."
                        : datos.size() + " reservación(es) de la cuenta.", datos);
            } catch (AccessDeniedException e) {
                return new ResultadoHerramienta("Debe iniciar sesión para consultar sus reservaciones.", List.of());
            }
        });
    }

    @Tool(description = "CANCELA una reservación confirmada. Por seguridad requiere el folio y el correo del huésped con el que se registró.")
    public ResultadoHerramienta cancelarReservacion(
            @ToolParam(description = "Folio de la reservación, por ejemplo RES-AB12CD.") String folio,
            @ToolParam(description = "Correo del huésped con el que se hizo la reservación.") String correoHuesped) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("folio", folio);
        args.put("correoHuesped", correoHuesped);
        return registro.ejecutar("cancelarReservacion", args, () -> {
            // (si estaba pagada en línea, el reembolso se hace automáticamente)
            String f = CatalogoIA.limpiar(folio);
            String c = CatalogoIA.limpiar(correoHuesped);
            if (f == null) return faltaDato("el folio de la reservación");
            if (c == null) return faltaDato("el correo del huésped");
            try {
                ReservacionResponse r = reservacionService.obtenerPorFolio(f);
                if (!r.correoHuesped().equalsIgnoreCase(c.trim())) {
                    return new ResultadoHerramienta("NO SE CANCELÓ: el correo no coincide con el de la reservación " + r.folio() + ".", List.of());
                }
                ReservacionResponse cancelada = reservacionService.cancelar(r.id());
                registro.registrarReservacion(cancelada);
                return new ResultadoHerramienta("Reservación " + cancelada.folio() + " CANCELADA.", aIA(cancelada));
            } catch (RecursoNoEncontradoException | ReglaNegocioException | AccessDeniedException e) {
                return new ResultadoHerramienta("NO SE CANCELÓ: " + e.getMessage(), List.of());
            }
        });
    }

    // ------------------------------------------------------------------ apoyo

    /** Error de los filtros escritos por el usuario (hotel inexistente, fecha ilegible...). */
    private static class FiltroInvalido extends RuntimeException {
        FiltroInvalido(String mensaje) {
            super(mensaje);
        }
    }

    private ResultadoHerramienta faltaDato(String dato) {
        return new ResultadoHerramienta("NO SE REGISTRÓ: falta " + dato + ". Pídeselo al usuario; no lo inventes.", List.of());
    }

    private static boolean pareceRelleno(String valor) {
        String n = CatalogoIA.normalizar(valor);
        return RELLENO.stream().anyMatch(n::contains);
    }

    private LocalDate fecha(String texto, String cual) {
        String t = CatalogoIA.limpiar(texto);
        if (t == null) {
            throw new FiltroInvalido("Falta la fecha de " + cual + ". Pídela al usuario.");
        }
        for (DateTimeFormatter f : FORMATOS) {
            try {
                return LocalDate.parse(t.trim(), f);
            } catch (DateTimeParseException ignorada) {
                // probar el siguiente formato
            }
        }
        throw new FiltroInvalido("La fecha de " + cual + " '" + t + "' no es válida. Usa el formato AAAA-MM-DD.");
    }

    private Long idHotel(String nombre) {
        String h = CatalogoIA.limpiar(nombre);
        if (h == null) return null;
        List<HotelResponse> c = catalogo.hotelesQueCoinciden(h);
        if (c.isEmpty()) {
            throw new FiltroInvalido("No existe ningún hotel llamado '" + h + "'. Hoteles registrados: " + catalogo.nombresDeHoteles() + ".");
        }
        if (c.size() > 1) {
            throw new FiltroInvalido("Hay varios hoteles que coinciden con '" + h + "': "
                    + String.join(", ", c.stream().map(HotelResponse::nombre).toList()) + ". Pide al usuario que indique cuál.");
        }
        return c.get(0).id();
    }

    private Long idTipo(String nombre) {
        String t = CatalogoIA.limpiar(nombre);
        if (t == null) return null;
        List<TipoHabitacionResponse> c = catalogo.tiposQueCoinciden(t);
        if (c.isEmpty()) {
            throw new FiltroInvalido("No existe el tipo de habitación '" + t + "'. Tipos registrados: " + catalogo.nombresDeTipos() + ".");
        }
        if (c.size() > 1) {
            throw new FiltroInvalido("Hay varios tipos que coinciden con '" + t + "': "
                    + String.join(", ", c.stream().map(TipoHabitacionResponse::nombre).toList()) + ". Pide al usuario que indique cuál.");
        }
        return c.get(0).id();
    }

    /** El número puede repetirse entre hoteles; si es ambiguo se pide el hotel. */
    private Long habitacionPorNumero(String numero, Long idHotel) {
        List<HabitacionResponse> c = habitacionService.listar().stream()
                .filter(h -> h.numero().equalsIgnoreCase(numero.trim()))
                .filter(h -> idHotel == null || h.idHotel().equals(idHotel))
                .toList();
        if (c.isEmpty()) {
            throw new FiltroInvalido("No existe la habitación " + numero + (idHotel == null ? "" : " en ese hotel") + ".");
        }
        if (c.size() > 1) {
            throw new FiltroInvalido("La habitación " + numero + " existe en varios hoteles ("
                    + String.join(", ", c.stream().map(HabitacionResponse::hotel).toList()) + "). Pregunta en cuál.");
        }
        return c.get(0).id();
    }

    private HabitacionLibreIA aIA(HabitacionLibreDTO x) {
        return new HabitacionLibreIA(x.hotel(), x.numero(), x.piso(), x.tipo(), x.capacidad(), x.precioNoche(), x.noches(),
                x.subtotal(), x.impuestos(), x.total());
    }

    private ReservacionIA aIA(ReservacionResponse r) {
        return new ReservacionIA(r.folio(), r.codigoConfirmacion(), r.estado().getEtiqueta(), r.estadoPago(), r.origen().getEtiqueta(),
                r.hotel(), r.numeroHabitacion(), r.tipo(), r.nombreHuesped(), r.correoHuesped(), r.huespedes(),
                r.fechaEntrada().format(FECHA), r.fechaSalida().format(FECHA), r.noches(), r.precioNoche(), r.subtotal(),
                r.impuestos(), r.total(), r.retencionExpira() == null ? null : r.retencionExpira().format(HORA) + " h");
    }
}

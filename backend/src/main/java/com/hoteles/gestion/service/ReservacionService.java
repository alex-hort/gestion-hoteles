package com.hoteles.gestion.service;

import com.hoteles.gestion.configuracion.ConfiguracionService;
import com.hoteles.gestion.dto.reservaciones.HabitacionLibreDTO;
import com.hoteles.gestion.dto.reservaciones.ReservacionRequest;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.entity.OrigenReservacion;
import com.hoteles.gestion.entity.Pago;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.PagoRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.SesionActual;
import com.hoteles.gestion.security.UsuarioAutenticado;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Reservaciones (formulario, checkout con Stripe y asistente de IA). Todas pasan por aquí, así que las reglas son las mismas:
 * <ul>
 *   <li>La fecha de salida debe ser posterior a la de entrada; no se reserva en el pasado; máximo {@value #MAX_NOCHES} noches.</li>
 *   <li>El hotel debe estar activo y la habitación no puede estar en mantenimiento.</li>
 *   <li>Los huéspedes no pueden superar la capacidad de la habitación.</li>
 *   <li>No puede haber dos reservaciones que ocupen la misma habitación en las mismas noches. Ocupan: Confirmada,
 *       Hospedada y Pendiente de pago mientras su retención siga vigente (evita el overbooking durante el pago).</li>
 *   <li>Precio: tarifa × noches = subtotal; + IVA + ISH = total (ver {@link CalculadoraTarifas}).</li>
 *   <li>HUÉSPED: su reservación nace "Pendiente de pago" con la habitación retenida los minutos de {@code reservaciones.minutos-retencion} (configurable)
 *       minutos; se confirma solo cuando Stripe aprueba el pago. ADMIN: nace Confirmada (pago en recepción).</li>
 *   <li>Check-in: Confirmada → Hospedada (la habitación pasa a Ocupada). Check-out: Hospedada → Finalizada (la habitación
 *       pasa a Limpieza; recepción la marca Disponible cuando queda lista).</li>
 *   <li>Permisos: ADMIN y RECEPCIONISTA ven y operan todas; el GERENTE las ve (solo lectura); un HUÉSPED solo ve y
 *       cancela las suyas (las que hizo con su cuenta o las que están a nombre de su correo) y solo antes del día de llegada.</li>
 *   <li>Recepción (huésped sin reservación): {@link #crearEnRecepcion} crea la reservación de origen Recepción retenida
 *       hasta el límite de pago del registro de llegada.</li>
 * </ul>
 */
@Service
@Transactional(readOnly = true)
public class ReservacionService {

    private static final Logger log = LoggerFactory.getLogger(ReservacionService.class);

    public static final int MAX_NOCHES = 30;
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();
    private static final Long NINGUNA = -1L;

    /** Se publica al cancelar una reservación pagada (PagoService hace el reembolso después del commit). */
    public record ReservacionCancelada(Long idReservacion) {
    }

    /** Se publica cuando un pago en línea confirma una reservación (recepción actualiza el registro de llegada). */
    public record ReservacionPagadaEnLinea(Long idReservacion) {
    }

    private final ReservacionRepository reservacionRepository;
    private final HabitacionRepository habitacionRepository;
    private final PagoRepository pagoRepository;
    private final CalculadoraTarifas tarifas;
    private final Clock reloj;
    private final SesionActual sesion;
    private final UsuarioRepository usuarioRepository;
    private final ApplicationEventPublisher eventos;
    private final ConfiguracionService configuracion;

    public ReservacionService(ReservacionRepository reservacionRepository, HabitacionRepository habitacionRepository,
                              PagoRepository pagoRepository, CalculadoraTarifas tarifas, Clock reloj, SesionActual sesion,
                              UsuarioRepository usuarioRepository, ApplicationEventPublisher eventos,
                              ConfiguracionService configuracion) {
        this.reservacionRepository = reservacionRepository;
        this.habitacionRepository = habitacionRepository;
        this.pagoRepository = pagoRepository;
        this.tarifas = tarifas;
        this.reloj = reloj;
        this.sesion = sesion;
        this.usuarioRepository = usuarioRepository;
        this.eventos = eventos;
        this.configuracion = configuracion;
    }

    // ------------------------------------------------------------------ permisos

    /** ¿La reservación pertenece al usuario de la sesión? */
    private boolean esPropia(Reservacion r, UsuarioAutenticado u) {
        return (r.getUsuario() != null && u.id().equals(r.getUsuario().getId()))
                || r.getCorreoHuesped().equalsIgnoreCase(u.correo());
    }

    /** Personal (admin, recepción, gerencia): todo. Huésped: solo lo propio. Sin sesión (no debería llegar aquí): nada. */
    private boolean puedeVer(Reservacion r) {
        if (sesion.veTodo()) return true;
        return sesion.usuario().map(u -> esPropia(r, u)).orElse(false);
    }

    /** Modificar (pagar, cancelar, liberar): admin y recepción cualquiera; el huésped solo las suyas; el gerente ninguna. */
    private boolean puedeModificar(Reservacion r) {
        if (sesion.esOperativo()) return true;
        if (sesion.esPersonal()) return false;
        return sesion.usuario().map(u -> esPropia(r, u)).orElse(false);
    }

    private void exigirAcceso(Reservacion r) {
        if (!puedeVer(r)) {
            throw new AccessDeniedException("Esta reservación pertenece a otro huésped.");
        }
    }

    private void exigirModificacion(Reservacion r) {
        if (!puedeModificar(r)) {
            throw new AccessDeniedException(sesion.esPersonal()
                    ? "Su rol solo puede consultar reservaciones." : "Esta reservación pertenece a otro huésped.");
        }
    }

    private void exigirOperacion() {
        if (!sesion.esOperativo()) {
            throw new AccessDeniedException("Solo recepción o el administrador pueden realizar esta acción.");
        }
    }

    public LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    // ------------------------------------------------------------------ consultas

    public List<ReservacionResponse> listar(Long idHotel, EstadoReservacion estado) {
        return listar(idHotel, estado, null, null, null);
    }

    /**
     * Listado con filtros opcionales (el huésped solo recibe las suyas):
     * texto = folio, código de confirmación, nombre o correo del huésped; desde/hasta = estancias que tocan ese rango.
     */
    public List<ReservacionResponse> listar(Long idHotel, EstadoReservacion estado, String texto, LocalDate desde, LocalDate hasta) {
        String q = texto == null || texto.isBlank() ? null : normalizar(texto);
        List<Reservacion> lista = reservacionRepository.listarConRelaciones().stream()
                .filter(this::puedeVer)
                .filter(r -> idHotel == null || r.getHabitacion().getHotel().getId().equals(idHotel))
                .filter(r -> estado == null || r.getEstado() == estado)
                .filter(r -> q == null || coincide(r, q))
                .filter(r -> desde == null || r.getFechaSalida().isAfter(desde))
                .filter(r -> hasta == null || !r.getFechaEntrada().isAfter(hasta))
                .toList();
        return aRespuestas(lista);
    }

    /** Solo las reservaciones de la cuenta en sesión (también para el administrador). Lo usa el asistente de IA. */
    public List<ReservacionResponse> listarPropias() {
        UsuarioAutenticado u = sesion.usuario().orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión."));
        return aRespuestas(reservacionRepository.historialDeCuenta(u.id(), u.correo()));
    }

    /** Historial de estancias de una cuenta (directorio de huéspedes del administrador). */
    public List<ReservacionResponse> historialDeCuenta(Long idUsuario, String correo) {
        if (!sesion.esAdmin() && !sesion.esGerente()) {
            throw new AccessDeniedException("Solo el administrador o el gerente pueden ver el historial de un huésped.");
        }
        return aRespuestas(reservacionRepository.historialDeCuenta(idUsuario, correo));
    }

    private static boolean coincide(Reservacion r, String q) {
        return normalizar(r.getFolio()).contains(q)
                || (r.getCodigoConfirmacion() != null && normalizar(r.getCodigoConfirmacion()).contains(q))
                || normalizar(r.getNombreHuesped()).contains(q)
                || normalizar(r.getCorreoHuesped()).contains(q);
    }

    private static String normalizar(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    public ReservacionResponse obtener(Long id) {
        Reservacion r = buscar(id);
        exigirAcceso(r);
        return aRespuesta(r);
    }

    public ReservacionResponse obtenerPorFolio(String folio) {
        Reservacion r = reservacionRepository.buscarPorFolio(folio.trim())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe ninguna reservación con folio o código " + folio.trim() + "."));
        exigirAcceso(r);
        return aRespuesta(r);
    }

    /** Un huésped solo puede buscar con su propio correo. */
    public List<ReservacionResponse> buscarPorCorreo(String correo) {
        if (!sesion.veTodo() && sesion.usuario().map(u -> !u.correo().equalsIgnoreCase(correo.trim())).orElse(true)) {
            throw new AccessDeniedException("Solo puede consultar las reservaciones de su propio correo.");
        }
        return aRespuestas(reservacionRepository.buscarPorCorreo(correo.trim()));
    }

    /**
     * Habitaciones que pueden reservarse en [entrada, salida): hotel activo, sin mantenimiento, con capacidad suficiente
     * y sin reservaciones (ni retenciones vigentes) que se crucen. Se ordenan por precio (la más económica primero).
     */
    public List<HabitacionLibreDTO> disponibilidad(Long idHotel, Long idTipo, Integer huespedes,
                                                   LocalDate entrada, LocalDate salida) {
        validarFechas(entrada, salida);
        if (huespedes != null && huespedes < 1) {
            throw new SolicitudInvalidaException("huespedes", "Debe haber al menos 1 huésped.");
        }
        int noches = (int) ChronoUnit.DAYS.between(entrada, salida);
        boolean empiezaHoy = !entrada.isAfter(hoy());
        Set<Long> reservadas = new HashSet<>(reservacionRepository.habitacionesReservadasEntre(
                EstadoReservacion.BLOQUEAN_FECHAS, EstadoReservacion.PENDIENTE_PAGO, ahora(), entrada, salida));

        return habitacionRepository.listarTodasConRelaciones().stream()
                .filter(ha -> ha.getHotel().isActivo())
                .filter(ha -> ha.getEstado() != EstadoHabitacion.MANTENIMIENTO)
                .filter(ha -> !(empiezaHoy && (ha.getEstado() == EstadoHabitacion.OCUPADA || ha.getEstado() == EstadoHabitacion.RESERVADA)))
                .filter(ha -> idHotel == null || ha.getHotel().getId().equals(idHotel))
                .filter(ha -> idTipo == null || ha.getTipo().getId().equals(idTipo))
                .filter(ha -> huespedes == null || ha.getCapacidadEfectiva() >= huespedes)
                .filter(ha -> !reservadas.contains(ha.getId()))
                .sorted(Comparator.comparing(Habitacion::getPrecioEfectivo)
                        .thenComparing(ha -> ha.getHotel().getNombre())
                        .thenComparing(Habitacion::getNumero))
                .map(ha -> {
                    CalculadoraTarifas.Cotizacion c = tarifas.cotizar(ha.getPrecioEfectivo(), noches);
                    return new HabitacionLibreDTO(ha.getId(), ha.getHotel().getId(), ha.getHotel().getNombre(),
                            ha.getHotel().getCiudad(), ha.getNumero(), ha.getPiso(), ha.getTipo().getId(), ha.getTipo().getNombre(),
                            ha.getCapacidadEfectiva(), ha.getDescripcionEfectiva(), ha.getPrecioEfectivo(), noches,
                            c.subtotal(), c.impuestos(), c.total(), HabitacionService.urlImagen(ha));
                })
                .toList();
    }

    // ------------------------------------------------------------------ crear (cotización + retención)

    /**
     * Registra una reservación. Si la registra el ADMIN o RECEPCIÓN queda Confirmada (cobro en mostrador). Si la registra un huésped
     * (formulario o IA) queda "Pendiente de pago" y la habitación se retiene unos minutos mientras paga con Stripe.
     */
    @Transactional
    public ReservacionResponse crear(ReservacionRequest req, OrigenReservacion origen) {
        return aRespuesta(registrar(req, origen, sesion.esOperativo(), null));
    }

    /**
     * Recepción: reservación para un huésped que llegó sin reservar (registro de llegada). Si aún no paga, queda
     * "Pendiente de pago" con la habitación retenida hasta {@code retenerHasta} (el límite de pago del registro).
     */
    @Transactional
    public Reservacion crearEnRecepcion(ReservacionRequest req, boolean pagada, LocalDateTime retenerHasta) {
        exigirOperacion();
        return registrar(req, OrigenReservacion.RECEPCION, pagada, retenerHasta);
    }

    private Reservacion registrar(ReservacionRequest req, OrigenReservacion origen, boolean confirmadaDirecta,
                                  LocalDateTime retenerHasta) {
        validarFechas(req.fechaEntrada(), req.fechaSalida());

        // Se bloquea la fila de la habitación: si dos personas reservan la misma al mismo tiempo, la segunda espera
        // y después ve la primera reservación (o retención) al revisar traslapes.
        Habitacion hab = habitacionRepository.bloquear(req.idHabitacion())
                .orElseThrow(() -> new SolicitudInvalidaException("idHabitacion", "La habitación seleccionada no existe."));
        Hotel hotel = hab.getHotel();
        String etiqueta = "La habitación " + hab.getNumero() + " del hotel «" + hotel.getNombre() + "»";

        if (!hotel.isActivo()) {
            throw new ReglaNegocioException("El hotel «" + hotel.getNombre() + "» está inactivo y no acepta reservaciones.");
        }
        if (hab.getEstado() == EstadoHabitacion.MANTENIMIENTO) {
            throw new ReglaNegocioException(etiqueta + " está en mantenimiento y no puede reservarse.");
        }
        if (req.huespedes() > hab.getCapacidadEfectiva()) {
            throw new SolicitudInvalidaException("huespedes", "La habitación " + hab.getNumero() + " (" + hab.getTipo().getNombre()
                    + ") admite máximo " + hab.getCapacidadEfectiva() + " persona(s).");
        }
        boolean empiezaHoy = !req.fechaEntrada().isAfter(hoy());
        if (empiezaHoy && hab.getEstado() == EstadoHabitacion.OCUPADA) {
            throw new ReglaNegocioException(etiqueta + " está ocupada en este momento. Elija otra habitación o una fecha posterior.");
        }
        if (empiezaHoy && hab.getEstado() == EstadoHabitacion.RESERVADA) {
            throw new ReglaNegocioException(etiqueta + " ya está asignada en recepción a otro huésped. Elija otra habitación.");
        }
        exigirSinTraslapes(hab, etiqueta, req.fechaEntrada(), req.fechaSalida(), NINGUNA);

        int noches = (int) ChronoUnit.DAYS.between(req.fechaEntrada(), req.fechaSalida());
        CalculadoraTarifas.Cotizacion c = tarifas.cotizar(hab.getPrecioEfectivo(), noches);

        Reservacion r = new Reservacion();
        r.setFolio(nuevoFolio());
        r.setHabitacion(hab);
        r.setNombreHuesped(req.nombreHuesped().trim());
        r.setCorreoHuesped(req.correoHuesped().trim().toLowerCase());
        r.setTelefonoHuesped(vacioANull(req.telefonoHuesped()));
        r.setHuespedes(req.huespedes());
        r.setFechaEntrada(req.fechaEntrada());
        r.setFechaSalida(req.fechaSalida());
        r.setNoches(noches);
        r.setPrecioNoche(c.precioNoche());
        r.setSubtotal(c.subtotal());
        r.setImpuestos(c.impuestos());
        r.setTotal(c.total());
        r.setOrigen(origen == null ? OrigenReservacion.MANUAL : origen);
        sesion.usuario().ifPresent(u -> r.setUsuario(usuarioRepository.getReferenceById(u.id())));
        r.setNotas(vacioANull(req.notas()));
        r.setFechaRegistro(ahora());
        if (confirmadaDirecta) {
            marcarConfirmada(r);
        } else {
            r.setEstado(EstadoReservacion.PENDIENTE_PAGO);
            r.setRetencionExpira(retenerHasta != null ? retenerHasta : ahora().plusMinutes(configuracion.entero(ConfiguracionService.MINUTOS_RETENCION)));
        }
        return reservacionRepository.saveAndFlush(r);
    }

    // ------------------------------------------------------------------ pago (lo llama PagoService)

    /**
     * Revisa que la retención de una reservación siga vigente antes de cobrar. Devuelve la entidad para el cobro.
     * Solo el dueño o el administrador pueden pagar.
     */
    @Transactional
    public Reservacion paraCobrar(Long id) {
        Reservacion r = buscar(id);
        exigirModificacion(r);
        if (r.getEstado() == EstadoReservacion.CONFIRMADA || r.getEstado() == EstadoReservacion.HOSPEDADA
                || r.getEstado() == EstadoReservacion.FINALIZADA) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " ya está pagada y confirmada.");
        }
        if (r.getEstado() != EstadoReservacion.PENDIENTE_PAGO) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " está " + r.getEstado().getEtiqueta().toLowerCase()
                    + " y ya no puede pagarse. Haga una nueva reservación.");
        }
        if (r.getRetencionExpira() == null || !r.getRetencionExpira().isAfter(ahora())) {
            // la tarea programada la marcará como Expirada; aquí solo se impide el cobro
            throw new ReglaNegocioException("El tiempo para pagar la reservación " + r.getFolio()
                    + " terminó y la habitación se liberó. Haga una nueva reservación.");
        }
        return r;
    }

    /**
     * El pago fue aprobado: la reservación pasa a Confirmada y recibe su código de confirmación.
     * Si la retención ya había vencido (pago tardío) se confirma solo si la habitación sigue libre; si no, devuelve false
     * para que PagoService reembolse.
     */
    @Transactional
    public boolean confirmarPorPago(Long id) {
        Reservacion r = buscar(id);
        if (EstadoReservacion.BLOQUEAN_FECHAS.contains(r.getEstado()) || r.getEstado() == EstadoReservacion.FINALIZADA) {
            return true; // ya estaba confirmada (por ejemplo, el webhook llegó después de la confirmación en pantalla)
        }
        if (r.getEstado() == EstadoReservacion.CANCELADA) {
            return false;
        }
        boolean vigente = r.getEstado() == EstadoReservacion.PENDIENTE_PAGO && r.getRetencionExpira() != null
                && r.getRetencionExpira().isAfter(ahora());
        if (!vigente) {
            Habitacion hab = habitacionRepository.bloquear(r.getHabitacion().getId()).orElseThrow();
            boolean libre = reservacionRepository.traslapes(hab.getId(), r.getId(), EstadoReservacion.BLOQUEAN_FECHAS,
                    EstadoReservacion.PENDIENTE_PAGO, ahora(), r.getFechaEntrada(), r.getFechaSalida()).isEmpty();
            if (!libre) {
                log.warn("Pago aprobado para {} pero la habitación ya fue reservada por otra persona: se debe reembolsar.", r.getFolio());
                return false;
            }
        }
        marcarConfirmada(r);
        reservacionRepository.saveAndFlush(r);
        eventos.publishEvent(new ReservacionPagadaEnLinea(r.getId()));
        return true;
    }

    /** Pago rechazado: se libera la habitación de inmediato. */
    @Transactional
    public void rechazarPorPago(Long id, String motivo) {
        Reservacion r = buscar(id);
        if (r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
            r.setEstado(EstadoReservacion.PAGO_RECHAZADO);
            r.setRetencionExpira(null);
            r.setNotas(recortar((r.getNotas() == null ? "" : r.getNotas() + " · ") + "Pago rechazado: " + motivo, 300));
            reservacionRepository.saveAndFlush(r);
        }
    }

    /** El huésped abandonó el checkout: se libera la retención. */
    @Transactional
    public ReservacionResponse liberarRetencion(Long id) {
        Reservacion r = buscar(id);
        exigirModificacion(r);
        if (r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
            r.setEstado(EstadoReservacion.EXPIRADA);
            r.setRetencionExpira(null);
            liberarHabitacion(r);
            reservacionRepository.saveAndFlush(r);
        }
        return aRespuesta(r);
    }

    /** Cada minuto: las retenciones vencidas pasan a Expirada y sus fechas vuelven a estar disponibles. */
    @Scheduled(fixedDelayString = "${app.reservaciones.revisar-retenciones-ms:60000}", initialDelay = 30000)
    @Transactional
    public void expirarRetenciones() {
        List<Reservacion> vencidas = reservacionRepository.retencionesVencidas(EstadoReservacion.PENDIENTE_PAGO, ahora());
        for (Reservacion r : vencidas) {
            r.setEstado(EstadoReservacion.EXPIRADA);
            r.setRetencionExpira(null);
            liberarHabitacion(r);
        }
        if (!vencidas.isEmpty()) {
            log.info("Retenciones de pago vencidas y liberadas: {}", vencidas.stream().map(Reservacion::getFolio).toList());
        }
    }

    // ------------------------------------------------------------------ operación (Update Booking)

    /** Recepción o el administrador confirman una reservación pendiente (por ejemplo, pago en efectivo en mostrador). */
    @Transactional
    public ReservacionResponse confirmar(Long id) {
        exigirOperacion();
        Reservacion r = buscar(id);
        if (r.getEstado() == EstadoReservacion.CONFIRMADA) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " ya está confirmada.");
        }
        if (r.getEstado() != EstadoReservacion.PENDIENTE_PAGO && r.getEstado() != EstadoReservacion.EXPIRADA
                && r.getEstado() != EstadoReservacion.PAGO_RECHAZADO) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " está " + r.getEstado().getEtiqueta().toLowerCase()
                    + " y no puede confirmarse.");
        }
        if (!r.getFechaSalida().isAfter(hoy())) {
            throw new ReglaNegocioException("Las fechas de la reservación " + r.getFolio() + " ya pasaron.");
        }
        Habitacion hab = habitacionRepository.bloquear(r.getHabitacion().getId()).orElseThrow();
        exigirSinTraslapes(hab, "La habitación " + hab.getNumero(), r.getFechaEntrada(), r.getFechaSalida(), r.getId());
        marcarConfirmada(r);
        return aRespuesta(reservacionRepository.saveAndFlush(r));
    }

    /** Check-in: el huésped llega. Confirmada → Hospedada y la habitación pasa a Ocupada. */
    @Transactional
    public ReservacionResponse checkIn(Long id) {
        exigirOperacion();
        Reservacion r = buscar(id);
        if (r.getEstado() != EstadoReservacion.CONFIRMADA) {
            throw new ReglaNegocioException("Solo una reservación confirmada puede hacer check-in (la " + r.getFolio() + " está "
                    + r.getEstado().getEtiqueta().toLowerCase() + ").");
        }
        if (r.getFechaEntrada().isAfter(hoy())) {
            throw new ReglaNegocioException("El check-in de " + r.getFolio() + " es a partir del " + r.getFechaEntrada().format(FECHA) + ".");
        }
        if (!r.getFechaSalida().isAfter(hoy())) {
            throw new ReglaNegocioException("La estancia de " + r.getFolio() + " ya terminó (salida el " + r.getFechaSalida().format(FECHA) + ").");
        }
        Habitacion hab = r.getHabitacion();
        if (hab.getEstado() == EstadoHabitacion.MANTENIMIENTO) {
            throw new ReglaNegocioException("La habitación " + hab.getNumero() + " está en mantenimiento. Cámbiela antes del check-in.");
        }
        if (hab.getEstado() == EstadoHabitacion.OCUPADA) {
            throw new ReglaNegocioException("La habitación " + hab.getNumero() + " sigue ocupada. Registre primero el check-out del huésped anterior.");
        }
        if (hab.getEstado() == EstadoHabitacion.LIMPIEZA) {
            throw new ReglaNegocioException("La habitación " + hab.getNumero() + " está en limpieza y todavía no está lista. "
                    + "Márquela como Disponible cuando termine la limpieza (Recepción → Habitaciones).");
        }
        r.setEstado(EstadoReservacion.HOSPEDADA);
        r.setFechaCheckIn(ahora());
        hab.setEstado(EstadoHabitacion.OCUPADA);
        return aRespuesta(reservacionRepository.saveAndFlush(r));
    }

    /** Check-out: Hospedada → Finalizada y la habitación queda Disponible. (Acepta Confirmada ya iniciada por compatibilidad.) */
    @Transactional
    public ReservacionResponse finalizar(Long id) {
        exigirOperacion();
        Reservacion r = buscar(id);
        boolean confirmadaIniciada = r.getEstado() == EstadoReservacion.CONFIRMADA && !r.getFechaEntrada().isAfter(hoy());
        if (r.getEstado() == EstadoReservacion.CONFIRMADA && r.getFechaEntrada().isAfter(hoy())) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " todavía no inicia (entrada el "
                    + r.getFechaEntrada().format(FECHA) + "). Si el huésped no vendrá, cancélela.");
        }
        if (r.getEstado() != EstadoReservacion.HOSPEDADA && !confirmadaIniciada) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " ya está " + r.getEstado().getEtiqueta().toLowerCase()
                    + " y no puede finalizarse.");
        }
        liberarHabitacion(r);
        r.setEstado(EstadoReservacion.FINALIZADA);
        r.setFechaCheckOut(ahora());
        return aRespuesta(reservacionRepository.saveAndFlush(r));
    }

    /** Cancela una reservación. El huésped solo antes del día de llegada; si estaba pagada se reembolsa (PagoService). */
    @Transactional
    public ReservacionResponse cancelar(Long id) {
        Reservacion r = buscar(id);
        exigirModificacion(r);
        if (!sesion.esOperativo() && !r.getFechaEntrada().isAfter(hoy())) {
            throw new ReglaNegocioException("Las reservaciones solo pueden cancelarse en línea antes del día de llegada. "
                    + "Comuníquese con recepción.");
        }
        if (r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
            r.setEstado(EstadoReservacion.EXPIRADA);
            r.setRetencionExpira(null);
            liberarHabitacion(r);
            return aRespuesta(reservacionRepository.saveAndFlush(r));
        }
        if (!EstadoReservacion.BLOQUEAN_FECHAS.contains(r.getEstado())) {
            throw new ReglaNegocioException("La reservación " + r.getFolio() + " ya está " + r.getEstado().getEtiqueta().toLowerCase()
                    + " y no puede cancelarse.");
        }
        liberarHabitacion(r);
        r.setEstado(EstadoReservacion.CANCELADA);
        r.setFechaCancelacion(ahora());
        ReservacionResponse respuesta = aRespuesta(reservacionRepository.saveAndFlush(r));
        eventos.publishEvent(new ReservacionCancelada(r.getId()));
        return respuesta;
    }

    // ------------------------------------------------------------------ apoyo

    private void marcarConfirmada(Reservacion r) {
        r.setEstado(EstadoReservacion.CONFIRMADA);
        r.setRetencionExpira(null);
        r.setFechaConfirmacion(ahora());
        if (r.getCodigoConfirmacion() == null) {
            r.setCodigoConfirmacion(nuevoCodigoConfirmacion());
        }
    }

    private void exigirSinTraslapes(Habitacion hab, String etiqueta, LocalDate entrada, LocalDate salida, Long excluir) {
        List<Reservacion> cruces = reservacionRepository.traslapes(hab.getId(), excluir, EstadoReservacion.BLOQUEAN_FECHAS,
                EstadoReservacion.PENDIENTE_PAGO, ahora(), entrada, salida);
        if (!cruces.isEmpty()) {
            Reservacion c = cruces.get(0);
            String motivo = c.getEstado() == EstadoReservacion.PENDIENTE_PAGO
                    ? " está retenida por otra persona que está pagando en este momento (del " + c.getFechaEntrada().format(FECHA)
                      + " al " + c.getFechaSalida().format(FECHA) + ")"
                    : " ya está reservada del " + c.getFechaEntrada().format(FECHA) + " al " + c.getFechaSalida().format(FECHA)
                      + " (folio " + c.getFolio() + ")";
            throw new ReglaNegocioException(etiqueta + motivo + ". Elija otras fechas u otra habitación.");
        }
    }

    /**
     * Estado físico de la habitación al terminar / cancelar / expirar una reservación (se llama ANTES de cambiar el estado
     * de la reservación):
     * <ul>
     *   <li>Si el huésped estaba hospedado (habitación Ocupada) → Limpieza: alguien la usó y hay que prepararla.</li>
     *   <li>Si solo estaba asignada en recepción (Reservada) → Disponible: nadie entró, sigue lista.</li>
     * </ul>
     */
    private void liberarHabitacion(Reservacion r) {
        LocalDate hoy = hoy();
        boolean enCurso = r.getEstado() == EstadoReservacion.HOSPEDADA
                || (!r.getFechaEntrada().isAfter(hoy) && r.getFechaSalida().isAfter(hoy));
        Habitacion hab = r.getHabitacion();
        if (enCurso && hab.getEstado() == EstadoHabitacion.OCUPADA) {
            hab.setEstado(EstadoHabitacion.LIMPIEZA);
        } else if (r.getEstado() != EstadoReservacion.HOSPEDADA && hab.getEstado() == EstadoHabitacion.RESERVADA
                && !r.getFechaEntrada().isAfter(hoy)) {
            hab.setEstado(EstadoHabitacion.DISPONIBLE);
        }
    }

    private void validarFechas(LocalDate entrada, LocalDate salida) {
        if (entrada == null) {
            throw new SolicitudInvalidaException("fechaEntrada", "La fecha de entrada es obligatoria.");
        }
        if (salida == null) {
            throw new SolicitudInvalidaException("fechaSalida", "La fecha de salida es obligatoria.");
        }
        if (entrada.isBefore(hoy())) {
            throw new SolicitudInvalidaException("fechaEntrada", "La fecha de entrada no puede ser anterior a hoy ("
                    + hoy().format(FECHA) + ").");
        }
        if (!salida.isAfter(entrada)) {
            throw new SolicitudInvalidaException("fechaSalida", "La fecha de salida debe ser posterior a la de entrada.");
        }
        if (ChronoUnit.DAYS.between(entrada, salida) > MAX_NOCHES) {
            throw new SolicitudInvalidaException("fechaSalida", "La estancia máxima es de " + MAX_NOCHES + " noches.");
        }
    }

    private Reservacion buscar(Long id) {
        return reservacionRepository.buscarConRelaciones(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("La reservación con id " + id + " no existe."));
    }

    private String nuevoFolio() {
        String folio;
        do {
            folio = "RES-" + aleatorio(6);
        } while (reservacionRepository.existsByFolio(folio));
        return folio;
    }

    /** Código de confirmación único, por ejemplo HP-7KQ2M9XA. */
    private String nuevoCodigoConfirmacion() {
        String codigo;
        do {
            codigo = "HP-" + aleatorio(8);
        } while (reservacionRepository.existsByCodigoConfirmacion(codigo));
        return codigo;
    }

    private static String aleatorio(int n) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < n; i++) sb.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
        return sb.toString();
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static String recortar(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }

    // ------------------------------------------------------------------ respuesta

    private List<ReservacionResponse> aRespuestas(List<Reservacion> lista) {
        if (lista.isEmpty()) return List.of();
        Map<Long, Pago> ultimoPago = new HashMap<>();
        Collection<Long> ids = lista.stream().map(Reservacion::getId).toList();
        for (Pago p : pagoRepository.deReservaciones(ids)) {
            ultimoPago.put(p.getReservacion().getId(), p); // vienen ordenados por id: queda el más reciente
        }
        return lista.stream().map(r -> aRespuesta(r, ultimoPago.get(r.getId()))).toList();
    }

    public ReservacionResponse aRespuesta(Reservacion r) {
        return aRespuesta(r, r.getId() == null ? null : pagoRepository.findFirstByReservacion_IdOrderByIdDesc(r.getId()).orElse(null));
    }

    private ReservacionResponse aRespuesta(Reservacion r, Pago pago) {
        Habitacion ha = r.getHabitacion();
        String estadoPago;
        if (pago != null) {
            estadoPago = pago.getEstado().getEtiqueta();
        } else if (r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
            estadoPago = EstadoPago.PENDIENTE.getEtiqueta();
        } else {
            estadoPago = "En recepción";
        }
        String metodo = pago == null ? null : pago.descripcionTarjeta() != null
                ? pago.descripcionTarjeta() + " · " + pago.getProveedor() : pago.getProveedor();
        return new ReservacionResponse(r.getId(), r.getFolio(), ha.getId(), ha.getNumero(), ha.getPiso(),
                ha.getHotel().getId(), ha.getHotel().getNombre(), ha.getHotel().getCiudad(), ha.getTipo().getNombre(),
                ha.getCapacidadEfectiva(), r.getNombreHuesped(), r.getCorreoHuesped(), r.getTelefonoHuesped(),
                r.getHuespedes(), r.getFechaEntrada(), r.getFechaSalida(), r.getNoches(), r.getPrecioNoche(), r.getTotal(),
                r.getEstado(), r.getOrigen(), r.getNotas(), r.getFechaRegistro(), r.getSubtotalEfectivo(),
                r.getImpuestosEfectivos(), r.getCodigoConfirmacion(),
                r.getEstado() == EstadoReservacion.PENDIENTE_PAGO ? r.getRetencionExpira() : null,
                estadoPago, metodo, HabitacionService.urlImagen(ha));
    }
}

package com.hoteles.gestion.recepcion;

import com.hoteles.gestion.configuracion.ConfiguracionService;
import com.hoteles.gestion.dto.reservaciones.HabitacionLibreDTO;
import com.hoteles.gestion.dto.reservaciones.ReservacionRequest;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoHuesped;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.entity.OrigenRegistro;
import com.hoteles.gestion.entity.RegistroHuesped;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.TipoHabitacion;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.recepcion.RecepcionDtos.*;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.HotelRepository;
import com.hoteles.gestion.repository.RegistroHuespedRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.SegmentoClienteRepository;
import com.hoteles.gestion.repository.TipoHabitacionRepository;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.SesionActual;
import com.hoteles.gestion.security.UsuarioAutenticado;
import com.hoteles.gestion.service.MaquinaEstados;
import com.hoteles.gestion.service.ReservacionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Flujo de llegada y recepción.
 *
 * <pre>
 *  1. REGISTRO      El huésped (desde su cuenta) o la recepción captura la llegada → estado «Pendiente de pago».
 *                   Se genera el código LLG-XXXXX y EMPIEZA A CONTAR el tiempo de estancia (fecha_registro).
 *  2. VERIFICACIÓN  El recepcionista busca el código, ve los datos y las habitaciones DISPONIBLES Y LISTAS del hotel
 *                   (las que están en Limpieza se muestran aparte, no se pueden asignar).
 *  3. ASIGNACIÓN    Asigna una habitación: se crea la reservación (origen Recepción) retenida hasta el límite de pago y
 *                   la habitación pasa a «Reservada».
 *  4. PAGO          Cobra en mostrador (o el huésped paga en línea): registro «Pagado», reservación «Confirmada» con su
 *                   código HP-XXXXXXXX.
 *  5. CHECK-IN      Registro «Hospedado», reservación «Hospedada», habitación «Ocupada». Se mide la espera en recepción.
 *  6. CHECK-OUT     Registro «Finalizado», reservación «Finalizada», habitación «Limpieza» → «Disponible» al terminar.
 *  Sin pago dentro de app/config «recepcion.horas-expiracion-registro» el registro expira y la habitación se libera.
 * </pre>
 * Todas las transiciones se validan con {@link MaquinaEstados}; las reglas de fechas, capacidad y traslapes son las de
 * {@link ReservacionService} (no se duplican).
 */
@Service
@Transactional(readOnly = true)
public class RecepcionService {

    private static final Logger log = LoggerFactory.getLogger(RecepcionService.class);
    private static final String LETRAS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom AZAR = new SecureRandom();

    private final RegistroHuespedRepository registros;
    private final HabitacionRepository habitaciones;
    private final HotelRepository hoteles;
    private final TipoHabitacionRepository tipos;
    private final UsuarioRepository usuarios;
    private final ReservacionRepository reservacionRepository;
    private final SegmentoClienteRepository segmentos;
    private final ReservacionService reservaciones;
    private final ConfiguracionService configuracion;
    private final SesionActual sesion;
    private final Clock reloj;

    public RecepcionService(RegistroHuespedRepository registros, HabitacionRepository habitaciones, HotelRepository hoteles,
                            TipoHabitacionRepository tipos, UsuarioRepository usuarios, ReservacionRepository reservacionRepository,
                            SegmentoClienteRepository segmentos, ReservacionService reservaciones,
                            ConfiguracionService configuracion, SesionActual sesion, Clock reloj) {
        this.registros = registros;
        this.habitaciones = habitaciones;
        this.hoteles = hoteles;
        this.tipos = tipos;
        this.usuarios = usuarios;
        this.reservacionRepository = reservacionRepository;
        this.segmentos = segmentos;
        this.reservaciones = reservaciones;
        this.configuracion = configuracion;
        this.sesion = sesion;
        this.reloj = reloj;
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    // ================================================================== 1. registro de llegada

    @Transactional
    public RegistroResponse registrar(RegistroLlegadaRequest req) {
        UsuarioAutenticado u = sesion.usuario().orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión."));
        if (sesion.esPersonal() && !sesion.esOperativo()) {
            throw new AccessDeniedException("El registro de llegada lo hace el huésped o la recepción.");
        }
        Hotel hotel = hoteles.findById(req.idHotel())
                .orElseThrow(() -> new SolicitudInvalidaException("idHotel", "La sucursal seleccionada no existe."));
        if (!hotel.isActivo()) {
            throw new ReglaNegocioException("La sucursal «" + hotel.getNombre() + "» no está operando.");
        }
        String tipo = validarTipo(req.tipoSolicitado(), req.huespedes());

        RegistroHuesped g = new RegistroHuesped();
        if (sesion.esOperativo()) {
            // captura en recepción (huésped que llegó sin cuenta o que prefiere no usar su celular)
            if (vacio(req.nombreHuesped())) {
                throw new SolicitudInvalidaException("nombreHuesped", "El nombre del huésped es obligatorio.");
            }
            if (vacio(req.correoHuesped())) {
                throw new SolicitudInvalidaException("correoHuesped", "El correo del huésped es obligatorio (ahí recibe su comprobante).");
            }
            g.setOrigen(OrigenRegistro.RECEPCION);
            g.setNombreHuesped(req.nombreHuesped().trim());
            g.setCorreoHuesped(req.correoHuesped().trim().toLowerCase(Locale.ROOT));
            g.setTelefonoHuesped(vacio(req.telefonoHuesped()) ? null : req.telefonoHuesped().trim());
            g.setAtendidoPor(usuarios.getReferenceById(u.id()));
            usuarios.findByCorreoIgnoreCase(g.getCorreoHuesped()).filter(x -> x.getRol() == RolUsuario.HUESPED).ifPresent(g::setUsuario);
        } else {
            Usuario cuenta = usuarios.findById(u.id()).orElseThrow(() -> new AccessDeniedException("Su cuenta ya no existe."));
            g.setOrigen(OrigenRegistro.AUTORREGISTRO);
            g.setUsuario(cuenta);
            g.setNombreHuesped(cuenta.getNombreCompleto());
            g.setCorreoHuesped(cuenta.getCorreo());
            g.setTelefonoHuesped(!vacio(req.telefonoHuesped()) ? req.telefonoHuesped().trim() : cuenta.getTelefono());
        }
        registros.deCuenta(g.getUsuario() == null ? -1L : g.getUsuario().getId(), g.getCorreoHuesped()).stream()
                .filter(x -> EstadoHuesped.ACTIVOS.contains(x.getEstado()))
                .findFirst()
                .ifPresent(x -> {
                    throw new ReglaNegocioException("Ya existe un registro de llegada activo para " + g.getCorreoHuesped()
                            + " (código " + x.getCodigo() + ", " + x.getEstado().getEtiqueta().toLowerCase(Locale.ROOT) + ").");
                });

        LocalDateTime ahora = ahora();
        g.setCodigo(nuevoCodigo());
        g.setHotel(hotel);
        g.setHuespedes(req.huespedes());
        g.setNoches(req.noches());
        g.setTipoSolicitado(tipo);
        g.setEmpresa(vacio(req.empresa()) ? null : req.empresa().trim());
        g.setNotas(vacio(req.notas()) ? null : req.notas().trim());
        g.setEstado(EstadoHuesped.PENDIENTE_PAGO);       // regla: nace pendiente de pago
        g.setFechaRegistro(ahora);                        // regla: aquí empieza a contar el tiempo de estancia
        g.setLimitePago(ahora.plusHours(configuracion.entero(ConfiguracionService.EXPIRACION_REGISTRO)));
        return aRespuesta(registros.saveAndFlush(g));
    }

    /** Registros de la cuenta en sesión (huésped). */
    public List<RegistroResponse> misRegistros() {
        UsuarioAutenticado u = sesion.usuario().orElseThrow(() -> new AccessDeniedException("Debe iniciar sesión."));
        return registros.deCuenta(u.id(), u.correo()).stream().map(this::aRespuesta).toList();
    }

    public RegistroResponse obtener(Long id) {
        RegistroHuesped g = buscar(id);
        exigirVer(g);
        return aRespuesta(g);
    }

    public RegistroResponse obtenerPorCodigo(String codigo) {
        RegistroHuesped g = registros.buscarPorCodigo(codigo.trim())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe ningún registro de llegada con el código " + codigo.trim() + "."));
        exigirVer(g);
        return aRespuesta(g);
    }

    // ================================================================== 2. verificación en recepción

    /** Busca un código de llegada (LLG-…) o el folio / código de una reservación en línea (RES-… / HP-…). */
    public BusquedaCodigo buscarCodigo(String codigo) {
        String c = codigo == null ? "" : codigo.trim().toUpperCase(Locale.ROOT);
        if (c.isEmpty()) {
            throw new SolicitudInvalidaException("codigo", "Escriba el código que muestra el huésped.");
        }
        Optional<RegistroHuesped> g = registros.buscarPorCodigo(c);
        if (g.isPresent()) {
            return new BusquedaCodigo("REGISTRO", aRespuesta(g.get()), null);
        }
        Reservacion r = reservacionRepository.buscarPorFolio(c)
                .orElseThrow(() -> new RecursoNoEncontradoException("No hay ningún registro de llegada ni reservación con el código " + c + "."));
        Optional<RegistroHuesped> vinculado = registros.findByReservacion_Id(r.getId());
        return new BusquedaCodigo(vinculado.isPresent() ? "REGISTRO" : "RESERVACION",
                vinculado.map(this::aRespuesta).orElse(null), reservaciones.aRespuesta(r));
    }

    /** Habitaciones del hotel del registro que se pueden asignar ahora (listas) y las que aún están en limpieza. */
    public HabitacionesParaAsignar opcionesHabitacion(Long id) {
        RegistroHuesped g = buscar(id);
        if (g.getEstado() != EstadoHuesped.PENDIENTE_PAGO) {
            throw new ReglaNegocioException("El registro " + g.getCodigo() + " está «" + g.getEstado().getEtiqueta()
                    + "»: solo se asigna habitación mientras está Pendiente de pago.");
        }
        LocalDate entrada = hoy();
        LocalDate salida = salidaParaReservar(g);
        Map<Long, Habitacion> porId = habitaciones.listarTodasConRelaciones().stream()
                .collect(Collectors.toMap(Habitacion::getId, Function.identity()));
        List<OpcionHabitacion> listas = new ArrayList<>();
        List<OpcionHabitacion> enLimpieza = new ArrayList<>();
        for (HabitacionLibreDTO l : reservaciones.disponibilidad(g.getHotel().getId(), null, g.getHuespedes(), entrada, salida)) {
            Habitacion ha = porId.get(l.idHabitacion());
            if (ha == null) continue;
            boolean coincide = g.getTipoSolicitado() != null && g.getTipoSolicitado().equalsIgnoreCase(l.tipo());
            OpcionHabitacion o = new OpcionHabitacion(l.idHabitacion(), l.numero(), l.piso(), l.tipo(), l.capacidad(),
                    ha.getEstado(), l.precioNoche(), l.total(), coincide);
            if (ha.getEstado() == EstadoHabitacion.DISPONIBLE) listas.add(o);
            else if (ha.getEstado() == EstadoHabitacion.LIMPIEZA) enLimpieza.add(o);
        }
        Comparator<OpcionHabitacion> orden = Comparator.comparing((OpcionHabitacion o) -> !o.coincideTipo())
                .thenComparing(OpcionHabitacion::precioNoche).thenComparing(OpcionHabitacion::numero);
        listas.sort(orden);
        enLimpieza.sort(orden);
        return new HabitacionesParaAsignar(g.getHotel().getNombre(), g.getHuespedes(),
                (int) java.time.temporal.ChronoUnit.DAYS.between(entrada, salida), entrada, salida, listas, enLimpieza);
    }

    // ================================================================== 3. asignación

    @Transactional
    public RegistroResponse asignarHabitacion(Long id, Long idHabitacion) {
        exigirOperacion();
        RegistroHuesped g = buscar(id);
        if (g.getEstado() != EstadoHuesped.PENDIENTE_PAGO) {
            throw new ReglaNegocioException("Solo se asigna habitación a registros «Pendiente de pago» (el " + g.getCodigo()
                    + " está " + g.getEstado().getEtiqueta().toLowerCase(Locale.ROOT) + ").");
        }
        if (g.getReservacion() != null) {
            throw new ReglaNegocioException("El registro " + g.getCodigo() + " ya tiene la habitación " + g.getHabitacion().getNumero()
                    + " asignada. Libérela primero si desea cambiarla.");
        }
        if (!g.getLimitePago().isAfter(ahora())) {
            throw new ReglaNegocioException("El registro " + g.getCodigo() + " superó el tiempo límite sin pago y expiró.");
        }
        Habitacion ha = habitaciones.buscarConRelaciones(idHabitacion)
                .orElseThrow(() -> new SolicitudInvalidaException("idHabitacion", "La habitación seleccionada no existe."));
        if (!ha.getHotel().getId().equals(g.getHotel().getId())) {
            throw new SolicitudInvalidaException("idHabitacion", "La habitación " + ha.getNumero() + " es de otra sucursal ("
                    + ha.getHotel().getNombre() + ").");
        }
        if (ha.getEstado() != EstadoHabitacion.DISPONIBLE) {
            throw new ReglaNegocioException("La habitación " + ha.getNumero() + " no está lista (estado: " + ha.getEstado().getEtiqueta()
                    + "). Solo se asignan habitaciones Disponibles, limpias e inspeccionadas.");
        }
        ReservacionRequest req = new ReservacionRequest(ha.getId(), g.getNombreHuesped(), g.getCorreoHuesped(),
                g.getTelefonoHuesped(), g.getHuespedes(), hoy(), salidaParaReservar(g),
                "Registro de llegada " + g.getCodigo());
        // las reglas de capacidad, mantenimiento, hotel activo y traslapes las aplica ReservacionService
        Reservacion r = reservaciones.crearEnRecepcion(req, false, g.getLimitePago());
        r.setUsuario(g.getUsuario());
        ha.setEstado(EstadoHabitacion.RESERVADA);
        g.setHabitacion(ha);
        g.setReservacion(r);
        g.setFechaAsignacion(ahora());
        g.setAtendidoPor(usuarios.getReferenceById(sesion.usuario().orElseThrow().id()));
        return aRespuesta(registros.saveAndFlush(g));
    }

    /** Quita la habitación asignada (antes del pago) para elegir otra: la reservación expira y la habitación queda Disponible. */
    @Transactional
    public RegistroResponse liberarHabitacion(Long id) {
        exigirOperacion();
        RegistroHuesped g = buscar(id);
        if (g.getReservacion() == null) {
            throw new ReglaNegocioException("El registro " + g.getCodigo() + " no tiene habitación asignada.");
        }
        if (g.getEstado() != EstadoHuesped.PENDIENTE_PAGO) {
            throw new ReglaNegocioException("Después del pago no se cambia la habitación desde aquí: cancele el registro y "
                    + "haga uno nuevo (o cambie la reservación " + g.getReservacion().getFolio() + ").");
        }
        reservaciones.liberarRetencion(g.getReservacion().getId());
        g.setReservacion(null);
        g.setHabitacion(null);
        g.setFechaAsignacion(null);
        return aRespuesta(registros.saveAndFlush(g));
    }

    // ================================================================== 4. pago en mostrador

    @Transactional
    public RegistroResponse registrarPago(Long id, PagoMostradorRequest req) {
        exigirOperacion();
        RegistroHuesped g = buscar(id);
        MaquinaEstados.validar(g.getEstado(), EstadoHuesped.PAGADO, g.getCodigo());
        if (g.getReservacion() == null) {
            throw new ReglaNegocioException("Asigne primero una habitación al registro " + g.getCodigo()
                    + ": el monto a cobrar depende de la habitación.");
        }
        ReservacionResponse confirmada = reservaciones.confirmar(g.getReservacion().getId());
        g.setEstado(EstadoHuesped.PAGADO);
        g.setFechaPago(ahora());
        g.setMetodoPago(req.metodo());
        g.setReferenciaPago(vacio(req.referencia()) ? null : req.referencia().trim());
        g.setMontoPagado(confirmada.total());
        g.setAtendidoPor(usuarios.getReferenceById(sesion.usuario().orElseThrow().id()));
        return aRespuesta(registros.saveAndFlush(g));
    }

    /** Si el huésped pagó su reservación en línea (Stripe), el registro de llegada pasa a Pagado solo. */
    @EventListener
    @Transactional
    public void alPagarEnLinea(ReservacionService.ReservacionPagadaEnLinea evento) {
        registros.findByReservacion_Id(evento.idReservacion()).ifPresent(g -> {
            if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO) {
                g.setEstado(EstadoHuesped.PAGADO);
                g.setFechaPago(ahora());
                g.setMetodoPago("Tarjeta en línea");
                g.setMontoPagado(g.getReservacion().getTotal());
                registros.save(g);
            }
        });
    }

    // ================================================================== 5 y 6. check-in / check-out

    @Transactional
    public RegistroResponse checkIn(Long id) {
        exigirOperacion();
        RegistroHuesped g = buscar(id);
        if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO) {
            throw new ReglaNegocioException("El huésped " + g.getNombreHuesped() + " (" + g.getCodigo()
                    + ") tiene el pago pendiente: registre el pago antes del check-in.");
        }
        MaquinaEstados.validar(g.getEstado(), EstadoHuesped.HOSPEDADO, g.getCodigo());
        reservaciones.checkIn(g.getReservacion().getId());
        g.setEstado(EstadoHuesped.HOSPEDADO);
        g.setFechaCheckIn(ahora());
        g.setAtendidoPor(usuarios.getReferenceById(sesion.usuario().orElseThrow().id()));
        return aRespuesta(registros.saveAndFlush(g));
    }

    @Transactional
    public RegistroResponse checkOut(Long id) {
        exigirOperacion();
        RegistroHuesped g = buscar(id);
        MaquinaEstados.validar(g.getEstado(), EstadoHuesped.FINALIZADO, g.getCodigo());
        reservaciones.finalizar(g.getReservacion().getId());
        g.setEstado(EstadoHuesped.FINALIZADO);
        g.setFechaCheckOut(ahora());
        return aRespuesta(registros.saveAndFlush(g));
    }

    @Transactional
    public RegistroResponse cancelar(Long id, String motivo) {
        RegistroHuesped g = buscar(id);
        boolean propio = esPropio(g);
        if (!sesion.esOperativo() && !propio) {
            throw new AccessDeniedException("Este registro de llegada pertenece a otro huésped.");
        }
        if (!sesion.esOperativo() && g.getReservacion() != null) {
            throw new ReglaNegocioException("Su registro ya tiene habitación asignada: para cancelarlo acuda a recepción.");
        }
        MaquinaEstados.validar(g.getEstado(), EstadoHuesped.CANCELADO, g.getCodigo());
        if (g.getReservacion() != null) {
            reservaciones.cancelar(g.getReservacion().getId());
        }
        g.setEstado(EstadoHuesped.CANCELADO);
        g.setFechaCancelacion(ahora());
        if (!vacio(motivo)) {
            String nota = (g.getNotas() == null ? "" : g.getNotas() + " · ") + "Cancelado: " + motivo.trim();
            g.setNotas(nota.length() > 300 ? nota.substring(0, 300) : nota);
        }
        return aRespuesta(registros.saveAndFlush(g));
    }

    /** Cada minuto: los registros sin pago que superaron su límite expiran y su habitación asignada se libera. */
    @Scheduled(fixedDelayString = "${app.recepcion.revisar-ms:60000}", initialDelay = 45000)
    @Transactional
    public void expirarRegistros() {
        List<RegistroHuesped> vencidos = registros.vencidos(EstadoHuesped.PENDIENTE_PAGO, ahora());
        for (RegistroHuesped g : vencidos) {
            g.setEstado(EstadoHuesped.EXPIRADO);
            g.setFechaCancelacion(ahora());
            Reservacion r = g.getReservacion();
            if (r != null && r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
                r.setEstado(EstadoReservacion.EXPIRADA);
                r.setRetencionExpira(null);
            }
            Habitacion ha = g.getHabitacion();
            if (ha != null && ha.getEstado() == EstadoHabitacion.RESERVADA) {
                ha.setEstado(EstadoHabitacion.DISPONIBLE);
            }
        }
        if (!vencidos.isEmpty()) {
            log.info("Registros de llegada expirados por falta de pago: {}", vencidos.stream().map(RegistroHuesped::getCodigo).toList());
        }
    }

    // ================================================================== tablero de recepción y habitaciones

    public TableroRecepcion tablero(Long idHotel) {
        int tolerancia = configuracion.entero(ConfiguracionService.TOLERANCIA_PAGO);
        List<RegistroResponse> activos = registros.listarPorEstados(EstadoHuesped.ACTIVOS, idHotel).stream()
                .map(this::aRespuesta).toList();
        List<RegistroResponse> pendientes = activos.stream().filter(r -> r.estado() == EstadoHuesped.PENDIENTE_PAGO).toList();
        List<RegistroResponse> porIngresar = activos.stream().filter(r -> r.estado() == EstadoHuesped.PAGADO).toList();
        List<RegistroResponse> hospedados = activos.stream().filter(r -> r.estado() == EstadoHuesped.HOSPEDADO)
                .sorted(Comparator.comparing(RegistroResponse::salidaPrevista)).toList();

        LocalDateTime inicioHoy = hoy().atStartOfDay();
        List<RegistroHuesped> hoyConCheckIn = registros.conCheckInEntre(inicioHoy, inicioHoy.plusDays(1));
        List<RegistroHuesped> ultimos30 = registros.conCheckInEntre(inicioHoy.minusDays(30), inicioHoy.plusDays(1));

        List<Habitacion> cuartos = habitaciones.listarTodasConRelaciones().stream()
                .filter(h -> h.getHotel().isActivo())
                .filter(h -> idHotel == null || h.getHotel().getId().equals(idHotel)).toList();
        Map<String, Long> porEstado = new LinkedHashMap<>();
        for (EstadoHabitacion e : EstadoHabitacion.values()) {
            porEstado.put(e.getEtiqueta(), cuartos.stream().filter(h -> h.getEstado() == e).count());
        }
        Indicadores ind = new Indicadores(pendientes.size(),
                (int) pendientes.stream().filter(r -> r.semaforo() == Semaforo.ROJO).count(),
                porIngresar.size(), hospedados.size(), (int) hospedados.stream().filter(RegistroResponse::salidaVencida).count(),
                hoyConCheckIn.size(), esperaPromedio(hoyConCheckIn), esperaPromedio(ultimos30), tolerancia,
                configuracion.entero(ConfiguracionService.EXPIRACION_REGISTRO));
        return new TableroRecepcion(ahora(), ind, pendientes, porIngresar, hospedados, porEstado);
    }

    /** Todas las habitaciones con su estado y quién las ocupa / tiene asignadas (registro de llegada o reservación en línea). */
    public List<HabitacionTablero> habitaciones(Long idHotel) {
        Map<Long, RegistroHuesped> porHabitacion = new LinkedHashMap<>();
        for (RegistroHuesped g : registros.listarPorEstados(EstadoHuesped.ACTIVOS, idHotel)) {
            if (g.getHabitacion() != null) porHabitacion.put(g.getHabitacion().getId(), g);
        }
        Map<Long, Reservacion> hospedadas = new LinkedHashMap<>();
        for (Reservacion r : reservacionRepository.listarConRelaciones()) {
            if (r.getEstado() == EstadoReservacion.HOSPEDADA) hospedadas.putIfAbsent(r.getHabitacion().getId(), r);
        }
        LocalDate hoy = hoy();
        return habitaciones.listarTodasConRelaciones().stream()
                .filter(h -> h.getHotel().isActivo())
                .filter(h -> idHotel == null || h.getHotel().getId().equals(idHotel))
                .sorted(Comparator.comparing((Habitacion h) -> h.getHotel().getNombre()).thenComparing(Habitacion::getPiso)
                        .thenComparing(Habitacion::getNumero))
                .map(h -> {
                    RegistroHuesped g = porHabitacion.get(h.getId());
                    Reservacion r = g != null ? g.getReservacion() : hospedadas.get(h.getId());
                    String huesped = g != null ? g.getNombreHuesped() : r != null ? r.getNombreHuesped() : null;
                    LocalDate salida = r != null ? r.getFechaSalida() : g != null ? g.getSalidaPrevista() : null;
                    boolean vencida = h.getEstado() == EstadoHabitacion.OCUPADA && salida != null && !salida.isAfter(hoy)
                            && LocalDateTime.now(reloj).getHour() >= 12;
                    return new HabitacionTablero(h.getId(), h.getHotel().getId(), h.getHotel().getNombre(), h.getNumero(),
                            h.getPiso(), h.getTipo().getNombre(), h.getCapacidadEfectiva(), h.getEstado(), huesped,
                            g != null ? g.getCodigo() : null, r != null ? r.getFolio() : null, salida, vencida,
                            List.copyOf(MaquinaEstados.manualesDesde(h.getEstado())));
                })
                .toList();
    }

    /** Cambio manual: Limpieza → Disponible (lista), Disponible ↔ Mantenimiento, etc. Validado con la máquina de estados. */
    @Transactional
    public HabitacionTablero cambiarEstadoHabitacion(Long idHabitacion, EstadoHabitacion nuevo) {
        exigirOperacion();
        Habitacion h = habitaciones.bloquear(idHabitacion)
                .orElseThrow(() -> new RecursoNoEncontradoException("La habitación con id " + idHabitacion + " no existe."));
        MaquinaEstados.validarManual(h.getEstado(), nuevo, h.getNumero());
        h.setEstado(nuevo);
        habitaciones.saveAndFlush(h);
        return habitaciones(h.getHotel().getId()).stream().filter(x -> x.id().equals(idHabitacion)).findFirst().orElseThrow();
    }

    // ================================================================== apoyo

    private static Double esperaPromedio(List<RegistroHuesped> lista) {
        if (lista.isEmpty()) return null;
        double prom = lista.stream().mapToLong(g -> Duration.between(g.getFechaRegistro(), g.getFechaCheckIn()).toMinutes())
                .average().orElse(0);
        return Math.round(prom * 10) / 10.0;
    }

    /** Salida: día del registro + noches (el tiempo cuenta desde el registro); al menos una noche desde hoy. */
    private LocalDate salidaParaReservar(RegistroHuesped g) {
        LocalDate prevista = g.getSalidaPrevista();
        LocalDate minima = hoy().plusDays(1);
        return prevista.isBefore(minima) ? minima : prevista;
    }

    private String validarTipo(String nombre, int huespedes) {
        if (vacio(nombre)) return null;
        TipoHabitacion t = tipos.findAll().stream().filter(x -> x.getNombre().equalsIgnoreCase(nombre.trim())).findFirst()
                .orElseThrow(() -> new SolicitudInvalidaException("tipoSolicitado", "El tipo de habitación «" + nombre.trim() + "» no existe."));
        if (t.getCapacidad() < huespedes) {
            throw new SolicitudInvalidaException("tipoSolicitado", "El tipo " + t.getNombre() + " admite máximo " + t.getCapacidad()
                    + " persona(s); elija otro o deje que recepción asigne la habitación.");
        }
        return t.getNombre();
    }

    private boolean esPropio(RegistroHuesped g) {
        return sesion.usuario().map(u -> (g.getUsuario() != null && u.id().equals(g.getUsuario().getId()))
                || g.getCorreoHuesped().equalsIgnoreCase(u.correo())).orElse(false);
    }

    private void exigirVer(RegistroHuesped g) {
        if (!sesion.esPersonal() && !esPropio(g)) {
            throw new AccessDeniedException("Este registro de llegada pertenece a otro huésped.");
        }
    }

    private void exigirOperacion() {
        if (!sesion.esOperativo()) {
            throw new AccessDeniedException("Solo recepción o el administrador pueden realizar esta acción.");
        }
    }

    private RegistroHuesped buscar(Long id) {
        return registros.buscarConRelaciones(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El registro de llegada con id " + id + " no existe."));
    }

    private String nuevoCodigo() {
        String c;
        do {
            StringBuilder sb = new StringBuilder("LLG-");
            for (int i = 0; i < 5; i++) sb.append(LETRAS.charAt(AZAR.nextInt(LETRAS.length())));
            c = sb.toString();
        } while (registros.existsByCodigo(c));
        return c;
    }

    private static boolean vacio(String s) {
        return s == null || s.isBlank();
    }

    /** Arma la respuesta con el control de tiempos (semáforo) y las acciones que la máquina de estados permite. */
    RegistroResponse aRespuesta(RegistroHuesped g) {
        LocalDateTime ahora = ahora();
        int tolerancia = configuracion.entero(ConfiguracionService.TOLERANCIA_PAGO);
        LocalDateTime fin = g.getFechaCheckOut() != null ? g.getFechaCheckOut()
                : g.getFechaCancelacion() != null ? g.getFechaCancelacion() : ahora;
        long desdeRegistro = Math.max(0, Duration.between(g.getFechaRegistro(), fin).toMinutes());
        Long espera = g.getFechaCheckIn() != null ? Duration.between(g.getFechaRegistro(), g.getFechaCheckIn()).toMinutes() : null;

        Semaforo semaforo = Semaforo.NINGUNO;
        String alerta = null;
        if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO || g.getEstado() == EstadoHuesped.PAGADO) {
            semaforo = desdeRegistro >= tolerancia ? Semaforo.ROJO : desdeRegistro >= tolerancia / 2 ? Semaforo.AMARILLO : Semaforo.VERDE;
            if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO && semaforo == Semaforo.ROJO) {
                alerta = "Pago pendiente desde hace " + desdeRegistro + " min (tolerancia " + tolerancia + " min). Expira a las "
                        + g.getLimitePago().toLocalTime().withSecond(0).withNano(0) + ".";
            } else if (g.getEstado() == EstadoHuesped.PAGADO && semaforo == Semaforo.ROJO) {
                alerta = "Pagado y esperando check-in desde hace " + desdeRegistro + " min.";
            }
        }
        Reservacion r = g.getReservacion();
        LocalDate salida = r != null ? r.getFechaSalida() : g.getSalidaPrevista();
        boolean salidaVencida = g.getEstado() == EstadoHuesped.HOSPEDADO && salida != null
                && (salida.isBefore(ahora.toLocalDate()) || (salida.isEqual(ahora.toLocalDate()) && ahora.getHour() >= 12));
        if (salidaVencida) {
            alerta = "La salida era el " + salida + ": registre el check-out o extienda la estancia.";
        }

        List<String> acciones = new ArrayList<>();
        if (sesion.esOperativo()) {
            if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO && r == null) acciones.add("asignar");
            if (g.getEstado() == EstadoHuesped.PENDIENTE_PAGO && r != null) {
                acciones.add("pagar");
                acciones.add("liberar");
            }
            if (g.getEstado() == EstadoHuesped.PAGADO) acciones.add("checkIn");
            if (g.getEstado() == EstadoHuesped.HOSPEDADO) acciones.add("checkOut");
            if (MaquinaEstados.puede(g.getEstado(), EstadoHuesped.CANCELADO)) acciones.add("cancelar");
        } else if (esPropio(g) && g.getEstado() == EstadoHuesped.PENDIENTE_PAGO && r == null) {
            acciones.add("cancelar");
        }
        if (esPropio(g) && !sesion.esPersonal() && g.getEstado() == EstadoHuesped.PENDIENTE_PAGO && r != null
                && r.getEstado() == EstadoReservacion.PENDIENTE_PAGO) {
            acciones.add("pagarEnLinea");
        }

        String segmento = sesion.esPersonal()
                ? segmentos.findByCorreoIgnoreCase(g.getCorreoHuesped()).map(s -> s.getSegmento()).orElse(null) : null;
        Habitacion ha = g.getHabitacion();
        return new RegistroResponse(g.getId(), g.getCodigo(), g.getEstado(), g.getOrigen().getEtiqueta(), g.getNombreHuesped(),
                g.getCorreoHuesped(), g.getTelefonoHuesped(), g.getEmpresa(), g.getHuespedes(), g.getNoches(),
                g.getHotel() != null ? g.getHotel().getId() : null, g.getHotel() != null ? g.getHotel().getNombre() : null,
                g.getTipoSolicitado(), g.getNotas(), g.getFechaRegistro(), g.getLimitePago(), salida,
                ha != null ? ha.getId() : null, ha != null ? ha.getNumero() : null, ha != null ? ha.getPiso() : null,
                ha != null ? ha.getTipo().getNombre() : null, r != null ? r.getId() : null, r != null ? r.getFolio() : null,
                r != null ? r.getCodigoConfirmacion() : null, r != null ? r.getTotal() : null, g.getMetodoPago(), g.getMontoPagado(),
                g.getFechaAsignacion(), g.getFechaPago(), g.getFechaCheckIn(), g.getFechaCheckOut(), g.getFechaCancelacion(),
                g.getAtendidoPor() != null ? g.getAtendidoPor().getNombreCompleto() : null,
                desdeRegistro, espera, semaforo, alerta, salidaVencida, segmento, acciones);
    }
}

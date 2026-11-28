package com.hoteles.gestion.admin;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.entity.Pago;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.HotelRepository;
import com.hoteles.gestion.repository.PagoRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.service.ReservacionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Dashboard y Reportes e Indicadores del administrador (la ruta /api/admin/** exige rol ADMIN en SecurityConfig).
 * <ul>
 *   <li><b>Ocupación</b> = noches vendidas / noches disponibles × 100 (habitaciones fuera de mantenimiento × días).</li>
 *   <li><b>ADR</b> (tarifa promedio diaria) = ingreso por habitaciones / noches vendidas.</li>
 *   <li><b>RevPAR</b> (ingreso por habitación disponible) = ingreso por habitaciones / noches disponibles = ADR × ocupación.</li>
 *   <li><b>Tasa de cancelación</b> = canceladas / (vendidas + canceladas) de las reservaciones registradas en el periodo.</li>
 * </ul>
 * El ingreso por habitaciones se reconoce por noche hospedada dentro del periodo y SIN impuestos (estándar de la industria).
 */
@Service
@Transactional(readOnly = true)
public class AdminService {

    private static final BigDecimal CIEN = BigDecimal.valueOf(100);
    private static final int MAX_DIAS = 366;

    private final ReservacionRepository reservaciones;
    private final HabitacionRepository habitaciones;
    private final HotelRepository hoteles;
    private final PagoRepository pagos;
    private final ReservacionService reservacionService;
    private final Clock reloj;

    public AdminService(ReservacionRepository reservaciones, HabitacionRepository habitaciones, HotelRepository hoteles,
                        PagoRepository pagos, ReservacionService reservacionService, Clock reloj) {
        this.reservaciones = reservaciones;
        this.habitaciones = habitaciones;
        this.hoteles = hoteles;
        this.pagos = pagos;
        this.reservacionService = reservacionService;
        this.reloj = reloj;
    }

    private LocalDate hoy() {
        return LocalDate.now(reloj);
    }

    // ------------------------------------------------------------------ dashboard

    /** Periodo por defecto: del día 1 del mes actual a hoy. */
    public AdminDtos.Dashboard dashboard(Long idHotel, LocalDate desde, LocalDate hasta) {
        LocalDate hoy = hoy();
        LocalDate d = desde != null ? desde : hoy.withDayOfMonth(1);
        LocalDate h = hasta != null ? hasta : hoy;
        validarPeriodo(d, h);

        List<Reservacion> todas = reservaciones.listarConRelaciones().stream()
                .filter(r -> idHotel == null || r.getHabitacion().getHotel().getId().equals(idHotel)).toList();
        List<Habitacion> cuartos = habitaciones.listarTodasConRelaciones().stream()
                .filter(ha -> ha.getHotel().isActivo())
                .filter(ha -> idHotel == null || ha.getHotel().getId().equals(idHotel)).toList();
        LocalDateTime ahora = LocalDateTime.now(reloj);

        List<Reservacion> llegadas = todas.stream().filter(r -> r.getFechaEntrada().equals(hoy))
                .filter(r -> r.getEstado() == EstadoReservacion.CONFIRMADA || r.getEstado() == EstadoReservacion.HOSPEDADA
                        || r.getEstado() == EstadoReservacion.FINALIZADA).toList();
        List<Reservacion> salidas = todas.stream().filter(r -> r.getFechaSalida().equals(hoy))
                .filter(r -> r.getEstado() == EstadoReservacion.HOSPEDADA || r.getEstado() == EstadoReservacion.FINALIZADA
                        || (r.getEstado() == EstadoReservacion.CONFIRMADA && r.getFechaEntrada().isBefore(hoy))).toList();
        List<Reservacion> nuevasHoy = todas.stream().filter(r -> r.getFechaRegistro().toLocalDate().equals(hoy))
                .filter(r -> r.getEstado() != EstadoReservacion.EXPIRADA).toList();

        // ocupación de esta noche por sucursal
        List<AdminDtos.OcupacionSucursal> ocupacion = new ArrayList<>();
        int totalVendibles = 0;
        int totalOcupadas = 0;
        for (Hotel hotel : hotelesActivos(idHotel)) {
            List<Habitacion> delHotel = cuartos.stream().filter(ha -> ha.getHotel().getId().equals(hotel.getId())).toList();
            int mantenimiento = (int) delHotel.stream().filter(ha -> ha.getEstado() == EstadoHabitacion.MANTENIMIENTO).count();
            int vendibles = delHotel.size() - mantenimiento;
            int ocupadas = (int) todas.stream()
                    .filter(r -> r.getHabitacion().getHotel().getId().equals(hotel.getId()))
                    .filter(r -> EstadoReservacion.BLOQUEAN_FECHAS.contains(r.getEstado()))
                    .filter(r -> ocupaNoche(r, hoy)).map(r -> r.getHabitacion().getId()).distinct().count();
            ocupacion.add(new AdminDtos.OcupacionSucursal(hotel.getId(), hotel.getNombre(), hotel.getCiudad(), delHotel.size(),
                    mantenimiento, ocupadas, Math.max(0, vendibles - ocupadas), porcentaje(ocupadas, vendibles)));
            totalVendibles += vendibles;
            totalOcupadas += ocupadas;
        }

        // ingresos y estados del periodo
        BigDecimal ingresos = BigDecimal.ZERO;
        BigDecimal conImpuestos = BigDecimal.ZERO;
        for (Reservacion r : todas) {
            if (!EstadoReservacion.VENDIDAS.contains(r.getEstado())) continue;
            long noches = nochesEn(r, d, h);
            if (noches == 0) continue;
            BigDecimal proporcion = BigDecimal.valueOf(noches).divide(BigDecimal.valueOf(r.getNoches()), 10, RoundingMode.HALF_UP);
            ingresos = ingresos.add(r.getSubtotalEfectivo().multiply(proporcion));
            conImpuestos = conImpuestos.add(r.getTotal().multiply(proporcion));
        }
        List<Reservacion> registradas = todas.stream().filter(r -> enRango(r.getFechaRegistro().toLocalDate(), d, h)).toList();
        Map<String, Long> porEstado = new LinkedHashMap<>();
        for (EstadoReservacion e : EstadoReservacion.values()) {
            porEstado.put(e.getEtiqueta(), registradas.stream().filter(r -> r.getEstado() == e).count());
        }
        BigDecimal cobrado = pagos.delPeriodo(d.atStartOfDay(), h.plusDays(1).atStartOfDay()).stream()
                .filter(p -> idHotel == null || p.getReservacion().getHabitacion().getHotel().getId().equals(idHotel))
                .filter(p -> p.getEstado() == EstadoPago.APROBADO)
                .map(Pago::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);

        int retenciones = (int) todas.stream().filter(r -> r.getEstado() == EstadoReservacion.PENDIENTE_PAGO
                && r.getRetencionExpira() != null && r.getRetencionExpira().isAfter(ahora)).count();
        int hospedados = (int) todas.stream().filter(r -> r.getEstado() == EstadoReservacion.HOSPEDADA).count();

        return new AdminDtos.Dashboard(hoy, idHotel, d, h, nuevasHoy.size(), llegadas.size(),
                (int) llegadas.stream().filter(r -> r.getEstado() == EstadoReservacion.CONFIRMADA).count(),
                salidas.size(),
                (int) salidas.stream().filter(r -> r.getEstado() != EstadoReservacion.FINALIZADA).count(),
                hospedados, retenciones, porcentaje(totalOcupadas, totalVendibles), ocupacion, dinero(ingresos),
                dinero(conImpuestos), dinero(cobrado), registradas.size(), porEstado, serie(todas, cuartos, d, h),
                respuestas(llegadas), respuestas(salidas), respuestas(nuevasHoy));
    }

    // ------------------------------------------------------------------ reportes e indicadores

    /** Periodo por defecto: últimos 30 días (incluye hoy). */
    public AdminDtos.Reporte reporte(Long idHotel, LocalDate desde, LocalDate hasta) {
        LocalDate h = hasta != null ? hasta : hoy();
        LocalDate d = desde != null ? desde : h.minusDays(29);
        validarPeriodo(d, h);
        int dias = (int) ChronoUnit.DAYS.between(d, h) + 1;

        List<Reservacion> todas = reservaciones.listarConRelaciones();
        List<Habitacion> cuartos = habitaciones.listarTodasConRelaciones().stream().filter(ha -> ha.getHotel().isActivo()).toList();

        List<AdminDtos.Indicadores> porSucursal = new ArrayList<>();
        for (Hotel hotel : hotelesActivos(idHotel)) {
            porSucursal.add(indicadores(hotel.getId(), hotel.getNombre(),
                    todas.stream().filter(r -> r.getHabitacion().getHotel().getId().equals(hotel.getId())).toList(),
                    cuartos.stream().filter(ha -> ha.getHotel().getId().equals(hotel.getId())).toList(), d, h, dias));
        }
        List<Reservacion> filtradas = todas.stream()
                .filter(r -> idHotel == null || r.getHabitacion().getHotel().getId().equals(idHotel)).toList();
        List<Habitacion> cuartosFiltrados = cuartos.stream()
                .filter(ha -> idHotel == null || ha.getHotel().getId().equals(idHotel)).toList();
        AdminDtos.Indicadores total = indicadores(idHotel, idHotel == null ? "Todas las sucursales" :
                porSucursal.isEmpty() ? "Sucursal" : porSucursal.get(0).hotel(), filtradas, cuartosFiltrados, d, h, dias);

        List<Pago> delPeriodo = pagos.delPeriodo(d.atStartOfDay(), h.plusDays(1).atStartOfDay()).stream()
                .filter(p -> idHotel == null || p.getReservacion().getHabitacion().getHotel().getId().equals(idHotel)).toList();
        AdminDtos.ResumenCobros cobros = new AdminDtos.ResumenCobros(
                cuenta(delPeriodo, EstadoPago.APROBADO), suma(delPeriodo, EstadoPago.APROBADO),
                cuenta(delPeriodo, EstadoPago.RECHAZADO), suma(delPeriodo, EstadoPago.RECHAZADO),
                cuenta(delPeriodo, EstadoPago.REEMBOLSADO), suma(delPeriodo, EstadoPago.REEMBOLSADO),
                cuenta(delPeriodo, EstadoPago.PENDIENTE),
                delPeriodo.stream().anyMatch(p -> "Stripe".equals(p.getProveedor())) ? "Stripe (modo de prueba)" : "Simulación de Stripe");

        return new AdminDtos.Reporte(d, h, dias, idHotel, total, porSucursal, cobros, serie(filtradas, cuartosFiltrados, d, h));
    }

    private AdminDtos.Indicadores indicadores(Long idHotel, String nombre, List<Reservacion> lista, List<Habitacion> cuartos,
                                              LocalDate d, LocalDate h, int dias) {
        int vendibles = (int) cuartos.stream().filter(ha -> ha.getEstado() != EstadoHabitacion.MANTENIMIENTO).count();
        long disponibles = (long) vendibles * dias;
        long vendidas = 0;
        BigDecimal ingreso = BigDecimal.ZERO;
        BigDecimal conImpuestos = BigDecimal.ZERO;
        for (Reservacion r : lista) {
            if (!EstadoReservacion.VENDIDAS.contains(r.getEstado())) continue;
            long n = nochesEn(r, d, h);
            if (n == 0) continue;
            vendidas += n;
            BigDecimal proporcion = BigDecimal.valueOf(n).divide(BigDecimal.valueOf(r.getNoches()), 10, RoundingMode.HALF_UP);
            ingreso = ingreso.add(r.getSubtotalEfectivo().multiply(proporcion));
            conImpuestos = conImpuestos.add(r.getTotal().multiply(proporcion));
        }
        List<Reservacion> registradas = lista.stream().filter(r -> enRango(r.getFechaRegistro().toLocalDate(), d, h))
                .filter(r -> EstadoReservacion.VENDIDAS.contains(r.getEstado()) || r.getEstado() == EstadoReservacion.CANCELADA).toList();
        int canceladas = (int) registradas.stream().filter(r -> r.getEstado() == EstadoReservacion.CANCELADA).count();
        BigDecimal adr = vendidas == 0 ? BigDecimal.ZERO : ingreso.divide(BigDecimal.valueOf(vendidas), 2, RoundingMode.HALF_UP);
        BigDecimal revpar = disponibles == 0 ? BigDecimal.ZERO : ingreso.divide(BigDecimal.valueOf(disponibles), 2, RoundingMode.HALF_UP);
        return new AdminDtos.Indicadores(idHotel, nombre, cuartos.size(), disponibles, vendidas, porcentaje(vendidas, disponibles),
                dinero(ingreso), adr, revpar, dinero(conImpuestos), registradas.size(), canceladas,
                porcentaje(canceladas, registradas.size()));
    }

    /** Ingresos (sin impuestos) y ocupación de cada día del periodo. */
    private List<AdminDtos.PuntoDia> serie(List<Reservacion> lista, List<Habitacion> cuartos, LocalDate d, LocalDate h) {
        int vendibles = (int) cuartos.stream().filter(ha -> ha.getEstado() != EstadoHabitacion.MANTENIMIENTO).count();
        List<AdminDtos.PuntoDia> serie = new ArrayList<>();
        for (LocalDate dia = d; !dia.isAfter(h); dia = dia.plusDays(1)) {
            final LocalDate noche = dia;
            List<Reservacion> esaNoche = lista.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.getEstado()))
                    .filter(r -> ocupaNoche(r, noche)).toList();
            BigDecimal ingreso = esaNoche.stream()
                    .map(r -> r.getSubtotalEfectivo().divide(BigDecimal.valueOf(r.getNoches()), 10, RoundingMode.HALF_UP))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            long ocupadas = esaNoche.stream().map(r -> r.getHabitacion().getId()).distinct().count();
            serie.add(new AdminDtos.PuntoDia(noche, dinero(ingreso), porcentaje(ocupadas, vendibles)));
        }
        return serie;
    }

    // ------------------------------------------------------------------ apoyo

    private List<Hotel> hotelesActivos(Long idHotel) {
        return hoteles.findAll().stream().filter(Hotel::isActivo)
                .filter(x -> idHotel == null || x.getId().equals(idHotel))
                .sorted(Comparator.comparing(Hotel::getNombre)).toList();
    }

    /** ¿La reservación ocupa la noche que empieza en {@code dia}? (la salida es exclusiva) */
    private static boolean ocupaNoche(Reservacion r, LocalDate dia) {
        return !r.getFechaEntrada().isAfter(dia) && r.getFechaSalida().isAfter(dia);
    }

    /** Noches de la reservación que caen dentro de [d, h] (ambos incluidos). */
    private static long nochesEn(Reservacion r, LocalDate d, LocalDate h) {
        LocalDate inicio = r.getFechaEntrada().isAfter(d) ? r.getFechaEntrada() : d;
        LocalDate finExclusivo = r.getFechaSalida().isBefore(h.plusDays(1)) ? r.getFechaSalida() : h.plusDays(1);
        return Math.max(0, ChronoUnit.DAYS.between(inicio, finExclusivo));
    }

    private static boolean enRango(LocalDate f, LocalDate d, LocalDate h) {
        return !f.isBefore(d) && !f.isAfter(h);
    }

    private static BigDecimal porcentaje(long parte, long total) {
        return total == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(parte).multiply(CIEN).divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP);
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static int cuenta(List<Pago> lista, EstadoPago e) {
        return (int) lista.stream().filter(p -> p.getEstado() == e).count();
    }

    private static BigDecimal suma(List<Pago> lista, EstadoPago e) {
        return lista.stream().filter(p -> p.getEstado() == e).map(Pago::getMonto).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private void validarPeriodo(LocalDate d, LocalDate h) {
        if (h.isBefore(d)) {
            throw new SolicitudInvalidaException("hasta", "La fecha final debe ser igual o posterior a la inicial.");
        }
        if (ChronoUnit.DAYS.between(d, h) + 1 > MAX_DIAS) {
            throw new SolicitudInvalidaException("desde", "El periodo máximo es de " + MAX_DIAS + " días.");
        }
    }

    private List<ReservacionResponse> respuestas(List<Reservacion> lista) {
        return lista.stream().map(Reservacion::getId).map(reservacionService::obtener).toList();
    }
}

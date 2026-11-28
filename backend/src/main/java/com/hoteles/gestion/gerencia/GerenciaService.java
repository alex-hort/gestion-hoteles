package com.hoteles.gestion.gerencia;

import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.RegistroHuesped;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.RegistroHuespedRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * Analítica histórica para la toma de decisiones del Gerente (todo el historial, 2020 → hoy):
 * evolución anual (reservaciones, noches, ingreso, ADR, ocupación, cancelación y crecimiento), estacionalidad por mes,
 * mezcla por canal, tipo de habitación, sucursal y día de llegada, y tiempo de espera en recepción por año.
 * Las noches y el ingreso se reconocen por NOCHE hospedada (sin impuestos), igual que en los reportes del administrador.
 */
@Service
@Transactional(readOnly = true)
public class GerenciaService {

    private static final Locale MX = Locale.forLanguageTag("es-MX");

    public record Totales(int reservaciones, long nochesVendidas, BigDecimal ingreso, BigDecimal adr, double tasaCancelacion,
                          int clientesUnicos, int habitaciones) {
    }

    public record FilaAnio(int anio, int reservaciones, long nochesVendidas, BigDecimal ingreso, BigDecimal adr,
                           double ocupacion, int canceladas, double tasaCancelacion, Double crecimientoIngreso) {
    }

    public record FilaMes(int mes, String nombre, double nochesPromedio, BigDecimal ingresoPromedio, double ocupacionPromedio) {
    }

    public record FilaCategoria(String nombre, int reservaciones, double porcentaje, BigDecimal ingreso) {
    }

    public record FilaEspera(int anio, int llegadas, double esperaPromedioMin) {
    }

    public record Analitica(LocalDate desde, LocalDate hasta, Long idHotel, Totales totales, List<FilaAnio> porAnio,
                            List<FilaMes> estacionalidad, List<FilaCategoria> porCanal, List<FilaCategoria> porTipo,
                            List<FilaCategoria> porSucursal, List<FilaCategoria> porDiaLlegada,
                            List<FilaEspera> esperaRecepcion) {
    }

    private final ReservacionRepository reservaciones;
    private final HabitacionRepository habitaciones;
    private final RegistroHuespedRepository registros;
    private final Clock reloj;

    public GerenciaService(ReservacionRepository reservaciones, HabitacionRepository habitaciones,
                           RegistroHuespedRepository registros, Clock reloj) {
        this.reservaciones = reservaciones;
        this.habitaciones = habitaciones;
        this.registros = registros;
        this.reloj = reloj;
    }

    public Analitica analitica(Long idHotel) {
        LocalDate hoy = LocalDate.now(reloj);
        List<Reservacion> todas = reservaciones.listarConRelaciones().stream()
                .filter(r -> idHotel == null || r.getHabitacion().getHotel().getId().equals(idHotel)).toList();
        List<Reservacion> vendidas = todas.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.getEstado())).toList();
        List<Reservacion> canceladas = todas.stream().filter(r -> r.getEstado() == EstadoReservacion.CANCELADA).toList();
        int cuartos = (int) habitaciones.listarTodasConRelaciones().stream()
                .filter(h -> h.getHotel().isActivo())
                .filter(h -> idHotel == null || h.getHotel().getId().equals(idHotel)).count();

        LocalDate desde = todas.stream().map(Reservacion::getFechaEntrada).min(LocalDate::compareTo).orElse(hoy);
        LocalDate hasta = hoy;

        // ---- noches e ingreso reconocidos por noche (solo noches ya transcurridas)
        Map<Integer, long[]> nochesAnio = new TreeMap<>();            // año → {noches}
        Map<Integer, BigDecimal> ingresoAnio = new TreeMap<>();
        Map<String, long[]> nochesMesAnio = new TreeMap<>();          // "aaaa-mm" → noches
        Map<String, BigDecimal> ingresoMesAnio = new TreeMap<>();
        Map<LocalDate, BigDecimal> ingresoDia = new TreeMap<>();
        for (Reservacion r : vendidas) {
            BigDecimal porNoche = r.getSubtotalEfectivo().divide(BigDecimal.valueOf(Math.max(1, r.getNoches())), 6, RoundingMode.HALF_UP);
            for (LocalDate d = r.getFechaEntrada(); d.isBefore(r.getFechaSalida()) && d.isBefore(hoy); d = d.plusDays(1)) {
                nochesAnio.computeIfAbsent(d.getYear(), x -> new long[1])[0]++;
                ingresoAnio.merge(d.getYear(), porNoche, BigDecimal::add);
                String clave = d.getYear() + "-" + String.format("%02d", d.getMonthValue());
                nochesMesAnio.computeIfAbsent(clave, x -> new long[1])[0]++;
                ingresoMesAnio.merge(clave, porNoche, BigDecimal::add);
                ingresoDia.merge(d, porNoche, BigDecimal::add);
            }
        }

        // ---- por año
        List<FilaAnio> porAnio = new ArrayList<>();
        BigDecimal ingresoAnterior = null;
        for (int anio = desde.getYear(); anio <= hoy.getYear(); anio++) {
            final int a = anio;
            int res = (int) todas.stream().filter(r -> r.getFechaEntrada().getYear() == a && r.getFechaEntrada().isBefore(hoy)).count();
            int canc = (int) canceladas.stream().filter(r -> r.getFechaEntrada().getYear() == a).count();
            int vend = (int) vendidas.stream().filter(r -> r.getFechaEntrada().getYear() == a && r.getFechaEntrada().isBefore(hoy)).count();
            long noches = nochesAnio.containsKey(anio) ? nochesAnio.get(anio)[0] : 0;
            BigDecimal ingreso = dinero(ingresoAnio.getOrDefault(anio, BigDecimal.ZERO));
            LocalDate ini = LocalDate.of(anio, 1, 1);
            LocalDate fin = anio == hoy.getYear() ? hoy : LocalDate.of(anio + 1, 1, 1);
            long dias = Math.max(1, Duration.between(ini.atStartOfDay(), fin.atStartOfDay()).toDays());
            double ocupacion = cuartos == 0 ? 0 : redondear(100.0 * noches / (cuartos * dias), 1);
            Double crecimiento = null;
            // el año en curso se compara contra el MISMO periodo del año anterior (acumulado al día de hoy)
            BigDecimal base = ingresoAnterior;
            if (anio == hoy.getYear() && ingresoAnterior != null) {
                LocalDate desdeAnt = LocalDate.of(anio - 1, 1, 1);
                LocalDate hastaAnt = hoy.minusYears(1);
                base = ingresoDia.entrySet().stream().filter(e -> !e.getKey().isBefore(desdeAnt) && e.getKey().isBefore(hastaAnt))
                        .map(Map.Entry::getValue).reduce(BigDecimal.ZERO, BigDecimal::add);
            }
            if (base != null && base.signum() > 0) {
                crecimiento = redondear(ingreso.subtract(base).multiply(BigDecimal.valueOf(100))
                        .divide(base, 4, RoundingMode.HALF_UP).doubleValue(), 1);
            }
            porAnio.add(new FilaAnio(anio, res, noches, ingreso, noches == 0 ? BigDecimal.ZERO : dinero(ingreso.divide(BigDecimal.valueOf(noches), 6, RoundingMode.HALF_UP)),
                    ocupacion, canc, vend + canc == 0 ? 0 : redondear(100.0 * canc / (vend + canc), 1), crecimiento));
            ingresoAnterior = ingreso;
        }

        // ---- estacionalidad: promedio por mes entre los años con datos de ese mes
        List<FilaMes> meses = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            long sumaNoches = 0;
            BigDecimal sumaIngreso = BigDecimal.ZERO;
            double sumaOcupacion = 0;
            int anios = 0;
            for (int anio = desde.getYear(); anio <= hoy.getYear(); anio++) {
                LocalDate primero = LocalDate.of(anio, m, 1);
                if (!primero.isBefore(hoy.withDayOfMonth(1)) || primero.isBefore(desde.withDayOfMonth(1))) continue;
                String clave = anio + "-" + String.format("%02d", m);
                long n = nochesMesAnio.containsKey(clave) ? nochesMesAnio.get(clave)[0] : 0;
                sumaNoches += n;
                sumaIngreso = sumaIngreso.add(ingresoMesAnio.getOrDefault(clave, BigDecimal.ZERO));
                sumaOcupacion += cuartos == 0 ? 0 : 100.0 * n / (cuartos * (double) primero.lengthOfMonth());
                anios++;
            }
            String nombre = java.time.Month.of(m).getDisplayName(TextStyle.FULL, MX);
            meses.add(new FilaMes(m, Character.toUpperCase(nombre.charAt(0)) + nombre.substring(1),
                    anios == 0 ? 0 : redondear((double) sumaNoches / anios, 1),
                    anios == 0 ? BigDecimal.ZERO : dinero(sumaIngreso.divide(BigDecimal.valueOf(anios), 6, RoundingMode.HALF_UP)),
                    anios == 0 ? 0 : redondear(sumaOcupacion / anios, 1)));
        }

        // ---- mezclas
        List<FilaCategoria> canal = categorias(vendidas, r -> r.getOrigen().getEtiqueta());
        List<FilaCategoria> tipo = categorias(vendidas, r -> r.getHabitacion().getTipo().getNombre());
        List<FilaCategoria> sucursal = categorias(vendidas, r -> r.getHabitacion().getHotel().getNombre());
        Map<String, Integer> ordenDias = new LinkedHashMap<>();
        for (DayOfWeek d : DayOfWeek.values()) ordenDias.put(capital(d.getDisplayName(TextStyle.FULL, MX)), d.getValue());
        List<FilaCategoria> dias = new ArrayList<>(categorias(vendidas, r -> capital(r.getFechaEntrada().getDayOfWeek().getDisplayName(TextStyle.FULL, MX))));
        dias.sort((x, y) -> Integer.compare(ordenDias.get(x.nombre()), ordenDias.get(y.nombre())));

        // ---- espera en recepción por año (registro → check-in)
        Map<Integer, List<Long>> esperas = new TreeMap<>();
        for (RegistroHuesped g : registros.conCheckIn()) {
            if (idHotel != null && (g.getHotel() == null || !g.getHotel().getId().equals(idHotel))) continue;
            long min = Duration.between(g.getFechaRegistro(), g.getFechaCheckIn()).toMinutes();
            if (min >= 0) esperas.computeIfAbsent(g.getFechaRegistro().getYear(), x -> new ArrayList<>()).add(min);
        }
        List<FilaEspera> espera = new ArrayList<>();
        esperas.forEach((anio, l) -> espera.add(new FilaEspera(anio, l.size(),
                redondear(l.stream().mapToLong(Long::longValue).average().orElse(0), 1))));

        long noches = nochesAnio.values().stream().mapToLong(x -> x[0]).sum();
        BigDecimal ingreso = dinero(ingresoAnio.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        Set<String> clientes = new HashSet<>();
        vendidas.forEach(r -> clientes.add(r.getCorreoHuesped().toLowerCase(Locale.ROOT)));
        int base = vendidas.size() + canceladas.size();
        Totales totales = new Totales(todas.size(), noches, ingreso,
                noches == 0 ? BigDecimal.ZERO : dinero(ingreso.divide(BigDecimal.valueOf(noches), 6, RoundingMode.HALF_UP)),
                base == 0 ? 0 : redondear(100.0 * canceladas.size() / base, 1), clientes.size(), cuartos);
        return new Analitica(desde, hasta, idHotel, totales, porAnio, meses, canal, tipo, sucursal, dias, espera);
    }

    private static List<FilaCategoria> categorias(List<Reservacion> lista, java.util.function.Function<Reservacion, String> clave) {
        Map<String, int[]> cuenta = new LinkedHashMap<>();
        Map<String, BigDecimal> ingreso = new LinkedHashMap<>();
        for (Reservacion r : lista) {
            String k = clave.apply(r);
            cuenta.computeIfAbsent(k, x -> new int[1])[0]++;
            ingreso.merge(k, r.getSubtotalEfectivo(), BigDecimal::add);
        }
        int total = lista.size();
        List<FilaCategoria> filas = new ArrayList<>();
        cuenta.forEach((k, v) -> filas.add(new FilaCategoria(k, v[0], total == 0 ? 0 : redondear(100.0 * v[0] / total, 1),
                dinero(ingreso.get(k)))));
        filas.sort((a, b) -> Integer.compare(b.reservaciones(), a.reservaciones()));
        return filas;
    }

    private static String capital(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static BigDecimal dinero(BigDecimal v) {
        return v.setScale(2, RoundingMode.HALF_UP);
    }

    private static double redondear(double v, int decimales) {
        double f = Math.pow(10, decimales);
        return Math.round(v * f) / f;
    }
}

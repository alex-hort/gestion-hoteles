package com.hoteles.gestion.config;

import com.hoteles.gestion.entity.EstadoHuesped;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.OrigenRegistro;
import com.hoteles.gestion.entity.OrigenReservacion;
import com.hoteles.gestion.entity.RegistroHuesped;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.RegistroHuespedRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Carga (una sola vez) las 2,000 reservaciones históricas simuladas de 2020 a 2026
 * ({@code resources/historico/reservaciones_2020_2026.csv}, generado por database/generador/generar_historico.py).
 * Alimentan la analítica del Gerente y el modelo de segmentación K-Means.
 * <ul>
 *   <li>Requiere las habitaciones de los datos de ejemplo (se buscan por hotel + número).</li>
 *   <li>No duplica: si ya existe el folio HIS-000001 no hace nada.</li>
 *   <li>Respeta la regla de no traslapes: omite cualquier fila que choque con una reservación existente.</li>
 *   <li>Los huéspedes que llegaron sin reservar (origen Recepción) también reciben su registro de llegada, con el tiempo
 *       de espera en recepción (registro → check-in).</li>
 * </ul>
 * Se desactiva con app.cargar-datos-historicos=false.
 */
@Component
@Order(3)
@ConditionalOnProperty(name = "app.cargar-datos-historicos", havingValue = "true")
public class DatosHistoricos implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DatosHistoricos.class);
    static final String ARCHIVO = "historico/reservaciones_2020_2026.csv";

    private final ReservacionRepository reservaciones;
    private final HabitacionRepository habitaciones;
    private final RegistroHuespedRepository registros;
    private final Clock reloj;

    public DatosHistoricos(ReservacionRepository reservaciones, HabitacionRepository habitaciones,
                           RegistroHuespedRepository registros, Clock reloj) {
        this.reservaciones = reservaciones;
        this.habitaciones = habitaciones;
        this.registros = registros;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void run(String... args) throws IOException {
        if (reservaciones.existsByFolio("HIS-000001")) {
            return;
        }
        Map<String, Habitacion> porClave = new HashMap<>();
        for (Habitacion h : habitaciones.listarTodasConRelaciones()) {
            porClave.put(clave(h.getHotel().getNombre(), h.getNumero()), h);
        }
        if (porClave.isEmpty()) {
            log.info("Sin habitaciones: no se cargan los datos históricos (active app.cargar-datos-demo).");
            return;
        }
        // rangos ya ocupados por habitación (para no crear traslapes con los datos de ejemplo)
        Map<Long, List<LocalDate[]>> ocupados = new HashMap<>();
        for (Reservacion r : reservaciones.listarConRelaciones()) {
            if (EstadoReservacion.VENDIDAS.contains(r.getEstado())) {
                ocupados.computeIfAbsent(r.getHabitacion().getId(), x -> new ArrayList<>())
                        .add(new LocalDate[]{r.getFechaEntrada(), r.getFechaSalida()});
            }
        }
        LocalDate hoy = LocalDate.now(reloj);

        List<Reservacion> nuevas = new ArrayList<>();
        List<String[]> filasRecepcion = new ArrayList<>();
        Map<String, Integer> ix = new HashMap<>();
        int omitidas = 0;
        try (BufferedReader in = new BufferedReader(new InputStreamReader(
                new ClassPathResource(ARCHIVO).getInputStream(), StandardCharsets.UTF_8))) {
            String[] cabecera = in.readLine().split(",");
            for (int i = 0; i < cabecera.length; i++) ix.put(cabecera[i].trim(), i);
            String linea;
            while ((linea = in.readLine()) != null) {
                if (linea.isBlank()) continue;
                String[] c = linea.split(",", -1);
                Habitacion h = porClave.get(clave(c[ix.get("hotel")], c[ix.get("habitacion")]));
                LocalDate entrada = LocalDate.parse(c[ix.get("fecha_entrada")]);
                LocalDate salida = LocalDate.parse(c[ix.get("fecha_salida")]);
                if (h == null || salida.isAfter(hoy) || choca(ocupados.get(h.getId()), entrada, salida)) {
                    omitidas++;
                    continue;
                }
                Reservacion r = new Reservacion();
                r.setFolio(c[ix.get("folio")]);
                r.setCodigoConfirmacion(c[ix.get("codigo_confirmacion")]);
                r.setHabitacion(h);
                r.setNombreHuesped(c[ix.get("nombre")]);
                r.setCorreoHuesped(c[ix.get("correo")]);
                r.setTelefonoHuesped(vacioANull(c[ix.get("telefono")]));
                r.setHuespedes(Integer.parseInt(c[ix.get("huespedes")]));
                r.setFechaEntrada(entrada);
                r.setFechaSalida(salida);
                r.setNoches(Integer.parseInt(c[ix.get("noches")]));
                r.setPrecioNoche(new BigDecimal(c[ix.get("precio_noche")]));
                r.setSubtotal(new BigDecimal(c[ix.get("subtotal")]));
                r.setImpuestos(new BigDecimal(c[ix.get("impuestos")]));
                r.setTotal(new BigDecimal(c[ix.get("total")]));
                r.setEstado(EstadoReservacion.desdeTexto(c[ix.get("estado")]));
                r.setOrigen(OrigenReservacion.desdeTexto(c[ix.get("origen")]));
                r.setNotas("Histórico simulado");
                r.setFechaRegistro(fechaHora(c[ix.get("fecha_registro")]));
                r.setFechaConfirmacion(fechaHora(c[ix.get("fecha_confirmacion")]));
                r.setFechaCheckIn(fechaHora(c[ix.get("fecha_check_in")]));
                r.setFechaCheckOut(fechaHora(c[ix.get("fecha_check_out")]));
                r.setFechaCancelacion(fechaHora(c[ix.get("fecha_cancelacion")]));
                nuevas.add(r);
                if (r.getEstado() != EstadoReservacion.CANCELADA) {
                    ocupados.computeIfAbsent(h.getId(), x -> new ArrayList<>()).add(new LocalDate[]{entrada, salida});
                }
                if (r.getOrigen() == OrigenReservacion.RECEPCION) {
                    filasRecepcion.add(c);
                }
            }
        }
        reservaciones.saveAll(nuevas);
        reservaciones.flush();

        Map<String, Reservacion> porFolio = new HashMap<>();
        nuevas.forEach(r -> porFolio.put(r.getFolio(), r));
        List<RegistroHuesped> llegadas = new ArrayList<>();
        int n = 0;
        for (String[] c : filasRecepcion) {
            Reservacion r = porFolio.get(c[ix.get("folio")]);
            RegistroHuesped g = new RegistroHuesped();
            g.setCodigo("LLG-H" + r.getFolio().substring(4));
            g.setNombreHuesped(r.getNombreHuesped());
            g.setCorreoHuesped(r.getCorreoHuesped());
            g.setTelefonoHuesped(r.getTelefonoHuesped());
            g.setHuespedes(r.getHuespedes());
            g.setNoches(r.getNoches());
            g.setHotel(r.getHabitacion().getHotel());
            g.setTipoSolicitado(r.getHabitacion().getTipo().getNombre());
            g.setOrigen(OrigenRegistro.RECEPCION);
            g.setHabitacion(r.getHabitacion());
            g.setReservacion(r);
            g.setFechaRegistro(r.getFechaRegistro());
            g.setLimitePago(r.getFechaRegistro().plusHours(6));
            g.setFechaAsignacion(r.getFechaConfirmacion());
            g.setFechaPago(r.getFechaConfirmacion());
            g.setMetodoPago(n++ % 3 == 0 ? "Tarjeta en terminal" : "Efectivo");
            g.setMontoPagado(r.getTotal());
            g.setFechaCheckIn(r.getFechaCheckIn());
            g.setFechaCheckOut(r.getFechaCheckOut());
            g.setEstado(r.getEstado() == EstadoReservacion.CANCELADA ? EstadoHuesped.CANCELADO : EstadoHuesped.FINALIZADO);
            g.setNotas("Histórico simulado");
            llegadas.add(g);
        }
        registros.saveAll(llegadas);
        log.info("Datos históricos cargados: {} reservaciones (2020–2026) y {} registros de llegada en recepción{}.",
                nuevas.size(), llegadas.size(), omitidas > 0 ? " (" + omitidas + " filas omitidas por traslape o habitación inexistente)" : "");
    }

    private static boolean choca(List<LocalDate[]> rangos, LocalDate entrada, LocalDate salida) {
        if (rangos == null) return false;
        for (LocalDate[] x : rangos) {
            if (x[0].isBefore(salida) && x[1].isAfter(entrada)) return true;
        }
        return false;
    }

    private static String clave(String hotel, String numero) {
        return hotel.trim().toLowerCase() + "#" + numero.trim().toLowerCase();
    }

    private static LocalDateTime fechaHora(String s) {
        return s == null || s.isBlank() ? null : LocalDateTime.parse(s.trim());
    }

    private static String vacioANull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}

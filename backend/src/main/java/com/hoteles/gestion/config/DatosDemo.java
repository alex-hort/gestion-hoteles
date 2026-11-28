package com.hoteles.gestion.config;

import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoHuesped;
import com.hoteles.gestion.entity.OrigenRegistro;
import com.hoteles.gestion.entity.RegistroHuesped;
import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.entity.OrigenReservacion;
import com.hoteles.gestion.entity.Pago;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.entity.TipoHabitacion;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.HotelRepository;
import com.hoteles.gestion.repository.PagoRepository;
import com.hoteles.gestion.repository.RegistroHuespedRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.TipoHabitacionRepository;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.service.CalculadoraTarifas;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * Carga datos de ejemplo la primera vez (si no hay hoteles). Se desactiva con app.cargar-datos-demo=false.
 * Incluye un historial de ~40 días en ambas sucursales para que el dashboard y los reportes (ocupación, ADR, RevPAR,
 * cancelaciones) muestren cifras reales desde el primer arranque, además de llegadas y salidas para hoy.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "app.cargar-datos-demo", havingValue = "true")
public class DatosDemo implements CommandLineRunner {

    private final HotelRepository hotelRepository;
    private final TipoHabitacionRepository tipoRepository;
    private final HabitacionRepository habitacionRepository;
    private final ReservacionRepository reservacionRepository;
    private final PagoRepository pagoRepository;
    private final UsuarioRepository usuarioRepository;
    private final CalculadoraTarifas tarifas;
    private final RegistroHuespedRepository registroRepository;
    private final Clock reloj;
    private int recibos = 0;

    public DatosDemo(HotelRepository hotelRepository, TipoHabitacionRepository tipoRepository,
                     HabitacionRepository habitacionRepository, ReservacionRepository reservacionRepository,
                     PagoRepository pagoRepository, UsuarioRepository usuarioRepository, CalculadoraTarifas tarifas,
                     RegistroHuespedRepository registroRepository, Clock reloj) {
        this.hotelRepository = hotelRepository;
        this.tipoRepository = tipoRepository;
        this.habitacionRepository = habitacionRepository;
        this.reservacionRepository = reservacionRepository;
        this.pagoRepository = pagoRepository;
        this.usuarioRepository = usuarioRepository;
        this.tarifas = tarifas;
        this.registroRepository = registroRepository;
        this.reloj = reloj;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (hotelRepository.count() > 0) {
            return;
        }

        Hotel paraiso = hotel("Hotel Paraíso", "Av. Costera Miguel Alemán 120", "Acapulco", "7441234567",
                "contacto@hotelparaiso.mx", true);
        Hotel ejecutivo = hotel("Hotel Paraíso Ejecutivo", "Paseo de la Reforma 450", "Ciudad de México", "5555123456",
                "ejecutivo@hotelparaiso.mx", true);
        Hotel norte = hotel("Hotel Paraíso Norte", "Blvd. Aeropuerto 800", "Monterrey", "8187654321",
                "norte@hotelparaiso.mx", false);

        TipoHabitacion sencilla = tipo("Sencilla", 1, "Una cama individual, baño privado y escritorio.", "850.00");
        TipoHabitacion doble = tipo("Doble", 2, "Dos camas individuales o una matrimonial, aire acondicionado y TV.", "1250.00");
        TipoHabitacion familiar = tipo("Familiar", 4, "Dos camas matrimoniales, sala pequeña y frigobar.", "1800.00");
        TipoHabitacion suite = tipo("Suite", 3, "Cama king size, sala, jacuzzi y vista panorámica.", "2900.00");

        // El número 101 se repite en hoteles distintos (permitido por la regla de negocio)
        // 101 acaba de desocuparse: está en Limpieza (recepción la marca Disponible cuando queda lista)
        Habitacion p101 = habitacion(paraiso, sencilla, "101", 1, EstadoHabitacion.LIMPIEZA);
        Habitacion p102 = habitacion(paraiso, doble, "102", 1, EstadoHabitacion.OCUPADA);
        Habitacion p201 = habitacion(paraiso, doble, "201", 2, EstadoHabitacion.DISPONIBLE);
        habitacion(paraiso, familiar, "202", 2, EstadoHabitacion.MANTENIMIENTO);
        Habitacion p301 = habitacion(paraiso, suite, "301", 3, EstadoHabitacion.DISPONIBLE);
        // Suite con vista al mar personalizada por el administrador (precio y descripción propios)
        p301.setPrecioNoche(new BigDecimal("3400.00"));
        p301.setDescripcion("Suite en el último piso con terraza privada frente a la bahía, cama king size y jacuzzi.");

        Habitacion e101 = habitacion(ejecutivo, sencilla, "101", 1, EstadoHabitacion.OCUPADA);
        Habitacion e102 = habitacion(ejecutivo, doble, "102", 1, EstadoHabitacion.DISPONIBLE);
        Habitacion e501 = habitacion(ejecutivo, suite, "501", 5, EstadoHabitacion.OCUPADA);
        Habitacion e502 = habitacion(ejecutivo, suite, "502", 5, EstadoHabitacion.DISPONIBLE);

        // Hotel inactivo: sus habitaciones nunca deben ofrecerse como disponibles
        habitacion(norte, doble, "101", 1, EstadoHabitacion.DISPONIBLE);
        habitacion(norte, familiar, "102", 1, EstadoHabitacion.DISPONIBLE);

        LocalDate hoy = LocalDate.now(reloj);
        final boolean online = true;
        final boolean recepcion = false;

        // --- huéspedes hospedados hoy (habitaciones "Ocupada") y movimientos del día
        reservacion("RES-DEMO01", p102, "María López", "maria.lopez@correo.mx", "7221112233", 2,
                hoy.minusDays(1), hoy.plusDays(2), EstadoReservacion.HOSPEDADA, OrigenReservacion.MANUAL, online, 6);
        reservacion("RES-DEMO02", e501, "Carlos Ramírez", "carlos.ramirez@correo.mx", null, 2,
                hoy.minusDays(2), hoy.plusDays(1), EstadoReservacion.HOSPEDADA, OrigenReservacion.IA, online, 4);
        reservacion("RES-DEMO07", e101, "Patricia Gómez", "patricia.gomez@correo.mx", "5544332211", 1,
                hoy.minusDays(3), hoy, EstadoReservacion.HOSPEDADA, OrigenReservacion.MANUAL, recepcion, 9);   // sale hoy
        reservacion("RES-DEMO06", p201, "Jorge Castillo", "jorge.castillo@correo.mx", "7445556677", 2,
                hoy, hoy.plusDays(3), EstadoReservacion.CONFIRMADA, OrigenReservacion.MANUAL, online, 2);      // llega hoy

        // --- próximas
        reservacion("RES-DEMO03", p301, "Ana Torres", "ana.torres@correo.mx", "5512345678", 3,
                hoy.plusDays(5), hoy.plusDays(8), EstadoReservacion.CONFIRMADA, OrigenReservacion.MANUAL, online, 3);
        reservacion("RES-DEMO08", e502, "Ricardo Vega", "ricardo.vega@correo.mx", null, 2,
                hoy.plusDays(2), hoy.plusDays(5), EstadoReservacion.CONFIRMADA, OrigenReservacion.IA, online, 1);
        reservacion("RES-DEMO09", p201, "Mónica Ruiz", "monica.ruiz@correo.mx", "7441239876", 2,
                hoy.plusDays(6), hoy.plusDays(9), EstadoReservacion.CONFIRMADA, OrigenReservacion.MANUAL, online, 0);
        reservacion("RES-DEMO05", e102, "Sofía Martínez", "sofia.mtz@correo.mx", null, 2,
                hoy.plusDays(3), hoy.plusDays(4), EstadoReservacion.CANCELADA, OrigenReservacion.IA, online, 5);
        reservacion("RES-DEMO10", p101, "Diego Navarro", "diego.navarro@correo.mx", null, 1,
                hoy.plusDays(4), hoy.plusDays(6), EstadoReservacion.PAGO_RECHAZADO, OrigenReservacion.MANUAL, online, 0);
        reservacion("RES-DEMO11", e102, "Elena Fuentes", "elena.fuentes@correo.mx", null, 2,
                hoy.plusDays(10), hoy.plusDays(12), EstadoReservacion.EXPIRADA, OrigenReservacion.MANUAL, online, 1);

        // --- historial de los últimos ~40 días (para ocupación, ADR, RevPAR y tasa de cancelación)
        String[][] h = {
                {"RES-HIST01", "Luis Hernández", "luis.hdz@correo.mx"}, {"RES-HIST02", "Fernanda Silva", "fer.silva@correo.mx"},
                {"RES-HIST03", "Andrés Molina", "andres.molina@correo.mx"}, {"RES-HIST04", "Valeria Ortiz", "valeria.ortiz@correo.mx"},
                {"RES-HIST05", "Roberto Díaz", "roberto.diaz@correo.mx"}, {"RES-HIST06", "Gabriela Rojas", "gaby.rojas@correo.mx"},
                {"RES-HIST07", "Héctor Salinas", "hector.salinas@correo.mx"}, {"RES-HIST08", "Daniela Cruz", "daniela.cruz@correo.mx"},
                {"RES-HIST09", "Miguel Ángel Ríos", "miguel.rios@correo.mx"}, {"RES-HIST10", "Lucía Paredes", "lucia.paredes@correo.mx"},
                {"RES-HIST11", "Emilio Campos", "emilio.campos@correo.mx"}, {"RES-HIST12", "Renata Ibarra", "renata.ibarra@correo.mx"},
                {"RES-HIST13", "Óscar Luna", "oscar.luna@correo.mx"}, {"RES-HIST14", "Paola Medina", "paola.medina@correo.mx"},
                {"RES-HIST15", "Tomás Aguilar", "tomas.aguilar@correo.mx"}, {"RES-HIST16", "Ximena Romero", "ximena.romero@correo.mx"},
                {"RES-HIST17", "Arturo Peña", "arturo.pena@correo.mx"}, {"RES-HIST18", "Natalia Sosa", "natalia.sosa@correo.mx"},
        };
        Object[][] estancias = {
                {p101, -10, -7, EstadoReservacion.FINALIZADA}, {p101, -25, -22, EstadoReservacion.FINALIZADA},
                {p101, -18, -15, EstadoReservacion.FINALIZADA}, {p201, -30, -27, EstadoReservacion.FINALIZADA},
                {p201, -14, -11, EstadoReservacion.FINALIZADA}, {p201, -6, -4, EstadoReservacion.FINALIZADA},
                {p301, -21, -18, EstadoReservacion.FINALIZADA}, {p301, -9, -6, EstadoReservacion.CANCELADA},
                {p102, -12, -9, EstadoReservacion.FINALIZADA}, {p102, -20, -17, EstadoReservacion.FINALIZADA},
                {e102, -28, -26, EstadoReservacion.FINALIZADA}, {e102, -16, -13, EstadoReservacion.FINALIZADA},
                {e102, -5, -3, EstadoReservacion.FINALIZADA}, {e501, -24, -21, EstadoReservacion.FINALIZADA},
                {e501, -11, -8, EstadoReservacion.FINALIZADA}, {e502, -19, -15, EstadoReservacion.FINALIZADA},
                {e502, -7, -5, EstadoReservacion.FINALIZADA}, {e101, -13, -10, EstadoReservacion.CANCELADA},
        };
        for (int i = 0; i < estancias.length; i++) {
            Object[] e = estancias[i];
            reservacion(h[i][0], (Habitacion) e[0], h[i][1], h[i][2], null, 1,
                    hoy.plusDays((int) e[1]), hoy.plusDays((int) e[2]), (EstadoReservacion) e[3],
                    i % 4 == 0 ? OrigenReservacion.IA : OrigenReservacion.MANUAL, i % 3 != 0, 4 + (i % 6));
        }
        usuarioRepository.findByCorreoIgnoreCase("maria.lopez@correo.mx").ifPresent(u ->
                reservacionRepository.buscarPorFolio("RES-DEMO01").ifPresent(r -> r.setUsuario(u)));

        // --- un huésped que acaba de llegar sin reservación: espera en recepción "Pendiente de pago"
        RegistroHuesped llegada = new RegistroHuesped();
        llegada.setCodigo("LLG-DEMO1");
        llegada.setNombreHuesped("Jorge Pineda Ruiz");
        llegada.setCorreoHuesped("jorge.pineda@correo.mx");
        llegada.setTelefonoHuesped("7225551234");
        llegada.setHuespedes(2);
        llegada.setNoches(2);
        llegada.setHotel(paraiso);
        llegada.setTipoSolicitado("Doble");
        llegada.setOrigen(OrigenRegistro.RECEPCION);
        llegada.setEstado(EstadoHuesped.PENDIENTE_PAGO);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        llegada.setFechaRegistro(ahora.minusMinutes(12));
        llegada.setLimitePago(ahora.minusMinutes(12).plusHours(6));
        registroRepository.save(llegada);
    }

    /**
     * @param pagoEnLinea   true = pagada con la simulación de Stripe (tarjeta 4242); false = cobrada en recepción
     * @param diasDeAnticipo cuántos días antes de la llegada se registró
     */
    private void reservacion(String folio, Habitacion hab, String nombre, String correo, String telefono, int huespedes,
                             LocalDate entrada, LocalDate salida, EstadoReservacion estado, OrigenReservacion origen,
                             boolean pagoEnLinea, int diasDeAnticipo) {
        int noches = (int) ChronoUnit.DAYS.between(entrada, salida);
        CalculadoraTarifas.Cotizacion c = tarifas.cotizar(hab.getPrecioEfectivo(), noches);
        LocalDateTime ahora = LocalDateTime.now(reloj);
        LocalDateTime registro = entrada.minusDays(diasDeAnticipo).atTime(LocalTime.of(11, 30));
        if (registro.isAfter(ahora)) registro = ahora.minusMinutes(30);

        Reservacion r = new Reservacion();
        r.setFolio(folio);
        r.setHabitacion(hab);
        r.setNombreHuesped(nombre);
        r.setCorreoHuesped(correo);
        r.setTelefonoHuesped(telefono);
        r.setHuespedes(huespedes);
        r.setFechaEntrada(entrada);
        r.setFechaSalida(salida);
        r.setNoches(noches);
        r.setPrecioNoche(c.precioNoche());
        r.setSubtotal(c.subtotal());
        r.setImpuestos(c.impuestos());
        r.setTotal(c.total());
        r.setEstado(estado);
        r.setOrigen(origen);
        r.setFechaRegistro(registro);
        boolean fueConfirmada = estado != EstadoReservacion.PAGO_RECHAZADO && estado != EstadoReservacion.EXPIRADA;
        if (fueConfirmada) {
            r.setCodigoConfirmacion("HP-" + folio.substring(4).replace("-", "") + "X");
            r.setFechaConfirmacion(registro.plusMinutes(5));
        }
        if (estado == EstadoReservacion.HOSPEDADA || estado == EstadoReservacion.FINALIZADA) {
            r.setFechaCheckIn(entrada.atTime(15, 0));
        }
        if (estado == EstadoReservacion.FINALIZADA) {
            r.setFechaCheckOut(salida.atTime(11, 45));
        }
        if (estado == EstadoReservacion.CANCELADA) {
            r.setFechaCancelacion(registro.plusDays(1).isAfter(ahora) ? ahora : registro.plusDays(1));
        }
        if (estado == EstadoReservacion.PAGO_RECHAZADO) {
            r.setNotas("Pago rechazado: La tarjeta fue rechazada (tarjeta de prueba 4000 0000 0000 0002).");
        }
        reservacionRepository.save(r);

        if (pagoEnLinea) {
            Pago p = new Pago();
            p.setReservacion(r);
            p.setProveedor("Simulación");
            p.setReferencia("sim_demo_" + folio.toLowerCase());
            p.setMonto(c.total());
            p.setMoneda("MXN");
            p.setFechaCreacion(registro.plusMinutes(4));
            p.setFechaActualizacion(registro.plusMinutes(5));
            p.setMarcaTarjeta("visa");
            if (estado == EstadoReservacion.PAGO_RECHAZADO) {
                p.setEstado(EstadoPago.RECHAZADO);
                p.setUltimos4("0002");
                p.setMensaje("La tarjeta fue rechazada.");
            } else if (estado == EstadoReservacion.EXPIRADA) {
                p.setEstado(EstadoPago.CANCELADO);
                p.setMarcaTarjeta(null);
            } else {
                p.setEstado(estado == EstadoReservacion.CANCELADA ? EstadoPago.REEMBOLSADO : EstadoPago.APROBADO);
                p.setUltimos4("4242");
                p.setNumeroRecibo(String.format("REC-DEMO-%04d", ++recibos));
            }
            pagoRepository.save(p);
        }
    }

    private Hotel hotel(String nombre, String direccion, String ciudad, String telefono, String correo, boolean activo) {
        Hotel h = new Hotel();
        h.setNombre(nombre);
        h.setDireccion(direccion);
        h.setCiudad(ciudad);
        h.setTelefono(telefono);
        h.setCorreo(correo);
        h.setActivo(activo);
        return hotelRepository.save(h);
    }

    private TipoHabitacion tipo(String nombre, int capacidad, String descripcion, String precio) {
        TipoHabitacion t = new TipoHabitacion();
        t.setNombre(nombre);
        t.setCapacidad(capacidad);
        t.setDescripcion(descripcion);
        t.setPrecioBase(new BigDecimal(precio));
        return tipoRepository.save(t);
    }

    private Habitacion habitacion(Hotel hotel, TipoHabitacion tipo, String numero, int piso, EstadoHabitacion estado) {
        Habitacion h = new Habitacion();
        h.setHotel(hotel);
        h.setTipo(tipo);
        h.setNumero(numero);
        h.setPiso(piso);
        h.setEstado(estado);
        return habitacionRepository.save(h);
    }
}

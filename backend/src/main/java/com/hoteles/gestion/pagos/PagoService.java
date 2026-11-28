package com.hoteles.gestion.pagos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.configuracion.ConfiguracionService;
import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.Pago;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.ServicioExternoException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.pagos.dto.ConfigPago;
import com.hoteles.gestion.pagos.dto.ConfirmarPagoRequest;
import com.hoteles.gestion.pagos.dto.IntentoPago;
import com.hoteles.gestion.pagos.dto.Recibo;
import com.hoteles.gestion.pagos.dto.ResultadoPago;
import com.hoteles.gestion.repository.PagoRepository;
import com.hoteles.gestion.service.CalculadoraTarifas;
import com.hoteles.gestion.service.ReservacionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Cobro en línea de las reservaciones (modelo estándar de la industria):
 * <ol>
 *   <li>El huésped elige fechas y habitación; el sistema cotiza (noches, impuestos, total) y al dar clic en «Reservar»
 *       la habitación queda RETENIDA (Pendiente de pago) para evitar el overbooking.</li>
 *   <li>{@link #iniciar}: se crea un PaymentIntent de Stripe (modo de prueba) por el total en MXN y se devuelve su
 *       client_secret para Stripe Elements. Sin llaves de Stripe se usa la simulación local.</li>
 *   <li>{@link #confirmar}: después de que Stripe procesa la tarjeta, el servidor CONSULTA a Stripe el estado real
 *       (no confía en el navegador). Si es {@code succeeded} → reservación Confirmada + código de confirmación + recibo.
 *       Si fue rechazada → se muestra el motivo y se libera la retención.</li>
 *   <li>{@link #procesarWebhook}: respaldo oficial de Stripe (payment_intent.succeeded / payment_failed), con firma verificada.</li>
 * </ol>
 */
@Service
public class PagoService {

    /** Se publica cuando un cobro queda aprobado: NotificacionesCorreo envía el recibo al huésped. */
    public record PagoAprobado(Long idPago, Long idReservacion) {
    }

    private static final Logger log = LoggerFactory.getLogger(PagoService.class);
    private static final String MONEDA = "MXN";
    private static final long TOLERANCIA_WEBHOOK_SEG = 300;

    private final PagoRepository pagos;
    private final ReservacionService reservaciones;
    private final StripeGateway stripe;
    private final CalculadoraTarifas tarifas;
    private final ObjectMapper json;
    private final Clock reloj;
    private final ApplicationEventPublisher eventos;
    private final String llavePublicable;
    private final String secretoWebhook;
    private final ConfiguracionService configuracion;

    public PagoService(PagoRepository pagos, ReservacionService reservaciones, StripeGateway stripe, CalculadoraTarifas tarifas,
                       ObjectMapper json, Clock reloj, ApplicationEventPublisher eventos,
                       @Value("${stripe.publishable-key:}") String llavePublicable,
                       @Value("${stripe.webhook-secret:}") String secretoWebhook,
                       ConfiguracionService configuracion) {
        this.pagos = pagos;
        this.reservaciones = reservaciones;
        this.stripe = stripe;
        this.tarifas = tarifas;
        this.json = json;
        this.reloj = reloj;
        this.eventos = eventos;
        this.llavePublicable = llavePublicable == null ? "" : llavePublicable.trim();
        this.secretoWebhook = secretoWebhook == null ? "" : secretoWebhook.trim();
        this.configuracion = configuracion;
        if (stripe.configurado() && !this.llavePublicable.startsWith("pk_test_")) {
            log.warn("Falta STRIPE_PUBLISHABLE_KEY (pk_test_...): el formulario de Stripe no podrá cargarse en el navegador.");
        }
    }

    private boolean usaStripe() {
        return stripe.configurado() && llavePublicable.startsWith("pk_test_");
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    public ConfigPago config() {
        return new ConfigPago(usaStripe() ? "stripe" : "simulacion", usaStripe() ? llavePublicable : null, MONEDA,
                configuracion.entero(ConfiguracionService.MINUTOS_RETENCION), tarifas.getTasaIva(), tarifas.getTasaIsh(), TarjetasPrueba.TODAS);
    }

    // ------------------------------------------------------------------ 1) iniciar el cobro

    @Transactional
    public IntentoPago iniciar(Long idReservacion) {
        Reservacion r = reservaciones.paraCobrar(idReservacion); // comprueba dueño + retención vigente
        BigDecimal monto = r.getTotal().setScale(2, RoundingMode.HALF_UP);
        Optional<Pago> previo = pagos.findFirstByReservacion_IdAndEstadoOrderByIdDesc(r.getId(), EstadoPago.PENDIENTE);

        if (usaStripe()) {
            // Si ya existe un PaymentIntent sin cobrar por el mismo monto, se reutiliza (recargar la página no duplica cobros)
            if (previo.isPresent() && "Stripe".equals(previo.get().getProveedor()) && previo.get().getMonto().compareTo(monto) == 0) {
                StripeGateway.IntentoStripe pi = stripe.obtener(previo.get().getReferencia());
                if (pi.estado().startsWith("requires_")) {
                    return intento("stripe", pi.clientSecret(), pi.id(), r);
                }
            }
            Map<String, String> metadata = new LinkedHashMap<>();
            metadata.put("id_reservacion", String.valueOf(r.getId()));
            metadata.put("folio", r.getFolio());
            metadata.put("hotel", r.getHabitacion().getHotel().getNombre());
            String descripcion = "Reservación " + r.getFolio() + " · " + r.getHabitacion().getHotel().getNombre() + " · hab. "
                    + r.getHabitacion().getNumero() + " · " + r.getNoches() + " noche(s)";
            StripeGateway.IntentoStripe pi = stripe.crear(centavos(monto), MONEDA, descripcion, r.getCorreoHuesped(), metadata,
                    "reservacion-" + r.getId() + "-" + UUID.randomUUID());
            previo.ifPresent(p -> p.setEstado(EstadoPago.CANCELADO));
            nuevoPago(r, "Stripe", pi.id(), monto);
            return intento("stripe", pi.clientSecret(), pi.id(), r);
        }

        Pago p = previo.filter(x -> "Simulación".equals(x.getProveedor()))
                .orElseGet(() -> nuevoPago(r, "Simulación", "sim_" + UUID.randomUUID().toString().replace("-", ""), monto));
        return intento("simulacion", null, p.getReferencia(), r);
    }

    private IntentoPago intento(String modo, String clientSecret, String referencia, Reservacion r) {
        return new IntentoPago(modo, "stripe".equals(modo) ? llavePublicable : null, clientSecret, referencia,
                r.getTotal(), MONEDA, r.getRetencionExpira(), reservaciones.aRespuesta(r));
    }

    private Pago nuevoPago(Reservacion r, String proveedor, String referencia, BigDecimal monto) {
        Pago p = new Pago();
        p.setReservacion(r);
        p.setProveedor(proveedor);
        p.setReferencia(referencia);
        p.setMonto(monto);
        p.setMoneda(MONEDA);
        p.setEstado(EstadoPago.PENDIENTE);
        p.setFechaCreacion(ahora());
        return pagos.saveAndFlush(p);
    }

    // ------------------------------------------------------------------ 2) confirmar (el servidor verifica el resultado)

    @Transactional
    public ResultadoPago confirmar(Long idReservacion, ConfirmarPagoRequest req) {
        reservaciones.obtener(idReservacion); // 403 si la reservación es de otro huésped
        Pago pago = pagos.findByReferencia(req.referencia().trim())
                .filter(p -> p.getReservacion().getId().equals(idReservacion))
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe ese pago para la reservación indicada."));

        if (pago.getEstado() == EstadoPago.APROBADO) {
            return aprobadoYa(pago);
        }
        if (pago.getEstado() != EstadoPago.PENDIENTE) {
            throw new ReglaNegocioException("Este intento de pago ya terminó (" + pago.getEstado().getEtiqueta().toLowerCase()
                    + "). Haga una nueva reservación.");
        }

        if ("Stripe".equals(pago.getProveedor())) {
            StripeGateway.IntentoStripe pi = stripe.obtener(pago.getReferencia());
            if (!String.valueOf(idReservacion).equals(pi.metadata().get("id_reservacion")) || pi.monto() != centavos(pago.getMonto())) {
                throw new ReglaNegocioException("El pago de Stripe no corresponde a esta reservación.");
            }
            return switch (pi.estado()) {
                case "succeeded" -> aprobar(pago, pi.marca(), pi.ultimos4());
                case "processing" -> pendiente(pago, "Stripe está procesando el pago. La confirmación llegará en unos segundos.");
                case "requires_action", "requires_confirmation" -> pendiente(pago, "Falta completar la autenticación de la tarjeta.");
                case "canceled" -> rechazar(pago, "El pago fue cancelado.", pi.marca(), pi.ultimos4());
                default -> pi.codigoError() == null && pi.mensajeError() == null
                        ? pendiente(pago, "Aún no se ha completado el pago.")
                        : rechazar(pago, TarjetasPrueba.mensaje(pi.codigoDeclinacion(), pi.codigoError(), pi.mensajeError()),
                        pi.marca(), pi.ultimos4());
            };
        }

        // --- simulación local: solo tarjetas de prueba oficiales de Stripe
        TarjetasPrueba.Tarjeta t = TarjetasPrueba.buscar(req.tarjeta());
        if (t == null) {
            throw new SolicitudInvalidaException("tarjeta", "Modo de simulación: use una tarjeta de prueba de Stripe, "
                    + "por ejemplo 4242 4242 4242 4242 (aprobada) o 4000 0000 0000 0002 (rechazada).");
        }
        String ultimos4 = t.numero().substring(t.numero().length() - 4);
        return "aprobada".equals(t.resultado())
                ? aprobar(pago, t.marca(), ultimos4)
                : rechazar(pago, TarjetasPrueba.mensaje(t.codigo(), null, null), t.marca(), ultimos4);
    }

    private ResultadoPago aprobar(Pago pago, String marca, String ultimos4) {
        pago.setMarcaTarjeta(marca);
        pago.setUltimos4(ultimos4);
        pago.setFechaActualizacion(ahora());
        Long idReservacion = pago.getReservacion().getId();
        boolean confirmada = reservaciones.confirmarPorPago(idReservacion);
        if (!confirmada) {
            reembolsar(pago);
            return new ResultadoPago("rechazado", "El pago se aprobó, pero la habitación ya no estaba disponible porque el tiempo "
                    + "de retención terminó. Se hizo el reembolso completo; por favor haga una nueva reservación.",
                    reservaciones.aRespuesta(pago.getReservacion()), null);
        }
        pago.setEstado(EstadoPago.APROBADO);
        pagos.saveAndFlush(pago);
        pago.setNumeroRecibo(String.format("REC-%d-%06d", ahora().getYear(), pago.getId()));
        pagos.saveAndFlush(pago);
        log.info("Pago aprobado: {} ({}) reservación {}", pago.getReferencia(), pago.getProveedor(), pago.getReservacion().getFolio());
        eventos.publishEvent(new PagoAprobado(pago.getId(), idReservacion));
        return aprobadoYa(pago);
    }

    private ResultadoPago aprobadoYa(Pago pago) {
        ReservacionResponse r = reservaciones.aRespuesta(pago.getReservacion());
        return new ResultadoPago("aprobado", "Pago aprobado. Su reservación está confirmada con el código " + r.codigoConfirmacion() + ".",
                r, recibo(pago));
    }

    private ResultadoPago rechazar(Pago pago, String motivo, String marca, String ultimos4) {
        pago.setEstado(EstadoPago.RECHAZADO);
        pago.setMensaje(motivo.length() > 300 ? motivo.substring(0, 300) : motivo);
        pago.setMarcaTarjeta(marca);
        pago.setUltimos4(ultimos4);
        pago.setFechaActualizacion(ahora());
        pagos.saveAndFlush(pago);
        reservaciones.rechazarPorPago(pago.getReservacion().getId(), motivo);
        if ("Stripe".equals(pago.getProveedor())) {
            stripe.cancelar(pago.getReferencia()); // ya no podrá cobrarse después
        }
        log.info("Pago rechazado: {} reservación {} — {}", pago.getReferencia(), pago.getReservacion().getFolio(), motivo);
        return new ResultadoPago("rechazado", motivo + " La habitación se liberó; puede intentarlo de nuevo con otra tarjeta.",
                reservaciones.aRespuesta(pago.getReservacion()), null);
    }

    private ResultadoPago pendiente(Pago pago, String mensaje) {
        return new ResultadoPago("pendiente", mensaje, reservaciones.aRespuesta(pago.getReservacion()), null);
    }

    // ------------------------------------------------------------------ abandono del checkout

    @Transactional
    public ReservacionResponse liberar(Long idReservacion) {
        ReservacionResponse r = reservaciones.liberarRetencion(idReservacion);
        pagos.findFirstByReservacion_IdAndEstadoOrderByIdDesc(idReservacion, EstadoPago.PENDIENTE).ifPresent(p -> {
            p.setEstado(EstadoPago.CANCELADO);
            p.setFechaActualizacion(ahora());
            if ("Stripe".equals(p.getProveedor())) stripe.cancelar(p.getReferencia());
        });
        return r;
    }

    // ------------------------------------------------------------------ recibo

    @Transactional(readOnly = true)
    public Recibo recibo(Long idReservacion) {
        reservaciones.obtener(idReservacion); // control de acceso
        Pago p = pagos.findFirstByReservacion_IdAndEstadoOrderByIdDesc(idReservacion, EstadoPago.APROBADO)
                .or(() -> pagos.findFirstByReservacion_IdAndEstadoOrderByIdDesc(idReservacion, EstadoPago.REEMBOLSADO))
                .orElseThrow(() -> new RecursoNoEncontradoException("Esta reservación no tiene un pago en línea aprobado."));
        return recibo(p);
    }

    /** Recibo de un pago, sin control de acceso (solo para el correo automático al titular de la reservación). */
    @Transactional(readOnly = true)
    public Recibo reciboDePago(Long idPago) {
        return recibo(pagos.findById(idPago).orElseThrow(() -> new RecursoNoEncontradoException("El pago no existe.")));
    }

    private Recibo recibo(Pago p) {
        Reservacion r = p.getReservacion();
        return new Recibo(p.getNumeroRecibo(), p.getFechaActualizacion(), p.getEstado().getEtiqueta(), r.getFolio(),
                r.getCodigoConfirmacion(), r.getEstado().getEtiqueta(), r.getNombreHuesped(), r.getCorreoHuesped(),
                r.getHabitacion().getHotel().getNombre(), r.getHabitacion().getHotel().getDireccion(),
                r.getHabitacion().getHotel().getCiudad(), r.getHabitacion().getNumero(), r.getHabitacion().getTipo().getNombre(),
                r.getHuespedes(), r.getFechaEntrada(), r.getFechaSalida(), r.getNoches(), r.getPrecioNoche(),
                r.getSubtotalEfectivo(), r.getImpuestosEfectivos(), tarifas.getTasaIva(), tarifas.getTasaIsh(), r.getTotal(),
                p.getMoneda(), p.descripcionTarjeta(), p.getProveedor(), p.getReferencia(), true);
    }

    // ------------------------------------------------------------------ reembolso al cancelar

    /** Al cancelar una reservación pagada en línea se reembolsa el total (después de confirmar la cancelación). */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void alCancelar(ReservacionService.ReservacionCancelada evento) {
        pagos.findFirstByReservacion_IdAndEstadoOrderByIdDesc(evento.idReservacion(), EstadoPago.APROBADO).ifPresent(p -> {
            try {
                reembolsar(p);
            } catch (ServicioExternoException e) {
                log.error("No se pudo reembolsar el pago {}: {}. Hágalo desde el Dashboard de Stripe.", p.getReferencia(), e.getMessage());
            }
        });
    }

    private void reembolsar(Pago p) {
        if ("Stripe".equals(p.getProveedor())) {
            p.setIdReembolso(stripe.reembolsar(p.getReferencia()));
        } else {
            p.setIdReembolso("sim_re_" + UUID.randomUUID().toString().substring(0, 8));
        }
        p.setEstado(EstadoPago.REEMBOLSADO);
        p.setFechaActualizacion(ahora());
        pagos.saveAndFlush(p);
        log.info("Pago {} reembolsado ({}).", p.getReferencia(), p.getIdReembolso());
    }

    // ------------------------------------------------------------------ webhook de Stripe

    /**
     * Eventos de Stripe (con la CLI: {@code stripe listen --forward-to localhost:9090/api/pagos/webhook}).
     * La firma {@code Stripe-Signature} se verifica con STRIPE_WEBHOOK_SECRET (HMAC-SHA256 sobre "t.cuerpo").
     */
    @Transactional
    public void procesarWebhook(byte[] cuerpo, String firma) {
        if (secretoWebhook.isBlank()) {
            throw new ReglaNegocioException("El webhook no está configurado (falta STRIPE_WEBHOOK_SECRET).");
        }
        if (!firmaValida(cuerpo, firma)) {
            throw new SolicitudInvalidaException("Stripe-Signature", "La firma del webhook no es válida.");
        }
        JsonNode evento;
        try {
            evento = json.readTree(cuerpo);
        } catch (IOException e) {
            throw new SolicitudInvalidaException("cuerpo", "El evento de Stripe no es un JSON válido.");
        }
        String tipo = evento.path("type").asText();
        JsonNode pi = evento.path("data").path("object");
        String referencia = pi.path("id").asText();
        Optional<Pago> pago = pagos.findByReferencia(referencia);
        if (pago.isEmpty() || pago.get().getEstado() != EstadoPago.PENDIENTE) {
            log.debug("Webhook {} para {} ignorado (sin pago pendiente).", tipo, referencia);
            return;
        }
        JsonNode err = pi.path("last_payment_error");
        switch (tipo) {
            case "payment_intent.succeeded" -> {
                StripeGateway.IntentoStripe detalle = stripe.obtener(referencia); // marca y últimos 4
                aprobar(pago.get(), detalle.marca(), detalle.ultimos4());
            }
            case "payment_intent.payment_failed" -> rechazar(pago.get(),
                    TarjetasPrueba.mensaje(err.path("decline_code").asText(null), err.path("code").asText(null),
                            err.path("message").asText(null)),
                    err.path("payment_method").path("card").path("brand").asText(null),
                    err.path("payment_method").path("card").path("last4").asText(null));
            default -> log.debug("Evento de Stripe no utilizado: {}", tipo);
        }
    }

    boolean firmaValida(byte[] cuerpo, String cabecera) {
        if (cabecera == null) return false;
        String t = null;
        java.util.List<String> firmas = new java.util.ArrayList<>();
        for (String parte : cabecera.split(",")) {
            String[] kv = parte.trim().split("=", 2);
            if (kv.length != 2) continue;
            if (kv[0].equals("t")) t = kv[1];
            if (kv[0].equals("v1")) firmas.add(kv[1]);
        }
        if (t == null || firmas.isEmpty()) return false;
        long marca;
        try {
            marca = Long.parseLong(t);
        } catch (NumberFormatException e) {
            return false;
        }
        long ahoraSeg = reloj.instant().getEpochSecond();
        if (Math.abs(ahoraSeg - marca) > TOLERANCIA_WEBHOOK_SEG) return false;
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secretoWebhook.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            mac.update((t + ".").getBytes(StandardCharsets.UTF_8));
            byte[] esperada = mac.doFinal(cuerpo);
            for (String f : firmas) {
                byte[] recibida;
                try {
                    recibida = HexFormat.of().parseHex(f);
                } catch (IllegalArgumentException e) {
                    continue;
                }
                if (MessageDigest.isEqual(esperada, recibida)) return true;
            }
            return false;
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    private static long centavos(BigDecimal monto) {
        return monto.setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact();
    }
}

package com.hoteles.gestion.controller;

import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.pagos.PagoService;
import com.hoteles.gestion.pagos.dto.ConfigPago;
import com.hoteles.gestion.pagos.dto.ConfirmarPagoRequest;
import com.hoteles.gestion.pagos.dto.IntentoPago;
import com.hoteles.gestion.pagos.dto.Recibo;
import com.hoteles.gestion.pagos.dto.ResultadoPago;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Checkout con Stripe (modo de prueba) o simulación local.
 * <pre>
 * GET  /api/pagos/config                               público: modo, llave publicable pk_test_, tasas e info de tarjetas de prueba
 * POST /api/pagos/reservaciones/{id}/intento           crea el PaymentIntent (o la simulación) de una reservación retenida
 * POST /api/pagos/reservaciones/{id}/confirmar         el servidor verifica con Stripe y confirma o libera la reservación
 * POST /api/pagos/reservaciones/{id}/liberar           el huésped abandona el pago: se libera la habitación
 * GET  /api/pagos/reservaciones/{id}/recibo            recibo digital
 * POST /api/pagos/webhook                              eventos de Stripe (firma verificada con STRIPE_WEBHOOK_SECRET)
 * </pre>
 */
@RestController
@RequestMapping("/api/pagos")
public class PagoController {

    private final PagoService servicio;

    public PagoController(PagoService servicio) {
        this.servicio = servicio;
    }

    @GetMapping("/config")
    public ConfigPago config() {
        return servicio.config();
    }

    @PostMapping("/reservaciones/{id}/intento")
    public IntentoPago iniciar(@PathVariable Long id) {
        return servicio.iniciar(id);
    }

    @PostMapping("/reservaciones/{id}/confirmar")
    public ResultadoPago confirmar(@PathVariable Long id, @Valid @RequestBody ConfirmarPagoRequest req) {
        return servicio.confirmar(id, req);
    }

    @PostMapping("/reservaciones/{id}/liberar")
    public ReservacionResponse liberar(@PathVariable Long id) {
        return servicio.liberar(id);
    }

    @GetMapping("/reservaciones/{id}/recibo")
    public Recibo recibo(@PathVariable Long id) {
        return servicio.recibo(id);
    }

    /** Stripe necesita el cuerpo EXACTO (bytes) para verificar la firma. */
    @PostMapping("/webhook")
    public ResponseEntity<Map<String, Boolean>> webhook(@RequestBody byte[] cuerpo,
                                                        @RequestHeader(value = "Stripe-Signature", required = false) String firma) {
        servicio.procesarWebhook(cuerpo, firma);
        return ResponseEntity.ok(Map.of("recibido", true));
    }
}

package com.hoteles.gestion.pagos;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.exception.ServicioExternoException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Cliente mínimo de la API REST de Stripe (https://api.stripe.com/v1) usando el RestClient de Spring, sin SDK:
 * crear / consultar / cancelar PaymentIntents y reembolsar. La llave secreta (sk_test_...) SOLO vive en el servidor.
 * Por seguridad este proyecto acepta únicamente llaves de MODO DE PRUEBA.
 */
@Component
public class StripeGateway {

    private static final Logger log = LoggerFactory.getLogger(StripeGateway.class);

    /** Datos del PaymentIntent que le importan al sistema. */
    public record IntentoStripe(String id, String estado, long monto, String moneda, String clientSecret,
                                Map<String, String> metadata, String codigoError, String codigoDeclinacion,
                                String mensajeError, String marca, String ultimos4) {
    }

    private final RestClient http;
    private final ObjectMapper json;
    private final boolean configurado;

    public StripeGateway(@Value("${stripe.secret-key:}") String llaveSecreta,
                         @Value("${stripe.api-url:https://api.stripe.com}") String url,
                         ObjectMapper json) {
        this.json = json;
        String llave = llaveSecreta == null ? "" : llaveSecreta.trim();
        boolean deLive = llave.startsWith("sk_live_") || llave.startsWith("rk_live_");
        if (deLive) {
            log.error("STRIPE_SECRET_KEY es una llave de PRODUCCIÓN (live). Este proyecto solo usa el modo de prueba: "
                    + "se ignora y se usará la simulación local. Use una llave sk_test_...");
        }
        this.configurado = !deLive && (llave.startsWith("sk_test_") || llave.startsWith("rk_test_"));
        SimpleClientHttpRequestFactory fabrica = new SimpleClientHttpRequestFactory();
        fabrica.setConnectTimeout(10_000);
        fabrica.setReadTimeout(30_000);
        this.http = RestClient.builder()
                .baseUrl(url)
                .requestFactory(fabrica)
                .defaultHeader("Authorization", "Bearer " + llave)
                .build();
        log.info(configurado ? "Pagos: Stripe en MODO DE PRUEBA." : "Pagos: sin STRIPE_SECRET_KEY de prueba; se usa la simulación local.");
    }

    public boolean configurado() {
        return configurado;
    }

    /** Crea un PaymentIntent solo con tarjeta. montoCentavos: 1 MXN = 100. */
    public IntentoStripe crear(long montoCentavos, String moneda, String descripcion, String correo,
                               Map<String, String> metadata, String llaveIdempotencia) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("amount", String.valueOf(montoCentavos));
        f.add("currency", moneda.toLowerCase());
        f.add("payment_method_types[]", "card");
        f.add("description", descripcion);
        if (correo != null) f.add("receipt_email", correo);
        metadata.forEach((k, v) -> f.add("metadata[" + k + "]", v));
        return leer(post("/v1/payment_intents", f, llaveIdempotencia));
    }

    /** Consulta el PaymentIntent incluyendo el último cargo (para conocer marca y últimos 4 dígitos). */
    public IntentoStripe obtener(String id) {
        JsonNode n = ejecutar(() -> http.get()
                .uri(u -> u.path("/v1/payment_intents/{id}").queryParam("expand[]", "latest_charge").build(id))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw error(res.getStatusCode().value(), new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8));
                })
                .body(JsonNode.class));
        return leer(n);
    }

    /** Cancela un PaymentIntent que ya no se cobrará (pago rechazado o retención liberada). Errores se ignoran. */
    public void cancelar(String id) {
        try {
            post("/v1/payment_intents/" + id + "/cancel", new LinkedMultiValueMap<>(), null);
        } catch (RuntimeException e) {
            log.debug("No se canceló el PaymentIntent {}: {}", id, e.getMessage());
        }
    }

    /** Reembolso total de un PaymentIntent cobrado. Devuelve el id del reembolso (re_...). */
    public String reembolsar(String idPaymentIntent) {
        MultiValueMap<String, String> f = new LinkedMultiValueMap<>();
        f.add("payment_intent", idPaymentIntent);
        f.add("reason", "requested_by_customer");
        return post("/v1/refunds", f, "reembolso-" + idPaymentIntent).path("id").asText(null);
    }

    // ------------------------------------------------------------------ apoyo

    private JsonNode post(String ruta, MultiValueMap<String, String> formulario, String llaveIdempotencia) {
        return ejecutar(() -> http.post()
                .uri(ruta)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .headers(h -> {
                    if (llaveIdempotencia != null) h.add("Idempotency-Key", llaveIdempotencia);
                })
                .body(formulario)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> {
                    throw error(res.getStatusCode().value(), new String(res.getBody().readAllBytes(), StandardCharsets.UTF_8));
                })
                .body(JsonNode.class));
    }

    private JsonNode ejecutar(java.util.function.Supplier<JsonNode> llamada) {
        if (!configurado) {
            throw new ServicioExternoException("Stripe no está configurado (falta STRIPE_SECRET_KEY de prueba).");
        }
        try {
            return llamada.get();
        } catch (ResourceAccessException e) {
            throw new ServicioExternoException("No se pudo conectar con Stripe. Revise su conexión a internet.", e);
        }
    }

    private ServicioExternoException error(int estado, String cuerpo) {
        String mensaje = "Stripe respondió con error " + estado + ".";
        try {
            JsonNode e = json.readTree(cuerpo).path("error");
            if (e.hasNonNull("message")) mensaje = "Stripe: " + e.get("message").asText();
            if (estado == 401) mensaje = "La llave secreta de Stripe no es válida. Revise STRIPE_SECRET_KEY (debe iniciar con sk_test_).";
        } catch (IOException ignorada) {
            // se usa el mensaje genérico
        }
        log.warn("Error de Stripe ({}): {}", estado, mensaje);
        return new ServicioExternoException(mensaje);
    }

    private IntentoStripe leer(JsonNode n) {
        Map<String, String> metadata = new LinkedHashMap<>();
        n.path("metadata").fields().forEachRemaining(e -> metadata.put(e.getKey(), e.getValue().asText()));
        JsonNode err = n.path("last_payment_error");
        JsonNode tarjeta = n.path("latest_charge").path("payment_method_details").path("card");
        if (tarjeta.isMissingNode() || tarjeta.isEmpty()) {
            tarjeta = err.path("payment_method").path("card");
        }
        return new IntentoStripe(n.path("id").asText(), n.path("status").asText(), n.path("amount").asLong(),
                n.path("currency").asText(), n.path("client_secret").asText(null), metadata,
                texto(err, "code"), texto(err, "decline_code"), texto(err, "message"),
                texto(tarjeta, "brand"), texto(tarjeta, "last4"));
    }

    private static String texto(JsonNode n, String campo) {
        JsonNode v = n.path(campo);
        return v.isMissingNode() || v.isNull() ? null : v.asText();
    }
}

package com.hoteles.gestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.UsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo de pago del huésped con la SIMULACIÓN de Stripe (sin llaves): retención temporal, tarjetas de prueba oficiales,
 * confirmación automática con código y recibo, rechazo que libera la habitación, permisos y firma del webhook.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=false",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_pagos;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.correo=admin@pagos.mx",
        "app.admin.password=Admin#2026",
        // se fuerza la simulación aunque la máquina tenga llaves de Stripe en sus variables de entorno
        "stripe.secret-key=",
        "stripe.publishable-key=",
        "stripe.webhook-secret=whsec_prueba_local",
        "app.uploads.dir=target/test-uploads"
})
@Transactional
class PagosApiTests {

    private static final String PASSWORD = "Huesped#2026";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    ReservacionRepository reservaciones;
    @Autowired
    PasswordEncoder encoder;

    private final LocalDate hoy = LocalDate.now(ZoneId.of("America/Mexico_City"));
    private String admin;
    private String ana;
    private String beto;

    // ---------------------------------------------------------------- apoyo

    private ResultActions enviar(String metodo, String url, String token, Object cuerpo) throws Exception {
        var req = switch (metodo) {
            case "POST" -> post(url);
            case "PATCH" -> patch(url);
            default -> get(url);
        };
        if (token != null) req.header("Authorization", token);
        if (cuerpo != null) req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo));
        return mvc.perform(req);
    }

    private JsonNode cuerpo(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private String sesion(String correo, String password) throws Exception {
        return "Bearer " + cuerpo(enviar("POST", "/api/auth/login", null, Map.of("identificador", correo, "password", password))
                .andExpect(status().isOk())).get("token").asText();
    }

    private void huesped(String nombre, String correo) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setApellidos("Prueba");
        u.setCorreo(correo);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRol(RolUsuario.HUESPED);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        usuarios.saveAndFlush(u);
    }

    private long idDe(ResultActions r) throws Exception {
        return cuerpo(r).get("id").asLong();
    }

    /** Habitación nueva (como admin) a 1,000 por noche para 2 personas. */
    private long habitacion() throws Exception {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("nombre", "Hotel Pagos " + System.nanoTime());
        h.put("direccion", "Calle 1");
        h.put("ciudad", "Toluca");
        h.put("telefono", "7221234567");
        h.put("correo", "hotel@pagos.mx");
        h.put("activo", true);
        long idHotel = idDe(enviar("POST", "/api/hoteles", admin, h).andExpect(status().isCreated()));
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("nombre", "Tipo " + System.nanoTime());
        t.put("capacidad", 2);
        t.put("descripcion", "Prueba");
        t.put("precioBase", 1000);
        long idTipo = idDe(enviar("POST", "/api/tipos-habitacion", admin, t).andExpect(status().isCreated()));
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", idHotel);
        m.put("idTipo", idTipo);
        m.put("numero", "101");
        m.put("piso", 1);
        m.put("estado", "Disponible");
        return idDe(enviar("POST", "/api/habitaciones", admin, m).andExpect(status().isCreated()));
    }

    private Map<String, Object> datos(long hab, String nombre, String correo, int desde, int hasta) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("idHabitacion", hab);
        r.put("nombreHuesped", nombre);
        r.put("correoHuesped", correo);
        r.put("huespedes", 2);
        r.put("fechaEntrada", hoy.plusDays(desde).toString());
        r.put("fechaSalida", hoy.plusDays(hasta).toString());
        return r;
    }

    @BeforeEach
    void preparar() throws Exception {
        huesped("Ana", "ana@pagos.mx");
        huesped("Beto", "beto@pagos.mx");
        admin = sesion("admin@pagos.mx", "Admin#2026");
        ana = sesion("ana@pagos.mx", PASSWORD);
        beto = sesion("beto@pagos.mx", PASSWORD);
    }

    // ---------------------------------------------------------------- pruebas

    @Test
    void configuracionPublicaEnModoSimulacion() throws Exception {
        enviar("GET", "/api/pagos/config", null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("simulacion"))
                .andExpect(jsonPath("$.publishableKey").doesNotExist())
                .andExpect(jsonPath("$.tarjetasPrueba[0].numero").value("4242424242424242"));
    }

    @Test
    void elHuespedRetieneLaHabitacionYNadieMasPuedeReservarlaMientrasPaga() throws Exception {
        long hab = habitacion();
        enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 5, 7))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente de pago"))
                .andExpect(jsonPath("$.retencionExpira").exists())
                .andExpect(jsonPath("$.codigoConfirmacion").doesNotExist())
                .andExpect(jsonPath("$.subtotal").value(2000.0))
                .andExpect(jsonPath("$.total").value(2380.0));
        // la misma habitación en fechas que se cruzan: rechazada por la retención (sin overbooking)
        enviar("POST", "/api/reservaciones", beto, datos(hab, "Beto Prueba", "beto@pagos.mx", 6, 8))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("retenida")));
        // y tampoco aparece en la disponibilidad
        enviar("GET", "/api/reservaciones/disponibilidad?entrada=" + hoy.plusDays(6) + "&salida=" + hoy.plusDays(8), null, null)
                .andExpect(jsonPath("$[*].idHabitacion", not(hasItem((int) hab))));
    }

    @Test
    void pagoAprobadoConLaTarjeta4242ConfirmaGeneraCodigoYRecibo() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        JsonNode intento = cuerpo(enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", ana, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modo").value("simulacion"))
                .andExpect(jsonPath("$.referencia", startsWith("sim_")))
                .andExpect(jsonPath("$.monto").value(2380.0)));

        enviar("POST", "/api/pagos/reservaciones/" + res + "/confirmar", ana,
                Map.of("referencia", intento.get("referencia").asText(), "tarjeta", "4242 4242 4242 4242"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("aprobado"))
                .andExpect(jsonPath("$.reservacion.estado").value("Confirmada"))
                .andExpect(jsonPath("$.reservacion.codigoConfirmacion", startsWith("HP-")))
                .andExpect(jsonPath("$.reservacion.estadoPago").value("Pagado"))
                .andExpect(jsonPath("$.recibo.numeroRecibo", startsWith("REC-")))
                .andExpect(jsonPath("$.recibo.metodoPago", containsString("4242")))
                .andExpect(jsonPath("$.recibo.total").value(2380.0));

        enviar("GET", "/api/pagos/reservaciones/" + res + "/recibo", ana, null).andExpect(status().isOk());
        // el recibo de Ana no lo puede ver otro huésped
        enviar("GET", "/api/pagos/reservaciones/" + res + "/recibo", beto, null).andExpect(status().isForbidden());
        // ya pagada: no se puede volver a cobrar
        enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", ana, null).andExpect(status().isConflict());
    }

    @Test
    void pagoRechazadoMuestraElMotivoYLiberaLaHabitacion() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        String ref = cuerpo(enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", ana, null)).get("referencia").asText();

        enviar("POST", "/api/pagos/reservaciones/" + res + "/confirmar", ana, Map.of("referencia", ref, "tarjeta", "4000000000009995"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value("rechazado"))
                .andExpect(jsonPath("$.mensaje", containsString("fondos suficientes")))
                .andExpect(jsonPath("$.reservacion.estado").value("Pago rechazado"));
        // la habitación quedó libre para otra persona
        enviar("POST", "/api/reservaciones", beto, datos(hab, "Beto Prueba", "beto@pagos.mx", 3, 5)).andExpect(status().isCreated());
    }

    @Test
    void enSimulacionSoloSeAceptanTarjetasDePrueba() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 4)));
        String ref = cuerpo(enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", ana, null)).get("referencia").asText();
        enviar("POST", "/api/pagos/reservaciones/" + res + "/confirmar", ana, Map.of("referencia", ref, "tarjeta", "4111 1111 1111 1112"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.tarjeta").exists());
        enviar("GET", "/api/reservaciones/" + res, ana, null).andExpect(jsonPath("$.estado").value("Pendiente de pago"));
    }

    @Test
    void unaRetencionVencidaNoBloqueaNiSePuedePagar() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        reservaciones.findById(res).ifPresent(r -> r.setRetencionExpira(LocalDateTime.now(ZoneId.of("America/Mexico_City")).minusHours(1)));
        reservaciones.flush();

        enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", ana, null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("terminó")));
        enviar("POST", "/api/reservaciones", beto, datos(hab, "Beto Prueba", "beto@pagos.mx", 3, 5)).andExpect(status().isCreated());
    }

    @Test
    void abandonarElPagoLiberaLaHabitacion() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        enviar("POST", "/api/pagos/reservaciones/" + res + "/liberar", ana, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Expirada"));
        enviar("POST", "/api/reservaciones", beto, datos(hab, "Beto Prueba", "beto@pagos.mx", 3, 5)).andExpect(status().isCreated());
    }

    @Test
    void otroHuespedNoPuedePagarNiVerLaReservacionAjena() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        enviar("POST", "/api/pagos/reservaciones/" + res + "/intento", beto, null).andExpect(status().isForbidden());
        enviar("GET", "/api/reservaciones/" + res, beto, null).andExpect(status().isForbidden());
        // y el huésped no puede confirmar ni hacer check-in él mismo
        enviar("PATCH", "/api/reservaciones/" + res + "/confirmar", ana, null).andExpect(status().isForbidden());
        enviar("PATCH", "/api/reservaciones/" + res + "/check-in", ana, null).andExpect(status().isForbidden());
    }

    @Test
    void elAdministradorConfirmaUnaReservacionPendiente() throws Exception {
        long hab = habitacion();
        long res = idDe(enviar("POST", "/api/reservaciones", ana, datos(hab, "Ana Prueba", "ana@pagos.mx", 3, 5)));
        enviar("PATCH", "/api/reservaciones/" + res + "/confirmar", admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Confirmada"))
                .andExpect(jsonPath("$.codigoConfirmacion", startsWith("HP-")));
    }

    @Test
    void elWebhookRechazaFirmasInvalidasYAceptaLasDeStripe() throws Exception {
        String evento = "{\"type\":\"payment_intent.succeeded\",\"data\":{\"object\":{\"id\":\"pi_inexistente\"}}}";
        mvc.perform(post("/api/pagos/webhook").contentType(MediaType.APPLICATION_JSON).content(evento)
                        .header("Stripe-Signature", "t=1,v1=abc"))
                .andExpect(status().isBadRequest());

        long t = java.time.Instant.now().getEpochSecond();
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec("whsec_prueba_local".getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        String firma = HexFormat.of().formatHex(mac.doFinal((t + "." + evento).getBytes(StandardCharsets.UTF_8)));
        mvc.perform(post("/api/pagos/webhook").contentType(MediaType.APPLICATION_JSON).content(evento)
                        .header("Stripe-Signature", "t=" + t + ",v1=" + firma))
                .andExpect(status().isOk()).andExpect(jsonPath("$.recibido").value(true));
    }
}

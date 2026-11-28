package com.hoteles.gestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.entity.RegistroHuesped;
import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.recepcion.RecepcionService;
import com.hoteles.gestion.repository.RegistroHuespedRepository;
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

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Flujo de llegada y recepción con los 4 roles (sesiones JWT reales):
 * registro «Pendiente de pago» → verificación del código → asignación de habitación lista → pago → check-in → check-out
 * → limpieza → disponible; máquina de estados, expiración por falta de pago, permisos y configuración.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=false",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_recepcion;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.correo=admin@recepcion.mx",
        "app.admin.password=Admin#2026",
        "stripe.secret-key=",
        "stripe.publishable-key=",
        "app.uploads.dir=target/test-uploads"
})
@Transactional
class RecepcionApiTests {

    private static final String PASSWORD = "Prueba#2026";

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @Autowired
    UsuarioRepository usuarios;
    @Autowired
    RegistroHuespedRepository registros;
    @Autowired
    RecepcionService recepcion;
    @Autowired
    PasswordEncoder encoder;

    private String admin;
    private String recepcionista;
    private String gerente;
    private String huesped;
    private long idHotel;
    private long lista;      // habitación Disponible (lista)
    private long sucia;      // habitación en Limpieza

    // ---------------------------------------------------------------- apoyo

    private ResultActions enviar(String metodo, String url, String token, Object cuerpo) throws Exception {
        var req = switch (metodo) {
            case "POST" -> post(url);
            case "PATCH" -> patch(url);
            case "PUT" -> put(url);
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

    private void cuenta(String correo, RolUsuario rol) {
        Usuario u = new Usuario();
        u.setNombre(rol.getEtiqueta());
        u.setApellidos("Prueba");
        u.setCorreo(correo);
        u.setPasswordHash(encoder.encode(PASSWORD));
        u.setRol(rol);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        usuarios.saveAndFlush(u);
    }

    private long id(ResultActions r) throws Exception {
        return cuerpo(r).get("id").asLong();
    }

    private long habitacion(long hotel, long tipo, String numero, String estado) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", hotel);
        m.put("idTipo", tipo);
        m.put("numero", numero);
        m.put("piso", 1);
        m.put("estado", estado);
        return id(enviar("POST", "/api/habitaciones", admin, m).andExpect(status().isCreated()));
    }

    private Map<String, Object> llegada(int personas, int noches) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", idHotel);
        m.put("huespedes", personas);
        m.put("noches", noches);
        m.put("tipoSolicitado", "Doble Recepción");
        return m;
    }

    @BeforeEach
    void preparar() throws Exception {
        cuenta("laura@recepcion.mx", RolUsuario.RECEPCIONISTA);
        cuenta("ricardo@recepcion.mx", RolUsuario.GERENTE);
        cuenta("ana@correo.mx", RolUsuario.HUESPED);
        admin = sesion("admin@recepcion.mx", "Admin#2026");
        recepcionista = sesion("laura@recepcion.mx", PASSWORD);
        gerente = sesion("ricardo@recepcion.mx", PASSWORD);
        huesped = sesion("ana@correo.mx", PASSWORD);

        Map<String, Object> h = new LinkedHashMap<>();
        h.put("nombre", "Hotel Recepción " + System.nanoTime());
        h.put("direccion", "Calle 1");
        h.put("ciudad", "Toluca");
        h.put("telefono", "7221234567");
        h.put("correo", "hotel@recepcion.mx");
        h.put("activo", true);
        idHotel = id(enviar("POST", "/api/hoteles", admin, h).andExpect(status().isCreated()));
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("nombre", "Doble Recepción");
        t.put("capacidad", 2);
        t.put("descripcion", "Prueba");
        t.put("precioBase", 1000);
        long idTipo = id(enviar("POST", "/api/tipos-habitacion", admin, t).andExpect(status().isCreated()));
        lista = habitacion(idHotel, idTipo, "101", "Disponible");
        sucia = habitacion(idHotel, idTipo, "102", "Limpieza");
    }

    // ---------------------------------------------------------------- pruebas

    @Test
    void flujoCompletoDeLlegadaHastaQueLaHabitacionQuedaLista() throws Exception {
        // 1. el huésped se registra desde su cuenta: nace Pendiente de pago y empieza a contar el tiempo
        JsonNode g = cuerpo(enviar("POST", "/api/llegadas", huesped, llegada(2, 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estado").value("Pendiente de pago"))
                .andExpect(jsonPath("$.codigo", startsWith("LLG-")))
                .andExpect(jsonPath("$.origen").value("Autorregistro"))
                .andExpect(jsonPath("$.correoHuesped").value("ana@correo.mx"))
                .andExpect(jsonPath("$.fechaRegistro").exists())
                .andExpect(jsonPath("$.semaforo").value("VERDE")));
        long id = g.get("id").asLong();
        String codigo = g.get("codigo").asText();
        // no puede tener dos registros activos
        enviar("POST", "/api/llegadas", huesped, llegada(1, 1)).andExpect(status().isConflict());

        // 2. recepción valida el código y ve solo habitaciones listas (la de limpieza aparte)
        enviar("GET", "/api/recepcion/buscar?codigo=" + codigo.toLowerCase(), recepcionista, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.tipo").value("REGISTRO"))
                .andExpect(jsonPath("$.registro.acciones", hasItem("asignar")));
        enviar("GET", "/api/recepcion/registros/" + id + "/habitaciones", recepcionista, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listas[*].idHabitacion", contains((int) lista)))
                .andExpect(jsonPath("$.enLimpieza[*].idHabitacion", contains((int) sucia)));
        // sin pago no hay check-in; sin habitación no hay pago; una habitación en limpieza no se asigna
        enviar("PATCH", "/api/recepcion/registros/" + id + "/check-in", recepcionista, null).andExpect(status().isConflict());
        enviar("PATCH", "/api/recepcion/registros/" + id + "/pago", recepcionista, Map.of("metodo", "Efectivo"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("Asigne primero")));
        enviar("PATCH", "/api/recepcion/registros/" + id + "/asignar", recepcionista, Map.of("idHabitacion", sucia))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("no está lista")));

        // 3. asignar: se crea la reservación de origen Recepción y la habitación queda Reservada
        enviar("PATCH", "/api/recepcion/registros/" + id + "/asignar", recepcionista, Map.of("idHabitacion", lista))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Pendiente de pago"))
                .andExpect(jsonPath("$.numeroHabitacion").value("101"))
                .andExpect(jsonPath("$.folio", startsWith("RES-")))
                .andExpect(jsonPath("$.acciones", hasItems("pagar", "liberar")));
        enviar("GET", "/api/habitaciones/" + lista, null, null).andExpect(jsonPath("$.estado").value("Reservada"));

        // 4. pago en mostrador: Pagado y la reservación queda Confirmada con su código
        enviar("PATCH", "/api/recepcion/registros/" + id + "/pago", recepcionista, Map.of("metodo", "Efectivo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Pagado"))
                .andExpect(jsonPath("$.codigoConfirmacion", startsWith("HP-")))
                .andExpect(jsonPath("$.montoPagado").value(2380.0)); // 2 noches × 1,000 + IVA 16 % + ISH 3 %
        enviar("PATCH", "/api/recepcion/registros/" + id + "/pago", recepcionista, Map.of("metodo", "Efectivo"))
                .andExpect(status().isConflict()); // máquina de estados: Pagado → Pagado no existe

        // 5. check-in: Hospedado y la habitación Ocupada; se mide la espera en recepción
        enviar("PATCH", "/api/recepcion/registros/" + id + "/check-in", recepcionista, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estado").value("Hospedado"))
                .andExpect(jsonPath("$.minutosEsperaRecepcion").isNumber());
        enviar("GET", "/api/habitaciones/" + lista, null, null).andExpect(jsonPath("$.estado").value("Ocupada"));
        enviar("GET", "/api/recepcion/tablero", recepcionista, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.indicadores.hospedados").value(1))
                .andExpect(jsonPath("$.indicadores.checkInsHoy").value(1));

        // 6. check-out: Finalizado y la habitación pasa a Limpieza; después recepción la marca Disponible
        enviar("PATCH", "/api/recepcion/registros/" + id + "/check-out", recepcionista, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Finalizado"));
        enviar("GET", "/api/habitaciones/" + lista, null, null).andExpect(jsonPath("$.estado").value("Limpieza"));
        enviar("PATCH", "/api/recepcion/habitaciones/" + lista + "/estado", recepcionista, Map.of("estado", "Ocupada"))
                .andExpect(status().isConflict()); // Ocupada solo la pone el check-in
        enviar("PATCH", "/api/recepcion/habitaciones/" + lista + "/estado", recepcionista, Map.of("estado", "Disponible"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Disponible"));
        // el huésped ve su historial
        enviar("GET", "/api/llegadas/mias", huesped, null).andExpect(jsonPath("$[0].estado").value("Finalizado"));
    }

    @Test
    void recepcionCapturaUnaLlegadaSinCuentaYCancelarLiberaLaHabitacion() throws Exception {
        Map<String, Object> req = llegada(1, 1);
        req.put("tipoSolicitado", "");
        enviar("POST", "/api/recepcion/registros", recepcionista, req)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.nombreHuesped").exists());
        req.put("nombreHuesped", "Pedro Walk-in");
        req.put("correoHuesped", "pedro@correo.mx");
        JsonNode g = cuerpo(enviar("POST", "/api/recepcion/registros", recepcionista, req)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.origen").value("Recepción"))
                .andExpect(jsonPath("$.estado").value("Pendiente de pago")));
        long id = g.get("id").asLong();
        enviar("PATCH", "/api/recepcion/registros/" + id + "/asignar", recepcionista, Map.of("idHabitacion", lista)).andExpect(status().isOk());
        // otra persona no puede reservar hoy esa habitación (está asignada)
        enviar("GET", "/api/reservaciones/disponibilidad?entrada=" + java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City"))
                + "&salida=" + java.time.LocalDate.now(java.time.ZoneId.of("America/Mexico_City")).plusDays(1), null, null)
                .andExpect(jsonPath("$[*].idHabitacion", not(hasItem((int) lista))));
        enviar("PATCH", "/api/recepcion/registros/" + id + "/cancelar", recepcionista, Map.of("motivo", "Cambió de planes"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Cancelado"));
        enviar("GET", "/api/habitaciones/" + lista, null, null).andExpect(jsonPath("$.estado").value("Disponible"));
        // un registro cancelado ya no cambia
        enviar("PATCH", "/api/recepcion/registros/" + id + "/asignar", recepcionista, Map.of("idHabitacion", lista))
                .andExpect(status().isConflict());
    }

    @Test
    void sinPagoDentroDelLimiteElRegistroExpiraYLiberaLaHabitacion() throws Exception {
        long id = id(enviar("POST", "/api/llegadas", huesped, llegada(2, 1)).andExpect(status().isCreated()));
        enviar("PATCH", "/api/recepcion/registros/" + id + "/asignar", recepcionista, Map.of("idHabitacion", lista)).andExpect(status().isOk());
        RegistroHuesped g = registros.findById(id).orElseThrow();
        g.setLimitePago(LocalDateTime.now(java.time.ZoneId.of("America/Mexico_City")).minusMinutes(1));
        registros.saveAndFlush(g);
        recepcion.expirarRegistros();
        enviar("GET", "/api/llegadas/" + g.getCodigo(), huesped, null).andExpect(jsonPath("$.estado").value("Expirado"));
        enviar("GET", "/api/habitaciones/" + lista, null, null).andExpect(jsonPath("$.estado").value("Disponible"));
    }

    @Test
    void permisosPorRol() throws Exception {
        // huésped y gerente no operan recepción; el huésped no ve registros ajenos
        enviar("GET", "/api/recepcion/tablero", huesped, null).andExpect(status().isForbidden());
        enviar("GET", "/api/recepcion/tablero", gerente, null).andExpect(status().isForbidden());
        enviar("POST", "/api/llegadas", gerente, llegada(1, 1)).andExpect(status().isForbidden());
        long ajeno = id(enviar("POST", "/api/recepcion/registros", recepcionista,
                new LinkedHashMap<>(Map.of("idHotel", idHotel, "huespedes", 1, "noches", 1, "nombreHuesped", "Otro", "correoHuesped", "otro@correo.mx")))
                .andExpect(status().isCreated()));
        String codigoAjeno = registros.findById(ajeno).orElseThrow().getCodigo();
        enviar("GET", "/api/llegadas/" + codigoAjeno, huesped, null).andExpect(status().isForbidden());
        // recepcionista: no administra usuarios, configuración, catálogo ni reportes
        enviar("GET", "/api/usuarios", recepcionista, null).andExpect(status().isForbidden());
        enviar("GET", "/api/admin/configuracion", recepcionista, null).andExpect(status().isForbidden());
        enviar("GET", "/api/admin/reportes", recepcionista, null).andExpect(status().isForbidden());
        enviar("GET", "/api/gerencia/analitica", recepcionista, null).andExpect(status().isForbidden());
        enviar("POST", "/api/hoteles", recepcionista, Map.of("nombre", "X")).andExpect(status().isForbidden());
        // gerente: analítica y reportes sí; operación no
        enviar("GET", "/api/gerencia/analitica", gerente, null).andExpect(status().isOk());
        enviar("GET", "/api/admin/reportes", gerente, null).andExpect(status().isOk());
        enviar("PATCH", "/api/reservaciones/1/check-in", gerente, null).andExpect(status().isForbidden());
        enviar("GET", "/api/usuarios", gerente, null).andExpect(status().isForbidden());
        enviar("GET", "/api/reservaciones", gerente, null).andExpect(status().isOk()); // ve todas (solo lectura)
        // el administrador puede todo
        enviar("GET", "/api/recepcion/tablero", admin, null).andExpect(status().isOk());
        enviar("GET", "/api/gerencia/analitica", admin, null).andExpect(status().isOk());
    }

    @Test
    void administradorDaDeAltaPersonalYCambiaLaConfiguracion() throws Exception {
        Map<String, Object> nuevo = new LinkedHashMap<>();
        nuevo.put("nombre", "Sofía");
        nuevo.put("apellidos", "Recepción");
        nuevo.put("correo", "sofia@recepcion.mx");
        nuevo.put("telefono", "");
        nuevo.put("password", "Recepcion#2026");
        nuevo.put("rol", "RECEPCIONISTA");
        enviar("POST", "/api/usuarios/personal", admin, nuevo)
                .andExpect(status().isCreated()).andExpect(jsonPath("$.rol").value("RECEPCIONISTA"))
                .andExpect(jsonPath("$.rolEtiqueta").value("Recepcionista"));
        nuevo.put("correo", "otro@recepcion.mx");
        nuevo.put("rol", "HUESPED");
        enviar("POST", "/api/usuarios/personal", admin, nuevo).andExpect(status().isBadRequest());

        enviar("GET", "/api/admin/configuracion", admin, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$[*].clave", hasItem("recepcion.minutos-tolerancia-pago")));
        enviar("PUT", "/api/admin/configuracion/recepcion.minutos-tolerancia-pago", admin, Map.of("valor", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.valor").value(10)).andExpect(jsonPath("$.personalizado").value(true));
        enviar("PUT", "/api/admin/configuracion/recepcion.minutos-tolerancia-pago", admin, Map.of("valor", "0"))
                .andExpect(status().isBadRequest());
        enviar("PUT", "/api/admin/configuracion/no.existe", admin, Map.of("valor", "1")).andExpect(status().isNotFound());
        // la tolerancia nueva se usa en el tablero de recepción
        enviar("GET", "/api/recepcion/tablero", recepcionista, null).andExpect(jsonPath("$.indicadores.toleranciaMinutos").value(10));
        enviar("GET", "/api/admin/configuracion/estados", admin, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.huesped['Pendiente de pago']", hasItem("Pagado")));
    }
}

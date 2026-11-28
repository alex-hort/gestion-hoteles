package com.hoteles.gestion;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Pruebas de integración de las reglas de negocio de la práctica
 * (usa la base de datos H2 en memoria; cada prueba se revierte al terminar).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=false",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_db;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
/* Las reglas de negocio se prueban como administrador; los permisos por rol están en AutenticacionApiTests. */
@WithMockUser(roles = "ADMIN")
class GestionHotelesApiTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    // ---------- utilidades ----------

    private ResultActions enviar(String metodo, String url, Object cuerpo) throws Exception {
        var req = switch (metodo) {
            case "POST" -> post(url);
            case "PUT" -> put(url);
            default -> throw new IllegalArgumentException(metodo);
        };
        return mvc.perform(req.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private Map<String, Object> hotelValido(String nombre) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", nombre);
        m.put("direccion", "Calle 1 #10");
        m.put("ciudad", "Toluca");
        m.put("telefono", "7221234567");
        m.put("correo", "hotel@ejemplo.mx");
        m.put("activo", true);
        return m;
    }

    private Map<String, Object> tipoValido(String nombre) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", nombre);
        m.put("capacidad", 2);
        m.put("descripcion", "Habitación de prueba");
        m.put("precioBase", 1000.50);
        return m;
    }

    private Map<String, Object> habitacion(long idHotel, long idTipo, String numero, String estado) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", idHotel);
        m.put("idTipo", idTipo);
        m.put("numero", numero);
        m.put("piso", 1);
        m.put("estado", estado);
        return m;
    }

    private long crearHotel(String nombre, boolean activo) throws Exception {
        Map<String, Object> h = hotelValido(nombre);
        h.put("activo", activo);
        String r = enviar("POST", "/api/hoteles", h).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(r).get("id").asLong();
    }

    private long crearTipo(String nombre, int capacidad) throws Exception {
        Map<String, Object> t = tipoValido(nombre);
        t.put("capacidad", capacidad);
        String r = enviar("POST", "/api/tipos-habitacion", t).andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(r).get("id").asLong();
    }

    private long crearHabitacion(long idHotel, long idTipo, String numero, String estado) throws Exception {
        String r = enviar("POST", "/api/habitaciones", habitacion(idHotel, idTipo, numero, estado))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return json.readTree(r).get("id").asLong();
    }

    // ---------- CRUD de hoteles ----------

    @Test
    void registraYConsultaUnHotel() throws Exception {
        long id = crearHotel("Hotel Paraíso", true);
        mvc.perform(get("/api/hoteles/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nombre", is("Hotel Paraíso")))
                .andExpect(jsonPath("$.activo", is(true)));
        mvc.perform(get("/api/hoteles")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void rechazaHotelConDatosVaciosOInvalidos() throws Exception {
        Map<String, Object> h = hotelValido("");
        h.put("direccion", "  ");
        h.put("telefono", "123");
        h.put("correo", "correo-sin-arroba");
        enviar("POST", "/api/hoteles", h)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre", is("El nombre del hotel es obligatorio")))
                .andExpect(jsonPath("$.errores.direccion", is("La dirección es obligatoria")))
                .andExpect(jsonPath("$.errores.telefono", containsString("no es válido")))
                .andExpect(jsonPath("$.errores.correo", containsString("formato incorrecto")));
    }

    @Test
    void noEliminaHotelConHabitacionesPeroSiPuedeMarcarloInactivo() throws Exception {
        long hotel = crearHotel("Hotel con cuartos", true);
        long tipo = crearTipo("Doble", 2);
        crearHabitacion(hotel, tipo, "101", "Disponible");

        mvc.perform(delete("/api/hoteles/" + hotel))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("habitación asociada")));

        mvc.perform(patch("/api/hoteles/" + hotel + "/activo").param("valor", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.activo", is(false)));
    }

    @Test
    void eliminaHotelSinHabitaciones() throws Exception {
        long hotel = crearHotel("Hotel vacío", true);
        mvc.perform(delete("/api/hoteles/" + hotel)).andExpect(status().isNoContent());
        mvc.perform(get("/api/hoteles/" + hotel)).andExpect(status().isNotFound());
    }

    // ---------- CRUD de tipos de habitación ----------

    @Test
    void rechazaTipoConCapacidadCeroPrecioNegativoOVacio() throws Exception {
        Map<String, Object> t = tipoValido("");
        t.put("capacidad", 0);
        t.put("precioBase", -5);
        enviar("POST", "/api/tipos-habitacion", t)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.nombre", is("El nombre del tipo de habitación es obligatorio")))
                .andExpect(jsonPath("$.errores.capacidad", is("La capacidad debe ser mayor que cero")))
                .andExpect(jsonPath("$.errores.precioBase", is("El precio base no puede ser negativo")));

        Map<String, Object> sinPrecio = tipoValido("Sin precio");
        sinPrecio.remove("precioBase");
        enviar("POST", "/api/tipos-habitacion", sinPrecio)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.precioBase", is("El precio base es obligatorio")));
    }

    @Test
    void noEliminaTipoUtilizadoPorUnaHabitacion() throws Exception {
        long hotel = crearHotel("H", true);
        long tipo = crearTipo("Suite", 3);
        crearHabitacion(hotel, tipo, "301", "Disponible");
        mvc.perform(delete("/api/tipos-habitacion/" + tipo))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("lo utilizan")));
    }

    // ---------- CRUD de habitaciones ----------

    @Test
    void numeroDeHabitacionSePuedeRepetirEnOtroHotelPeroNoEnElMismo() throws Exception {
        long paraiso = crearHotel("Hotel Paraíso", true);
        long ejecutivo = crearHotel("Hotel Paraíso Ejecutivo", true);
        long tipo = crearTipo("Sencilla", 1);

        crearHabitacion(paraiso, tipo, "101", "Disponible");
        crearHabitacion(ejecutivo, tipo, "101", "Disponible");           // permitido

        enviar("POST", "/api/habitaciones", habitacion(paraiso, tipo, "101", "Disponible"))   // no permitido
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("Ya existe la habitación 101")));
    }

    @Test
    void validaHotelTipoPisoYEstado() throws Exception {
        long hotel = crearHotel("H", true);
        long tipo = crearTipo("T", 2);

        enviar("POST", "/api/habitaciones", habitacion(9999, tipo, "1", "Disponible"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.idHotel", is("El hotel seleccionado no existe.")));
        enviar("POST", "/api/habitaciones", habitacion(hotel, 9999, "1", "Disponible"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.idTipo", is("El tipo de habitación seleccionado no existe.")));
        enviar("POST", "/api/habitaciones", habitacion(hotel, tipo, " ", "Disponible"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.numero", is("El número de habitación es obligatorio")));

        Map<String, Object> pisoMalo = habitacion(hotel, tipo, "2", "Disponible");
        pisoMalo.put("piso", -1);
        enviar("POST", "/api/habitaciones", pisoMalo)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.piso", containsString("no es válido")));

        enviar("POST", "/api/habitaciones", habitacion(hotel, tipo, "3", "Reservada"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.estado", containsString("Estado no permitido")));
    }

    @Test
    void eliminarHabitacionInexistenteDevuelve404() throws Exception {
        mvc.perform(delete("/api/habitaciones/123456"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje", containsString("no existe")));
    }

    @Test
    void noPermiteCrearHabitacionesEnUnHotelInactivo() throws Exception {
        long inactivo = crearHotel("Hotel cerrado", false);
        long tipo = crearTipo("T", 2);
        enviar("POST", "/api/habitaciones", habitacion(inactivo, tipo, "1", "Disponible"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje", containsString("inactivo")));
    }

    // ---------- Consultas (historias 4 y 5 + opcional) ----------

    @Test
    void consultaDeDisponiblesExcluyeOcupadasMantenimientoYHotelesInactivos() throws Exception {
        long activo = crearHotel("Hotel A", true);
        long tipo = crearTipo("Doble", 2);
        long grande = crearTipo("Familiar", 4);
        crearHabitacion(activo, tipo, "101", "Disponible");
        crearHabitacion(activo, tipo, "102", "Ocupada");
        crearHabitacion(activo, tipo, "103", "Mantenimiento");
        crearHabitacion(activo, grande, "104", "Disponible");

        // una habitación disponible que pertenece a un hotel que luego se desactiva
        long luego = crearHotel("Hotel B", true);
        crearHabitacion(luego, tipo, "101", "Disponible");
        mvc.perform(patch("/api/hoteles/" + luego + "/activo").param("valor", "false")).andExpect(status().isOk());

        mvc.perform(get("/api/consultas/habitaciones-disponibles"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[*].hotel", everyItem(is("Hotel A"))))
                .andExpect(jsonPath("$[*].habitacion", contains("101", "104")));

        // filtro opcional por capacidad mínima
        mvc.perform(get("/api/consultas/habitaciones-disponibles").param("capacidad", "3"))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].tipo", is("Familiar")));
    }

    @Test
    void consultaPorHotelYTipoVieneOrdenadaYTraeEstado() throws Exception {
        long b = crearHotel("B Hotel", true);
        long a = crearHotel("A Hotel", true);
        long tipo = crearTipo("Doble", 2);
        crearHabitacion(b, tipo, "101", "Ocupada");
        crearHabitacion(a, tipo, "202", "Disponible");
        crearHabitacion(a, tipo, "201", "Mantenimiento");

        String r = mvc.perform(get("/api/consultas/habitaciones-por-hotel-y-tipo"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode filas = json.readTree(r);
        org.junit.jupiter.api.Assertions.assertEquals(3, filas.size());
        org.junit.jupiter.api.Assertions.assertEquals("A Hotel", filas.get(0).get("hotel").asText());
        org.junit.jupiter.api.Assertions.assertEquals("201", filas.get(0).get("habitacion").asText());
        org.junit.jupiter.api.Assertions.assertEquals("Mantenimiento", filas.get(0).get("estado").asText());
        org.junit.jupiter.api.Assertions.assertEquals("B Hotel", filas.get(2).get("hotel").asText());
    }

    @Test
    void consultaOpcionalCuentaDisponiblesPorHotel() throws Exception {
        long a = crearHotel("Hotel A", true);
        long tipo = crearTipo("Doble", 2);
        crearHabitacion(a, tipo, "1", "Disponible");
        crearHabitacion(a, tipo, "2", "Disponible");
        crearHabitacion(a, tipo, "3", "Ocupada");

        mvc.perform(get("/api/consultas/disponibles-por-hotel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].hotel", is("Hotel A")))
                .andExpect(jsonPath("$[0].habitacionesDisponibles", is(2)));
    }
}

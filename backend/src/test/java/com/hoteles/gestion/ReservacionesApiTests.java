package com.hoteles.gestion;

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

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Reglas de negocio de las reservaciones (H2 en memoria; cada prueba se revierte). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=false",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_reservaciones;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
/* Las reglas de negocio se prueban como administrador; los permisos por rol están en AutenticacionApiTests. */
@WithMockUser(roles = "ADMIN")
class ReservacionesApiTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;

    private final LocalDate hoy = LocalDate.now(ZoneId.of("America/Mexico_City"));

    private ResultActions post(String url, Object cuerpo) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(url)
                .contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private long id(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }

    private long hotel(boolean activo) throws Exception {
        Map<String, Object> h = new LinkedHashMap<>();
        h.put("nombre", "Hotel Prueba " + System.nanoTime());
        h.put("direccion", "Calle 1");
        h.put("ciudad", "Toluca");
        h.put("telefono", "7221234567");
        h.put("correo", "hotel@prueba.mx");
        h.put("activo", activo);
        return id(post("/api/hoteles", h).andExpect(status().isCreated()));
    }

    private long tipo(int capacidad, double precio) throws Exception {
        Map<String, Object> t = new LinkedHashMap<>();
        t.put("nombre", "Tipo " + System.nanoTime());
        t.put("capacidad", capacidad);
        t.put("descripcion", "Tipo de prueba");
        t.put("precioBase", precio);
        return id(post("/api/tipos-habitacion", t).andExpect(status().isCreated()));
    }

    private long habitacion(long idHotel, long idTipo, String numero, String estado) throws Exception {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", idHotel);
        m.put("idTipo", idTipo);
        m.put("numero", numero);
        m.put("piso", 1);
        m.put("estado", estado);
        return id(post("/api/habitaciones", m).andExpect(status().isCreated()));
    }

    private Map<String, Object> reservacion(long idHabitacion, int huespedes, LocalDate entrada, LocalDate salida) {
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("idHabitacion", idHabitacion);
        r.put("nombreHuesped", "Juan Pérez");
        r.put("correoHuesped", "juan.perez@correo.mx");
        r.put("telefonoHuesped", "");
        r.put("huespedes", huespedes);
        r.put("fechaEntrada", entrada.toString());
        r.put("fechaSalida", salida.toString());
        return r;
    }

    @Test
    void registraReservacionYCalculaNochesYTotal() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1250), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 2, hoy.plusDays(3), hoy.plusDays(6)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.folio", startsWith("RES-")))
                .andExpect(jsonPath("$.noches").value(3))
                .andExpect(jsonPath("$.subtotal").value(3750.0))
                // impuestos: IVA 16 % + ISH 3 % = 19 % de 3,750 = 712.50
                .andExpect(jsonPath("$.impuestos").value(712.5))
                .andExpect(jsonPath("$.total").value(4462.5))
                // registrada por el administrador: queda confirmada (cobro en recepción) con código de confirmación
                .andExpect(jsonPath("$.estado").value("Confirmada"))
                .andExpect(jsonPath("$.codigoConfirmacion", startsWith("HP-")))
                .andExpect(jsonPath("$.estadoPago").value("En recepción"))
                .andExpect(jsonPath("$.origen").value("Manual"));
    }

    @Test
    void rechazaFechasInvalidas() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 2, hoy.plusDays(5), hoy.plusDays(5)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.fechaSalida").exists());
        post("/api/reservaciones", reservacion(hab, 2, hoy.minusDays(1), hoy.plusDays(2)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.fechaEntrada").exists());
    }

    @Test
    void rechazaMasHuespedesQueLaCapacidad() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 3, hoy.plusDays(1), hoy.plusDays(2)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.huespedes").exists());
    }

    @Test
    void noPermiteReservacionesQueSeCrucen() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(10), hoy.plusDays(13))).andExpect(status().isCreated());
        // se cruza con la anterior
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(12), hoy.plusDays(15)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("ya está reservada")));
        // empieza justo el día de salida de la anterior: sí se permite
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(13), hoy.plusDays(14))).andExpect(status().isCreated());
    }

    @Test
    void noReservaEnMantenimientoNiEnHotelInactivo() throws Exception {
        long t = tipo(2, 1000);
        long enMantenimiento = habitacion(hotel(true), t, "101", "Mantenimiento");
        post("/api/reservaciones", reservacion(enMantenimiento, 1, hoy.plusDays(1), hoy.plusDays(2))).andExpect(status().isConflict());

        long hotelInactivo = hotel(true);
        long hab = habitacion(hotelInactivo, t, "102", "Disponible");
        mvc.perform(patch("/api/hoteles/" + hotelInactivo + "/activo").param("valor", "false")).andExpect(status().isOk());
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(1), hoy.plusDays(2)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("inactivo")));
    }

    @Test
    void checkInOcupaLaHabitacionYCheckOutLaDejaEnLimpieza() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        long res = id(post("/api/reservaciones", reservacion(hab, 2, hoy, hoy.plusDays(2))).andExpect(status().isCreated()));
        // reservar no ocupa la habitación: se ocupa hasta que el huésped llega (check-in)
        mvc.perform(get("/api/habitaciones/" + hab)).andExpect(jsonPath("$.estado").value("Disponible"));
        mvc.perform(patch("/api/reservaciones/" + res + "/check-in"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Hospedada"));
        mvc.perform(get("/api/habitaciones/" + hab)).andExpect(jsonPath("$.estado").value("Ocupada"));
        // no se puede hacer check-in dos veces
        mvc.perform(patch("/api/reservaciones/" + res + "/check-in")).andExpect(status().isConflict());

        mvc.perform(patch("/api/reservaciones/" + res + "/check-out"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Finalizada"));
        // al salir el huésped la habitación queda en Limpieza (no se ofrece como lista hasta que se marque Disponible)
        mvc.perform(get("/api/habitaciones/" + hab)).andExpect(jsonPath("$.estado").value("Limpieza"));
        mvc.perform(patch("/api/recepcion/habitaciones/" + hab + "/estado").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estado\":\"Disponible\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Disponible"));
        mvc.perform(get("/api/habitaciones/" + hab)).andExpect(jsonPath("$.estado").value("Disponible"));
        // una reservación finalizada ya no se puede cancelar
        mvc.perform(patch("/api/reservaciones/" + res + "/cancelar")).andExpect(status().isConflict());
    }

    @Test
    void cancelarLiberaLasFechas() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        long res = id(post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(4), hoy.plusDays(6))).andExpect(status().isCreated()));
        mvc.perform(patch("/api/reservaciones/" + res + "/cancelar")).andExpect(jsonPath("$.estado").value("Cancelada"));
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(4), hoy.plusDays(6))).andExpect(status().isCreated());
    }

    @Test
    void disponibilidadExcluyeHabitacionesReservadasEnEsasFechas() throws Exception {
        long h = hotel(true);
        long t = tipo(4, 1800);
        long a = habitacion(h, t, "201", "Disponible");
        habitacion(h, t, "202", "Disponible");
        post("/api/reservaciones", reservacion(a, 2, hoy.plusDays(7), hoy.plusDays(9))).andExpect(status().isCreated());

        mvc.perform(get("/api/reservaciones/disponibilidad")
                        .param("entrada", hoy.plusDays(8).toString()).param("salida", hoy.plusDays(10).toString())
                        .param("idHotel", String.valueOf(h)).param("huespedes", "3"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].numero").value("202"))
                .andExpect(jsonPath("$[0].noches").value(2))
                .andExpect(jsonPath("$[0].subtotal").value(3600.0))
                .andExpect(jsonPath("$[0].total").value(4284.0));
    }

    @Test
    void noSeEliminaUnaHabitacionConReservaciones() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(2), hoy.plusDays(3))).andExpect(status().isCreated());
        mvc.perform(delete("/api/habitaciones/" + hab))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("reservaci")));
    }

    @Test
    void consultaDeReservacionesPorHotelSumaNochesEIngresos() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(2), hoy.plusDays(4))).andExpect(status().isCreated());
        mvc.perform(get("/api/consultas/reservaciones-por-hotel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].reservaciones").value(1))
                .andExpect(jsonPath("$[0].noches").value(2))
                .andExpect(jsonPath("$[0].ingresos").value(2380.0));
    }

    @Test
    void noSeHaceCheckInAntesDelDiaDeLlegada() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        long res = id(post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(3), hoy.plusDays(4))).andExpect(status().isCreated()));
        mvc.perform(patch("/api/reservaciones/" + res + "/check-in"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.mensaje", containsString("a partir del")));
    }

    @Test
    void busquedaPorFolioNombreYRangoDeFechas() throws Exception {
        long hab = habitacion(hotel(true), tipo(2, 1000), "101", "Disponible");
        String folio = json.readTree(post("/api/reservaciones", reservacion(hab, 1, hoy.plusDays(20), hoy.plusDays(22)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).get("folio").asText();
        mvc.perform(get("/api/reservaciones").param("q", folio.toLowerCase()))
                .andExpect(jsonPath("$.length()").value(1)).andExpect(jsonPath("$[0].folio").value(folio));
        mvc.perform(get("/api/reservaciones").param("q", "juan pérez"))
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/reservaciones").param("desde", hoy.plusDays(21).toString()).param("hasta", hoy.plusDays(30).toString()))
                .andExpect(jsonPath("$[*].folio", hasItem(folio)));
        mvc.perform(get("/api/reservaciones").param("desde", hoy.plusDays(40).toString()).param("hasta", hoy.plusDays(50).toString()))
                .andExpect(jsonPath("$[*].folio", not(hasItem(folio))));
    }

    @Test
    void habitacionConPrecioYCapacidadPropios() throws Exception {
        long h = hotel(true);
        long t = tipo(2, 1000);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("idHotel", h);
        m.put("idTipo", t);
        m.put("numero", "900");
        m.put("piso", 9);
        m.put("estado", "Disponible");
        m.put("precioNoche", 1500);
        m.put("capacidad", 3);
        m.put("descripcion", "Vista al mar");
        long hab = id(post("/api/habitaciones", m).andExpect(status().isCreated())
                .andExpect(jsonPath("$.precioBase").value(1500.0)).andExpect(jsonPath("$.capacidad").value(3))
                .andExpect(jsonPath("$.descripcion").value("Vista al mar")));
        // la reservación usa el precio y la capacidad de la habitación (no los del tipo)
        post("/api/reservaciones", reservacion(hab, 3, hoy.plusDays(2), hoy.plusDays(3)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.subtotal").value(1500.0));
    }
}

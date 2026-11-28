package com.hoteles.gestion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Módulos exclusivos del administrador sobre los datos de ejemplo (dos sucursales activas con historial). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=true",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_admin;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "stripe.secret-key=",
        "stripe.publishable-key=",
        "app.uploads.dir=target/test-uploads"
})
@Transactional
@WithMockUser(roles = "ADMIN")
class AdminApiTests {

    @Autowired
    MockMvc mvc;

    /** PNG de 1×1 píxel. */
    private static final byte[] PNG = java.util.Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==");

    @Test
    void dashboardMuestraLlegadasSalidasOcupacionEIngresos() throws Exception {
        mvc.perform(get("/api/admin/dashboard"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ocupacion.length()").value(2))           // ambas sucursales activas
                .andExpect(jsonPath("$.llegadasHoy", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.salidasHoy", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.hospedadosAhora", greaterThanOrEqualTo(2)))
                .andExpect(jsonPath("$.porEstado.Confirmada").exists())
                .andExpect(jsonPath("$.serie.length()", greaterThanOrEqualTo(1)));
        // filtro por sucursal
        mvc.perform(get("/api/admin/dashboard").param("idHotel", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.ocupacion.length()").value(1));
    }

    @Test
    void reportesCalculanOcupacionAdrRevparYCancelaciones() throws Exception {
        mvc.perform(get("/api/admin/reportes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dias").value(30))
                .andExpect(jsonPath("$.porSucursal.length()").value(2))
                .andExpect(jsonPath("$.total.nochesVendidas", greaterThan(0)))
                .andExpect(jsonPath("$.total.adr", greaterThan(0.0)))
                .andExpect(jsonPath("$.total.revpar", greaterThan(0.0)))
                .andExpect(jsonPath("$.total.tasaCancelacion", greaterThan(0.0)))
                .andExpect(jsonPath("$.cobros.aprobados", greaterThan(0)));
        mvc.perform(get("/api/admin/reportes").param("desde", "2026-12-10").param("hasta", "2026-12-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registraUnNuevoAdministradorVerificado() throws Exception {
        String cuerpo = "{\"nombre\":\"Rosa\",\"apellidos\":\"Mena\",\"correo\":\"rosa.mena@hotelparaiso.mx\",\"telefono\":\"\","
                + "\"password\":\"Gerente#2026\"}";
        mvc.perform(post("/api/usuarios/administradores").contentType(MediaType.APPLICATION_JSON).content(cuerpo))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rol").value("ADMIN"))
                .andExpect(jsonPath("$.verificado").value(true));
        mvc.perform(post("/api/usuarios/administradores").contentType(MediaType.APPLICATION_JSON)
                        .content(cuerpo.replace("Gerente#2026", "debil")))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.password").exists());
    }

    @Test
    void historialDeEstanciasDeUnHuesped() throws Exception {
        String lista = mvc.perform(get("/api/usuarios")).andReturn().getResponse().getContentAsString();
        long idMaria = 0;
        for (var n : new com.fasterxml.jackson.databind.ObjectMapper().readTree(lista)) {
            if (n.get("correo").asText().equals("maria.lopez@correo.mx")) idMaria = n.get("id").asLong();
        }
        mvc.perform(get("/api/usuarios/" + idMaria + "/historial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservaciones", greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.historial[0].folio").value("RES-DEMO01"));
    }

    @Test
    void checkInDeLaLlegadaDeHoyYCheckOutDeLaSalidaDeHoy() throws Exception {
        String llegada = mvc.perform(get("/api/reservaciones").param("q", "RES-DEMO06")).andReturn().getResponse().getContentAsString();
        long idLlegada = new com.fasterxml.jackson.databind.ObjectMapper().readTree(llegada).get(0).get("id").asLong();
        mvc.perform(patch("/api/reservaciones/" + idLlegada + "/check-in"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Hospedada"));

        String salida = mvc.perform(get("/api/reservaciones").param("q", "RES-DEMO07")).andReturn().getResponse().getContentAsString();
        long idSalida = new com.fasterxml.jackson.databind.ObjectMapper().readTree(salida).get(0).get("id").asLong();
        mvc.perform(patch("/api/reservaciones/" + idSalida + "/check-out"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.estado").value("Finalizada"));
    }

    @Test
    void subeYSirveLaFotografiaDeUnaHabitacion() throws Exception {
        mvc.perform(multipart("/api/habitaciones/1/imagen").file(new MockMultipartFile("archivo", "foto.png", "image/png", PNG)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.imagenUrl", containsString("/habitaciones/1/imagen")));
        mvc.perform(get("/api/habitaciones/1/imagen"))
                .andExpect(status().isOk()).andExpect(content().contentType("image/png"));
        // un archivo que no es imagen se rechaza aunque diga .png
        mvc.perform(multipart("/api/habitaciones/1/imagen")
                        .file(new MockMultipartFile("archivo", "virus.png", "image/png", "hola".getBytes())))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.archivo").exists());
    }
}

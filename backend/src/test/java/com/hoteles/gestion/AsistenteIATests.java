package com.hoteles.gestion;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pruebas que NO necesitan un modelo de IA en ejecución: casos esperados desde la base de datos y validaciones. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=true",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_ia;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
/* Las reglas de negocio se prueban como administrador; los permisos por rol están en AutenticacionApiTests. */
@WithMockUser(roles = "ADMIN")
class AsistenteIATests {

    @Autowired
    MockMvc mvc;

    @Test
    void casosDePruebaTraenElResultadoEsperadoDeLaBaseDeDatos() throws Exception {
        mvc.perform(get("/api/hotel-ai/casos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(8)))
                .andExpect(jsonPath("$[0].esperado.filas.length()", greaterThanOrEqualTo(1)));
    }

    @Test
    void preguntaVaciaEsRechazada() throws Exception {
        mvc.perform(post("/api/hotel-ai/ask").contentType(MediaType.APPLICATION_JSON).content("{\"pregunta\":\"  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errores.pregunta").exists());
    }

    @Test
    void proveedorInexistenteEsRechazado() throws Exception {
        mvc.perform(post("/api/hotel-ai/ask").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"pregunta\":\"hola\",\"proveedor\":\"xyz\"}"))
                .andExpect(status().isBadRequest());
    }
}

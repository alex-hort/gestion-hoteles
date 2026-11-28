package com.hoteles.gestion;

import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.SegmentoClienteRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Datos históricos 2020–2026, analítica del gerente y segmentación de clientes con K-Means. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=true",
        "app.cargar-datos-historicos=true",
        "spring.datasource.url=jdbc:h2:mem:pruebas_gerencia;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "stripe.secret-key=",
        "stripe.publishable-key=",
        "app.uploads.dir=target/test-uploads"
})
@WithMockUser(roles = "GERENTE")
class GerenciaApiTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ReservacionRepository reservaciones;
    @Autowired
    SegmentoClienteRepository segmentos;

    @Test
    void seCarganLas2000ReservacionesHistoricas() {
        assertThat(reservaciones.findAll().stream().filter(r -> r.getFolio().startsWith("HIS-")).count()).isEqualTo(2000);
    }

    @Test
    void analiticaHistoricaPorAnioMesCanalYRecepcion() throws Exception {
        mvc.perform(get("/api/gerencia/analitica"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.desde", startsWith("20")))
                .andExpect(jsonPath("$.porAnio[0].anio").value(lessThanOrEqualTo(2020)))
                .andExpect(jsonPath("$.porAnio.length()", greaterThanOrEqualTo(7)))
                .andExpect(jsonPath("$.totales.reservaciones", greaterThanOrEqualTo(2000)))
                .andExpect(jsonPath("$.estacionalidad.length()").value(12))
                .andExpect(jsonPath("$.porCanal[*].nombre", hasItem("Recepción")))
                .andExpect(jsonPath("$.esperaRecepcion.length()", greaterThanOrEqualTo(5)));
    }

    @Test
    void kMeansEncuentraLosCincoPerfilesDeClientes() throws Exception {
        mvc.perform(get("/api/gerencia/segmentacion").param("k", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado.k").value(5))
                .andExpect(jsonPath("$.resultado.segmentos.length()").value(5))
                .andExpect(jsonPath("$.resultado.clientesAnalizados", greaterThan(900)))
                .andExpect(jsonPath("$.resultado.silueta", greaterThan(0.4)))
                .andExpect(jsonPath("$.resultado.curva.length()").value(7))
                .andExpect(jsonPath("$.resultado.segmentos[*].nombre",
                        containsInAnyOrder("Corporativos", "Frecuentes leales", "Alta gama", "Familias vacacionales", "Ocasionales")));
        assertThat(segmentos.count()).isGreaterThan(900);

        mvc.perform(post("/api/gerencia/segmentacion/entrenar").param("k", "3"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultado.segmentos.length()").value(3));
        mvc.perform(get("/api/gerencia/segmentacion").param("k", "9")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "RECEPCIONISTA")
    void recepcionNoAccedeALaGerencia() throws Exception {
        mvc.perform(get("/api/gerencia/segmentacion")).andExpect(status().isForbidden());
    }
}

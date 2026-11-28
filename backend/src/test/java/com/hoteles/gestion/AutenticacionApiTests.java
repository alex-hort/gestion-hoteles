package com.hoteles.gestion;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.auth.CorreoService;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.JwtService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.hamcrest.Matchers.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Casos de la práctica de autenticación: registro, correo de verificación, inicio de sesión, JWT, roles y cierre de sesión.
 * El envío de correo se simula para capturar el enlace de verificación.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("h2")
@TestPropertySource(properties = {
        "app.cargar-datos-demo=false",
        "app.cargar-datos-historicos=false",
        "spring.datasource.url=jdbc:h2:mem:pruebas_auth;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "app.admin.correo=admin@prueba.mx",
        "app.admin.password=Admin#2026",
        "app.login.max-intentos=3"
})
@Transactional
class AutenticacionApiTests {

    @Autowired
    MockMvc mvc;
    @Autowired
    ObjectMapper json;
    @MockitoBean
    CorreoService correo;
    @Autowired
    JwtService jwtService;
    @Autowired
    UsuarioRepository usuarioRepository;

    private static final String PASSWORD = "Segura#2026";

    private ResultActions postJson(String url, Object cuerpo) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(cuerpo)));
    }

    private Map<String, Object> registro(String correoUsuario) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nombre", "Ana");
        m.put("apellidos", "Ruiz");
        m.put("correo", correoUsuario);
        m.put("telefono", "");
        m.put("password", PASSWORD);
        m.put("confirmarPassword", PASSWORD);
        m.put("aceptaTerminos", true);
        return m;
    }

    private ResultActions login(String identificador, String password) throws Exception {
        return postJson("/api/auth/login", Map.of("identificador", identificador, "password", password));
    }

    private String token(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString()).get("token").asText();
    }

    /** Registra y devuelve el token del enlace que "se envió" por correo. */
    private String registrarYObtenerEnlace(String correoUsuario) throws Exception {
        postJson("/api/auth/registro", registro(correoUsuario)).andExpect(status().isCreated());
        ArgumentCaptor<String> enlace = ArgumentCaptor.forClass(String.class);
        verify(correo).enviarVerificacion(any(Usuario.class), enlace.capture(), anyInt());
        return enlace.getValue().substring(enlace.getValue().indexOf("token=") + 6);
    }

    private String sesionDeHuesped(String correoUsuario) throws Exception {
        String t = registrarYObtenerEnlace(correoUsuario);
        mvc.perform(get("/api/auth/verificar").param("token", t)).andExpect(status().isOk());
        return token(login(correoUsuario, PASSWORD).andExpect(status().isOk()));
    }

    // ---------------------------------------------------------------- registro y verificación

    @Test
    void registroExitosoGuardaHashYNoPermiteEntrarSinVerificar() throws Exception {
        registrarYObtenerEnlace("ana1@correo.mx");
        login("ana1@correo.mx", PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.codigo").value("CUENTA_NO_VERIFICADA"));
    }

    @Test
    void verificarElCorreoPermiteIniciarSesionYElEnlaceSoloSirveUnaVez() throws Exception {
        String t = registrarYObtenerEnlace("ana2@correo.mx");
        mvc.perform(get("/api/auth/verificar").param("token", t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.mensaje", containsString("verificado")));
        mvc.perform(get("/api/auth/verificar").param("token", t))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.codigo").value("ENLACE_INVALIDO"));

        login("ana2@correo.mx", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token", not(emptyOrNullString())))
                .andExpect(jsonPath("$.tipo").value("Bearer"))
                .andExpect(jsonPath("$.usuario.rol").value("HUESPED"))
                .andExpect(jsonPath("$.usuario.passwordHash").doesNotExist());
    }

    @Test
    void rechazaRegistroInvalidoYCorreoDuplicado() throws Exception {
        Map<String, Object> debil = registro("ana3@correo.mx");
        debil.put("password", "12345678");
        debil.put("confirmarPassword", "12345678");
        postJson("/api/auth/registro", debil).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.password").exists());

        Map<String, Object> distinta = registro("ana3@correo.mx");
        distinta.put("confirmarPassword", "Otra#2026x");
        postJson("/api/auth/registro", distinta).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.confirmarPassword").exists());

        Map<String, Object> sinTerminos = registro("ana3@correo.mx");
        sinTerminos.put("aceptaTerminos", false);
        postJson("/api/auth/registro", sinTerminos).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errores.aceptaTerminos").exists());

        postJson("/api/auth/registro", registro("ana3@correo.mx")).andExpect(status().isCreated());
        postJson("/api/auth/registro", registro("ANA3@correo.mx")).andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------- inicio de sesión

    @Test
    void credencialesIncorrectasDanMensajeGenericoYBloqueanTrasVariosIntentos() throws Exception {
        login("nadie@correo.mx", PASSWORD).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("CREDENCIALES_INVALIDAS"));
        login("admin@prueba.mx", "Mala#1234").andExpect(status().isUnauthorized());
        login("admin@prueba.mx", "Mala#1234").andExpect(status().isUnauthorized());
        login("admin@prueba.mx", "Mala#1234").andExpect(status().isUnauthorized());
        // tercer fallo (máximo de prueba = 3): bloqueada aunque ahora la contraseña sea correcta
        login("admin@prueba.mx", "Admin#2026").andExpect(status().isLocked()).andExpect(jsonPath("$.codigo").value("CUENTA_BLOQUEADA"));
    }

    @Test
    void elTokenDaAccesoYCerrarSesionLoInvalida() throws Exception {
        String jwt = token(login("admin@prueba.mx", "Admin#2026").andExpect(status().isOk()));
        mvc.perform(get("/api/auth/yo").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMIN"));
        mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + jwt)).andExpect(status().isOk());
        mvc.perform(get("/api/auth/yo").header("Authorization", "Bearer " + jwt))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensaje", containsString("sesión")));
    }

    @Test
    void tokenFalsoOAusenteNoEntraARutasProtegidas() throws Exception {
        mvc.perform(get("/api/reservaciones")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.codigo").value("NO_AUTENTICADO"));
        mvc.perform(get("/api/reservaciones").header("Authorization", "Bearer abc.def.ghi"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.mensaje", containsString("no es válido")));
        // el catálogo sí es público
        mvc.perform(get("/api/hoteles")).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- roles (comprobados en el servidor)

    @Test
    void unHuespedNoPuedeAdministrarNiVerConsultasNiUsuarios() throws Exception {
        String jwt = sesionDeHuesped("huesped1@correo.mx");
        String h = "Bearer " + jwt;
        Map<String, Object> hotel = Map.of("nombre", "X", "direccion", "Y", "ciudad", "Z", "telefono", "7221234567", "correo", "x@y.mx");
        mvc.perform(post("/api/hoteles").header("Authorization", h).contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(hotel))).andExpect(status().isForbidden()).andExpect(jsonPath("$.codigo").value("SIN_PERMISO"));
        mvc.perform(get("/api/usuarios").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(get("/api/consultas/reservaciones-por-hotel").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservaciones/1/finalizar").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(patch("/api/reservaciones/1/check-in").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/reportes").header("Authorization", h)).andExpect(status().isForbidden());
        mvc.perform(get("/api/hotel-ai/casos").header("Authorization", h)).andExpect(status().isForbidden());
        // pero sí puede ver SUS reservaciones (lista vacía)
        mvc.perform(get("/api/reservaciones").header("Authorization", h)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void elAdministradorGestionaUsuariosYElCambioDeRolCierraLaSesion() throws Exception {
        String jwtHuesped = sesionDeHuesped("huesped2@correo.mx");
        String admin = "Bearer " + token(login("admin@prueba.mx", "Admin#2026"));
        String lista = mvc.perform(get("/api/usuarios").header("Authorization", admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        long idHuesped = 0;
        for (var n : json.readTree(lista)) if (n.get("correo").asText().equals("huesped2@correo.mx")) idHuesped = n.get("id").asLong();

        mvc.perform(patch("/api/usuarios/" + idHuesped + "/rol").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"rol\":\"ADMIN\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.rol").value("ADMIN"));
        // el token viejo (con rol HUESPED) ya no sirve
        mvc.perform(get("/api/auth/yo").header("Authorization", "Bearer " + jwtHuesped)).andExpect(status().isUnauthorized());
        // al volver a entrar ya tiene acceso a las consultas
        String nuevo = "Bearer " + token(login("huesped2@correo.mx", PASSWORD));
        mvc.perform(get("/api/consultas/reservaciones-por-hotel").header("Authorization", nuevo)).andExpect(status().isOk());
    }

    // ---------------------------------------------------------------- «No fui yo» (correo de aviso de inicio de sesión)

    @Test
    void elEnlaceNoFuiYoCierraTodasLasSesionesYNoSirveComoToken() throws Exception {
        String jwt = sesionDeHuesped("huesped3@correo.mx");
        Usuario u = usuarioRepository.findByCorreoIgnoreCase("huesped3@correo.mx").orElseThrow();
        String enlace = jwtService.generarEnlaceSeguridad(u);
        // el token del correo NO es un token de sesión
        mvc.perform(get("/api/auth/yo").header("Authorization", "Bearer " + enlace)).andExpect(status().isUnauthorized());
        postJson("/api/auth/cerrar-sesiones", Map.of("token", "inventado")).andExpect(status().isBadRequest());
        postJson("/api/auth/cerrar-sesiones", Map.of("token", enlace)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje", containsString("cerramos todas las sesiones")));
        // la sesión que estaba abierta ya no sirve
        mvc.perform(get("/api/auth/yo").header("Authorization", "Bearer " + jwt)).andExpect(status().isUnauthorized());
        // el enlace es de un solo uso
        postJson("/api/auth/cerrar-sesiones", Map.of("token", enlace)).andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje", containsString("ya se habían cerrado")));
    }
}

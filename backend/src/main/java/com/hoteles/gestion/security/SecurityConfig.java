package com.hoteles.gestion.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.dto.ApiError;
import com.hoteles.gestion.repository.UsuarioRepository;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * Permisos por rol comprobados EN EL SERVIDOR (no basta con ocultar botones en la interfaz).
 *
 * <pre>
 * Público ............ registro, login, verificación de correo, catálogo (GET hoteles/tipos/habitaciones y fotos),
 *                      disponibilidad por fechas, configuración de pagos/voz y el webhook de Stripe (firmado)
 * Cualquier sesión ... reservaciones (un huésped solo ve/cancela/paga las suyas), registro de llegada (/api/llegadas),
 *                      pagos de sus reservaciones, asistente de IA (las herramientas dependen del rol), /api/auth/yo
 * RECEPCIONISTA ...... /api/recepcion/** (cola de llegadas, asignar habitación, cobro en mostrador, check-in/out,
 *                      estado de limpieza) y confirmar / check-in / check-out de reservaciones
 * GERENTE ............ /api/gerencia/** (analítica 2020–2026 y segmentación K-Means), dashboard, reportes y consultas
 * ADMIN .............. todo lo anterior + configuración (/api/admin/configuracion), usuarios y roles, catálogo
 *                      (hoteles, tipos, habitaciones con foto) y verificación de la IA
 * </pre>
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private static RequestMatcher r(HttpMethod metodo, String patron) {
        return AntPathRequestMatcher.antMatcher(metodo, patron);
    }

    private static RequestMatcher r(String patron) {
        return AntPathRequestMatcher.antMatcher(patron);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    public SecurityFilterChain cadenaDeSeguridad(HttpSecurity http, JwtService jwt, UsuarioRepository usuarios,
                                                 ObjectMapper json) throws Exception {
        http
                .csrf(c -> c.disable()) // API sin cookies: el JWT viaja en la cabecera Authorization
                .cors(Customizer.withDefaults())
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .headers(h -> h.frameOptions(f -> f.sameOrigin())) // consola H2
                .httpBasic(b -> b.disable())
                .formLogin(f -> f.disable())
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> {
                            Object motivo = req.getAttribute(JwtFiltro.ATRIBUTO_ERROR);
                            escribir(res, json, 401, "Unauthorized",
                                    motivo != null ? motivo.toString() : "Debe iniciar sesión para acceder a este recurso.", "NO_AUTENTICADO");
                        })
                        .accessDeniedHandler((req, res, ex) -> escribir(res, json, 403, "Forbidden",
                                "Su cuenta no tiene permiso para acceder a este recurso.", "SIN_PERMISO")))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(r(HttpMethod.OPTIONS, "/**")).permitAll()
                        // --- autenticación
                        .requestMatchers(r(HttpMethod.POST, "/api/auth/registro"), r(HttpMethod.POST, "/api/auth/login"),
                                r(HttpMethod.GET, "/api/auth/verificar"), r(HttpMethod.POST, "/api/auth/reenviar-verificacion"),
                                r(HttpMethod.POST, "/api/auth/cerrar-sesiones")).permitAll()
                        // --- catálogo público (página de inicio y "Ver disponibles")
                        .requestMatchers(r(HttpMethod.GET, "/api/hoteles/**"), r(HttpMethod.GET, "/api/tipos-habitacion/**"),
                                r(HttpMethod.GET, "/api/habitaciones/**"), r(HttpMethod.GET, "/api/consultas/habitaciones-disponibles"),
                                r(HttpMethod.GET, "/api/reservaciones/disponibilidad")).permitAll()
                        // --- pagos: configuración pública (llave publicable) y webhook de Stripe (se valida su firma)
                        .requestMatchers(r(HttpMethod.GET, "/api/pagos/config"), r(HttpMethod.POST, "/api/pagos/webhook"),
                                r(HttpMethod.GET, "/api/voz/config")).permitAll()
                        // --- recepción (validar códigos, asignar habitaciones, cobrar en mostrador, check-in/out, limpieza)
                        .requestMatchers(r("/api/recepcion/**")).hasAnyRole("ADMIN", "RECEPCIONISTA")
                        .requestMatchers(r(HttpMethod.PATCH, "/api/reservaciones/*/finalizar"), r(HttpMethod.PATCH, "/api/reservaciones/*/check-out"),
                                r(HttpMethod.PATCH, "/api/reservaciones/*/check-in"), r(HttpMethod.PATCH, "/api/reservaciones/*/confirmar"))
                                .hasAnyRole("ADMIN", "RECEPCIONISTA")
                        // --- gerencia (reportes, analítica histórica y segmentación de clientes con K-Means)
                        .requestMatchers(r("/api/gerencia/**")).hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(r(HttpMethod.GET, "/api/admin/dashboard"), r(HttpMethod.GET, "/api/admin/reportes"))
                                .hasAnyRole("ADMIN", "GERENTE")
                        .requestMatchers(r("/api/consultas/**")).hasAnyRole("ADMIN", "GERENTE")
                        // --- solo administrador (control total: configuración, usuarios y catálogo)
                        .requestMatchers(r("/api/admin/**"), r("/api/usuarios/**")).hasRole("ADMIN")
                        .requestMatchers(r("/api/hoteles/**"), r("/api/tipos-habitacion/**"), r("/api/habitaciones/**")).hasRole("ADMIN")
                        .requestMatchers(r("/api/hotel-ai/casos"), r("/api/hotel-ai/verificar")).hasRole("ADMIN")
                        // --- cualquier usuario con sesión
                        .requestMatchers(r("/api/**")).authenticated()
                        .anyRequest().permitAll())
                .addFilterBefore(new JwtFiltro(jwt, usuarios), UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    private static void escribir(HttpServletResponse res, ObjectMapper json, int estado, String error, String mensaje,
                                 String codigo) throws IOException {
        res.setStatus(estado);
        res.setContentType(MediaType.APPLICATION_JSON_VALUE);
        res.setCharacterEncoding("UTF-8");
        json.writeValue(res.getOutputStream(), new ApiError(LocalDateTime.now(), estado, error, mensaje, Map.of(), codigo));
    }

    /** CORS para el frontend en React (incluye la cabecera Authorization). */
    @Bean
    public CorsConfigurationSource corsConfigurationSource(@Value("${app.cors.origenes}") String[] origenes) {
        CorsConfiguration c = new CorsConfiguration();
        c.setAllowedOriginPatterns(Arrays.asList(origenes));
        c.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        c.setAllowedHeaders(List.of("*"));
        c.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource fuente = new UrlBasedCorsConfigurationSource();
        fuente.registerCorsConfiguration("/api/**", c);
        return fuente;
    }
}

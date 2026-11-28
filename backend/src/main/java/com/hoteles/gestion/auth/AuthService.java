package com.hoteles.gestion.auth;

import com.hoteles.gestion.auth.dto.LoginRequest;
import com.hoteles.gestion.auth.dto.MensajeResponse;
import com.hoteles.gestion.auth.dto.RegistroRequest;
import com.hoteles.gestion.auth.dto.SesionResponse;
import com.hoteles.gestion.auth.dto.UsuarioResponse;
import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.exception.AutenticacionException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.JwtService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Registro, verificación de correo, inicio y cierre de sesión.
 * <ul>
 *   <li>Contraseñas con BCrypt (nunca en texto plano).</li>
 *   <li>El enlace de verificación lleva un token aleatorio de 256 bits; en la BD solo se guarda su SHA-256 y caduca.</li>
 *   <li>Sin verificar el correo no se puede iniciar sesión (403 CUENTA_NO_VERIFICADA).</li>
 *   <li>Mensaje genérico ante credenciales incorrectas y bloqueo temporal tras varios intentos fallidos.</li>
 *   <li>Cerrar sesión incrementa la versión del token: el JWT anterior deja de funcionar en el servidor.</li>
 * </ul>
 */
@Service
public class AuthService {

    /** Se publica tras un inicio de sesión correcto: NotificacionesCorreo envía el aviso al titular de la cuenta. */
    public record InicioSesion(Long idUsuario, LocalDateTime fecha, String ip, String navegador) {
    }

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom AZAR = new SecureRandom();
    private static final String CREDENCIALES = "El correo/teléfono o la contraseña son incorrectos.";

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CorreoService correo;
    private final Clock reloj;
    private final ApplicationEventPublisher eventos;
    private final String frontendUrl;
    private final int horasVerificacion;
    private final int maxIntentos;
    private final int minutosBloqueo;
    /** Hash de relleno: si el usuario no existe se compara igual, para que el tiempo de respuesta no lo delate. */
    private final String hashFicticio;

    public AuthService(UsuarioRepository usuarios, PasswordEncoder encoder, JwtService jwt, CorreoService correo, Clock reloj,
                       ApplicationEventPublisher eventos,
                       @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl,
                       @Value("${app.verificacion.horas:24}") int horasVerificacion,
                       @Value("${app.login.max-intentos:5}") int maxIntentos,
                       @Value("${app.login.minutos-bloqueo:15}") int minutosBloqueo) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.jwt = jwt;
        this.correo = correo;
        this.reloj = reloj;
        this.eventos = eventos;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.horasVerificacion = horasVerificacion;
        this.maxIntentos = maxIntentos;
        this.minutosBloqueo = minutosBloqueo;
        this.hashFicticio = encoder.encode("contrasena-de-relleno-" + AZAR.nextInt());
    }

    private LocalDateTime ahora() {
        return LocalDateTime.now(reloj);
    }

    // ------------------------------------------------------------------ registro

    @Transactional
    public MensajeResponse registrar(RegistroRequest req) {
        if (!req.password().equals(req.confirmarPassword())) {
            throw new SolicitudInvalidaException("confirmarPassword", "Las contraseñas no coinciden.");
        }
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new SolicitudInvalidaException("password", "La contraseña es demasiado larga.");
        }
        String correoNormal = req.correo().trim().toLowerCase();
        Optional<Usuario> existente = usuarios.findByCorreoIgnoreCase(correoNormal);
        if (existente.isPresent()) {
            throw new ReglaNegocioException(existente.get().isVerificado()
                    ? "Ya existe una cuenta con ese correo. Inicie sesión."
                    : "Ya existe una cuenta con ese correo pendiente de verificación. Revise su bandeja o solicite un nuevo enlace.");
        }
        String telefono = normalizarTelefono(req.telefono());
        if (telefono != null && usuarios.existsByTelefono(telefono)) {
            throw new ReglaNegocioException("Ese teléfono ya está registrado en otra cuenta.");
        }

        Usuario u = new Usuario();
        u.setNombre(req.nombre().trim());
        u.setApellidos(req.apellidos().trim());
        u.setCorreo(correoNormal);
        u.setTelefono(telefono);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRol(RolUsuario.HUESPED); // el registro público siempre crea huéspedes; el administrador asigna otros roles
        u.setVerificado(false);
        u.setActivo(true);
        u.setFechaRegistro(ahora());
        String token = nuevoTokenVerificacion(u);
        usuarios.saveAndFlush(u);

        boolean enviado = correo.enviarVerificacion(u, enlace(token), horasVerificacion);
        return new MensajeResponse(enviado
                ? "Le enviamos un correo a " + u.getCorreo() + " con un enlace para activar su cuenta."
                : "Cuenta creada. No fue posible enviar el correo de verificación en este momento; solicite un nuevo enlace.",
                u.getCorreo(), enviado);
    }

    // ------------------------------------------------------------------ verificación

    @Transactional
    public MensajeResponse verificar(String token) {
        if (token == null || token.isBlank()) {
            throw new AutenticacionException(HttpStatus.BAD_REQUEST, "ENLACE_INVALIDO", "El enlace de verificación no es válido.");
        }
        Usuario u = usuarios.findByTokenVerificacion(sha256(token.trim()))
                .orElseThrow(() -> new AutenticacionException(HttpStatus.BAD_REQUEST, "ENLACE_INVALIDO",
                        "El enlace de verificación no es válido o ya fue utilizado."));
        if (u.getTokenVerificacionExpira() == null || u.getTokenVerificacionExpira().isBefore(ahora())) {
            throw new AutenticacionException(HttpStatus.GONE, "ENLACE_EXPIRADO",
                    "El enlace de verificación expiró. Solicite uno nuevo desde la página de acceso.");
        }
        u.setVerificado(true);
        u.setTokenVerificacion(null);
        u.setTokenVerificacionExpira(null);
        log.info("Cuenta verificada: {}", u.getCorreo());
        return new MensajeResponse("¡Su correo fue verificado! Ya puede iniciar sesión.", u.getCorreo(), null);
    }

    /** Respuesta genérica aunque el correo no exista (no revela qué cuentas están registradas). */
    @Transactional
    public MensajeResponse reenviarVerificacion(String correoTexto) {
        usuarios.findByCorreoIgnoreCase(correoTexto.trim()).filter(u -> !u.isVerificado()).ifPresent(this::enviarNuevoEnlace);
        return MensajeResponse.de("Si existe una cuenta pendiente de verificación con ese correo, le enviamos un nuevo enlace.");
    }

    /** Usado también por el administrador. */
    @Transactional
    public boolean enviarNuevoEnlace(Usuario u) {
        String token = nuevoTokenVerificacion(u);
        usuarios.saveAndFlush(u);
        return correo.enviarVerificacion(u, enlace(token), horasVerificacion);
    }

    // ------------------------------------------------------------------ inicio / cierre de sesión

    /** noRollbackFor: los intentos fallidos se guardan aunque se lance la excepción. */
    public SesionResponse iniciarSesion(LoginRequest req) {
        return iniciarSesion(req, null, null);
    }

    /** ip y navegador solo se usan para el correo de aviso de inicio de sesión. */
    @Transactional(noRollbackFor = AutenticacionException.class)
    public SesionResponse iniciarSesion(LoginRequest req, String ip, String navegador) {
        String id = req.identificador().trim();
        Optional<Usuario> encontrado = id.contains("@")
                ? usuarios.findByCorreoIgnoreCase(id)
                : Optional.ofNullable(normalizarTelefono(id)).flatMap(usuarios::findByTelefono);
        if (encontrado.isEmpty()) {
            encoder.matches(req.password(), hashFicticio); // mismo tiempo de respuesta exista o no la cuenta
            throw credenciales();
        }
        Usuario u = encontrado.get();
        LocalDateTime ahora = ahora();

        if (u.getBloqueadoHasta() != null && u.getBloqueadoHasta().isAfter(ahora)) {
            long minutos = Math.max(1, Duration.between(ahora, u.getBloqueadoHasta()).toMinutes() + 1);
            throw new AutenticacionException(HttpStatus.LOCKED, "CUENTA_BLOQUEADA",
                    "Demasiados intentos fallidos. Por seguridad la cuenta está bloqueada; intente de nuevo en " + minutos + " minuto(s).");
        }
        if (!encoder.matches(req.password(), u.getPasswordHash())) {
            u.setIntentosFallidos(u.getIntentosFallidos() + 1);
            if (u.getIntentosFallidos() >= maxIntentos) {
                u.setIntentosFallidos(0);
                u.setBloqueadoHasta(ahora.plusMinutes(minutosBloqueo));
                log.warn("Cuenta {} bloqueada {} min por intentos fallidos", u.getCorreo(), minutosBloqueo);
            }
            throw credenciales();
        }
        // la contraseña es correcta: ahora sí se informa el estado de la cuenta
        if (!u.isVerificado()) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN, "CUENTA_NO_VERIFICADA",
                    "Su correo aún no ha sido verificado. Abra el enlace que le enviamos o solicite uno nuevo.");
        }
        if (!u.isActivo()) {
            throw new AutenticacionException(HttpStatus.FORBIDDEN, "CUENTA_DESACTIVADA",
                    "Su cuenta está desactivada. Comuníquese con la administración del hotel.");
        }
        u.setIntentosFallidos(0);
        u.setBloqueadoHasta(null);
        u.setUltimoAcceso(ahora);
        JwtService.TokenEmitido t = jwt.generar(u, Boolean.TRUE.equals(req.recordarme()));
        log.info("Inicio de sesión: {} ({})", u.getCorreo(), u.getRol());
        eventos.publishEvent(new InicioSesion(u.getId(), ahora, ip, navegador));
        return new SesionResponse(t.token(), "Bearer", t.expira(), UsuarioResponse.de(u, ahora));
    }

    /** Invalida todos los JWT del usuario (incluido el actual). */
    @Transactional
    public void cerrarSesion(Long idUsuario) {
        usuarios.findById(idUsuario).ifPresent(u -> u.setVersionToken(u.getVersionToken() + 1));
    }

    /**
     * «No fui yo»: desde el enlace del correo de aviso se cierran TODAS las sesiones de la cuenta (los JWT dejan de
     * servir). El enlace es de un solo uso porque, al usarlo, la versión de sesión cambia.
     */
    @Transactional
    public MensajeResponse cerrarSesionesDesdeCorreo(String token) {
        Claims c;
        try {
            c = jwt.validarEnlaceSeguridad(token == null ? "" : token.trim());
        } catch (JwtException | IllegalArgumentException e) {
            throw new AutenticacionException(HttpStatus.BAD_REQUEST, "ENLACE_INVALIDO", "El enlace no es válido o ya expiró.");
        }
        Usuario u = usuarios.findById(Long.valueOf(c.getSubject()))
                .orElseThrow(() -> new AutenticacionException(HttpStatus.BAD_REQUEST, "ENLACE_INVALIDO", "El enlace no es válido."));
        Integer version = c.get("ver", Integer.class);
        if (version == null || version != u.getVersionToken()) {
            return new MensajeResponse("Sus sesiones ya se habían cerrado. Por seguridad, cambie su contraseña si no reconoce el acceso.",
                    u.getCorreo(), null);
        }
        u.setVersionToken(u.getVersionToken() + 1);
        log.warn("El titular de {} cerró todas sus sesiones desde el correo de aviso («No fui yo»).", u.getCorreo());
        return new MensajeResponse("Listo: cerramos todas las sesiones de su cuenta. Si usted no inició sesión, cambie su contraseña.",
                u.getCorreo(), null);
    }

    @Transactional(readOnly = true)
    public UsuarioResponse perfil(Long idUsuario) {
        return usuarios.findById(idUsuario).map(u -> UsuarioResponse.de(u, ahora()))
                .orElseThrow(() -> new AutenticacionException(HttpStatus.UNAUTHORIZED, "NO_AUTENTICADO", "La cuenta ya no existe."));
    }

    // ------------------------------------------------------------------ apoyo

    private AutenticacionException credenciales() {
        return new AutenticacionException(HttpStatus.UNAUTHORIZED, "CREDENCIALES_INVALIDAS", CREDENCIALES);
    }

    private String nuevoTokenVerificacion(Usuario u) {
        byte[] b = new byte[32];
        AZAR.nextBytes(b);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(b);
        u.setTokenVerificacion(sha256(token));
        u.setTokenVerificacionExpira(ahora().plusHours(horasVerificacion));
        return token;
    }

    private String enlace(String token) {
        return frontendUrl + "/verificar?token=" + token;
    }

    static String sha256(String texto) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(texto.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Deja solo dígitos (y el + inicial); null si viene vacío. */
    public static String normalizarTelefono(String telefono) {
        if (telefono == null || telefono.isBlank()) return null;
        String t = telefono.trim();
        String digitos = t.replaceAll("\\D", "");
        if (digitos.isEmpty()) return null;
        return (t.startsWith("+") ? "+" : "") + digitos;
    }
}

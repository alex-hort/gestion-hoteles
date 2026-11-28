package com.hoteles.gestion.controller;

import com.hoteles.gestion.auth.AuthService;
import com.hoteles.gestion.auth.dto.CorreoRequest;
import com.hoteles.gestion.auth.dto.LoginRequest;
import com.hoteles.gestion.auth.dto.MensajeResponse;
import com.hoteles.gestion.auth.dto.RegistroRequest;
import com.hoteles.gestion.auth.dto.SesionResponse;
import com.hoteles.gestion.auth.dto.UsuarioResponse;
import com.hoteles.gestion.security.UsuarioAutenticado;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

/** Registro, verificación de correo, inicio/cierre de sesión y perfil. */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService servicio;

    public AuthController(AuthService servicio) {
        this.servicio = servicio;
    }

    /** Crea una cuenta de huésped (sin verificar) y envía el correo con el enlace de confirmación. */
    @PostMapping("/registro")
    @ResponseStatus(HttpStatus.CREATED)
    public MensajeResponse registrar(@Valid @RequestBody RegistroRequest req) {
        return servicio.registrar(req);
    }

    /** Destino del enlace del correo (lo llama la página /verificar del frontend). */
    @GetMapping("/verificar")
    public MensajeResponse verificar(@RequestParam(required = false) String token) {
        return servicio.verificar(token);
    }

    @PostMapping("/reenviar-verificacion")
    public MensajeResponse reenviar(@Valid @RequestBody CorreoRequest req) {
        return servicio.reenviarVerificacion(req.correo());
    }

    /** Devuelve el JWT. Errores: 401 credenciales, 403 correo sin verificar o cuenta desactivada, 423 bloqueada. */
    @PostMapping("/login")
    public SesionResponse login(@Valid @RequestBody LoginRequest req, HttpServletRequest http) {
        String ip = http.getHeader("X-Forwarded-For");
        ip = ip == null || ip.isBlank() ? http.getRemoteAddr() : ip.split(",")[0].trim();
        return servicio.iniciarSesion(req, ip, navegador(http.getHeader("User-Agent")));
    }

    /** Enlace «No fui yo» del correo de aviso de inicio de sesión (público; el token va firmado). */
    @PostMapping("/cerrar-sesiones")
    public MensajeResponse cerrarSesiones(@RequestBody java.util.Map<String, String> cuerpo) {
        return servicio.cerrarSesionesDesdeCorreo(cuerpo.get("token"));
    }

    /** "Mozilla/5.0 (Windows NT 10.0…) … Chrome/130…" → "Chrome en Windows" (para el correo de aviso). */
    static String navegador(String ua) {
        if (ua == null || ua.isBlank()) return "Navegador desconocido";
        String n = ua.contains("Edg/") ? "Edge" : ua.contains("OPR/") ? "Opera" : ua.contains("Firefox/") ? "Firefox"
                : ua.contains("Chrome/") ? "Chrome" : ua.contains("Safari/") ? "Safari" : ua.contains("PostmanRuntime") ? "Postman" : "Navegador";
        String so = ua.contains("Windows") ? "Windows" : ua.contains("Android") ? "Android" : ua.contains("iPhone") || ua.contains("iPad") ? "iOS"
                : ua.contains("Mac OS") ? "macOS" : ua.contains("Linux") ? "Linux" : null;
        return so == null ? n : n + " en " + so;
    }

    /** Usuario de la sesión actual (útil para comprobar el token en Postman). */
    @GetMapping("/yo")
    public UsuarioResponse yo(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        return servicio.perfil(usuario.id());
    }

    /** Cierra la sesión en el servidor: el token deja de ser válido aunque no haya expirado. */
    @PostMapping("/logout")
    public MensajeResponse logout(@AuthenticationPrincipal UsuarioAutenticado usuario) {
        servicio.cerrarSesion(usuario.id());
        return MensajeResponse.de("Sesión cerrada correctamente.");
    }
}

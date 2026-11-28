package com.hoteles.gestion.security;

import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.repository.UsuarioRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Lee "Authorization: Bearer &lt;jwt&gt;", valida firma y expiración, y comprueba contra la base de datos que la cuenta siga
 * activa, verificada y que la sesión no se haya cerrado (versión del token). Si todo está bien, autentica la petición.
 * Si el token es inválido no autentica: las rutas protegidas responderán 401 con el motivo.
 */
public class JwtFiltro extends OncePerRequestFilter {

    public static final String ATRIBUTO_ERROR = "jwt.error";

    private final JwtService jwt;
    private final UsuarioRepository usuarios;

    public JwtFiltro(JwtService jwt, UsuarioRepository usuarios) {
        this.jwt = jwt;
        this.usuarios = usuarios;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain cadena)
            throws ServletException, IOException {
        String cabecera = req.getHeader("Authorization");
        if (cabecera != null && cabecera.startsWith("Bearer ")) {
            try {
                Claims c = jwt.validar(cabecera.substring(7).trim());
                Usuario u = usuarios.findById(Long.valueOf(c.getSubject())).orElse(null);
                Integer version = c.get("ver", Integer.class);
                if (u == null || !u.isActivo() || !u.isVerificado() || version == null || version != u.getVersionToken()) {
                    req.setAttribute(ATRIBUTO_ERROR, "Su sesión ya no es válida. Inicie sesión de nuevo.");
                } else {
                    UsuarioAutenticado principal = new UsuarioAutenticado(u.getId(), u.getNombreCompleto(), u.getCorreo(), u.getRol());
                    var auth = new UsernamePasswordAuthenticationToken(principal, null,
                            List.of(new SimpleGrantedAuthority("ROLE_" + u.getRol().name())));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (ExpiredJwtException e) {
                req.setAttribute(ATRIBUTO_ERROR, "Su sesión expiró. Inicie sesión de nuevo.");
            } catch (JwtException | IllegalArgumentException e) {
                req.setAttribute(ATRIBUTO_ERROR, "El token de sesión no es válido.");
            }
        }
        cadena.doFilter(req, res);
    }
}

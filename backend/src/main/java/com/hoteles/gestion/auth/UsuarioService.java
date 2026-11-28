package com.hoteles.gestion.auth;

import com.hoteles.gestion.auth.dto.HistorialHuesped;
import com.hoteles.gestion.auth.dto.MensajeResponse;
import com.hoteles.gestion.auth.dto.RegistroAdminRequest;
import com.hoteles.gestion.auth.dto.UsuarioResponse;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.UsuarioRepository;
import com.hoteles.gestion.security.SesionActual;
import com.hoteles.gestion.service.ReservacionService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

/** Gestión de usuarios, personal y roles (solo ADMIN, ver SecurityConfig). */
@Service
@Transactional(readOnly = true)
public class UsuarioService {

    private final UsuarioRepository usuarios;
    private final AuthService authService;
    private final SesionActual sesion;
    private final Clock reloj;
    private final PasswordEncoder encoder;
    private final ReservacionService reservaciones;

    public UsuarioService(UsuarioRepository usuarios, AuthService authService, SesionActual sesion, Clock reloj,
                          PasswordEncoder encoder, ReservacionService reservaciones) {
        this.usuarios = usuarios;
        this.authService = authService;
        this.sesion = sesion;
        this.reloj = reloj;
        this.encoder = encoder;
        this.reservaciones = reservaciones;
    }

    /**
     * Admin-User Registration: un administrador da de alta a otro administrador. La cuenta queda verificada
     * (la creó alguien de confianza) y puede iniciar sesión de inmediato.
     */
    @Transactional
    public UsuarioResponse registrarAdministrador(RegistroAdminRequest req) {
        return registrarPersonal(req, RolUsuario.ADMIN);
    }

    /**
     * Alta de personal del hotel (Administrador, Gerente o Recepcionista) por un administrador. La cuenta queda verificada.
     * Los huéspedes no se dan de alta aquí: se registran solos en /registro.
     */
    @Transactional
    public UsuarioResponse registrarPersonal(RegistroAdminRequest req, RolUsuario rol) {
        if (rol == null || rol == RolUsuario.HUESPED) {
            throw new SolicitudInvalidaException("rol", "Elija un rol de personal: Administrador, Gerente o Recepcionista.");
        }
        if (req.password().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new SolicitudInvalidaException("password", "La contraseña es demasiado larga.");
        }
        String correo = req.correo().trim().toLowerCase();
        if (usuarios.existsByCorreoIgnoreCase(correo)) {
            throw new ReglaNegocioException("Ya existe una cuenta con el correo " + correo + ". Cambie su rol desde el directorio de usuarios.");
        }
        String telefono = AuthService.normalizarTelefono(req.telefono());
        if (telefono != null && usuarios.existsByTelefono(telefono)) {
            throw new ReglaNegocioException("Ese teléfono ya está registrado en otra cuenta.");
        }
        Usuario u = new Usuario();
        u.setNombre(req.nombre().trim());
        u.setApellidos(req.apellidos().trim());
        u.setCorreo(correo);
        u.setTelefono(telefono);
        u.setPasswordHash(encoder.encode(req.password()));
        u.setRol(rol);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now(reloj));
        return UsuarioResponse.de(usuarios.saveAndFlush(u), LocalDateTime.now(reloj));
    }

    /** Directorio de huéspedes: historial de estancias de una cuenta (por usuario o por su correo). */
    public HistorialHuesped historial(Long id) {
        Usuario u = buscar(id);
        List<ReservacionResponse> lista = reservaciones.historialDeCuenta(u.getId(), u.getCorreo());
        int finalizadas = (int) lista.stream().filter(r -> r.estado() == EstadoReservacion.FINALIZADA).count();
        int proximas = (int) lista.stream().filter(r -> r.estado() == EstadoReservacion.CONFIRMADA
                || r.estado() == EstadoReservacion.HOSPEDADA).count();
        int canceladas = (int) lista.stream().filter(r -> r.estado() == EstadoReservacion.CANCELADA).count();
        long noches = lista.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.estado()))
                .mapToLong(ReservacionResponse::noches).sum();
        BigDecimal pagado = lista.stream().filter(r -> EstadoReservacion.VENDIDAS.contains(r.estado()))
                .map(ReservacionResponse::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new HistorialHuesped(UsuarioResponse.de(u, LocalDateTime.now(reloj)), lista.size(), finalizadas, proximas,
                canceladas, noches, pagado, lista);
    }

    public List<UsuarioResponse> listar() {
        LocalDateTime ahora = LocalDateTime.now(reloj);
        return usuarios.findAllByOrderByFechaRegistroDesc().stream().map(u -> UsuarioResponse.de(u, ahora)).toList();
    }

    /** Cambiar el rol obliga a volver a iniciar sesión (el JWT anterior lleva el rol viejo). */
    @Transactional
    public UsuarioResponse cambiarRol(Long id, RolUsuario rol) {
        Usuario u = buscar(id);
        if (esUnoMismo(u) && rol != RolUsuario.ADMIN) {
            throw new ReglaNegocioException("No puede quitarse a sí mismo el rol de administrador.");
        }
        if (u.getRol() == RolUsuario.ADMIN && rol != RolUsuario.ADMIN && usuarios.countByRolAndActivoTrue(RolUsuario.ADMIN) <= 1) {
            throw new ReglaNegocioException("Debe existir al menos un administrador activo.");
        }
        if (u.getRol() != rol) {
            u.setRol(rol);
            u.setVersionToken(u.getVersionToken() + 1);
        }
        return UsuarioResponse.de(u, LocalDateTime.now(reloj));
    }

    /** Desactivar cierra todas sus sesiones al instante. */
    @Transactional
    public UsuarioResponse cambiarActivo(Long id, boolean activo) {
        Usuario u = buscar(id);
        if (esUnoMismo(u) && !activo) {
            throw new ReglaNegocioException("No puede desactivar su propia cuenta.");
        }
        if (!activo && u.getRol() == RolUsuario.ADMIN && u.isActivo() && usuarios.countByRolAndActivoTrue(RolUsuario.ADMIN) <= 1) {
            throw new ReglaNegocioException("Debe existir al menos un administrador activo.");
        }
        u.setActivo(activo);
        if (!activo) u.setVersionToken(u.getVersionToken() + 1);
        return UsuarioResponse.de(u, LocalDateTime.now(reloj));
    }

    @Transactional
    public UsuarioResponse desbloquear(Long id) {
        Usuario u = buscar(id);
        u.setBloqueadoHasta(null);
        u.setIntentosFallidos(0);
        return UsuarioResponse.de(u, LocalDateTime.now(reloj));
    }

    @Transactional
    public MensajeResponse reenviarVerificacion(Long id) {
        Usuario u = buscar(id);
        if (u.isVerificado()) {
            throw new ReglaNegocioException("La cuenta de " + u.getCorreo() + " ya está verificada.");
        }
        boolean enviado = authService.enviarNuevoEnlace(u);
        return new MensajeResponse(enviado ? "Se envió un nuevo enlace a " + u.getCorreo() + "."
                : "No hay correo configurado: el enlace se escribió en la consola del backend.", u.getCorreo(), enviado);
    }

    private boolean esUnoMismo(Usuario u) {
        return sesion.usuario().map(x -> x.id().equals(u.getId())).orElse(false);
    }

    private Usuario buscar(Long id) {
        return usuarios.findById(id).orElseThrow(() -> new RecursoNoEncontradoException("El usuario con id " + id + " no existe."));
    }
}

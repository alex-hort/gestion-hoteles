package com.hoteles.gestion.controller;

import com.hoteles.gestion.auth.UsuarioService;
import com.hoteles.gestion.auth.dto.CambioRolRequest;
import com.hoteles.gestion.auth.dto.HistorialHuesped;
import com.hoteles.gestion.auth.dto.MensajeResponse;
import com.hoteles.gestion.auth.dto.RegistroAdminRequest;
import com.hoteles.gestion.auth.dto.RegistroPersonalRequest;
import com.hoteles.gestion.auth.dto.UsuarioResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Administración de cuentas. Toda la ruta /api/usuarios exige rol ADMIN (SecurityConfig). */
@RestController
@RequestMapping("/api/usuarios")
public class UsuarioController {

    private final UsuarioService servicio;

    public UsuarioController(UsuarioService servicio) {
        this.servicio = servicio;
    }

    @GetMapping
    public List<UsuarioResponse> listar() {
        return servicio.listar();
    }

    /** Admin-User Registration: alta de un nuevo administrador (cuenta verificada). */
    @PostMapping("/administradores")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse registrarAdministrador(@Valid @RequestBody RegistroAdminRequest req) {
        return servicio.registrarAdministrador(req);
    }

    /** Alta de personal con rol: {"nombre","apellidos","correo","telefono","password","rol":"RECEPCIONISTA"|"GERENTE"|"ADMIN"} */
    @PostMapping("/personal")
    @ResponseStatus(HttpStatus.CREATED)
    public UsuarioResponse registrarPersonal(@Valid @RequestBody RegistroPersonalRequest req) {
        return servicio.registrarPersonal(new RegistroAdminRequest(req.nombre(), req.apellidos(), req.correo(), req.telefono(),
                req.password()), req.rol());
    }

    /** Historial de estancias de un huésped. */
    @GetMapping("/{id}/historial")
    public HistorialHuesped historial(@PathVariable Long id) {
        return servicio.historial(id);
    }

    @PatchMapping("/{id}/rol")
    public UsuarioResponse cambiarRol(@PathVariable Long id, @Valid @RequestBody CambioRolRequest req) {
        return servicio.cambiarRol(id, req.rol());
    }

    @PatchMapping("/{id}/activo")
    public UsuarioResponse cambiarActivo(@PathVariable Long id, @RequestParam boolean valor) {
        return servicio.cambiarActivo(id, valor);
    }

    @PatchMapping("/{id}/desbloquear")
    public UsuarioResponse desbloquear(@PathVariable Long id) {
        return servicio.desbloquear(id);
    }

    @PostMapping("/{id}/reenviar-verificacion")
    public MensajeResponse reenviar(@PathVariable Long id) {
        return servicio.reenviarVerificacion(id);
    }
}

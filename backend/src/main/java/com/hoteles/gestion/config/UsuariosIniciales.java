package com.hoteles.gestion.config;

import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import com.hoteles.gestion.repository.UsuarioRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;

/**
 * Crea el administrador inicial (credenciales desde ADMIN_EMAIL / ADMIN_PASSWORD) si no hay ninguno.
 * Con datos de ejemplo activos crea además cuentas de demostración ya verificadas para cada rol:
 * huésped, recepcionista y gerente (ver README). En producción se crean desde Usuarios → Registrar personal.
 */
@Component
@Order(1)
public class UsuariosIniciales implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(UsuariosIniciales.class);

    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final Clock reloj;
    private final String correoAdmin;
    private final String passwordAdmin;
    private final String nombreAdmin;
    private final boolean demo;

    public UsuariosIniciales(UsuarioRepository usuarios, PasswordEncoder encoder, Clock reloj,
                             @Value("${app.admin.correo}") String correoAdmin,
                             @Value("${app.admin.password}") String passwordAdmin,
                             @Value("${app.admin.nombre:Admin}") String nombreAdmin,
                             @Value("${app.cargar-datos-demo:false}") boolean demo) {
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.reloj = reloj;
        this.correoAdmin = correoAdmin;
        this.passwordAdmin = passwordAdmin;
        this.nombreAdmin = nombreAdmin;
        this.demo = demo;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (!usuarios.existsByRol(RolUsuario.ADMIN) && !usuarios.existsByCorreoIgnoreCase(correoAdmin)) {
            crear(nombreAdmin, "Hotel Paraíso", correoAdmin, passwordAdmin, RolUsuario.ADMIN);
            log.info("Administrador inicial creado: {} (cambie ADMIN_PASSWORD en producción)", correoAdmin);
        }
        if (!demo) {
            return;
        }
        if (usuarios.count() == 1) {
            crear("María", "López", "maria.lopez@correo.mx", "Huesped#2026", RolUsuario.HUESPED);
            log.info("Usuario de ejemplo (huésped): maria.lopez@correo.mx / Huesped#2026");
        }
        if (!usuarios.existsByRol(RolUsuario.RECEPCIONISTA) && !usuarios.existsByCorreoIgnoreCase("recepcion@hotelparaiso.mx")) {
            crear("Laura", "Méndez", "recepcion@hotelparaiso.mx", "Recepcion#2026", RolUsuario.RECEPCIONISTA);
            log.info("Usuario de ejemplo (recepcionista): recepcion@hotelparaiso.mx / Recepcion#2026");
        }
        if (!usuarios.existsByRol(RolUsuario.GERENTE) && !usuarios.existsByCorreoIgnoreCase("gerencia@hotelparaiso.mx")) {
            crear("Ricardo", "Salas", "gerencia@hotelparaiso.mx", "Gerente#2026", RolUsuario.GERENTE);
            log.info("Usuario de ejemplo (gerente): gerencia@hotelparaiso.mx / Gerente#2026");
        }
    }

    private void crear(String nombre, String apellidos, String correo, String password, RolUsuario rol) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setApellidos(apellidos);
        u.setCorreo(correo.trim().toLowerCase());
        u.setPasswordHash(encoder.encode(password));
        u.setRol(rol);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now(reloj));
        usuarios.save(u);
    }
}

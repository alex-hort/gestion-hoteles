package com.hoteles.gestion.repository;

import com.hoteles.gestion.entity.RolUsuario;
import com.hoteles.gestion.entity.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UsuarioRepository extends JpaRepository<Usuario, Long> {

    Optional<Usuario> findByCorreoIgnoreCase(String correo);

    Optional<Usuario> findByTelefono(String telefono);

    Optional<Usuario> findByTokenVerificacion(String tokenVerificacion);

    boolean existsByCorreoIgnoreCase(String correo);

    boolean existsByTelefono(String telefono);

    long countByRolAndActivoTrue(RolUsuario rol);

    boolean existsByRol(RolUsuario rol);

    List<Usuario> findAllByOrderByFechaRegistroDesc();
}

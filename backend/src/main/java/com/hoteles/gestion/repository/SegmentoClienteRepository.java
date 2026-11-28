package com.hoteles.gestion.repository;

import com.hoteles.gestion.entity.SegmentoCliente;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface SegmentoClienteRepository extends JpaRepository<SegmentoCliente, Long> {

    Optional<SegmentoCliente> findByCorreoIgnoreCase(String correo);

    @Modifying
    @Query("delete from SegmentoCliente s")
    void borrarTodos();
}

package com.hoteles.gestion.repository;

import com.hoteles.gestion.entity.EstadoPago;
import com.hoteles.gestion.entity.Pago;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PagoRepository extends JpaRepository<Pago, Long> {

    Optional<Pago> findByReferencia(String referencia);

    Optional<Pago> findFirstByReservacion_IdOrderByIdDesc(Long idReservacion);

    Optional<Pago> findFirstByReservacion_IdAndEstadoOrderByIdDesc(Long idReservacion, EstadoPago estado);

    @Query("select p from Pago p where p.reservacion.id in :ids order by p.id")
    List<Pago> deReservaciones(@Param("ids") Collection<Long> ids);

    /** Cobros de un periodo (por fecha de creación), con su reservación y hotel para los reportes. */
    @Query("""
            select p from Pago p
            join fetch p.reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            where p.fechaCreacion >= :desde and p.fechaCreacion < :hasta
            order by p.fechaCreacion desc
            """)
    List<Pago> delPeriodo(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    boolean existsByNumeroRecibo(String numeroRecibo);
}

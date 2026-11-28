package com.hoteles.gestion.repository;

import com.hoteles.gestion.entity.EstadoHuesped;
import com.hoteles.gestion.entity.RegistroHuesped;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RegistroHuespedRepository extends JpaRepository<RegistroHuesped, Long> {

    String CON_RELACIONES = """
            select g from RegistroHuesped g
            left join fetch g.hotel h
            left join fetch g.habitacion ha
            left join fetch ha.tipo t
            left join fetch g.reservacion r
            left join fetch g.atendidoPor a
            """;

    @Query(CON_RELACIONES + " where g.id = :id")
    Optional<RegistroHuesped> buscarConRelaciones(@Param("id") Long id);

    @Query(CON_RELACIONES + " where upper(g.codigo) = upper(:codigo)")
    Optional<RegistroHuesped> buscarPorCodigo(@Param("codigo") String codigo);

    /** Cola de recepción: registros activos (opcionalmente de una sucursal), los más antiguos primero. */
    @Query(CON_RELACIONES + " where g.estado in :estados and (:idHotel is null or h.id = :idHotel) order by g.fechaRegistro")
    List<RegistroHuesped> listarPorEstados(@Param("estados") Collection<EstadoHuesped> estados, @Param("idHotel") Long idHotel);

    /** Registros de una cuenta (por usuario o por su correo), los más recientes primero. */
    @Query(CON_RELACIONES + " left join g.usuario u where u.id = :idUsuario or lower(g.correoHuesped) = lower(:correo) order by g.fechaRegistro desc")
    List<RegistroHuesped> deCuenta(@Param("idUsuario") Long idUsuario, @Param("correo") String correo);

    /** Registros con check-in en un periodo (para medir la espera en recepción). */
    @Query("select g from RegistroHuesped g where g.fechaCheckIn is not null and g.fechaRegistro >= :desde and g.fechaRegistro < :hasta")
    List<RegistroHuesped> conCheckInEntre(@Param("desde") LocalDateTime desde, @Param("hasta") LocalDateTime hasta);

    @Query("select g from RegistroHuesped g where g.fechaCheckIn is not null")
    List<RegistroHuesped> conCheckIn();

    /** Pendientes de pago cuyo límite ya venció (la tarea programada los expira). */
    @Query("select g from RegistroHuesped g left join fetch g.habitacion where g.estado = :pendiente and g.limitePago <= :ahora")
    List<RegistroHuesped> vencidos(@Param("pendiente") EstadoHuesped pendiente, @Param("ahora") LocalDateTime ahora);

    Optional<RegistroHuesped> findByReservacion_Id(Long idReservacion);

    boolean existsByCodigo(String codigo);

    long countByEstadoIn(Collection<EstadoHuesped> estados);
}

package com.hoteles.gestion.repository;

import com.hoteles.gestion.dto.consultas.ReservacionesPorHotelDTO;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Reservacion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ReservacionRepository extends JpaRepository<Reservacion, Long> {

    @Query("""
            select r from Reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            order by r.fechaEntrada desc, r.id desc
            """)
    List<Reservacion> listarConRelaciones();

    @Query("""
            select r from Reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            where r.id = :id
            """)
    Optional<Reservacion> buscarConRelaciones(@Param("id") Long id);

    @Query("""
            select r from Reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            where upper(r.folio) = upper(:folio) or upper(r.codigoConfirmacion) = upper(:folio)
            """)
    Optional<Reservacion> buscarPorFolio(@Param("folio") String folio);

    @Query("""
            select r from Reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            where lower(r.correoHuesped) = lower(:correo)
            order by r.fechaEntrada desc
            """)
    List<Reservacion> buscarPorCorreo(@Param("correo") String correo);

    /** Historial de estancias de una cuenta: las que hizo con su usuario o las que están a nombre de su correo. */
    @Query("""
            select r from Reservacion r
            join fetch r.habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            left join r.usuario u
            where u.id = :idUsuario or lower(r.correoHuesped) = lower(:correo)
            order by r.fechaEntrada desc, r.id desc
            """)
    List<Reservacion> historialDeCuenta(@Param("idUsuario") Long idUsuario, @Param("correo") String correo);

    boolean existsByFolio(String folio);

    boolean existsByCodigoConfirmacion(String codigoConfirmacion);

    long countByHabitacion_Id(Long idHabitacion);

    /**
     * Reservaciones de una habitación que ocupan alguna noche de [entrada, salida): confirmadas, hospedadas o con una
     * retención de pago vigente. Dos rangos se traslapan cuando: entradaExistente &lt; salidaNueva AND salidaExistente &gt; entradaNueva.
     * {@code excluir} permite ignorar la propia reservación (al confirmar una retención).
     */
    @Query("""
            select r from Reservacion r
            where r.habitacion.id = :idHabitacion
              and r.id <> :excluir
              and r.fechaEntrada < :salida
              and r.fechaSalida > :entrada
              and (r.estado in :bloqueantes or (r.estado = :pendiente and r.retencionExpira > :ahora))
            order by r.fechaEntrada
            """)
    List<Reservacion> traslapes(@Param("idHabitacion") Long idHabitacion,
                                @Param("excluir") Long excluir,
                                @Param("bloqueantes") Collection<EstadoReservacion> bloqueantes,
                                @Param("pendiente") EstadoReservacion pendiente,
                                @Param("ahora") LocalDateTime ahora,
                                @Param("entrada") LocalDate entrada,
                                @Param("salida") LocalDate salida);

    /** Ids de habitaciones ocupadas (confirmadas, hospedadas o retenidas) en alguna noche de [entrada, salida). */
    @Query("""
            select distinct r.habitacion.id from Reservacion r
            where r.fechaEntrada < :salida
              and r.fechaSalida > :entrada
              and (r.estado in :bloqueantes or (r.estado = :pendiente and r.retencionExpira > :ahora))
            """)
    List<Long> habitacionesReservadasEntre(@Param("bloqueantes") Collection<EstadoReservacion> bloqueantes,
                                           @Param("pendiente") EstadoReservacion pendiente,
                                           @Param("ahora") LocalDateTime ahora,
                                           @Param("entrada") LocalDate entrada,
                                           @Param("salida") LocalDate salida);

    /** Retenciones de pago que ya vencieron (se liberan automáticamente). */
    @Query("select r from Reservacion r where r.estado = :pendiente and r.retencionExpira <= :ahora")
    List<Reservacion> retencionesVencidas(@Param("pendiente") EstadoReservacion pendiente, @Param("ahora") LocalDateTime ahora);

    // ------------------------- Consulta (JOIN + WHERE + COUNT + SUM + GROUP BY) -------------------------
    @Query("""
            select new com.hoteles.gestion.dto.consultas.ReservacionesPorHotelDTO(
                h.nombre, count(r.id), sum(r.noches), sum(r.total))
            from Reservacion r
            join r.habitacion ha
            join ha.hotel h
            where r.estado in :vendidas
            group by h.id, h.nombre
            order by h.nombre
            """)
    List<ReservacionesPorHotelDTO> resumenPorHotel(@Param("vendidas") Collection<EstadoReservacion> vendidas);
}

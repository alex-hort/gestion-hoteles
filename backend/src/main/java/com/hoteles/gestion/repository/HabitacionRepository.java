package com.hoteles.gestion.repository;

import com.hoteles.gestion.dto.consultas.DisponiblesPorHotelDTO;
import com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO;
import com.hoteles.gestion.dto.consultas.HabitacionPorHotelTipoDTO;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.Habitacion;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface HabitacionRepository extends JpaRepository<Habitacion, Long> {

    // ------------------------- CRUD / reglas de negocio -------------------------

    @Query("""
            select ha from Habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            order by h.nombre, ha.numero
            """)
    List<Habitacion> listarTodasConRelaciones();

    @Query("""
            select ha from Habitacion ha
            join fetch ha.hotel h
            join fetch ha.tipo t
            where ha.id = :id
            """)
    Optional<Habitacion> buscarConRelaciones(@Param("id") Long id);

    /** Bloquea la habitación mientras se registra una reservación (evita dos reservaciones simultáneas). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ha from Habitacion ha where ha.id = :id")
    Optional<Habitacion> bloquear(@Param("id") Long id);

    boolean existsByHotel_IdAndNumeroIgnoreCase(Long idHotel, String numero);

    boolean existsByHotel_IdAndNumeroIgnoreCaseAndIdNot(Long idHotel, String numero, Long id);

    long countByHotel_Id(Long idHotel);

    long countByTipo_Id(Long idTipo);

    @Query("select ha.hotel.id, count(ha) from Habitacion ha group by ha.hotel.id")
    List<Object[]> contarPorHotel();

    @Query("select ha.tipo.id, count(ha) from Habitacion ha group by ha.tipo.id")
    List<Object[]> contarPorTipo();

    // ------------------------- Historia de usuario 4 -------------------------
    // SELECT h.nombre, ha.numero, ha.piso, t.nombre, t.capacidad, t.precio_base
    // FROM habitacion ha INNER JOIN hotel h ... INNER JOIN tipo_habitacion t ...
    // WHERE ha.estado = 'Disponible' AND h.activo = TRUE   (+ filtros opcionales)
    // Capacidad y precio: los de la habitación si el administrador los personalizó; si no, los del tipo (COALESCE).
    @Query("""
            select new com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO(
                ha.id, h.nombre, ha.numero, ha.piso, t.nombre, coalesce(ha.capacidad, t.capacidad), coalesce(ha.precioNoche, t.precioBase))
            from Habitacion ha
            join ha.hotel h
            join ha.tipo t
            where ha.estado = :estado
              and h.activo = true
              and (:idHotel is null or h.id = :idHotel)
              and (:idTipo is null or t.id = :idTipo)
              and (:capacidad is null or coalesce(ha.capacidad, t.capacidad) >= :capacidad)
            order by h.nombre, ha.numero
            """)
    List<HabitacionDisponibleDTO> consultarDisponibles(@Param("estado") EstadoHabitacion estado,
                                                       @Param("idHotel") Long idHotel,
                                                       @Param("idTipo") Long idTipo,
                                                       @Param("capacidad") Integer capacidad);

    // ------------------------- Historia de usuario 5 -------------------------
    // INNER JOIN de las tres tablas, ORDER BY h.nombre, ha.numero
    @Query("""
            select new com.hoteles.gestion.dto.consultas.HabitacionPorHotelTipoDTO(
                h.nombre, ha.numero, ha.piso, ha.estado, t.nombre, coalesce(ha.capacidad, t.capacidad), coalesce(ha.precioNoche, t.precioBase))
            from Habitacion ha
            join ha.hotel h
            join ha.tipo t
            order by h.nombre, ha.numero
            """)
    List<HabitacionPorHotelTipoDTO> consultarPorHotelYTipo();

    // ------------------------- Consulta opcional (JOIN + WHERE + COUNT + GROUP BY) -------------------------
    @Query("""
            select new com.hoteles.gestion.dto.consultas.DisponiblesPorHotelDTO(h.nombre, count(ha.id))
            from Habitacion ha
            join ha.hotel h
            where ha.estado = :estado
            group by h.id, h.nombre
            order by h.nombre
            """)
    List<DisponiblesPorHotelDTO> contarDisponiblesPorHotel(@Param("estado") EstadoHabitacion estado);
}

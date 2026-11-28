package com.hoteles.gestion.service;

import com.hoteles.gestion.dto.consultas.DisponiblesPorHotelDTO;
import com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO;
import com.hoteles.gestion.dto.consultas.HabitacionPorHotelTipoDTO;
import com.hoteles.gestion.dto.consultas.ReservacionesPorHotelDTO;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ConsultaService {

    private final HabitacionRepository habitacionRepository;
    private final ReservacionRepository reservacionRepository;

    public ConsultaService(HabitacionRepository habitacionRepository, ReservacionRepository reservacionRepository) {
        this.habitacionRepository = habitacionRepository;
        this.reservacionRepository = reservacionRepository;
    }

    /** Historia 4: solo habitaciones 'Disponible' de hoteles activos. Filtros opcionales. */
    public List<HabitacionDisponibleDTO> habitacionesDisponibles(Long idHotel, Long idTipo, Integer capacidad) {
        if (capacidad != null && capacidad < 1) {
            throw new SolicitudInvalidaException("capacidad", "La capacidad mínima debe ser mayor que cero.");
        }
        return habitacionRepository.consultarDisponibles(EstadoHabitacion.DISPONIBLE, idHotel, idTipo, capacidad);
    }

    /** Historia 5: todas las habitaciones con su hotel y tipo, ordenadas por hotel y número. */
    public List<HabitacionPorHotelTipoDTO> habitacionesPorHotelYTipo() {
        return habitacionRepository.consultarPorHotelYTipo();
    }

    /** Consulta opcional: JOIN + WHERE + COUNT + GROUP BY. */
    public List<DisponiblesPorHotelDTO> disponiblesPorHotel() {
        return habitacionRepository.contarDisponiblesPorHotel(EstadoHabitacion.DISPONIBLE);
    }

    /** Consulta nueva: reservaciones vendidas por hotel (Confirmada, Hospedada o Finalizada) con COUNT + SUM + GROUP BY. */
    public List<ReservacionesPorHotelDTO> reservacionesPorHotel() {
        return reservacionRepository.resumenPorHotel(EstadoReservacion.VENDIDAS);
    }
}

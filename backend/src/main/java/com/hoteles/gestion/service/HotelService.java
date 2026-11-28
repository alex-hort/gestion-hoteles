package com.hoteles.gestion.service;

import com.hoteles.gestion.dto.HotelRequest;
import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.HotelRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class HotelService {

    private final HotelRepository hotelRepository;
    private final HabitacionRepository habitacionRepository;

    public HotelService(HotelRepository hotelRepository, HabitacionRepository habitacionRepository) {
        this.hotelRepository = hotelRepository;
        this.habitacionRepository = habitacionRepository;
    }

    public List<HotelResponse> listar() {
        Map<Long, Long> conteo = new HashMap<>();
        for (Object[] fila : habitacionRepository.contarPorHotel()) {
            conteo.put((Long) fila[0], (Long) fila[1]);
        }
        return hotelRepository.findAll(Sort.by("nombre")).stream()
                .map(h -> aRespuesta(h, conteo.getOrDefault(h.getId(), 0L)))
                .toList();
    }

    public HotelResponse obtener(Long id) {
        return aRespuesta(buscar(id));
    }

    @Transactional
    public HotelResponse crear(HotelRequest req) {
        Hotel hotel = new Hotel();
        copiar(req, hotel);
        hotel.setActivo(req.activo() == null || req.activo());
        return aRespuesta(hotelRepository.save(hotel));
    }

    @Transactional
    public HotelResponse actualizar(Long id, HotelRequest req) {
        Hotel hotel = buscar(id);
        copiar(req, hotel);
        if (req.activo() != null) {
            hotel.setActivo(req.activo());
        }
        return aRespuesta(hotelRepository.save(hotel));
    }

    @Transactional
    public HotelResponse cambiarActivo(Long id, boolean activo) {
        Hotel hotel = buscar(id);
        hotel.setActivo(activo);
        return aRespuesta(hotelRepository.save(hotel));
    }

    /** Regla: no se elimina un hotel con habitaciones asociadas; en su lugar se puede marcar como inactivo. */
    @Transactional
    public void eliminar(Long id) {
        Hotel hotel = buscar(id);
        long habitaciones = habitacionRepository.countByHotel_Id(id);
        if (habitaciones > 0) {
            throw new ReglaNegocioException("No se puede eliminar el hotel «" + hotel.getNombre() + "» porque tiene "
                    + habitaciones + (habitaciones == 1 ? " habitación asociada" : " habitaciones asociadas")
                    + ". En su lugar, puede marcarlo como inactivo.");
        }
        hotelRepository.delete(hotel);
    }

    private Hotel buscar(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El hotel con id " + id + " no existe."));
    }

    private void copiar(HotelRequest req, Hotel hotel) {
        hotel.setNombre(req.nombre().trim());
        hotel.setDireccion(req.direccion().trim());
        hotel.setCiudad(req.ciudad().trim());
        hotel.setTelefono(req.telefono().trim());
        hotel.setCorreo(req.correo().trim());
    }

    private HotelResponse aRespuesta(Hotel h) {
        return aRespuesta(h, habitacionRepository.countByHotel_Id(h.getId()));
    }

    private HotelResponse aRespuesta(Hotel h, long totalHabitaciones) {
        return new HotelResponse(h.getId(), h.getNombre(), h.getDireccion(), h.getCiudad(),
                h.getTelefono(), h.getCorreo(), h.isActivo(), totalHabitaciones);
    }
}

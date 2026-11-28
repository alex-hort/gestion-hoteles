package com.hoteles.gestion.service;

import com.hoteles.gestion.dto.HabitacionRequest;
import com.hoteles.gestion.dto.HabitacionResponse;
import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Habitacion;
import com.hoteles.gestion.entity.Hotel;
import com.hoteles.gestion.entity.TipoHabitacion;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.HotelRepository;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.TipoHabitacionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class HabitacionService {

    private final HabitacionRepository habitacionRepository;
    private final HotelRepository hotelRepository;
    private final TipoHabitacionRepository tipoRepository;
    private final ReservacionRepository reservacionRepository;
    private final ImagenService imagenes;

    public HabitacionService(HabitacionRepository habitacionRepository,
                             HotelRepository hotelRepository,
                             TipoHabitacionRepository tipoRepository,
                             ReservacionRepository reservacionRepository,
                             ImagenService imagenes) {
        this.habitacionRepository = habitacionRepository;
        this.hotelRepository = hotelRepository;
        this.tipoRepository = tipoRepository;
        this.reservacionRepository = reservacionRepository;
        this.imagenes = imagenes;
    }

    public List<HabitacionResponse> listar() {
        return habitacionRepository.listarTodasConRelaciones().stream().map(this::aRespuesta).toList();
    }

    public HabitacionResponse obtener(Long id) {
        return aRespuesta(buscar(id));
    }

    @Transactional
    public HabitacionResponse crear(HabitacionRequest req) {
        Hotel hotel = buscarHotel(req.idHotel());
        TipoHabitacion tipo = buscarTipo(req.idTipo());
        String numero = req.numero().trim();

        if (!hotel.isActivo()) {
            throw new ReglaNegocioException("El hotel «" + hotel.getNombre()
                    + "» está inactivo y no admite nuevas habitaciones.");
        }
        if (habitacionRepository.existsByHotel_IdAndNumeroIgnoreCase(hotel.getId(), numero)) {
            throw duplicada(numero, hotel);
        }

        Habitacion hab = new Habitacion();
        hab.setHotel(hotel);
        hab.setTipo(tipo);
        hab.setNumero(numero);
        hab.setPiso(req.piso());
        hab.setEstado(req.estado());
        personalizar(hab, req);
        return aRespuesta(habitacionRepository.saveAndFlush(hab));
    }

    @Transactional
    public HabitacionResponse actualizar(Long id, HabitacionRequest req) {
        Habitacion hab = buscar(id);
        Hotel hotel = buscarHotel(req.idHotel());
        TipoHabitacion tipo = buscarTipo(req.idTipo());
        String numero = req.numero().trim();

        boolean cambiaDeHotel = !hab.getHotel().getId().equals(hotel.getId());
        if (cambiaDeHotel && !hotel.isActivo()) {
            throw new ReglaNegocioException("El hotel «" + hotel.getNombre()
                    + "» está inactivo y no admite nuevas habitaciones.");
        }
        if (habitacionRepository.existsByHotel_IdAndNumeroIgnoreCaseAndIdNot(hotel.getId(), numero, id)) {
            throw duplicada(numero, hotel);
        }

        hab.setHotel(hotel);
        hab.setTipo(tipo);
        hab.setNumero(numero);
        hab.setPiso(req.piso());
        hab.setEstado(req.estado());
        personalizar(hab, req);
        return aRespuesta(habitacionRepository.saveAndFlush(hab));
    }

    /**
     * Cambio rápido de estado (Disponible / Limpieza / Mantenimiento…), por ejemplo desde el asistente del administrador.
     * No se manda a mantenimiento ni se marca disponible una habitación con un huésped hospedado.
     */
    @Transactional
    public HabitacionResponse cambiarEstado(Long id, EstadoHabitacion estado) {
        Habitacion hab = buscar(id);
        boolean hospedado = reservacionRepository.listarConRelaciones().stream()
                .anyMatch(r -> r.getHabitacion().getId().equals(id) && r.getEstado() == EstadoReservacion.HOSPEDADA);
        if (hospedado && estado != EstadoHabitacion.OCUPADA) {
            throw new ReglaNegocioException("La habitación " + hab.getNumero() + " tiene un huésped hospedado. Registre primero su check-out.");
        }
        hab.setEstado(estado);
        return aRespuesta(habitacionRepository.saveAndFlush(hab));
    }

    /** Precio, capacidad y descripción propios (vacío = se usan los del tipo). */
    private void personalizar(Habitacion hab, HabitacionRequest req) {
        hab.setPrecioNoche(req.precioNoche());
        hab.setCapacidad(req.capacidad());
        hab.setDescripcion(req.descripcion() == null || req.descripcion().isBlank() ? null : req.descripcion().trim());
    }

    // ------------------------------------------------------------------ fotografía

    @Transactional
    public HabitacionResponse cambiarImagen(Long id, MultipartFile archivo) {
        Habitacion hab = buscar(id);
        String nueva = imagenes.guardar(id, archivo);
        String anterior = hab.getImagen();
        hab.setImagen(nueva);
        habitacionRepository.saveAndFlush(hab);
        imagenes.eliminar(anterior);
        return aRespuesta(hab);
    }

    @Transactional
    public HabitacionResponse quitarImagen(Long id) {
        Habitacion hab = buscar(id);
        imagenes.eliminar(hab.getImagen());
        hab.setImagen(null);
        return aRespuesta(habitacionRepository.saveAndFlush(hab));
    }

    public record Foto(byte[] bytes, String tipoContenido) {
    }

    /** Bytes y tipo de la foto, o 404 si no tiene. */
    public Foto imagen(Long id) {
        Habitacion hab = buscar(id);
        if (hab.getImagen() == null) {
            throw new RecursoNoEncontradoException("La habitación no tiene fotografía.");
        }
        return new Foto(imagenes.leer(hab.getImagen()), imagenes.tipoDeContenido(hab.getImagen()));
    }

    @Transactional
    public void eliminar(Long id) {
        if (!habitacionRepository.existsById(id)) {
            throw new RecursoNoEncontradoException("La habitación con id " + id + " no existe, no se puede eliminar.");
        }
        long reservaciones = reservacionRepository.countByHabitacion_Id(id);
        if (reservaciones > 0) {
            throw new ReglaNegocioException("No se puede eliminar la habitación porque tiene " + reservaciones
                    + (reservaciones == 1 ? " reservación registrada" : " reservaciones registradas")
                    + ". Puede cambiar su estado a Mantenimiento para que ya no se ofrezca.");
        }
        String imagen = habitacionRepository.findById(id).map(Habitacion::getImagen).orElse(null);
        habitacionRepository.deleteById(id);
        imagenes.eliminar(imagen);
    }

    private Habitacion buscar(Long id) {
        return habitacionRepository.buscarConRelaciones(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("La habitación con id " + id + " no existe."));
    }

    private Hotel buscarHotel(Long id) {
        return hotelRepository.findById(id)
                .orElseThrow(() -> new SolicitudInvalidaException("idHotel", "El hotel seleccionado no existe."));
    }

    private TipoHabitacion buscarTipo(Long id) {
        return tipoRepository.findById(id)
                .orElseThrow(() -> new SolicitudInvalidaException("idTipo", "El tipo de habitación seleccionado no existe."));
    }

    private ReglaNegocioException duplicada(String numero, Hotel hotel) {
        return new ReglaNegocioException("Ya existe la habitación " + numero + " en el hotel «" + hotel.getNombre()
                + "». El número puede repetirse en otros hoteles, pero no dentro del mismo.");
    }

    public static String urlImagen(Habitacion h) {
        return h.getImagen() == null ? null : "/habitaciones/" + h.getId() + "/imagen?v=" + h.getImagen();
    }

    private HabitacionResponse aRespuesta(Habitacion h) {
        return new HabitacionResponse(h.getId(), h.getHotel().getId(), h.getHotel().getNombre(), h.getHotel().isActivo(),
                h.getTipo().getId(), h.getTipo().getNombre(), h.getCapacidadEfectiva(), h.getPrecioEfectivo(),
                h.getNumero(), h.getPiso(), h.getEstado(), h.getDescripcionEfectiva(), h.getPrecioNoche(), h.getCapacidad(),
                h.getDescripcion(), h.getTipo().getPrecioBase(), h.getTipo().getCapacidad(), urlImagen(h));
    }
}

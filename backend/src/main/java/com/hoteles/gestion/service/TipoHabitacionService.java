package com.hoteles.gestion.service;

import com.hoteles.gestion.dto.TipoHabitacionRequest;
import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.entity.TipoHabitacion;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.repository.HabitacionRepository;
import com.hoteles.gestion.repository.TipoHabitacionRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@Transactional(readOnly = true)
public class TipoHabitacionService {

    private final TipoHabitacionRepository tipoRepository;
    private final HabitacionRepository habitacionRepository;

    public TipoHabitacionService(TipoHabitacionRepository tipoRepository, HabitacionRepository habitacionRepository) {
        this.tipoRepository = tipoRepository;
        this.habitacionRepository = habitacionRepository;
    }

    public List<TipoHabitacionResponse> listar() {
        Map<Long, Long> conteo = new HashMap<>();
        for (Object[] fila : habitacionRepository.contarPorTipo()) {
            conteo.put((Long) fila[0], (Long) fila[1]);
        }
        return tipoRepository.findAll(Sort.by("nombre")).stream()
                .map(t -> aRespuesta(t, conteo.getOrDefault(t.getId(), 0L)))
                .toList();
    }

    public TipoHabitacionResponse obtener(Long id) {
        TipoHabitacion tipo = buscar(id);
        return aRespuesta(tipo, habitacionRepository.countByTipo_Id(id));
    }

    @Transactional
    public TipoHabitacionResponse crear(TipoHabitacionRequest req) {
        String nombre = req.nombre().trim();
        if (tipoRepository.existsByNombreIgnoreCase(nombre)) {
            throw new ReglaNegocioException("Ya existe un tipo de habitación llamado «" + nombre + "».");
        }
        TipoHabitacion tipo = new TipoHabitacion();
        copiar(req, tipo);
        return aRespuesta(tipoRepository.save(tipo), 0);
    }

    @Transactional
    public TipoHabitacionResponse actualizar(Long id, TipoHabitacionRequest req) {
        TipoHabitacion tipo = buscar(id);
        String nombre = req.nombre().trim();
        if (tipoRepository.existsByNombreIgnoreCaseAndIdNot(nombre, id)) {
            throw new ReglaNegocioException("Ya existe otro tipo de habitación llamado «" + nombre + "».");
        }
        copiar(req, tipo);
        return aRespuesta(tipoRepository.save(tipo), habitacionRepository.countByTipo_Id(id));
    }

    /** Regla: un tipo utilizado por alguna habitación no puede eliminarse. */
    @Transactional
    public void eliminar(Long id) {
        TipoHabitacion tipo = buscar(id);
        long usos = habitacionRepository.countByTipo_Id(id);
        if (usos > 0) {
            throw new ReglaNegocioException("No se puede eliminar el tipo «" + tipo.getNombre() + "» porque lo utilizan "
                    + usos + (usos == 1 ? " habitación." : " habitaciones."));
        }
        tipoRepository.delete(tipo);
    }

    private TipoHabitacion buscar(Long id) {
        return tipoRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("El tipo de habitación con id " + id + " no existe."));
    }

    private void copiar(TipoHabitacionRequest req, TipoHabitacion tipo) {
        tipo.setNombre(req.nombre().trim());
        tipo.setCapacidad(req.capacidad());
        tipo.setDescripcion(req.descripcion().trim());
        tipo.setPrecioBase(req.precioBase());
    }

    private TipoHabitacionResponse aRespuesta(TipoHabitacion t, long habitaciones) {
        return new TipoHabitacionResponse(t.getId(), t.getNombre(), t.getCapacidad(), t.getDescripcion(),
                t.getPrecioBase(), habitaciones);
    }
}

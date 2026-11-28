package com.hoteles.gestion.ia;

import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.service.HotelService;
import com.hoteles.gestion.service.TipoHabitacionService;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.List;
import java.util.function.Function;

/** Convierte los nombres que escribe el usuario ("hotel paraiso") en registros reales de la base de datos. */
@Component
public class CatalogoIA {

    private final HotelService hotelService;
    private final TipoHabitacionService tipoService;

    public CatalogoIA(HotelService hotelService, TipoHabitacionService tipoService) {
        this.hotelService = hotelService;
        this.tipoService = tipoService;
    }

    /** Texto vacío, "null", "todos", etc. significan "sin filtro". */
    public static String limpiar(String valor) {
        if (valor == null) return null;
        String t = valor.trim();
        String n = normalizar(t);
        if (n.isEmpty() || n.equals("null") || n.equals("todos") || n.equals("todas") || n.equals("ninguno")) return null;
        return t;
    }

    public static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase().trim();
    }

    public List<HotelResponse> hotelesQueCoinciden(String nombre) {
        return coincidencias(hotelService.listar(), nombre, HotelResponse::nombre);
    }

    public List<TipoHabitacionResponse> tiposQueCoinciden(String nombre) {
        return coincidencias(tipoService.listar(), nombre, TipoHabitacionResponse::nombre);
    }

    public String nombresDeHoteles() {
        return String.join(", ", hotelService.listar().stream().map(HotelResponse::nombre).toList());
    }

    public String nombresDeTipos() {
        return String.join(", ", tipoService.listar().stream().map(TipoHabitacionResponse::nombre).toList());
    }

    /** Coincidencia exacta (sin acentos ni mayúsculas); si no hay, las que contienen el texto. */
    private <T> List<T> coincidencias(List<T> todos, String nombre, Function<T, String> campo) {
        String buscado = normalizar(nombre);
        List<T> exactas = todos.stream().filter(t -> normalizar(campo.apply(t)).equals(buscado)).toList();
        if (!exactas.isEmpty()) return exactas;
        return todos.stream().filter(t -> normalizar(campo.apply(t)).contains(buscado)).toList();
    }
}

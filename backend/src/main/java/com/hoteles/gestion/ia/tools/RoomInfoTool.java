package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.dto.consultas.HabitacionPorHotelTipoDTO;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.service.ConsultaService;
import com.hoteles.gestion.service.TipoHabitacionService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Solo lectura: tipos de habitación y listado de habitaciones (Historia de usuario 5). */
@Component
public class RoomInfoTool {

    public record TipoIA(String tipo, Integer capacidad, String descripcion, BigDecimal precioBasePorNoche, long habitacionesRegistradas) {
    }

    public record HabitacionIA(String hotel, String habitacion, Integer piso, String estado, String tipo, Integer capacidad,
                               BigDecimal precioBasePorNoche) {
    }

    private final TipoHabitacionService tipoService;
    private final ConsultaService consultaService;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;

    public RoomInfoTool(TipoHabitacionService tipoService, ConsultaService consultaService, CatalogoIA catalogo,
                        RegistroHerramientas registro) {
        this.tipoService = tipoService;
        this.consultaService = consultaService;
        this.catalogo = catalogo;
        this.registro = registro;
    }

    @Tool(description = "Consulta los tipos de habitación (Sencilla, Doble, Familiar, Suite...) con su capacidad, descripción y precio base por noche. "
            + "Úsala cuando pregunten qué tipos de habitación existen, cuánto cuestan o cuántas personas caben.")
    public ResultadoHerramienta consultarTiposHabitacion() {
        return registro.ejecutar("consultarTiposHabitacion", new LinkedHashMap<>(), () -> {
            List<TipoIA> datos = tipoService.listar().stream().map((TipoHabitacionResponse t) ->
                    new TipoIA(t.nombre(), t.capacidad(), t.descripcion(), t.precioBase(), t.habitacionesAsociadas())).toList();
            return new ResultadoHerramienta(datos.size() + " tipo(s) de habitación.", datos);
        });
    }

    @Tool(description = "Lista TODAS las habitaciones registradas (en cualquier estado: Disponible, Reservada, Ocupada, Limpieza o Mantenimiento) con su hotel, número, piso, "
            + "estado, tipo, capacidad y precio. Úsala cuando pidan las habitaciones de un hotel o de un tipo, o un inventario general. "
            + "Para saber solo cuáles están libres usa consultarHabitacionesDisponibles.")
    public ResultadoHerramienta consultarHabitaciones(
            @ToolParam(description = "Nombre del hotel, por ejemplo: Hotel Paraíso. Déjalo vacío para todos los hoteles.", required = false) String nombreHotel,
            @ToolParam(description = "Nombre del tipo de habitación, por ejemplo: Doble. Déjalo vacío para todos los tipos.", required = false) String nombreTipo) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        args.put("nombreTipo", nombreTipo);
        return registro.ejecutar("consultarHabitaciones", args, () -> {
            String hotel = CatalogoIA.limpiar(nombreHotel);
            String tipo = CatalogoIA.limpiar(nombreTipo);
            String nombreHotelReal = null;
            String nombreTipoReal = null;
            if (hotel != null) {
                var coincidencias = catalogo.hotelesQueCoinciden(hotel);
                if (coincidencias.isEmpty()) {
                    return new ResultadoHerramienta("No existe ningún hotel llamado '" + hotel + "'. Hoteles registrados: "
                            + catalogo.nombresDeHoteles() + ".", List.of());
                }
                if (coincidencias.size() > 1) {
                    return new ResultadoHerramienta("Hay varios hoteles que coinciden con '" + hotel + "': "
                            + String.join(", ", coincidencias.stream().map(h -> h.nombre()).toList())
                            + ". Pide al usuario que indique cuál.", List.of());
                }
                nombreHotelReal = coincidencias.get(0).nombre();
            }
            if (tipo != null) {
                var coincidencias = catalogo.tiposQueCoinciden(tipo);
                if (coincidencias.isEmpty()) {
                    return new ResultadoHerramienta("No existe el tipo de habitación '" + tipo + "'. Tipos registrados: "
                            + catalogo.nombresDeTipos() + ".", List.of());
                }
                if (coincidencias.size() > 1) {
                    return new ResultadoHerramienta("Hay varios tipos que coinciden con '" + tipo + "': "
                            + String.join(", ", coincidencias.stream().map(t -> t.nombre()).toList())
                            + ". Pide al usuario que indique cuál.", List.of());
                }
                nombreTipoReal = coincidencias.get(0).nombre();
            }
            final String hotelFiltro = nombreHotelReal;
            final String tipoFiltro = nombreTipoReal;
            List<HabitacionIA> datos = consultaService.habitacionesPorHotelYTipo().stream()
                    .filter(x -> hotelFiltro == null || x.hotel().equals(hotelFiltro))
                    .filter(x -> tipoFiltro == null || x.tipo().equals(tipoFiltro))
                    .map((HabitacionPorHotelTipoDTO x) -> new HabitacionIA(x.hotel(), x.habitacion(), x.piso(), x.estado().getEtiqueta(),
                            x.tipo(), x.capacidad(), x.precioBase()))
                    .toList();
            return new ResultadoHerramienta(datos.size() + " habitación(es) encontrada(s).", datos);
        });
    }
}

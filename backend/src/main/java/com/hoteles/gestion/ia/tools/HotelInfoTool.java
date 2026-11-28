package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.service.HotelService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Solo lectura: catálogo de hoteles (tabla hotel + conteo de habitaciones). */
@Component
public class HotelInfoTool {

    public record HotelIA(String hotel, String ciudad, String direccion, String telefono, String correo,
                          String estado, long totalHabitaciones) {
    }

    private final HotelService hotelService;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;

    public HotelInfoTool(HotelService hotelService, CatalogoIA catalogo, RegistroHerramientas registro) {
        this.hotelService = hotelService;
        this.catalogo = catalogo;
        this.registro = registro;
    }

    @Tool(description = "Consulta los hoteles de la cadena: nombre, ciudad, dirección, teléfono, si el hotel está Activo o Inactivo "
            + "y cuántas habitaciones tiene registradas en total (sin importar su estado). "
            + "Úsala cuando pregunten qué hoteles existen, cuántas habitaciones tiene cada hotel o por los datos de un hotel.")
    public ResultadoHerramienta consultarHoteles(
            @ToolParam(description = "Nombre del hotel a consultar, por ejemplo: Hotel Paraíso. Déjalo vacío para listar todos los hoteles.",
                    required = false) String nombreHotel) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        return registro.ejecutar("consultarHoteles", args, () -> {
            String filtro = CatalogoIA.limpiar(nombreHotel);
            List<HotelResponse> hoteles = filtro == null ? hotelService.listar() : catalogo.hotelesQueCoinciden(filtro);
            if (hoteles.isEmpty()) {
                return new ResultadoHerramienta("No existe ningún hotel llamado '" + filtro + "'. Hoteles registrados: "
                        + catalogo.nombresDeHoteles() + ".", List.of());
            }
            List<HotelIA> datos = hoteles.stream().map(h -> new HotelIA(h.nombre(), h.ciudad(), h.direccion(), h.telefono(),
                    h.correo(), h.activo() ? "Activo" : "Inactivo", h.totalHabitaciones())).toList();
            return new ResultadoHerramienta(datos.size() + " hotel(es) encontrado(s).", datos);
        });
    }
}

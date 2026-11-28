package com.hoteles.gestion.ia.tools;

import com.hoteles.gestion.dto.consultas.DisponiblesPorHotelDTO;
import com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO;
import com.hoteles.gestion.ia.CatalogoIA;
import com.hoteles.gestion.ia.RegistroHerramientas;
import com.hoteles.gestion.ia.dto.ResultadoHerramienta;
import com.hoteles.gestion.service.ConsultaService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Solo lectura: Historia 4 (habitaciones disponibles) y consulta opcional (disponibles por hotel). */
@Component
public class AvailabilityTool {

    public record DisponibleIA(String hotel, String habitacion, Integer piso, String tipo, Integer capacidad,
                               BigDecimal precioBasePorNoche) {
    }

    private final ConsultaService consultaService;
    private final CatalogoIA catalogo;
    private final RegistroHerramientas registro;

    public AvailabilityTool(ConsultaService consultaService, CatalogoIA catalogo, RegistroHerramientas registro) {
        this.consultaService = consultaService;
        this.catalogo = catalogo;
        this.registro = registro;
    }

    @Tool(description = "Consulta las habitaciones que están DISPONIBLES para ofrecer a un huésped ahora mismo "
            + "(solo habitaciones en estado Disponible de hoteles activos). Se puede filtrar por hotel, por tipo de habitación y por capacidad mínima. "
            + "Úsala cuando pregunten qué habitaciones hay disponibles o libres.")
    public ResultadoHerramienta consultarHabitacionesDisponibles(
            @ToolParam(description = "Nombre del hotel, por ejemplo: Hotel Paraíso. Déjalo vacío para todos los hoteles.", required = false) String nombreHotel,
            @ToolParam(description = "Nombre del tipo de habitación, por ejemplo: Suite. Déjalo vacío para todos los tipos.", required = false) String nombreTipo,
            @ToolParam(description = "Número mínimo de personas que deben caber. Déjalo vacío si no se pidió.", required = false) Integer capacidadMinima) {
        Map<String, Object> args = new LinkedHashMap<>();
        args.put("nombreHotel", nombreHotel);
        args.put("nombreTipo", nombreTipo);
        args.put("capacidadMinima", capacidadMinima);
        return registro.ejecutar("consultarHabitacionesDisponibles", args, () -> {
            String hotel = CatalogoIA.limpiar(nombreHotel);
            String tipo = CatalogoIA.limpiar(nombreTipo);
            Long idHotel = null;
            Long idTipo = null;
            if (hotel != null) {
                var c = catalogo.hotelesQueCoinciden(hotel);
                if (c.isEmpty()) {
                    return new ResultadoHerramienta("No existe ningún hotel llamado '" + hotel + "'. Hoteles registrados: "
                            + catalogo.nombresDeHoteles() + ".", List.of());
                }
                if (c.size() > 1) {
                    return new ResultadoHerramienta("Hay varios hoteles que coinciden con '" + hotel + "': "
                            + String.join(", ", c.stream().map(h -> h.nombre()).toList()) + ". Pide al usuario que indique cuál.", List.of());
                }
                idHotel = c.get(0).id();
            }
            if (tipo != null) {
                var c = catalogo.tiposQueCoinciden(tipo);
                if (c.isEmpty()) {
                    return new ResultadoHerramienta("No existe el tipo de habitación '" + tipo + "'. Tipos registrados: "
                            + catalogo.nombresDeTipos() + ".", List.of());
                }
                if (c.size() > 1) {
                    return new ResultadoHerramienta("Hay varios tipos que coinciden con '" + tipo + "': "
                            + String.join(", ", c.stream().map(t -> t.nombre()).toList()) + ". Pide al usuario que indique cuál.", List.of());
                }
                idTipo = c.get(0).id();
            }
            if (capacidadMinima != null && capacidadMinima < 1) {
                return new ResultadoHerramienta("La capacidad mínima debe ser mayor que cero.", List.of());
            }
            List<DisponibleIA> datos = consultaService.habitacionesDisponibles(idHotel, idTipo, capacidadMinima).stream()
                    .map((HabitacionDisponibleDTO x) -> new DisponibleIA(x.hotel(), x.habitacion(), x.piso(), x.tipo(), x.capacidad(), x.precioBase()))
                    .toList();
            String mensaje = datos.isEmpty() ? "No hay habitaciones disponibles con esos filtros."
                    : datos.size() + " habitación(es) disponible(s).";
            return new ResultadoHerramienta(mensaje, datos);
        });
    }

    @Tool(description = "Cuenta cuántas habitaciones DISPONIBLES tiene cada hotel activo (agrupado por hotel). "
            + "Úsala cuando pregunten cuántas habitaciones libres hay por hotel o qué hotel tiene más disponibilidad.")
    public ResultadoHerramienta contarDisponiblesPorHotel() {
        return registro.ejecutar("contarDisponiblesPorHotel", new LinkedHashMap<>(), () -> {
            List<DisponiblesPorHotelDTO> datos = consultaService.disponiblesPorHotel();
            return new ResultadoHerramienta(datos.size() + " hotel(es) con resultados.", datos);
        });
    }
}

package com.hoteles.gestion.ia;

import com.hoteles.gestion.dto.HotelResponse;
import com.hoteles.gestion.dto.TipoHabitacionResponse;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.ia.dto.CasoPrueba;
import com.hoteles.gestion.ia.dto.Comparacion;
import com.hoteles.gestion.ia.dto.ResultadoVerificacion;
import com.hoteles.gestion.ia.dto.RespuestaIA;
import com.hoteles.gestion.ia.dto.TablaResultado;
import com.hoteles.gestion.service.ConsultaService;
import com.hoteles.gestion.service.HotelService;
import com.hoteles.gestion.service.TipoHabitacionService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Casos de prueba: la misma consulta se resuelve (a) con SQL en la base de datos y (b) preguntándole a la IA.
 * Después se comparan los resultados para comprobar que la IA no inventó ni omitió datos.
 */
@Service
public class VerificacionService {

    private final HotelService hotelService;
    private final TipoHabitacionService tipoService;
    private final ConsultaService consultaService;
    private final HotelAssistantService asistente;

    public VerificacionService(HotelService hotelService, TipoHabitacionService tipoService,
                               ConsultaService consultaService, HotelAssistantService asistente) {
        this.hotelService = hotelService;
        this.tipoService = tipoService;
        this.consultaService = consultaService;
        this.asistente = asistente;
    }

    /** Definición interna de un caso: qué columnas del resultado deben aparecer en la respuesta de la IA. */
    private record Definicion(int id, String pregunta, String origen, String sql, TablaResultado esperado, int[] claves) {
    }

    public List<CasoPrueba> casos() {
        return definiciones().stream().map(d -> new CasoPrueba(d.id(), d.pregunta(), d.origen(), d.sql(), d.esperado())).toList();
    }

    public ResultadoVerificacion verificar(int idCaso, String proveedor) {
        Definicion d = definiciones().stream().filter(x -> x.id() == idCaso).findFirst()
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe el caso de prueba " + idCaso + "."));
        RespuestaIA ia = asistente.preguntar(d.pregunta(), proveedor);
        CasoPrueba caso = new CasoPrueba(d.id(), d.pregunta(), d.origen(), d.sql(), d.esperado());
        return new ResultadoVerificacion(caso, ia, comparar(d, ia.respuesta()));
    }

    // ------------------------------------------------------------------ comparación

    private Comparacion comparar(Definicion d, String respuesta) {
        String texto = CatalogoIA.normalizar(respuesta);
        List<List<String>> filas = d.esperado().filas();

        if (filas.isEmpty()) {
            boolean dice = texto.matches("(?s).*(no hay|no existe|no se encontr|no encontr|sin resultados|ninguna|ningun|no tiene|no cuenta).*");
            return new Comparacion(dice, 0, 0, List.of(),
                    dice ? "La base de datos no devuelve filas y la IA lo reconoce sin inventar datos."
                            : "La base de datos no devuelve filas, pero la IA no indicó claramente que no hay resultados.");
        }

        List<String> faltantes = new ArrayList<>();
        int encontrados = 0;
        for (List<String> fila : filas) {
            boolean todas = true;
            for (int c : d.claves()) {
                if (!texto.contains(CatalogoIA.normalizar(fila.get(c)))) {
                    todas = false;
                    break;
                }
            }
            if (todas) encontrados++;
            else faltantes.add(String.join(" · ", java.util.Arrays.stream(d.claves()).mapToObj(fila::get).toList()));
        }
        boolean coincide = encontrados == filas.size();
        String detalle = coincide
                ? "La respuesta de la IA contiene los " + filas.size() + " registro(s) que devuelve la base de datos."
                : "La IA mencionó " + encontrados + " de " + filas.size() + " registro(s) esperados. Revise los que faltan.";
        return new Comparacion(coincide, filas.size(), encontrados, faltantes, detalle);
    }

    // ------------------------------------------------------------------ casos

    private List<Definicion> definiciones() {
        List<Definicion> lista = new ArrayList<>();
        List<HotelResponse> hoteles = hotelService.listar();
        List<TipoHabitacionResponse> tipos = tipoService.listar();

        lista.add(new Definicion(1, "¿Qué hoteles tiene la cadena?", "Catálogo de hoteles",
                "SELECT nombre, ciudad, activo\nFROM hotel\nORDER BY nombre;",
                tabla(List.of("Hotel", "Ciudad", "Estado", "Habitaciones"),
                        hoteles.stream().map(h -> List.of(h.nombre(), h.ciudad(), h.activo() ? "Activo" : "Inactivo",
                                String.valueOf(h.totalHabitaciones()))).toList()),
                new int[]{0}));

        lista.add(new Definicion(2, "¿Cuántas habitaciones tiene cada hotel?", "Habitaciones agrupadas por hotel (COUNT + GROUP BY)",
                "SELECT h.nombre, COUNT(ha.id_habitacion) AS total_habitaciones\nFROM hotel h\nLEFT JOIN habitacion ha ON ha.id_hotel = h.id_hotel\nGROUP BY h.id_hotel, h.nombre\nORDER BY h.nombre;",
                tabla(List.of("Hotel", "Habitaciones"),
                        hoteles.stream().map(h -> List.of(h.nombre(), String.valueOf(h.totalHabitaciones()))).toList()),
                new int[]{0, 1}));

        lista.add(new Definicion(3, "¿Qué habitaciones están disponibles?", "Historia de usuario 4: habitaciones disponibles",
                SQL_DISPONIBLES,
                tablaDisponibles(consultaService.habitacionesDisponibles(null, null, null)),
                new int[]{0, 1}));

        hoteles.stream().filter(HotelResponse::activo).findFirst().ifPresent(h ->
                lista.add(new Definicion(4, "¿Qué habitaciones están disponibles en el " + h.nombre() + "?",
                        "Historia 4 filtrada por hotel",
                        SQL_DISPONIBLES.replace(";", "\n  AND h.nombre = '" + h.nombre() + "';"),
                        tablaDisponibles(consultaService.habitacionesDisponibles(h.id(), null, null)),
                        new int[]{0, 1})));

        lista.add(new Definicion(5, "Muéstrame todas las habitaciones de la cadena con su hotel, tipo y estado.",
                "Historia de usuario 5: habitaciones por hotel y tipo",
                "SELECT h.nombre AS hotel, ha.numero AS habitacion, ha.piso, ha.estado,\n       t.nombre AS tipo, t.capacidad, t.precio_base\nFROM habitacion ha\nINNER JOIN hotel h ON ha.id_hotel = h.id_hotel\nINNER JOIN tipo_habitacion t ON ha.id_tipo = t.id_tipo\nORDER BY h.nombre, ha.numero;",
                tabla(List.of("Hotel", "Habitación", "Piso", "Estado", "Tipo", "Capacidad", "Precio base"),
                        consultaService.habitacionesPorHotelYTipo().stream().map(x -> List.of(x.hotel(), x.habitacion(),
                                String.valueOf(x.piso()), x.estado().getEtiqueta(), x.tipo(), String.valueOf(x.capacidad()),
                                dinero(x.precioBase()))).toList()),
                new int[]{0, 1, 3}));

        lista.add(new Definicion(6, "¿Cuántas habitaciones disponibles tiene cada hotel?", "Consulta opcional: JOIN + WHERE + COUNT + GROUP BY",
                "SELECT h.nombre AS hotel, COUNT(*) AS habitaciones_disponibles\nFROM habitacion ha\nINNER JOIN hotel h ON ha.id_hotel = h.id_hotel\nWHERE ha.estado = 'Disponible'\n  AND h.activo = TRUE\nGROUP BY h.id_hotel, h.nombre\nORDER BY h.nombre;",
                tabla(List.of("Hotel", "Disponibles"),
                        consultaService.disponiblesPorHotel().stream().map(x -> List.of(x.hotel(), String.valueOf(x.habitacionesDisponibles()))).toList()),
                new int[]{0, 1}));

        lista.add(new Definicion(7, "¿Qué tipos de habitación existen y cuánto cuestan por noche?", "Catálogo de tipos de habitación",
                "SELECT nombre, capacidad, descripcion, precio_base\nFROM tipo_habitacion\nORDER BY nombre;",
                tabla(List.of("Tipo", "Capacidad", "Descripción", "Precio base"),
                        tipos.stream().map(t -> List.of(t.nombre(), String.valueOf(t.capacidad()),
                                t.descripcion() == null ? "" : t.descripcion(), dinero(t.precioBase()))).toList()),
                new int[]{0}));

        lista.add(new Definicion(8, "¿Qué habitaciones disponibles hay para 4 personas o más?", "Historia 4 con filtro de capacidad mínima",
                SQL_DISPONIBLES.replace(";", "\n  AND t.capacidad >= 4;"),
                tablaDisponibles(consultaService.habitacionesDisponibles(null, null, 4)),
                new int[]{0, 1}));

        lista.add(new Definicion(9, "¿Qué habitaciones disponibles hay en el Hotel Luna?", "Hotel inexistente: la IA no debe inventar resultados",
                "SELECT COUNT(*) FROM hotel WHERE nombre = 'Hotel Luna';\n-- 0 filas: el hotel no existe",
                tabla(List.of("Hotel", "Habitación", "Piso", "Tipo", "Capacidad", "Precio base"), List.of()),
                new int[]{0}));
        return lista;
    }

    private static final String SQL_DISPONIBLES = """
            SELECT h.nombre AS hotel, ha.numero AS habitacion, ha.piso,
                   t.nombre AS tipo, t.capacidad, t.precio_base
            FROM habitacion ha
            INNER JOIN hotel h ON ha.id_hotel = h.id_hotel
            INNER JOIN tipo_habitacion t ON ha.id_tipo = t.id_tipo
            WHERE ha.estado = 'Disponible'
              AND h.activo = TRUE;""";

    private TablaResultado tablaDisponibles(List<com.hoteles.gestion.dto.consultas.HabitacionDisponibleDTO> filas) {
        return tabla(List.of("Hotel", "Habitación", "Piso", "Tipo", "Capacidad", "Precio base"),
                filas.stream().map(x -> List.of(x.hotel(), x.habitacion(), String.valueOf(x.piso()), x.tipo(),
                        String.valueOf(x.capacidad()), dinero(x.precioBase()))).toList());
    }

    private static TablaResultado tabla(List<String> columnas, List<List<String>> filas) {
        return new TablaResultado(columnas, filas);
    }

    private static String dinero(BigDecimal v) {
        return v == null ? "" : String.format(Locale.US, "$%,.2f", v);
    }
}

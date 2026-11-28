package com.hoteles.gestion.service;

import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoHuesped;
import com.hoteles.gestion.exception.ReglaNegocioException;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.hoteles.gestion.entity.EstadoHabitacion.DISPONIBLE;
import static com.hoteles.gestion.entity.EstadoHabitacion.LIMPIEZA;
import static com.hoteles.gestion.entity.EstadoHabitacion.MANTENIMIENTO;
import static com.hoteles.gestion.entity.EstadoHabitacion.OCUPADA;
import static com.hoteles.gestion.entity.EstadoHabitacion.RESERVADA;
import static com.hoteles.gestion.entity.EstadoHuesped.CANCELADO;
import static com.hoteles.gestion.entity.EstadoHuesped.EXPIRADO;
import static com.hoteles.gestion.entity.EstadoHuesped.FINALIZADO;
import static com.hoteles.gestion.entity.EstadoHuesped.HOSPEDADO;
import static com.hoteles.gestion.entity.EstadoHuesped.PAGADO;
import static com.hoteles.gestion.entity.EstadoHuesped.PENDIENTE_PAGO;

/**
 * Única fuente de verdad de las transiciones de estado de HUÉSPEDES (registro de llegada) y HABITACIONES.
 * Cualquier cambio que no esté aquí se rechaza con un mensaje claro (409).
 *
 * <pre>
 * HUÉSPED
 *   Pendiente de pago → Pagado | Cancelado | Expirado
 *   Pagado            → Hospedado | Cancelado
 *   Hospedado         → Finalizado
 *   Finalizado, Cancelado, Expirado: finales
 *
 * HABITACIÓN (automáticos = los hace el sistema; manuales = recepción / limpieza / administrador)
 *   Disponible    → Reservada (auto: asignar) · Ocupada (auto: check-in) · Limpieza · Mantenimiento
 *   Reservada     → Ocupada (auto: check-in) · Disponible (auto: liberar / cancelar / expirar)
 *   Ocupada       → Limpieza (auto: check-out o cancelación de un hospedado)
 *   Limpieza      → Disponible (limpieza terminada) · Mantenimiento
 *   Mantenimiento → Limpieza · Disponible
 * </pre>
 */
public final class MaquinaEstados {

    private static final Map<EstadoHuesped, Set<EstadoHuesped>> HUESPED = new EnumMap<>(EstadoHuesped.class);
    private static final Map<EstadoHabitacion, Set<EstadoHabitacion>> HABITACION = new EnumMap<>(EstadoHabitacion.class);
    private static final Map<EstadoHabitacion, Set<EstadoHabitacion>> HABITACION_MANUAL = new EnumMap<>(EstadoHabitacion.class);

    static {
        HUESPED.put(PENDIENTE_PAGO, EnumSet.of(PAGADO, CANCELADO, EXPIRADO));
        HUESPED.put(PAGADO, EnumSet.of(HOSPEDADO, CANCELADO));
        HUESPED.put(HOSPEDADO, EnumSet.of(FINALIZADO));
        HUESPED.put(FINALIZADO, EnumSet.noneOf(EstadoHuesped.class));
        HUESPED.put(CANCELADO, EnumSet.noneOf(EstadoHuesped.class));
        HUESPED.put(EXPIRADO, EnumSet.noneOf(EstadoHuesped.class));

        HABITACION.put(DISPONIBLE, EnumSet.of(RESERVADA, OCUPADA, LIMPIEZA, MANTENIMIENTO));
        HABITACION.put(RESERVADA, EnumSet.of(OCUPADA, DISPONIBLE));
        HABITACION.put(OCUPADA, EnumSet.of(LIMPIEZA));
        HABITACION.put(LIMPIEZA, EnumSet.of(DISPONIBLE, MANTENIMIENTO));
        HABITACION.put(MANTENIMIENTO, EnumSet.of(LIMPIEZA, DISPONIBLE));

        // lo que el personal puede cambiar a mano (Reservada y Ocupada solo las pone el sistema)
        HABITACION_MANUAL.put(DISPONIBLE, EnumSet.of(LIMPIEZA, MANTENIMIENTO));
        HABITACION_MANUAL.put(RESERVADA, EnumSet.noneOf(EstadoHabitacion.class));
        HABITACION_MANUAL.put(OCUPADA, EnumSet.noneOf(EstadoHabitacion.class));
        HABITACION_MANUAL.put(LIMPIEZA, EnumSet.of(DISPONIBLE, MANTENIMIENTO));
        HABITACION_MANUAL.put(MANTENIMIENTO, EnumSet.of(LIMPIEZA, DISPONIBLE));
    }

    private MaquinaEstados() {
    }

    public static boolean puede(EstadoHuesped de, EstadoHuesped a) {
        return HUESPED.getOrDefault(de, Set.of()).contains(a);
    }

    public static void validar(EstadoHuesped de, EstadoHuesped a, String codigo) {
        if (!puede(de, a)) {
            throw new ReglaNegocioException("El registro " + codigo + " está «" + de.getEtiqueta() + "» y no puede pasar a «"
                    + a.getEtiqueta() + "». " + siguientes(de));
        }
    }

    public static boolean puede(EstadoHabitacion de, EstadoHabitacion a) {
        return HABITACION.getOrDefault(de, Set.of()).contains(a);
    }

    public static Set<EstadoHabitacion> manualesDesde(EstadoHabitacion de) {
        return HABITACION_MANUAL.getOrDefault(de, Set.of());
    }

    /** Cambio manual de una habitación (limpieza, mantenimiento). */
    public static void validarManual(EstadoHabitacion de, EstadoHabitacion a, String numero) {
        if (de == a) {
            throw new ReglaNegocioException("La habitación " + numero + " ya está en «" + a.getEtiqueta() + "».");
        }
        if (!manualesDesde(de).contains(a)) {
            String motivo = switch (de) {
                case OCUPADA -> "Hay un huésped hospedado: el cambio se hace solo con el check-out (pasa a Limpieza).";
                case RESERVADA -> "Está asignada a un huésped: libérela desde su registro de llegada o haga el check-in.";
                default -> "Desde «" + de.getEtiqueta() + "» solo puede pasar a: " + etiquetas(manualesDesde(de)) + ".";
            };
            throw new ReglaNegocioException("La habitación " + numero + " no puede pasar de «" + de.getEtiqueta() + "» a «"
                    + a.getEtiqueta() + "». " + motivo);
        }
    }

    private static String siguientes(EstadoHuesped de) {
        Set<EstadoHuesped> s = HUESPED.getOrDefault(de, Set.of());
        if (s.isEmpty()) return "Es un estado final.";
        return "Desde «" + de.getEtiqueta() + "» solo puede pasar a: "
                + String.join(", ", s.stream().map(EstadoHuesped::getEtiqueta).toList()) + ".";
    }

    private static String etiquetas(Set<EstadoHabitacion> s) {
        return s.isEmpty() ? "ninguno" : String.join(", ", s.stream().map(EstadoHabitacion::getEtiqueta).toList());
    }

    /** Para documentación / interfaz: transiciones en texto. */
    public static Map<String, Object> describir() {
        Map<String, List<String>> h = new LinkedHashMap<>();
        HUESPED.forEach((k, v) -> h.put(k.getEtiqueta(), v.stream().map(EstadoHuesped::getEtiqueta).toList()));
        Map<String, List<String>> ha = new LinkedHashMap<>();
        HABITACION.forEach((k, v) -> ha.put(k.getEtiqueta(), v.stream().map(EstadoHabitacion::getEtiqueta).toList()));
        Map<String, List<String>> m = new LinkedHashMap<>();
        HABITACION_MANUAL.forEach((k, v) -> m.put(k.getEtiqueta(), v.stream().map(EstadoHabitacion::getEtiqueta).toList()));
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("huesped", h);
        r.put("habitacion", ha);
        r.put("habitacionManual", m);
        return r;
    }
}

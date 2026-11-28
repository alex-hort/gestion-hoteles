package com.hoteles.gestion.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;

/**
 * Migración automática para bases creadas con versiones ANTERIORES (Proyecto 09).
 * {@code ddl-auto=update} agrega tablas y columnas nuevas, pero NO cambia las restricciones CHECK que ya existían
 * (las del script SQL o las que Hibernate genera para los enum). Esas CHECK rechazarían los valores nuevos:
 * <ul>
 *   <li>usuario.rol: 'GERENTE' y 'RECEPCIONISTA'</li>
 *   <li>habitacion.estado: 'Reservada' y 'Limpieza'</li>
 *   <li>reservacion.origen: 'Recepción'</li>
 * </ul>
 * Aquí se buscan en information_schema (funciona en MySQL 8 y H2) y se eliminan solo las CHECK viejas; las reglas siguen
 * validándose en la aplicación (enums + Bean Validation + MaquinaEstados). Si algo falla, solo se registra un aviso.
 */
@Component
@Order(0)
public class MigracionEsquema implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(MigracionEsquema.class);

    /** {texto que identifica la CHECK vieja, texto que tendría la CHECK nueva}. */
    private static final List<String[]> VIEJAS = List.of(
            new String[]{"HUESPED", "GERENTE"},
            new String[]{"Mantenimiento", "Limpieza"},
            new String[]{"Asistente IA", "Recepci"});

    private final JdbcTemplate jdbc;

    public MigracionEsquema(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(String... args) {
        List<Map<String, Object>> checks;
        try {
            checks = jdbc.queryForList("""
                    select tc.table_name as tabla, cc.constraint_name as nombre, cc.check_clause as clausula
                    from information_schema.check_constraints cc
                    join information_schema.table_constraints tc
                      on tc.constraint_name = cc.constraint_name and tc.constraint_schema = cc.constraint_schema
                    where lower(tc.table_name) in ('usuario', 'habitacion', 'reservacion')
                    """);
        } catch (RuntimeException e) {
            log.debug("No se pudieron revisar las restricciones CHECK: {}", e.getMessage());
            return;
        }
        for (Map<String, Object> c : checks) {
            String clausula = String.valueOf(valor(c, "clausula"));
            for (String[] v : VIEJAS) {
                if (clausula.contains(v[0]) && !clausula.contains(v[1])) {
                    String tabla = String.valueOf(valor(c, "tabla"));
                    String nombre = String.valueOf(valor(c, "nombre"));
                    try {
                        jdbc.execute("alter table " + tabla + " drop constraint " + nombre);
                        log.warn("Migración: se eliminó la restricción {} de {} (no aceptaba los valores nuevos).", nombre, tabla);
                    } catch (RuntimeException e) {
                        log.warn("No se pudo eliminar la restricción {} de {}: {}. Ejecute la MIGRACIÓN de database/script.sql.",
                                nombre, tabla, e.getMessage());
                    }
                }
            }
        }
    }

    /** H2 devuelve las columnas en mayúsculas y MySQL como se escribieron. */
    private static Object valor(Map<String, Object> fila, String clave) {
        for (Map.Entry<String, Object> e : fila.entrySet()) {
            if (e.getKey().equalsIgnoreCase(clave)) return e.getValue();
        }
        return null;
    }
}

package com.hoteles.gestion.ia;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hoteles.gestion.dto.reservaciones.ReservacionResponse;
import com.hoteles.gestion.ia.dto.LlamadaHerramienta;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Guarda qué herramientas invocó el modelo durante la pregunta en curso.
 * Spring AI ejecuta las Tools en el mismo hilo de la petición, por eso basta un ThreadLocal.
 */
@Component
public class RegistroHerramientas {

    private static final Logger log = LoggerFactory.getLogger(RegistroHerramientas.class);
    private static final int MAX_RESULTADO = 2500;

    private final ThreadLocal<List<LlamadaHerramienta>> llamadas = new ThreadLocal<>();
    private final ThreadLocal<List<ReservacionResponse>> reservaciones = new ThreadLocal<>();
    private final ObjectMapper json;

    public RegistroHerramientas(ObjectMapper json) {
        this.json = json;
    }

    public void iniciar() {
        llamadas.set(new ArrayList<>());
        reservaciones.set(new ArrayList<>());
    }

    public List<LlamadaHerramienta> finalizar() {
        List<LlamadaHerramienta> resultado = llamadas.get() == null ? List.of() : llamadas.get();
        llamadas.remove();
        return resultado;
    }

    /** Una Tool de reservaciones avisa que creó o canceló una reservación (para mostrarla en pantalla). */
    public void registrarReservacion(ReservacionResponse r) {
        if (reservaciones.get() != null) {
            reservaciones.get().add(r);
        }
    }

    /** Reservaciones creadas/canceladas en la pregunta en curso; limpia el registro. */
    public List<ReservacionResponse> tomarReservaciones() {
        List<ReservacionResponse> resultado = reservaciones.get() == null ? List.of() : reservaciones.get();
        reservaciones.remove();
        return resultado;
    }

    /** Ejecuta la lógica de la Tool, la registra en el log y en la lista de la pregunta en curso. */
    public <T> T ejecutar(String herramienta, Map<String, Object> argumentos, Supplier<T> logica) {
        log.info("Tool invocada — {}: {}", herramienta, argumentos);
        long inicio = System.currentTimeMillis();
        T resultado = logica.get();
        long ms = System.currentTimeMillis() - inicio;
        if (llamadas.get() != null) {
            llamadas.get().add(new LlamadaHerramienta(herramienta, argumentos, aTexto(resultado), ms));
        }
        return resultado;
    }

    private String aTexto(Object o) {
        try {
            String t = json.writeValueAsString(o);
            return t.length() > MAX_RESULTADO ? t.substring(0, MAX_RESULTADO) + "…" : t;
        } catch (Exception e) {
            return String.valueOf(o);
        }
    }
}

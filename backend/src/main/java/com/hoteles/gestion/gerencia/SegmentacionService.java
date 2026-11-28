package com.hoteles.gestion.gerencia;

import com.hoteles.gestion.configuracion.ConfiguracionService;
import com.hoteles.gestion.entity.EstadoReservacion;
import com.hoteles.gestion.entity.Reservacion;
import com.hoteles.gestion.entity.SegmentoCliente;
import com.hoteles.gestion.exception.ReglaNegocioException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.ml.SegmentacionClientes;
import com.hoteles.gestion.ml.SegmentacionClientes.EstanciaML;
import com.hoteles.gestion.repository.ReservacionRepository;
import com.hoteles.gestion.repository.SegmentoClienteRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Módulo de Machine Learning del Gerente: segmentación de clientes con K-Means sobre el historial de reservaciones.
 * Lee la base de datos, arma el formato del modelo ({@link EstanciaML}), ejecuta {@link SegmentacionClientes} y guarda el
 * segmento de cada cliente en la tabla segmento_cliente (recepción lo muestra al validar un código de llegada).
 * El resultado se guarda en memoria mientras no cambien los datos ni k (no se recalcula en cada consulta).
 */
@Service
public class SegmentacionService {

    private static final Logger log = LoggerFactory.getLogger(SegmentacionService.class);

    /** Lo que recibe la pantalla del gerente. */
    public record SegmentacionResponse(LocalDateTime calculado, int corridas, long reservacionesEnBase,
                                       SegmentacionClientes.Resultado resultado) {
    }

    private record Cache(int k, int corridas, long firma, SegmentacionResponse respuesta) {
    }

    private final ReservacionRepository reservaciones;
    private final SegmentoClienteRepository segmentos;
    private final ConfiguracionService configuracion;
    private final Clock reloj;
    private volatile Cache cache;

    public SegmentacionService(ReservacionRepository reservaciones, SegmentoClienteRepository segmentos,
                               ConfiguracionService configuracion, Clock reloj) {
        this.reservaciones = reservaciones;
        this.segmentos = segmentos;
        this.configuracion = configuracion;
        this.reloj = reloj;
    }

    /** Devuelve la última segmentación (si los datos y k no cambiaron) o entrena una nueva. */
    @Transactional
    public SegmentacionResponse consultar(Integer k) {
        int kk = validarK(k);
        int corridas = configuracion.entero(ConfiguracionService.CORRIDAS_KMEANS);
        long firma = firma();
        Cache c = cache;
        if (c != null && c.k() == kk && c.corridas() == corridas && c.firma() == firma) {
            return c.respuesta();
        }
        return entrenar(kk);
    }

    /** Entrena el modelo con los datos actuales y guarda el segmento de cada cliente. */
    @Transactional
    public synchronized SegmentacionResponse entrenar(Integer k) {
        int kk = validarK(k);
        int corridas = configuracion.entero(ConfiguracionService.CORRIDAS_KMEANS);
        List<Reservacion> lista = reservaciones.listarConRelaciones();
        List<EstanciaML> datos = new ArrayList<>(lista.size());
        for (Reservacion r : lista) {
            boolean vendida = EstadoReservacion.VENDIDAS.contains(r.getEstado());
            boolean cancelada = r.getEstado() == EstadoReservacion.CANCELADA;
            if (!vendida && !cancelada) continue;
            datos.add(new EstanciaML(r.getCorreoHuesped(), r.getNombreHuesped(), vendida, cancelada, r.getFechaEntrada(),
                    r.getFechaSalida(), r.getFechaRegistro(), r.getNoches(), r.getSubtotalEfectivo().doubleValue(),
                    r.getHuespedes(), r.getOrigen().getEtiqueta(), r.getHabitacion().getHotel().getNombre(),
                    r.getHabitacion().getTipo().getNombre()));
        }
        long inicio = System.currentTimeMillis();
        SegmentacionClientes.Resultado resultado;
        try {
            resultado = new SegmentacionClientes(corridas, 2026L).ejecutar(datos, kk, LocalDate.now(reloj));
        } catch (IllegalStateException e) {
            throw new ReglaNegocioException(e.getMessage());
        }
        log.info("Segmentación K-Means: k={}, {} clientes, silueta={}, {} ms", resultado.k(), resultado.clientesAnalizados(),
                resultado.silueta(), System.currentTimeMillis() - inicio);

        LocalDateTime ahora = LocalDateTime.now(reloj);
        segmentos.borrarTodos();
        segmentos.flush();
        List<SegmentoCliente> guardar = new ArrayList<>();
        for (SegmentacionClientes.Cliente c : resultado.clientes()) {
            SegmentoCliente s = new SegmentoCliente();
            s.setCorreo(c.correo());
            s.setNombre(c.nombre());
            s.setGrupo(c.segmento());
            s.setSegmento(c.nombreSegmento());
            s.setEstancias(c.estancias());
            s.setGasto(BigDecimal.valueOf(c.gasto()));
            s.setFechaCalculo(ahora);
            guardar.add(s);
        }
        segmentos.saveAll(guardar);

        SegmentacionResponse respuesta = new SegmentacionResponse(ahora, corridas, lista.size(), resultado);
        cache = new Cache(kk, corridas, firma(), respuesta);
        return respuesta;
    }

    private int validarK(Integer k) {
        int kk = k != null ? k : configuracion.entero(ConfiguracionService.K_SEGMENTOS);
        if (kk < 2 || kk > 8) {
            throw new SolicitudInvalidaException("k", "El número de segmentos debe estar entre 2 y 8.");
        }
        return kk;
    }

    /** Cambia cuando se agregan reservaciones o cambia el estado de alguna (aproximación barata). */
    private long firma() {
        long n = reservaciones.count();
        long cerradas = reservaciones.listarConRelaciones().stream()
                .filter(r -> r.getEstado() == EstadoReservacion.FINALIZADA || r.getEstado() == EstadoReservacion.CANCELADA).count();
        return n * 100_003L + cerradas;
    }
}

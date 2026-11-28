package com.hoteles.gestion.configuracion;

import com.hoteles.gestion.entity.ParametroSistema;
import com.hoteles.gestion.exception.RecursoNoEncontradoException;
import com.hoteles.gestion.exception.SolicitudInvalidaException;
import com.hoteles.gestion.repository.ParametroSistemaRepository;
import com.hoteles.gestion.security.SesionActual;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Parámetros del sistema que el ADMINISTRADOR puede cambiar en caliente (sin reiniciar). Cada parámetro tiene un valor por
 * defecto (application.properties / variables de entorno) y un rango válido; si el administrador lo cambia, el nuevo
 * valor se guarda en la tabla parametro_sistema y tiene prioridad.
 */
@Service
@Transactional(readOnly = true)
public class ConfiguracionService {

    public static final String TOLERANCIA_PAGO = "recepcion.minutos-tolerancia-pago";
    public static final String EXPIRACION_REGISTRO = "recepcion.horas-expiracion-registro";
    public static final String MINUTOS_RETENCION = "reservaciones.minutos-retencion";
    public static final String K_SEGMENTOS = "ml.k-segmentos";
    public static final String CORRIDAS_KMEANS = "ml.corridas";

    /** Definición de un parámetro: grupo, nombre visible, descripción, valor por defecto y rango permitido. */
    public record Definicion(String clave, String grupo, String nombre, String descripcion, int porDefecto, int minimo,
                             int maximo, String unidad) {
    }

    /** Lo que ve el administrador en la pantalla de configuración. */
    public record Parametro(String clave, String grupo, String nombre, String descripcion, int valor, int porDefecto,
                            int minimo, int maximo, String unidad, boolean personalizado, LocalDateTime fechaActualizacion,
                            String actualizadoPor) {
    }

    private final ParametroSistemaRepository repositorio;
    private final SesionActual sesion;
    private final Clock reloj;
    private final Map<String, Definicion> definiciones = new LinkedHashMap<>();

    public ConfiguracionService(ParametroSistemaRepository repositorio, SesionActual sesion, Clock reloj,
                                @Value("${app.recepcion.minutos-tolerancia-pago:30}") int tolerancia,
                                @Value("${app.recepcion.horas-expiracion-registro:6}") int expiracion,
                                @Value("${app.reservaciones.minutos-retencion:15}") int retencion,
                                @Value("${app.ml.k-segmentos:5}") int k,
                                @Value("${app.ml.corridas:20}") int corridas) {
        this.repositorio = repositorio;
        this.sesion = sesion;
        this.reloj = reloj;
        definir(new Definicion(TOLERANCIA_PAGO, "Recepción", "Tolerancia de pago",
                "Minutos que un huésped puede estar «Pendiente de pago» antes de mostrarse en rojo (alerta) en la cola de recepción.",
                tolerancia, 5, 240, "minutos"));
        definir(new Definicion(EXPIRACION_REGISTRO, "Recepción", "Expiración del registro de llegada",
                "Horas sin pagar tras las cuales el registro de llegada expira solo y la habitación asignada se libera.",
                expiracion, 1, 48, "horas"));
        definir(new Definicion(MINUTOS_RETENCION, "Reservaciones en línea", "Retención durante el pago",
                "Minutos que una habitación queda apartada mientras el huésped paga en línea con Stripe.",
                retencion, 5, 60, "minutos"));
        definir(new Definicion(K_SEGMENTOS, "Machine Learning", "Número de segmentos (k)",
                "Grupos de clientes que forma K-Means por defecto. El gerente puede probar otros valores en su pantalla.",
                k, 2, 8, "grupos"));
        definir(new Definicion(CORRIDAS_KMEANS, "Machine Learning", "Corridas de K-Means",
                "Veces que se repite K-Means con distintos centroides iniciales; se conserva la de menor inercia.",
                corridas, 1, 50, "corridas"));
    }

    private void definir(Definicion d) {
        definiciones.put(d.clave(), d);
    }

    /** Valor efectivo (personalizado o por defecto). */
    public int entero(String clave) {
        Definicion d = definicion(clave);
        return repositorio.findById(clave).map(p -> {
            try {
                return Integer.parseInt(p.getValor().trim());
            } catch (NumberFormatException e) {
                return d.porDefecto();
            }
        }).orElse(d.porDefecto());
    }

    public List<Parametro> listar() {
        return definiciones.values().stream().map(this::aParametro).toList();
    }

    @Transactional
    public Parametro actualizar(String clave, String valor) {
        Definicion d = definicion(clave);
        int numero;
        try {
            numero = Integer.parseInt(valor == null ? "" : valor.trim());
        } catch (NumberFormatException e) {
            throw new SolicitudInvalidaException("valor", "«" + d.nombre() + "» debe ser un número entero.");
        }
        if (numero < d.minimo() || numero > d.maximo()) {
            throw new SolicitudInvalidaException("valor", "«" + d.nombre() + "» debe estar entre " + d.minimo() + " y "
                    + d.maximo() + " " + d.unidad() + ".");
        }
        ParametroSistema p = repositorio.findById(clave).orElseGet(() -> {
            ParametroSistema nuevo = new ParametroSistema();
            nuevo.setClave(clave);
            return nuevo;
        });
        p.setValor(String.valueOf(numero));
        p.setFechaActualizacion(LocalDateTime.now(reloj));
        p.setActualizadoPor(sesion.usuario().map(u -> u.correo()).orElse("sistema"));
        repositorio.saveAndFlush(p);
        return aParametro(d);
    }

    /** Regresa el parámetro a su valor por defecto. */
    @Transactional
    public Parametro restablecer(String clave) {
        Definicion d = definicion(clave);
        repositorio.findById(clave).ifPresent(repositorio::delete);
        repositorio.flush();
        return aParametro(d);
    }

    private Parametro aParametro(Definicion d) {
        Optional<ParametroSistema> guardado = repositorio.findById(d.clave());
        return new Parametro(d.clave(), d.grupo(), d.nombre(), d.descripcion(), entero(d.clave()), d.porDefecto(), d.minimo(),
                d.maximo(), d.unidad(), guardado.isPresent(), guardado.map(ParametroSistema::getFechaActualizacion).orElse(null),
                guardado.map(ParametroSistema::getActualizadoPor).orElse(null));
    }

    private Definicion definicion(String clave) {
        Definicion d = definiciones.get(clave);
        if (d == null) {
            throw new RecursoNoEncontradoException("No existe el parámetro de configuración «" + clave + "».");
        }
        return d;
    }
}

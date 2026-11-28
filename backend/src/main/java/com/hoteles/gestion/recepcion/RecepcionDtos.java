package com.hoteles.gestion.recepcion;

import com.hoteles.gestion.entity.EstadoHabitacion;
import com.hoteles.gestion.entity.EstadoHuesped;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/** Peticiones y respuestas del flujo de llegada y recepción. */
public final class RecepcionDtos {

    private RecepcionDtos() {
    }

    /**
     * Registro de llegada. Si lo hace un HUÉSPED con su cuenta, nombre/correo/teléfono se toman de su cuenta (los que envíe
     * se ignoran). Si lo captura recepción, son obligatorios.
     */
    public record RegistroLlegadaRequest(
            @NotNull(message = "Seleccione la sucursal a la que llega")
            Long idHotel,

            @NotNull(message = "Indique cuántas personas se hospedan")
            @Min(value = 1, message = "Debe haber al menos 1 huésped")
            @Max(value = 10, message = "Para grupos de más de 10 personas, acuda a recepción")
            Integer huespedes,

            @NotNull(message = "Indique cuántas noches se quedará")
            @Min(value = 1, message = "La estancia mínima es de 1 noche")
            @Max(value = 30, message = "La estancia máxima es de 30 noches")
            Integer noches,

            @Size(max = 60, message = "El tipo de habitación no es válido")
            String tipoSolicitado,

            @Size(max = 120, message = "El nombre no puede exceder 120 caracteres")
            String nombreHuesped,

            @Size(max = 120, message = "El correo no puede exceder 120 caracteres")
            @Pattern(regexp = "^$|^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$",
                    message = "El correo electrónico tiene un formato incorrecto")
            String correoHuesped,

            @Pattern(regexp = "^$|^(?=(?:\\D*\\d){10,15}\\D*$)\\+?[0-9\\s\\-()]+$",
                    message = "El teléfono no es válido (use de 10 a 15 dígitos)")
            String telefonoHuesped,

            @Size(max = 120, message = "La empresa no puede exceder 120 caracteres")
            String empresa,

            @Size(max = 300, message = "Las notas no pueden exceder 300 caracteres")
            String notas
    ) {
    }

    public record AsignarHabitacionRequest(@NotNull(message = "Seleccione la habitación") Long idHabitacion) {
    }

    public record PagoMostradorRequest(
            @NotBlank(message = "Indique el método de pago")
            @Pattern(regexp = "Efectivo|Tarjeta en terminal|Transferencia", message = "Método no válido: Efectivo, Tarjeta en terminal o Transferencia")
            String metodo,
            @Size(max = 60, message = "La referencia no puede exceder 60 caracteres")
            String referencia
    ) {
    }

    public record CancelarRequest(@Size(max = 200, message = "El motivo no puede exceder 200 caracteres") String motivo) {
    }

    public record CambioEstadoHabitacionRequest(@NotNull(message = "Indique el nuevo estado") EstadoHabitacion estado) {
    }

    /** Semáforo del tiempo de espera en recepción: verde (a tiempo), amarillo (más de la mitad de la tolerancia), rojo. */
    public enum Semaforo { VERDE, AMARILLO, ROJO, NINGUNO }

    public record RegistroResponse(
            Long id,
            String codigo,
            EstadoHuesped estado,
            String origen,
            String nombreHuesped,
            String correoHuesped,
            String telefonoHuesped,
            String empresa,
            Integer huespedes,
            Integer noches,
            Long idHotel,
            String hotel,
            String tipoSolicitado,
            String notas,
            LocalDateTime fechaRegistro,
            LocalDateTime limitePago,
            LocalDate salidaPrevista,
            Long idHabitacion,
            String numeroHabitacion,
            Integer piso,
            String tipoHabitacion,
            Long idReservacion,
            String folio,
            String codigoConfirmacion,
            BigDecimal total,
            String metodoPago,
            BigDecimal montoPagado,
            LocalDateTime fechaAsignacion,
            LocalDateTime fechaPago,
            LocalDateTime fechaCheckIn,
            LocalDateTime fechaCheckOut,
            LocalDateTime fechaCancelacion,
            String atendidoPor,
            /* control de tiempos */
            long minutosDesdeRegistro,
            Long minutosEsperaRecepcion,
            Semaforo semaforo,
            String alerta,
            boolean salidaVencida,
            /* reconocimiento del cliente (modelo K-Means) */
            String segmentoCliente,
            /* qué puede hacer quien consulta, según la máquina de estados y su rol */
            List<String> acciones
    ) {
    }

    /** Habitaciones del hotel del registro para asignar: listas (Disponible) y las que aún están en limpieza. */
    public record HabitacionesParaAsignar(String hotel, int huespedes, int noches, LocalDate entrada, LocalDate salida,
                                          List<OpcionHabitacion> listas, List<OpcionHabitacion> enLimpieza) {
    }

    public record OpcionHabitacion(Long idHabitacion, String numero, Integer piso, String tipo, Integer capacidad,
                                   EstadoHabitacion estado, BigDecimal precioNoche, BigDecimal total,
                                   boolean coincideTipo) {
    }

    /** Una habitación en el tablero de recepción con quién la ocupa / tiene asignada. */
    public record HabitacionTablero(Long id, Long idHotel, String hotel, String numero, Integer piso, String tipo,
                                    Integer capacidad, EstadoHabitacion estado, String huesped, String codigoRegistro,
                                    String folio, LocalDate salidaPrevista, boolean salidaVencida,
                                    List<EstadoHabitacion> cambiosPermitidos) {
    }

    public record Indicadores(int pendientesPago, int enAlerta, int pagadosSinCheckIn, int hospedados, int salidasVencidas,
                              int checkInsHoy, Double esperaPromedioHoyMin, Double esperaPromedio30DiasMin,
                              int toleranciaMinutos, int horasExpiracion) {
    }

    public record TableroRecepcion(LocalDateTime ahora, Indicadores indicadores, List<RegistroResponse> pendientesPago,
                                   List<RegistroResponse> porIngresar, List<RegistroResponse> hospedados,
                                   Map<String, Long> habitacionesPorEstado) {
    }

    /** Resultado de buscar un código en recepción: un registro de llegada (LLG-…) o una reservación en línea (HP-… / RES-…). */
    public record BusquedaCodigo(String tipo, RegistroResponse registro,
                                 com.hoteles.gestion.dto.reservaciones.ReservacionResponse reservacion) {
    }
}

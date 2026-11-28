package com.hoteles.gestion.exception;

import com.fasterxml.jackson.databind.JsonMappingException;
import com.hoteles.gestion.dto.ApiError;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Convierte cualquier error en una respuesta JSON clara y en español. */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(AutenticacionException.class)
    public ResponseEntity<ApiError> autenticacion(AutenticacionException ex) {
        ApiError cuerpo = new ApiError(LocalDateTime.now(), ex.getEstado().value(), ex.getEstado().getReasonPhrase(),
                ex.getMessage(), Map.of(), ex.getCodigo());
        return ResponseEntity.status(ex.getEstado()).body(cuerpo);
    }

    /** El servicio comprobó que el recurso no le pertenece al usuario (por ejemplo, la reservación de otro huésped). */
    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ApiError> sinPermiso(org.springframework.security.access.AccessDeniedException ex) {
        ApiError cuerpo = new ApiError(LocalDateTime.now(), 403, "Forbidden",
                ex.getMessage() == null || ex.getMessage().equals("Access Denied") ? "No tiene permiso para realizar esta acción." : ex.getMessage(),
                Map.of(), "SIN_PERMISO");
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(cuerpo);
    }

    @ExceptionHandler(RecursoNoEncontradoException.class)
    public ResponseEntity<ApiError> noEncontrado(RecursoNoEncontradoException ex) {
        return responder(HttpStatus.NOT_FOUND, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(ReglaNegocioException.class)
    public ResponseEntity<ApiError> reglaNegocio(ReglaNegocioException ex) {
        return responder(HttpStatus.CONFLICT, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(ServicioIAException.class)
    public ResponseEntity<ApiError> servicioIA(ServicioIAException ex) {
        log.error("Falla del modelo de IA", ex);
        return responder(HttpStatus.SERVICE_UNAVAILABLE, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(SolicitudInvalidaException.class)
    public ResponseEntity<ApiError> solicitudInvalida(SolicitudInvalidaException ex) {
        return responder(HttpStatus.BAD_REQUEST, ex.getMessage(), ex.getErrores());
    }

    /** Falla de @Valid en el cuerpo de la petición: devuelve un mensaje por campo. */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ApiError> validacion(MethodArgumentNotValidException ex) {
        List<org.springframework.validation.FieldError> campos = ex.getBindingResult().getFieldErrors().stream()
                // los mensajes "obligatorio" (NotBlank/NotNull) se prefieren sobre los de formato
                .sorted((a, b) -> Integer.compare(prioridad(a.getCode()), prioridad(b.getCode())))
                .toList();
        Map<String, String> errores = new LinkedHashMap<>();
        campos.forEach(fe -> errores.putIfAbsent(fe.getField(), fe.getDefaultMessage()));
        return responder(HttpStatus.BAD_REQUEST, "Hay datos incompletos o inválidos. Revise el formulario.", errores);
    }

    private int prioridad(String codigo) {
        return ("NotBlank".equals(codigo) || "NotNull".equals(codigo)) ? 0 : 1;
    }

    /** JSON mal formado, estado no permitido, número inválido, etc. */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiError> cuerpoIlegible(HttpMessageNotReadableException ex) {
        Map<String, String> errores = new LinkedHashMap<>();
        String mensaje = "El cuerpo de la solicitud no es válido.";
        if (ex.getCause() instanceof JsonMappingException jme && !jme.getPath().isEmpty()) {
            String campo = jme.getPath().get(jme.getPath().size() - 1).getFieldName();
            if (campo != null) {
                mensaje = switch (campo) {
                    case "estado" -> "Estado no permitido. Valores válidos: Disponible, Reservada, Ocupada, Limpieza, Mantenimiento.";
                    case "piso" -> "El piso no es válido.";
                    case "capacidad" -> "La capacidad no es válida.";
                    case "precioBase" -> "El precio base no es válido.";
                    case "idHotel" -> "El hotel seleccionado no es válido.";
                    case "idTipo" -> "El tipo de habitación seleccionado no es válido.";
                    case "activo" -> "El campo activo solo admite verdadero o falso.";
                    case "fechaEntrada" -> "La fecha de entrada no es válida (use el formato AAAA-MM-DD).";
                    case "fechaSalida" -> "La fecha de salida no es válida (use el formato AAAA-MM-DD).";
                    case "huespedes" -> "El número de huéspedes no es válido.";
                    case "idHabitacion" -> "La habitación seleccionada no es válida.";
                    case "rol" -> "Rol no permitido. Valores válidos: ADMIN, HUESPED.";
                    case "aceptaTerminos", "recordarme" -> "El valor del campo '" + campo + "' debe ser verdadero o falso.";
                    default -> "El valor del campo '" + campo + "' no es válido.";
                };
                errores.put(campo, mensaje);
            }
        }
        return responder(HttpStatus.BAD_REQUEST, mensaje, errores);
    }

    /** Ruta inexistente (404), método no permitido (405), parámetro faltante (400), etc. */
    @ExceptionHandler({NoResourceFoundException.class, HttpRequestMethodNotSupportedException.class,
            MissingServletRequestParameterException.class, HttpMediaTypeNotSupportedException.class})
    public ResponseEntity<ApiError> errorDeSolicitud(Exception ex) {
        HttpStatus estado = HttpStatus.valueOf(((ErrorResponse) ex).getStatusCode().value());
        String mensaje = switch (estado) {
            case NOT_FOUND -> "El recurso solicitado no existe.";
            case METHOD_NOT_ALLOWED -> "El método HTTP no está permitido para esta ruta.";
            case BAD_REQUEST -> "Falta un parámetro obligatorio en la solicitud.";
            default -> "La solicitud no pudo ser procesada.";
        };
        return responder(estado, mensaje, Map.of());
    }

    /** Imagen de habitación demasiado grande o petición multipart sin archivo. */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiError> archivoGrande(MaxUploadSizeExceededException ex) {
        return responder(HttpStatus.PAYLOAD_TOO_LARGE, "La imagen no puede pesar más de 5 MB.", Map.of("archivo", "Máximo 5 MB."));
    }

    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiError> faltaArchivo(MissingServletRequestPartException ex) {
        return responder(HttpStatus.BAD_REQUEST, "Seleccione una imagen.", Map.of("archivo", "Seleccione una imagen."));
    }

    /** Falla de comunicación con Stripe o con el servicio de voz. */
    @ExceptionHandler(ServicioExternoException.class)
    public ResponseEntity<ApiError> servicioExterno(ServicioExternoException ex) {
        return responder(HttpStatus.BAD_GATEWAY, ex.getMessage(), Map.of());
    }

    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiError> tipoArgumento(MethodArgumentTypeMismatchException ex) {
        return responder(HttpStatus.BAD_REQUEST, "El valor del parámetro '" + ex.getName() + "' no es válido.", Map.of());
    }

    /** Respaldo ante violaciones de integridad (por ejemplo, dos altas simultáneas con el mismo número). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiError> integridad(DataIntegrityViolationException ex) {
        log.warn("Violación de integridad: {}", ex.getMostSpecificCause().getMessage());
        return responder(HttpStatus.CONFLICT,
                "La operación no se pudo completar porque el registro duplica o depende de otros datos.", Map.of());
    }

    /** Error de conexión o de base de datos: mensaje amigable. */
    @ExceptionHandler({DataAccessException.class, CannotCreateTransactionException.class})
    public ResponseEntity<ApiError> baseDeDatos(Exception ex) {
        log.error("Error de base de datos", ex);
        return responder(HttpStatus.SERVICE_UNAVAILABLE,
                "No fue posible comunicarse con la base de datos. Inténtelo de nuevo en unos momentos.", Map.of());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiError> inesperado(Exception ex) {
        log.error("Error inesperado", ex);
        return responder(HttpStatus.INTERNAL_SERVER_ERROR,
                "Ocurrió un error inesperado. Inténtelo de nuevo más tarde.", Map.of());
    }

    private ResponseEntity<ApiError> responder(HttpStatus estado, String mensaje, Map<String, String> errores) {
        ApiError cuerpo = new ApiError(LocalDateTime.now(), estado.value(), estado.getReasonPhrase(), mensaje, errores);
        return ResponseEntity.status(estado).body(cuerpo);
    }
}

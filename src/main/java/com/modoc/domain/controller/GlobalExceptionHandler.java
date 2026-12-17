package com.modoc.domain.controller;

import com.modoc.domain.dto.ErrorResponse;
import com.modoc.domain.exception.ApiException;
import com.modoc.domain.exception.DatoInvalidoException;
import com.modoc.domain.exception.ErrorNegocio;
import com.modoc.domain.exception.OperacionNoPermitidaException;
import com.modoc.domain.exception.OrdenNoEncontradaException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.TypeMismatchException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingRequestHeaderException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;
import java.util.Objects;

/**
 * Convierte toda excepción en una respuesta con el formato estándar ErrorResponse
 * ({timestamp, status, error, message, path, details}). Las excepciones propias de Spring MVC
 * (JSON mal formado, cabecera faltante, tipo de parámetro, método no soportado...) conservan su
 * código HTTP; los errores inesperados responden 500 con un mensaje genérico, sin detalles internos.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    static final String MENSAJE_VALIDACION = "Los datos enviados no son válidos";
    static final String MENSAJE_INTERNO = "Error interno del servidor";

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApi(ApiException e, HttpServletRequest request) {
        return respuesta(e.getStatus(), e.getMessage(), request, List.of());
    }

    /** Reglas de negocio de las órdenes (no existe, estado no permitido, motivo faltante): 400. */
    @ExceptionHandler({OrdenNoEncontradaException.class, OperacionNoPermitidaException.class,
            DatoInvalidoException.class})
    public ResponseEntity<ErrorResponse> handleNegocio(RuntimeException e, HttpServletRequest request) {
        return respuesta(HttpStatus.BAD_REQUEST, e.getMessage(), request, List.of());
    }

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<ErrorResponse> handleConstraintViolation(ConstraintViolationException e,
                                                                   HttpServletRequest request) {
        return respuesta(HttpStatus.BAD_REQUEST, MENSAJE_VALIDACION, request, detallesDeViolaciones(e));
    }

    /**
     * Las violaciones de validación detectadas al confirmar la transacción llegan envueltas.
     */
    @ExceptionHandler(TransactionSystemException.class)
    public ResponseEntity<ErrorResponse> handleTransactionSystem(TransactionSystemException e,
                                                                 HttpServletRequest request) {
        ConstraintViolationException cve = buscarCausa(e, ConstraintViolationException.class);
        if (cve == null) {
            return handleInesperado(e, request);
        }
        return handleConstraintViolation(cve, request);
    }

    /**
     * Reglas de negocio de la entidad (p. ej. validarFechas) lanzan IllegalArgumentException
     * durante el guardado; Spring las envuelve en InvalidDataAccessApiUsageException.
     */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<ErrorResponse> handleInvalidUsage(InvalidDataAccessApiUsageException e,
                                                            HttpServletRequest request) {
        IllegalArgumentException iae = buscarCausa(e, IllegalArgumentException.class);
        if (iae == null) {
            return handleInesperado(e, request);
        }
        return respuesta(HttpStatus.BAD_REQUEST, iae.getMessage(), request, List.of());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ErrorResponse> handleDataIntegrity(DataIntegrityViolationException e,
                                                             HttpServletRequest request) {
        // Mensaje genérico: nunca exponer el SQL ni detalles de la base de datos
        return respuesta(HttpStatus.BAD_REQUEST, "Los datos violan una restricción de integridad", request, List.of());
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException e, HttpServletRequest request) {
        return respuesta(HttpStatus.UNAUTHORIZED, ErrorResponse.mensajePorDefecto(401), request, List.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException e, HttpServletRequest request) {
        return respuesta(HttpStatus.FORBIDDEN, ErrorResponse.mensajePorDefecto(403), request, List.of());
    }

    /** Cualquier otra excepción: 500 con mensaje genérico; el detalle solo va al log del servidor. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleInesperado(Exception e, HttpServletRequest request) {
        log.error("Error no controlado en {} {}", request.getMethod(), request.getRequestURI(), e);
        return respuesta(HttpStatus.INTERNAL_SERVER_ERROR, MENSAJE_INTERNO, request, List.of());
    }

    /**
     * Excepciones estándar de Spring MVC: se conserva el código que asigna Spring y se reemplaza
     * el cuerpo (ProblemDetail) por ErrorResponse.
     */
    @Override
    protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
                                                             HttpStatusCode statusCode, WebRequest request) {
        if (request instanceof ServletWebRequest servlet && servlet.getResponse() != null
                && servlet.getResponse().isCommitted()) {
            return null;
        }
        List<String> details = List.of();
        String message;
        if (ex instanceof HttpMessageNotReadableException) {
            message = "El cuerpo de la petición no es válido";
        } else if (ex instanceof MissingRequestHeaderException mrh) {
            message = "Falta la cabecera requerida '" + mrh.getHeaderName() + "'";
        } else if (ex instanceof MethodArgumentTypeMismatchException mat) {
            message = "El parámetro '" + mat.getName() + "' tiene un formato inválido";
        } else if (ex instanceof TypeMismatchException tme && tme.getPropertyName() != null) {
            message = "El parámetro '" + tme.getPropertyName() + "' tiene un formato inválido";
        } else if (ex instanceof HttpRequestMethodNotSupportedException mns) {
            message = "El método " + mns.getMethod() + " no está permitido en esta ruta";
        } else if (ex instanceof MethodArgumentNotValidException manv) {
            message = MENSAJE_VALIDACION;
            details = manv.getBindingResult().getAllErrors().stream()
                    .map(err -> err.getDefaultMessage())
                    .filter(Objects::nonNull)
                    .sorted()
                    .toList();
        } else {
            message = ErrorResponse.mensajePorDefecto(statusCode.value());
        }
        if (statusCode.is5xxServerError()) {
            log.error("Error interno procesando la petición", ex);
        }
        HttpHeaders salida = new HttpHeaders();
        salida.putAll(headers);
        salida.setContentType(MediaType.APPLICATION_JSON);
        return new ResponseEntity<>(ErrorResponse.of(statusCode, message, ruta(request), details), salida, statusCode);
    }

    private static ResponseEntity<ErrorResponse> respuesta(HttpStatus status, String message,
                                                           HttpServletRequest request, List<String> details) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_JSON)
                .body(ErrorResponse.of(status, message, request.getRequestURI(), details));
    }

    private static String ruta(WebRequest request) {
        if (request instanceof ServletWebRequest servlet) {
            return servlet.getRequest().getRequestURI();
        }
        return request.getDescription(false).replaceFirst("^uri=", "");
    }

    private static List<String> detallesDeViolaciones(ConstraintViolationException e) {
        if (e.getConstraintViolations() == null || e.getConstraintViolations().isEmpty()) {
            return List.of();
        }
        return e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .sorted()
                .toList();
    }

    private static <T extends Throwable> T buscarCausa(Throwable e, Class<T> tipo) {
        Throwable actual = e;
        while (actual != null) {
            if (tipo.isInstance(actual)) {
                return tipo.cast(actual);
            }
            if (actual.getCause() == actual) {
                break;
            }
            actual = actual.getCause();
        }
        return null;
    }

    /**
     * Convierte un IllegalArgumentException/IllegalStateException capturado en un controlador en un 400:
     * usa su mensaje solo si es un error de negocio tipificado; si no, un mensaje genérico.
     */
    static ApiException solicitudInvalida(RuntimeException e) {
        String mensaje = e instanceof ErrorNegocio && e.getMessage() != null
                ? e.getMessage() : ErrorResponse.mensajePorDefecto(400);
        return new ApiException(HttpStatus.BAD_REQUEST, mensaje);
    }
}

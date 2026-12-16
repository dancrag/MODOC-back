package com.modoc.domain.controller;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.InvalidDataAccessApiUsageException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Convierte los errores de datos inválidos en respuestas 400 con un mensaje JSON,
 * en lugar de dejarlos escapar como 500 (que el cliente veía como 403).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<Map<String, Object>> handleConstraintViolation(ConstraintViolationException e) {
        return badRequest(mensajeDeViolaciones(e));
    }

    /**
     * Las violaciones de validación detectadas al confirmar la transacción llegan envueltas.
     */
    @ExceptionHandler(TransactionSystemException.class)
    public ResponseEntity<Map<String, Object>> handleTransactionSystem(TransactionSystemException e) {
        ConstraintViolationException cve = buscarCausa(e, ConstraintViolationException.class);
        if (cve == null) {
            throw e;
        }
        return badRequest(mensajeDeViolaciones(cve));
    }

    /**
     * Reglas de negocio de la entidad (p. ej. validarFechas) lanzan IllegalArgumentException
     * durante el guardado; Spring las envuelve en InvalidDataAccessApiUsageException.
     */
    @ExceptionHandler(InvalidDataAccessApiUsageException.class)
    public ResponseEntity<Map<String, Object>> handleInvalidUsage(InvalidDataAccessApiUsageException e) {
        IllegalArgumentException iae = buscarCausa(e, IllegalArgumentException.class);
        if (iae == null) {
            throw e;
        }
        return badRequest(iae.getMessage());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, Object>> handleDataIntegrity(DataIntegrityViolationException e) {
        // Mensaje genérico: nunca exponer el SQL ni detalles de la base de datos
        return badRequest("Los datos violan una restricción de integridad");
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, Object>> handleNotReadable(HttpMessageNotReadableException e) {
        return badRequest("El cuerpo de la petición no es válido");
    }

    private static String mensajeDeViolaciones(ConstraintViolationException e) {
        if (e.getConstraintViolations() == null || e.getConstraintViolations().isEmpty()) {
            return "Datos inválidos";
        }
        return e.getConstraintViolations().stream()
                .map(ConstraintViolation::getMessage)
                .sorted()
                .collect(Collectors.joining("; "));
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

    private static ResponseEntity<Map<String, Object>> badRequest(String mensaje) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("status", HttpStatus.BAD_REQUEST.value());
        body.put("error", HttpStatus.BAD_REQUEST.getReasonPhrase());
        body.put("message", mensaje);
        return ResponseEntity.badRequest().body(body);
    }
}

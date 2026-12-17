package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.List;

/**
 * Cuerpo único de todas las respuestas de error de la API (400, 401, 403, 404, 405, 409, 500...).
 * Lo producen GlobalExceptionHandler, los manejadores de Spring Security y el endpoint /error.
 */
@Schema(name = "ErrorResponse", description = "Formato estándar de todas las respuestas de error")
public record ErrorResponse(
        @Schema(description = "Instante del error (ISO-8601, UTC)", format = "date-time",
                example = "2025-01-15T10:30:00.123Z")
        String timestamp,
        @Schema(description = "Código HTTP", example = "400")
        int status,
        @Schema(description = "Frase del código HTTP", example = "Bad Request")
        String error,
        @Schema(description = "Mensaje legible en español con la causa", example = "Los datos enviados no son válidos")
        String message,
        @Schema(description = "Ruta de la petición", example = "/api/ordenes")
        String path,
        @ArraySchema(arraySchema = @Schema(description = "Mensajes de validación por campo, ordenados; vacío si no aplica",
                example = "[\"Proveedor es obligatorio\", \"Tipo de orden es obligatorio\"]"),
                schema = @Schema(type = "string"))
        List<String> details) {

    public ErrorResponse {
        details = details == null ? List.of() : List.copyOf(details);
    }

    public static ErrorResponse of(HttpStatusCode status, String message, String path, List<String> details) {
        HttpStatus resuelto = HttpStatus.resolve(status.value());
        String error = resuelto != null ? resuelto.getReasonPhrase() : String.valueOf(status.value());
        return new ErrorResponse(Instant.now().toString(), status.value(), error, message, path, details);
    }

    public static ErrorResponse of(HttpStatusCode status, String message, String path) {
        return of(status, message, path, List.of());
    }

    /** Mensaje genérico en español para un código HTTP cuando no hay uno más específico. */
    public static String mensajePorDefecto(int status) {
        return switch (status) {
            case 400 -> "La solicitud no es válida";
            case 401 -> "Se requiere autenticación: token ausente o inválido";
            case 403 -> "No tiene permisos para acceder a este recurso";
            case 404 -> "Recurso no encontrado";
            case 405 -> "Método HTTP no permitido en esta ruta";
            case 406 -> "Formato de respuesta no aceptable";
            case 409 -> "Conflicto con el estado actual del recurso";
            case 415 -> "Tipo de contenido no soportado";
            default -> status >= 500 ? "Error interno del servidor" : "La solicitud no se pudo procesar";
        };
    }
}

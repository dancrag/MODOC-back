package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Solo documentación: forma del cuerpo JSON que devuelve GlobalExceptionHandler en los 400
 * por datos inválidos. No se usa en tiempo de ejecución.
 */
@Schema(name = "ErrorResponse", description = "Error de validación o de datos (HTTP 400)")
public record ErrorResponse(
        @Schema(description = "Código HTTP", example = "400")
        int status,
        @Schema(description = "Frase del código HTTP", example = "Bad Request")
        String error,
        @Schema(description = "Mensaje legible con la causa (violaciones separadas por '; ')",
                example = "Proveedor es obligatorio")
        String message) {
}

package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * Solo documentación OpenAPI: esquema concreto de PaginaDTO&lt;OrdenDTO&gt; (springdoc no infiere el
 * genérico cuando la respuesta 200 se declara con @ApiResponse). La respuesta real es PaginaDTO;
 * SwaggerApiTest verifica que ambos expongan los mismos campos.
 */
@Schema(name = "PaginaOrdenDTO", description = "Página de órdenes")
public record PaginaOrdenesDTO(
        @Schema(description = "Órdenes de la página (vacío si no hay resultados o la página no existe)")
        List<OrdenDTO> content,
        @Schema(description = "Número de página (empieza en 0)", example = "0")
        int page,
        @Schema(description = "Tamaño de página aplicado (máximo 100)", example = "10")
        int size,
        @Schema(description = "Total de órdenes que cumplen los filtros", example = "37")
        long totalElements,
        @Schema(description = "Total de páginas", example = "4")
        int totalPages) {
}

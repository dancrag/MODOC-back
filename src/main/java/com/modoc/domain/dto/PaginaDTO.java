package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.Page;

import java.util.List;
import java.util.function.Function;

/**
 * Página de resultados con un formato propio y estable (no el JSON de Page de Spring).
 */
@Schema(description = "Página de resultados")
public record PaginaDTO<T>(
        @Schema(description = "Elementos de la página (vacío si no hay resultados o la página no existe)")
        List<T> content,
        @Schema(description = "Número de página (empieza en 0)", example = "0")
        int page,
        @Schema(description = "Tamaño de página aplicado (máximo 100)", example = "10")
        int size,
        @Schema(description = "Total de elementos que cumplen los filtros", example = "37")
        long totalElements,
        @Schema(description = "Total de páginas", example = "4")
        int totalPages) {

    public PaginaDTO {
        content = content == null ? List.of() : List.copyOf(content);
    }

    public static <E, T> PaginaDTO<T> de(Page<E> pagina, Function<? super E, ? extends T> mapper) {
        List<T> contenido = pagina.getContent().stream().<T>map(mapper).toList();
        return new PaginaDTO<>(contenido, pagina.getNumber(), pagina.getSize(),
                pagina.getTotalElements(), pagina.getTotalPages());
    }
}

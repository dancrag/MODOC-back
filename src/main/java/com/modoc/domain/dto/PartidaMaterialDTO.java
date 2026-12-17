package com.modoc.domain.dto;

import com.modoc.domain.entity.Unidad;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Partida de material de una orden")
public class PartidaMaterialDTO {
    @Schema(description = "Identificador de la partida", example = "1")
    private Long id;
    @Schema(description = "Descripción del material (máx. 200)", example = "Tornillo hexagonal 1/4\"")
    private String descripcion;
    @Schema(description = "Cantidad (> 0 y ≤ 999999.999)", example = "10.000")
    private BigDecimal cantidad;
    @Schema(description = "Unidad de medida", example = "PZA")
    private Unidad unidad;
    @Schema(description = "Precio unitario (> 0 y ≤ 999999.99)", example = "12.50")
    private BigDecimal precioUnitario;
    @Schema(description = "Importe calculado: cantidad × precioUnitario", example = "125.00")
    private BigDecimal importe;
}

package com.modoc.domain.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Motivo del rechazo de una orden")
public class RechazarOrdenDTO {
    @Schema(description = "Motivo del rechazo", example = "El proveedor no está dado de alta", requiredMode = Schema.RequiredMode.REQUIRED)
    private String motivo;
}

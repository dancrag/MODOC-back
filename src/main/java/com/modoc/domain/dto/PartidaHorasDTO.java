package com.modoc.domain.dto;

import java.math.BigDecimal;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Partida de horas de servicio de una orden")
public class PartidaHorasDTO {
    @Schema(description = "Identificador de la partida", example = "1")
    private Long id;
    @Schema(description = "Actividad realizada (máx. 200)", example = "Instalación de cableado")
    private String actividad;
    @Schema(description = "Persona que realiza la actividad (máx. 100)", example = "Juan Pérez")
    private String persona;
    @Schema(description = "Horas trabajadas (> 0 y ≤ 160)", example = "8.00")
    private BigDecimal horas;
    @Schema(description = "Tarifa por hora (> 0 y ≤ 999999.99)", example = "350.00")
    private BigDecimal tarifaHora;
    @Schema(description = "Importe calculado: horas × tarifaHora", example = "2800.00")
    private BigDecimal importe;
}

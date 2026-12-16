package com.modoc.domain.dto;

import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartidaHorasDTO {
    private Long id;
    private String actividad;
    private String persona;
    private BigDecimal horas;
    private BigDecimal tarifaHora;
    private BigDecimal importe;
}

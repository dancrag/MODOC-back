package com.modoc.domain.dto;

import com.modoc.domain.entity.Unidad;
import lombok.*;

import java.math.BigDecimal;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PartidaMaterialDTO {
    private Long id;
    private String descripcion;
    private BigDecimal cantidad;
    private Unidad unidad;
    private BigDecimal precioUnitario;
    private BigDecimal importe;
}

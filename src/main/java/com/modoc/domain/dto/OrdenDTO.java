package com.modoc.domain.dto;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.TipoOrden;
import lombok.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OrdenDTO {
    private Long id;
    private String folio;
    private TipoOrden tipo;
    private String proveedor;
    private LocalDate fechaSolicitud;
    private LocalDate fechaRequerida;
    private String observaciones;
    private EstatusOrden estatus;
    private BigDecimal subtotal;
    private BigDecimal iva;
    private BigDecimal total;
    private String motivoRechazo;
    
    @Builder.Default
    private List<PartidaMaterialDTO> partidasMaterial = new ArrayList<>();
    
    @Builder.Default
    private List<PartidaHorasDTO> partidasHoras = new ArrayList<>();
}

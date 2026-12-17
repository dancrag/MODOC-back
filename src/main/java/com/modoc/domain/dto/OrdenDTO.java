package com.modoc.domain.dto;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.TipoOrden;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.ArrayList;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Schema(description = "Orden de compra o servicio con sus partidas y totales")
public class OrdenDTO {
    @Schema(description = "Identificador de la orden", example = "1")
    private Long id;
    @Schema(description = "Folio generado por el servidor (OC-AAAA-NNNN)", example = "OC-2025-0001")
    private String folio;
    @Schema(description = "Tipo de orden", example = "COMPRA")
    private TipoOrden tipo;
    @Schema(description = "Proveedor", example = "Ferretería del Centro S.A. de C.V.")
    private String proveedor;
    @Schema(description = "Fecha de solicitud", example = "2025-01-15")
    private LocalDate fechaSolicitud;
    @Schema(description = "Fecha requerida", example = "2025-01-30")
    private LocalDate fechaRequerida;
    @Schema(description = "Observaciones", example = "Entregar en almacén central")
    private String observaciones;
    @Schema(description = "Estatus actual de la orden", example = "BORRADOR")
    private EstatusOrden estatus;
    @Schema(description = "Suma de importes de las partidas", example = "125.00")
    private BigDecimal subtotal;
    @Schema(description = "IVA (16 % del subtotal)", example = "20.00")
    private BigDecimal iva;
    @Schema(description = "Total: subtotal + IVA", example = "145.00")
    private BigDecimal total;
    @Schema(description = "Motivo del último rechazo (si aplica)", example = "El proveedor no está dado de alta")
    private String motivoRechazo;
    @Schema(description = "Instante de la aprobación en ISO-8601 UTC (Instant). Null si la orden no está aprobada "
            + "o se aprobó antes de registrar este dato", example = "2025-01-16T18:45:12.345Z", format = "date-time",
            nullable = true, accessMode = Schema.AccessMode.READ_ONLY)
    private Instant fechaAprobacion;
    @Schema(description = "Usuario que aprobó la orden. Null si no está aprobada o se aprobó antes de registrar este dato",
            example = "autorizador", nullable = true, accessMode = Schema.AccessMode.READ_ONLY)
    private String usuarioAprobacion;
    
    @Builder.Default
    @Schema(description = "Partidas de material")
    private List<PartidaMaterialDTO> partidasMaterial = new ArrayList<>();
    
    @Builder.Default
    @Schema(description = "Partidas de horas de servicio")
    private List<PartidaHorasDTO> partidasHoras = new ArrayList<>();
}

package com.modoc.domain.dto;

import com.modoc.domain.entity.Bitacora;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.TipoOperacion;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "Registro de la bitácora de operaciones sobre órdenes")
public record BitacoraDTO(
        @Schema(description = "Identificador del registro", example = "1")
        Long id,
        @Schema(description = "Identificador de la orden", example = "1")
        Long ordenId,
        @Schema(description = "Folio de la orden", example = "OC-2025-0001")
        String folio,
        @Schema(description = "Usuario que realizó la operación", example = "comprador")
        String usuario,
        @Schema(description = "Email del usuario", example = "comprador@modoc.com")
        String email,
        @Schema(description = "Fecha y hora de la operación (UTC)")
        Instant fechaActividad,
        @Schema(description = "Operación realizada", example = "ENVIO")
        TipoOperacion operacion,
        @Schema(description = "Estado antes de la operación (null en CREACION)", example = "BORRADOR", nullable = true)
        EstatusOrden estadoAnterior,
        @Schema(description = "Estado después de la operación", example = "ENVIADA")
        EstatusOrden estadoNuevo,
        @Schema(description = "Información adicional (ej: motivo de rechazo)", nullable = true)
        String detalle
) {

    public static BitacoraDTO de(Bitacora b) {
        return new BitacoraDTO(b.getId(), b.getOrdenId(), b.getFolio(), b.getUsuario(), b.getEmail(),
                b.getFechaActividad(), b.getOperacion(), b.getEstadoAnterior(), b.getEstadoNuevo(), b.getDetalle());
    }
}

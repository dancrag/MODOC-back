package com.modoc.domain.controller;

import com.modoc.domain.config.OpenApiConfig;
import com.modoc.domain.dto.ErrorResponse;
import com.modoc.domain.dto.OrdenDTO;
import com.modoc.domain.dto.PartidaHorasDTO;
import com.modoc.domain.dto.PartidaMaterialDTO;
import com.modoc.domain.dto.RechazarOrdenDTO;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.exception.ApiException;
import com.modoc.domain.exception.OrdenNoEncontradaException;
import com.modoc.domain.service.OrdenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ordenes")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"})
@Tag(name = "Órdenes", description = "Órdenes de compra y servicio. Flujo: BORRADOR → ENVIADA → (APROBADA | RECHAZADA → BORRADOR)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class OrdenController {
    
    private final OrdenService ordenService;
    
    public OrdenController(OrdenService ordenService) {
        this.ordenService = ordenService;
    }
    
    /**
     * GET /api/ordenes - Obtiene todas las órdenes
     */
    @Operation(summary = "Listar órdenes",
            description = "Devuelve todas las órdenes con sus partidas y totales.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Lista de órdenes",
                    content = @Content(mediaType = "application/json", array = @ArraySchema(schema = @Schema(implementation = OrdenDTO.class)))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping
    public ResponseEntity<List<OrdenDTO>> getAllOrdenes() {
        List<Orden> ordenes = ordenService.getAllOrdenes();
        List<OrdenDTO> ordenDTOs = ordenes.stream()
                .map(this::mapToDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ordenDTOs);
    }
    
    /**
     * GET /api/ordenes/{id} - Obtiene una orden por ID
     */
    @Operation(summary = "Obtener una orden",
            description = "Devuelve la orden indicada con sus partidas y totales.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden encontrada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "El id no es numérico",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "La orden no existe", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}")
    public ResponseEntity<OrdenDTO> getOrdenById(@Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id) {
        return ordenService.getOrdenById(id)
                .map(orden -> ResponseEntity.ok(mapToDTO(orden)))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, OrdenNoEncontradaException.MENSAJE));
    }
    
    /**
     * POST /api/ordenes - Crea una nueva orden
     */
    @Operation(summary = "Crear orden",
            description = "Crea una orden en BORRADOR. El servidor genera el folio (OC-AAAA-NNNN) y calcula importes, subtotal, IVA (16 %) y total.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Orden creada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "Datos inválidos (campos obligatorios, longitudes, fechas o importes fuera de rango). "
                    + "Los errores de validación por campo se listan en details",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PostMapping
    public ResponseEntity<OrdenDTO> createOrden(@RequestBody Orden orden) {
        try {
            Orden ordenCreada = ordenService.createOrden(orden);
            return ResponseEntity.status(HttpStatus.CREATED).body(mapToDTO(ordenCreada));
        } catch (IllegalArgumentException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * PUT /api/ordenes/{id} - Actualiza una orden (solo en BORRADOR)
     */
    @Operation(summary = "Actualizar orden",
            description = "Reemplaza los datos y las partidas de una orden. Solo se permite en BORRADOR.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden actualizada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, la orden no existe o no está en BORRADOR. "
                    + "Los errores de validación por campo se listan en details",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/{id}")
    public ResponseEntity<OrdenDTO> updateOrden(
            @Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id,
            @RequestBody Orden orden) {
        try {
            Orden ordenActualizada = ordenService.updateOrden(id, orden);
            return ResponseEntity.ok(mapToDTO(ordenActualizada));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * DELETE /api/ordenes/{id} - Elimina una orden (solo en BORRADOR)
     */
    @Operation(summary = "Eliminar orden",
            description = "Elimina una orden. Solo se permite en BORRADOR.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Orden eliminada", content = @Content),
            @ApiResponse(responseCode = "400", description = "La orden no existe o no está en BORRADOR", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOrden(@Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id) {
        try {
            ordenService.deleteOrden(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/enviar - Envía una orden (BORRADOR → ENVIADA)
     */
    @Operation(summary = "Enviar orden",
            description = "Envía la orden a revisión: BORRADOR → ENVIADA.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden actualizada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "La orden no existe, no está en BORRADOR o no cumple los requisitos para enviarse",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/{id}/enviar")
    public ResponseEntity<OrdenDTO> enviarOrden(@Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id) {
        try {
            Orden orden = ordenService.enviarOrden(id);
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/aprobar - Aprueba una orden (ENVIADA → APROBADA)
     */
    @Operation(summary = "Aprobar orden",
            description = "Aprueba la orden: ENVIADA → APROBADA (estado final).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden actualizada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "La orden no existe o no está en ENVIADA",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/{id}/aprobar")
    public ResponseEntity<OrdenDTO> aprobarOrden(@Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id) {
        try {
            Orden orden = ordenService.aprobarOrden(id);
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/rechazar - Rechaza una orden (ENVIADA → RECHAZADA)
     */
    @Operation(summary = "Rechazar orden",
            description = "Rechaza la orden con un motivo: ENVIADA → RECHAZADA.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden actualizada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "La orden no existe, no está en ENVIADA, falta el motivo "
                    + "o el JSON está mal formado",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/{id}/rechazar")
    public ResponseEntity<OrdenDTO> rechazarOrden(
            @Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id,
            @RequestBody RechazarOrdenDTO request) {
        try {
            Orden orden = ordenService.rechazarOrden(id, request.getMotivo());
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/corregir - Corrige una orden rechazada (RECHAZADA → BORRADOR)
     */
    @Operation(summary = "Corregir orden rechazada",
            description = "Aplica las correcciones a una orden rechazada y la devuelve a edición: RECHAZADA → BORRADOR.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Orden actualizada",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = OrdenDTO.class))),
            @ApiResponse(responseCode = "400", description = "Datos inválidos, la orden no existe o no está en RECHAZADA. "
                    + "Los errores de validación por campo se listan en details",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @PutMapping("/{id}/corregir")
    public ResponseEntity<OrdenDTO> corregirOrden(
            @Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id,
            @RequestBody Orden orden) {
        try {
            Orden ordenCorregida = ordenService.corregirOrden(id, orden);
            return ResponseEntity.ok(mapToDTO(ordenCorregida));
        } catch (IllegalArgumentException | IllegalStateException e) {
            throw GlobalExceptionHandler.solicitudInvalida(e);
        }
    }
    
    /**
     * Mapper: Orden → OrdenDTO
     */
    private OrdenDTO mapToDTO(Orden orden) {
        return OrdenDTO.builder()
                .id(orden.getId())
                .folio(orden.getFolio())
                .tipo(orden.getTipo())
                .proveedor(orden.getProveedor())
                .fechaSolicitud(orden.getFechaSolicitud())
                .fechaRequerida(orden.getFechaRequerida())
                .observaciones(orden.getObservaciones())
                .estatus(orden.getEstatus())
                .subtotal(orden.getSubtotal())
                .iva(orden.getIva())
                .total(orden.getTotal())
                .motivoRechazo(orden.getMotivoRechazo())
                .partidasMaterial(orden.getPartidasMaterial() != null 
                    ? orden.getPartidasMaterial().stream()
                        .map(p -> PartidaMaterialDTO.builder()
                            .id(p.getId())
                            .descripcion(p.getDescripcion())
                            .cantidad(p.getCantidad())
                            .unidad(p.getUnidad())
                            .precioUnitario(p.getPrecioUnitario())
                            .importe(p.getImporte())
                            .build())
                        .toList()
                    : new java.util.ArrayList<>())
                .partidasHoras(orden.getPartidasHoras() != null 
                    ? orden.getPartidasHoras().stream()
                        .map(p -> PartidaHorasDTO.builder()
                            .id(p.getId())
                            .actividad(p.getActividad())
                            .persona(p.getPersona())
                            .horas(p.getHoras())
                            .tarifaHora(p.getTarifaHora())
                            .importe(p.getImporte())
                            .build())
                        .toList()
                    : new java.util.ArrayList<>())
                .build();
    }
}

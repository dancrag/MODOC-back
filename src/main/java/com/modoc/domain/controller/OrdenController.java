package com.modoc.domain.controller;

import com.modoc.domain.config.OpenApiConfig;
import com.modoc.domain.dto.ErrorResponse;
import com.modoc.domain.dto.OrdenDTO;
import com.modoc.domain.dto.PaginaDTO;
import com.modoc.domain.dto.PaginaOrdenesDTO;
import com.modoc.domain.dto.PartidaHorasDTO;
import com.modoc.domain.dto.PartidaMaterialDTO;
import com.modoc.domain.dto.RechazarOrdenDTO;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.exception.ApiException;
import com.modoc.domain.exception.OrdenNoEncontradaException;
import com.modoc.domain.service.OrdenPdfService;
import com.modoc.domain.service.OrdenService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Arrays;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ordenes")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"}, exposedHeaders = HttpHeaders.CONTENT_DISPOSITION)
@Tag(name = "Órdenes", description = "Órdenes de compra y servicio. Flujo: BORRADOR → ENVIADA → (APROBADA | RECHAZADA → BORRADOR)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class OrdenController {
    
    /** Mensaje del 409 al exportar una orden que no está APROBADA. */
    public static final String MENSAJE_PDF_NO_APROBADA = "Solo se pueden exportar órdenes APROBADAS";
    
    private final OrdenService ordenService;
    private final OrdenPdfService ordenPdfService;
    
    public OrdenController(OrdenService ordenService, OrdenPdfService ordenPdfService) {
        this.ordenService = ordenService;
        this.ordenPdfService = ordenPdfService;
    }
    
    /**
     * GET /api/ordenes - Lista órdenes paginadas y filtradas (en la base de datos)
     */
    @Operation(summary = "Listar órdenes (paginado y filtros)",
            description = "Devuelve una página de órdenes con sus partidas y totales, de la más reciente a la más antigua "
                    + "(fecha de solicitud descendente y, a igual fecha, id descendente). El paginado y los filtros se "
                    + "aplican en la consulta a la base de datos. Todos los parámetros son opcionales y combinables.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de órdenes (content vacío si no hay resultados)",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = PaginaOrdenesDTO.class))),
            @ApiResponse(responseCode = "400", description = "Parámetros inválidos: page < 0, size < 1, page/size no numéricos "
                    + "o estatus/tipo desconocidos",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping
    public ResponseEntity<PaginaDTO<OrdenDTO>> getOrdenes(
            @Parameter(in = ParameterIn.QUERY, description = "Número de página (empieza en 0)",
                    schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(required = false) Integer page,
            @Parameter(in = ParameterIn.QUERY, description = "Tamaño de página; los valores mayores a 100 se limitan a 100",
                    schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "10"))
            @RequestParam(required = false) Integer size,
            @Parameter(in = ParameterIn.QUERY, description = "Coincidencia parcial con el proveedor, sin distinguir mayúsculas "
                    + "(se recortan espacios; en blanco = sin filtro)", example = "acme")
            @RequestParam(required = false) String proveedor,
            @Parameter(in = ParameterIn.QUERY, description = "Estatus exacto (en blanco = sin filtro)",
                    schema = @Schema(type = "string", allowableValues = {"BORRADOR", "ENVIADA", "RECHAZADA", "APROBADA"}))
            @RequestParam(required = false) String estatus,
            @Parameter(in = ParameterIn.QUERY, description = "Tipo exacto (en blanco = sin filtro)",
                    schema = @Schema(type = "string", allowableValues = {"COMPRA", "SERVICIO", "MIXTA"}))
            @RequestParam(required = false) String tipo) {
        int numeroPagina = page == null ? 0 : page;
        int tamano = size == null ? OrdenService.TAMANO_PAGINA_POR_DEFECTO : size;
        if (numeroPagina < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'page' debe ser mayor o igual a 0");
        }
        if (tamano < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'size' debe ser mayor o igual a 1");
        }
        EstatusOrden filtroEstatus = enumOpcional(EstatusOrden.class, estatus, "Estatus");
        TipoOrden filtroTipo = enumOpcional(TipoOrden.class, tipo, "Tipo");
        return ResponseEntity.ok(PaginaDTO.de(
                ordenService.buscarOrdenes(proveedor, filtroEstatus, filtroTipo, numeroPagina, tamano),
                this::mapToDTO));
    }

    /** Valor exacto del enum (sensible a mayúsculas); null o en blanco = sin filtro; desconocido = 400. */
    private static <E extends Enum<E>> E enumOpcional(Class<E> tipo, String valor, String nombre) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        for (E constante : tipo.getEnumConstants()) {
            if (constante.name().equals(valor.trim())) {
                return constante;
            }
        }
        String permitidos = Arrays.stream(tipo.getEnumConstants()).map(Enum::name).collect(Collectors.joining(", "));
        throw new ApiException(HttpStatus.BAD_REQUEST, nombre + " no válido. Valores permitidos: " + permitidos);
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
     * GET /api/ordenes/{id}/pdf - Exporta a PDF una orden APROBADA (S25)
     */
    @Operation(summary = "Exportar orden a PDF",
            description = "Descarga el PDF de una orden APROBADA con sus datos, partidas de material y de horas, "
                    + "subtotal, IVA (16 %), total y datos de aprobación. El nombre del archivo es el folio "
                    + "(Content-Disposition: attachment; filename=\"OC-AAAA-NNNN.pdf\"). Los errores responden "
                    + "en JSON con el formato estándar aunque la petición envíe Accept: application/pdf.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "PDF de la orden (descarga)",
                    content = @Content(mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary"))),
            @ApiResponse(responseCode = "400", description = "El id no es numérico",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "404", description = "La orden no existe", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "409", description = "La orden no está APROBADA", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping("/{id}/pdf")
    public ResponseEntity<byte[]> exportarPdf(@Parameter(description = "Identificador de la orden", example = "1") @PathVariable Long id) {
        Orden orden = ordenService.getOrdenById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, OrdenNoEncontradaException.MENSAJE));
        if (orden.getEstatus() != EstatusOrden.APROBADA) {
            throw new ApiException(HttpStatus.CONFLICT, MENSAJE_PDF_NO_APROBADA);
        }
        byte[] pdf = ordenPdfService.generar(orden);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(orden.getFolio() + ".pdf").build().toString())
                .body(pdf);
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
                .fechaAprobacion(orden.getFechaAprobacion())
                .usuarioAprobacion(orden.getUsuarioAprobacion())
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

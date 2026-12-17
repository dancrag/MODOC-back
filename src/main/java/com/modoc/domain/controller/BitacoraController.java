package com.modoc.domain.controller;

import com.modoc.domain.config.OpenApiConfig;
import com.modoc.domain.dto.BitacoraDTO;
import com.modoc.domain.dto.ErrorResponse;
import com.modoc.domain.dto.PaginaDTO;
import com.modoc.domain.entity.Rol;
import com.modoc.domain.entity.TipoOperacion;
import com.modoc.domain.exception.ApiException;
import com.modoc.domain.service.BitacoraService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/bitacora")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"})
@Tag(name = "Bitácora", description = "Consulta de la bitácora de operaciones sobre órdenes (solo AUTORIZADOR)")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class BitacoraController {

    private static final String ROL_AUTORIZADOR = "ROLE_" + Rol.AUTORIZADOR.name();

    private final BitacoraService bitacoraService;

    public BitacoraController(BitacoraService bitacoraService) {
        this.bitacoraService = bitacoraService;
    }

    /**
     * GET /api/bitacora - Lista registros paginados y filtrados, más recientes primero (solo AUTORIZADOR)
     */
    @Operation(summary = "Listar bitácora (paginado y filtros)",
            description = "Devuelve una página de registros de la bitácora ordenados por fecha de actividad descendente "
                    + "(a igual fecha, id descendente). Solo para usuarios con rol AUTORIZADOR. Todos los parámetros "
                    + "son opcionales y combinables. Las fechas aceptan AAAA-MM-DD (día completo, UTC) o un instante "
                    + "ISO-8601 (ej: 2025-01-31T18:00:00Z).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Página de registros (content vacío si no hay resultados)"),
            @ApiResponse(responseCode = "400", description = "Parámetros inválidos: page < 0, size < 1, operación "
                    + "desconocida, fecha mal formada o fechaDesde posterior a fechaHasta",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "401", description = "Sin token o token inválido", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class))),
            @ApiResponse(responseCode = "403", description = "El usuario no tiene rol AUTORIZADOR", content = @Content(mediaType = "application/json", schema = @Schema(implementation = ErrorResponse.class)))
    })
    @GetMapping
    public ResponseEntity<PaginaDTO<BitacoraDTO>> getBitacora(
            @Parameter(in = ParameterIn.QUERY, description = "Número de página (empieza en 0)",
                    schema = @Schema(type = "integer", format = "int32", minimum = "0", defaultValue = "0"))
            @RequestParam(required = false) Integer page,
            @Parameter(in = ParameterIn.QUERY, description = "Tamaño de página; los valores mayores a 100 se limitan a 100",
                    schema = @Schema(type = "integer", format = "int32", minimum = "1", maximum = "100", defaultValue = "10"))
            @RequestParam(required = false) Integer size,
            @Parameter(in = ParameterIn.QUERY, description = "Coincidencia parcial con el folio, sin distinguir mayúsculas", example = "OC-2025")
            @RequestParam(required = false) String folio,
            @Parameter(in = ParameterIn.QUERY, description = "Coincidencia parcial con el email, sin distinguir mayúsculas", example = "autorizador")
            @RequestParam(required = false) String email,
            @Parameter(in = ParameterIn.QUERY, description = "Operación exacta (en blanco = sin filtro)",
                    schema = @Schema(type = "string", allowableValues = {"CREACION", "ENVIO", "APROBACION", "RECHAZO", "CORRECCION", "ELIMINACION"}))
            @RequestParam(required = false) String operacion,
            @Parameter(in = ParameterIn.QUERY, description = "Desde (inclusive): AAAA-MM-DD o instante ISO-8601", example = "2025-01-01")
            @RequestParam(required = false) String fechaDesde,
            @Parameter(in = ParameterIn.QUERY, description = "Hasta: AAAA-MM-DD incluye todo ese día; un instante ISO-8601 es exclusivo", example = "2025-01-31")
            @RequestParam(required = false) String fechaHasta) {
        exigirAutorizador();

        int numeroPagina = page == null ? 0 : page;
        int tamano = size == null ? BitacoraService.TAMANO_PAGINA_POR_DEFECTO : size;
        if (numeroPagina < 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'page' debe ser mayor o igual a 0");
        }
        if (tamano < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'size' debe ser mayor o igual a 1");
        }
        TipoOperacion filtroOperacion = operacionOpcional(operacion);
        Instant desde = fechaOpcional(fechaDesde, "fechaDesde", false);
        Instant hasta = fechaOpcional(fechaHasta, "fechaHasta", true);
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "El parámetro 'fechaDesde' no puede ser posterior a 'fechaHasta'");
        }

        return ResponseEntity.ok(PaginaDTO.de(
                bitacoraService.buscar(folio, email, filtroOperacion, desde, hasta, numeroPagina, tamano),
                BitacoraDTO::de));
    }

    /** 403 (formato estándar vía GlobalExceptionHandler) si el usuario autenticado no es AUTORIZADOR. */
    private static void exigirAutorizador() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        boolean autorizador = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> ROL_AUTORIZADOR.equals(a.getAuthority()));
        if (!autorizador) {
            throw new AccessDeniedException("Solo AUTORIZADOR puede consultar la bitácora");
        }
    }

    /** Valor exacto del enum; null o en blanco = sin filtro; desconocido = 400. */
    private static TipoOperacion operacionOpcional(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        for (TipoOperacion op : TipoOperacion.values()) {
            if (op.name().equals(valor.trim())) {
                return op;
            }
        }
        String permitidos = Arrays.stream(TipoOperacion.values()).map(Enum::name).collect(Collectors.joining(", "));
        throw new ApiException(HttpStatus.BAD_REQUEST, "Operación no válida. Valores permitidos: " + permitidos);
    }

    /**
     * AAAA-MM-DD → inicio del día UTC (o inicio del día siguiente si es el límite superior, para incluir
     * el día completo); un instante ISO-8601 se usa tal cual. null o en blanco = sin filtro; mal formada = 400.
     */
    private static Instant fechaOpcional(String valor, String nombre, boolean limiteSuperior) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String texto = valor.trim();
        try {
            if (texto.contains("T")) {
                return Instant.parse(texto);
            }
            LocalDate dia = LocalDate.parse(texto);
            return (limiteSuperior ? dia.plusDays(1) : dia).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeParseException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST,
                    "El parámetro '" + nombre + "' debe tener formato AAAA-MM-DD o ISO-8601");
        }
    }
}

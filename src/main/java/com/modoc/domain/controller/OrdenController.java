package com.modoc.domain.controller;

import com.modoc.domain.dto.OrdenDTO;
import com.modoc.domain.dto.PartidaHorasDTO;
import com.modoc.domain.dto.PartidaMaterialDTO;
import com.modoc.domain.dto.RechazarOrdenDTO;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.service.OrdenService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/ordenes")
@CrossOrigin(origins = {"http://localhost:4200", "http://localhost:3000"})
public class OrdenController {
    
    private final OrdenService ordenService;
    
    public OrdenController(OrdenService ordenService) {
        this.ordenService = ordenService;
    }
    
    /**
     * GET /api/ordenes - Obtiene todas las órdenes
     */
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
    @GetMapping("/{id}")
    public ResponseEntity<OrdenDTO> getOrdenById(@PathVariable Long id) {
        return ordenService.getOrdenById(id)
                .map(orden -> ResponseEntity.ok(mapToDTO(orden)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
    
    /**
     * POST /api/ordenes - Crea una nueva orden
     */
    @PostMapping
    public ResponseEntity<OrdenDTO> createOrden(@RequestBody Orden orden) {
        try {
            Orden ordenCreada = ordenService.createOrden(orden);
            return ResponseEntity.status(HttpStatus.CREATED).body(mapToDTO(ordenCreada));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * PUT /api/ordenes/{id} - Actualiza una orden (solo en BORRADOR)
     */
    @PutMapping("/{id}")
    public ResponseEntity<OrdenDTO> updateOrden(
            @PathVariable Long id,
            @RequestBody Orden orden) {
        try {
            Orden ordenActualizada = ordenService.updateOrden(id, orden);
            return ResponseEntity.ok(mapToDTO(ordenActualizada));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * DELETE /api/ordenes/{id} - Elimina una orden (solo en BORRADOR)
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteOrden(@PathVariable Long id) {
        try {
            ordenService.deleteOrden(id);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/enviar - Envía una orden (BORRADOR → ENVIADA)
     */
    @PutMapping("/{id}/enviar")
    public ResponseEntity<OrdenDTO> enviarOrden(@PathVariable Long id) {
        try {
            Orden orden = ordenService.enviarOrden(id);
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/aprobar - Aprueba una orden (ENVIADA → APROBADA)
     */
    @PutMapping("/{id}/aprobar")
    public ResponseEntity<OrdenDTO> aprobarOrden(@PathVariable Long id) {
        try {
            Orden orden = ordenService.aprobarOrden(id);
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/rechazar - Rechaza una orden (ENVIADA → RECHAZADA)
     */
    @PutMapping("/{id}/rechazar")
    public ResponseEntity<OrdenDTO> rechazarOrden(
            @PathVariable Long id,
            @RequestBody RechazarOrdenDTO request) {
        try {
            Orden orden = ordenService.rechazarOrden(id, request.getMotivo());
            return ResponseEntity.ok(mapToDTO(orden));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
        }
    }
    
    /**
     * PUT /api/ordenes/{id}/corregir - Corrige una orden rechazada (RECHAZADA → BORRADOR)
     */
    @PutMapping("/{id}/corregir")
    public ResponseEntity<OrdenDTO> corregirOrden(
            @PathVariable Long id,
            @RequestBody Orden orden) {
        try {
            Orden ordenCorregida = ordenService.corregirOrden(id, orden);
            return ResponseEntity.ok(mapToDTO(ordenCorregida));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().build();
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

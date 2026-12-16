package com.modoc.domain.service;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.repository.OrdenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class OrdenService {
    
    private final OrdenRepository ordenRepository;
    
    public OrdenService(OrdenRepository ordenRepository) {
        this.ordenRepository = ordenRepository;
    }
    
    /**
     * Crea una nueva orden en estado BORRADOR
     */
    public Orden createOrden(Orden orden) {
        orden.setEstatus(EstatusOrden.BORRADOR);
        return ordenRepository.save(orden);
    }
    
    /**
     * Obtiene todas las órdenes
     */
    public List<Orden> getAllOrdenes() {
        return ordenRepository.findAll();
    }
    
    /**
     * Obtiene una orden por ID
     */
    public Optional<Orden> getOrdenById(Long id) {
        return ordenRepository.findById(id);
    }
    
    /**
     * Obtiene una orden por folio
     */
    public Optional<Orden> getOrdenByFolio(String folio) {
        return ordenRepository.findByFolio(folio);
    }
    
    /**
     * Actualiza una orden (solo en estado BORRADOR)
     */
    public Orden updateOrden(Long id, Orden ordenActualizada) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new IllegalStateException("Solo se pueden editar órdenes en estado BORRADOR");
        }
        
        orden.setTipo(ordenActualizada.getTipo());
        orden.setProveedor(ordenActualizada.getProveedor());
        orden.setFechaSolicitud(ordenActualizada.getFechaSolicitud());
        orden.setFechaRequerida(ordenActualizada.getFechaRequerida());
        orden.setObservaciones(ordenActualizada.getObservaciones());
        orden.setPartidasMaterial(ordenActualizada.getPartidasMaterial());
        orden.setPartidasHoras(ordenActualizada.getPartidasHoras());
        orden.recalcularTotales();
        
        return ordenRepository.save(orden);
    }
    
    /**
     * Envía una orden: BORRADOR → ENVIADA
     * Solo si tiene al menos una partida
     */
    public Orden enviarOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new IllegalStateException("Solo se pueden enviar órdenes en estado BORRADOR");
        }
        
        int totalPartidas = orden.getPartidasMaterial().size() + orden.getPartidasHoras().size();
        if (totalPartidas == 0) {
            throw new IllegalStateException("Debe agregar al menos una partida antes de enviar");
        }
        
        orden.setEstatus(EstatusOrden.ENVIADA);
        return ordenRepository.save(orden);
    }
    
    /**
     * Aprueba una orden: ENVIADA → APROBADA
     */
    public Orden aprobarOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.ENVIADA)) {
            throw new IllegalStateException("Solo se pueden aprobar órdenes en estado ENVIADA");
        }
        
        orden.setEstatus(EstatusOrden.APROBADA);
        orden.setMotivoRechazo(null); // Limpiar motivo si había rechazo previo
        return ordenRepository.save(orden);
    }
    
    /**
     * Rechaza una orden: ENVIADA → RECHAZADA
     * Requiere un motivo obligatorio
     */
    public Orden rechazarOrden(Long id, String motivo) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.ENVIADA)) {
            throw new IllegalStateException("Solo se pueden rechazar órdenes en estado ENVIADA");
        }
        
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new IllegalArgumentException("Debe proporcionar un motivo para rechazar la orden");
        }
        
        orden.setEstatus(EstatusOrden.RECHAZADA);
        orden.setMotivoRechazo(motivo);
        return ordenRepository.save(orden);
    }
    
    /**
     * Corrige una orden rechazada: RECHAZADA → BORRADOR
     * Permite editarla de nuevo
     */
    public Orden corregirOrden(Long id, Orden ordenActualizada) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.RECHAZADA)) {
            throw new IllegalStateException("Solo se pueden corregir órdenes en estado RECHAZADA");
        }
        
        orden.setTipo(ordenActualizada.getTipo());
        orden.setProveedor(ordenActualizada.getProveedor());
        orden.setFechaSolicitud(ordenActualizada.getFechaSolicitud());
        orden.setFechaRequerida(ordenActualizada.getFechaRequerida());
        orden.setObservaciones(ordenActualizada.getObservaciones());
        orden.setPartidasMaterial(ordenActualizada.getPartidasMaterial());
        orden.setPartidasHoras(ordenActualizada.getPartidasHoras());
        orden.setEstatus(EstatusOrden.BORRADOR);
        orden.setMotivoRechazo(null);
        orden.recalcularTotales();
        
        return ordenRepository.save(orden);
    }
    
    /**
     * Elimina una orden (solo en estado BORRADOR)
     */
    public void deleteOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Orden no encontrada"));
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new IllegalStateException("Solo se pueden eliminar órdenes en estado BORRADOR");
        }
        
        ordenRepository.delete(orden);
    }
}

package com.modoc.domain.service;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.TipoOperacion;
import com.modoc.domain.entity.TipoOrden;
import com.modoc.domain.exception.DatoInvalidoException;
import com.modoc.domain.exception.OperacionNoPermitidaException;
import com.modoc.domain.exception.OrdenNoEncontradaException;
import com.modoc.domain.repository.OrdenRepository;
import com.modoc.domain.repository.OrdenSpecifications;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@Transactional
public class OrdenService {
    
    /** Tamaño de página cuando el cliente no lo indica. */
    public static final int TAMANO_PAGINA_POR_DEFECTO = 10;
    /** Tamaño de página máximo: los valores mayores se limitan a este. */
    public static final int TAMANO_PAGINA_MAXIMO = 100;

    /** Detalle de bitácora para la edición de una orden en BORRADOR (se registra como CORRECCION). */
    public static final String DETALLE_EDICION_BORRADOR = "Edición de orden en BORRADOR";
    
    /** Más recientes primero; el id desempata para que el orden entre páginas sea estable. */
    private static final Sort ORDEN_RECIENTES = Sort.by(Sort.Order.desc("fechaSolicitud"), Sort.Order.desc("id"));
    
    private final OrdenRepository ordenRepository;
    private final BitacoraService bitacoraService;
    
    public OrdenService(OrdenRepository ordenRepository, BitacoraService bitacoraService) {
        this.ordenRepository = ordenRepository;
        this.bitacoraService = bitacoraService;
    }
    
    /**
     * Crea una nueva orden en estado BORRADOR
     * Genera automáticamente el folio en formato OC-YYYY-NNNN
     * Vincula cada partida a la orden (relación bidireccional)
     */
    public Orden createOrden(Orden orden) {
        // Generar folio automáticamente
        String folio = generarFolio();
        orden.setFolio(folio);
        orden.setEstatus(EstatusOrden.BORRADOR);
        
        // Vincular partidas a la orden (relación bidireccional)
        if (orden.getPartidasMaterial() != null) {
            for (var partida : orden.getPartidasMaterial()) {
                partida.setOrden(orden);
            }
        }
        
        if (orden.getPartidasHoras() != null) {
            for (var partida : orden.getPartidasHoras()) {
                partida.setOrden(orden);
            }
        }
        
        // Totales calculados en el servidor (se ignoran los enviados por el cliente)
        calcularTotales(orden);

        // Se guarda primero para que la bitácora registre el id asignado
        Orden guardada = ordenRepository.save(orden);
        bitacoraService.insertarRegistro(usuarioAutenticado(), guardada, TipoOperacion.CREACION, null, null);
        
        return guardada;
    }
    
    /**
     * Calcula el importe de cada partida y los totales (subtotal, IVA, total) de la orden
     */
    private void calcularTotales(Orden orden) {
        if (orden.getPartidasMaterial() != null) {
            orden.getPartidasMaterial().forEach(p -> p.calcularImporte());
        }
        if (orden.getPartidasHoras() != null) {
            orden.getPartidasHoras().forEach(p -> p.calcularImporte());
        }
        orden.recalcularTotales();
    }
    
    /**
     * Genera un folio único en formato OC-YYYY-NNNN
     */
    private String generarFolio() {
        int year = java.time.LocalDate.now().getYear();
        String prefijo = "OC-" + year + "-";
        // Usa el folio más alto del año (no el conteo) para no repetir folios tras borrar órdenes
        int ultimo = ordenRepository.findTopByFolioStartingWithOrderByFolioDesc(prefijo)
                .map(o -> Integer.parseInt(o.getFolio().substring(prefijo.length())))
                .orElse(0);
        return String.format("OC-%d-%04d", year, ultimo + 1);
    }

    /**
     * Busca órdenes paginadas y filtradas en la base de datos, más recientes primero.
     * El controlador valida page &gt;= 0 y size &gt;= 1; aquí size se limita a TAMANO_PAGINA_MAXIMO.
     */
    @Transactional(readOnly = true)
    public Page<Orden> buscarOrdenes(String proveedor, EstatusOrden estatus, TipoOrden tipo, int page, int size) {
        PageRequest pagina = PageRequest.of(page, Math.min(size, TAMANO_PAGINA_MAXIMO), ORDEN_RECIENTES);
        return ordenRepository.findAll(OrdenSpecifications.conFiltros(proveedor, estatus, tipo), pagina);
    }
    
    /**
     * Obtiene una orden por ID
     */
    public Optional<Orden> getOrdenById(Long id) {
        return ordenRepository.findById(id);
    }

    /**
     * Actualiza una orden (solo en estado BORRADOR)
     */
    public Orden updateOrden(Long id, Orden ordenActualizada) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new OrdenNoEncontradaException());
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new OperacionNoPermitidaException("Solo se pueden editar órdenes en estado BORRADOR");
        }
        
        orden.setTipo(ordenActualizada.getTipo());
        orden.setProveedor(ordenActualizada.getProveedor());
        orden.setFechaSolicitud(ordenActualizada.getFechaSolicitud());
        orden.setFechaRequerida(ordenActualizada.getFechaRequerida());
        orden.setObservaciones(ordenActualizada.getObservaciones());
        // Reemplazar partidas dentro de las colecciones gestionadas (orphanRemoval)
        // y vincular cada partida a la orden; reemplazar la lista completa rompe el guardado
        orden.getPartidasMaterial().clear();
        if (ordenActualizada.getPartidasMaterial() != null) {
            for (var partida : ordenActualizada.getPartidasMaterial()) {
                partida.setId(null);
                partida.setOrden(orden);
                orden.getPartidasMaterial().add(partida);
            }
        }
        orden.getPartidasHoras().clear();
        if (ordenActualizada.getPartidasHoras() != null) {
            for (var partida : ordenActualizada.getPartidasHoras()) {
                partida.setId(null);
                partida.setOrden(orden);
                orden.getPartidasHoras().add(partida);
            }
        }
        calcularTotales(orden);

        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.CORRECCION,
                EstatusOrden.BORRADOR, DETALLE_EDICION_BORRADOR);

        return ordenRepository.save(orden);
    }
    
    /**
     * Envía una orden: BORRADOR → ENVIADA
     * Solo si tiene al menos una partida
     */
    public Orden enviarOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new OrdenNoEncontradaException());
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new OperacionNoPermitidaException("Solo se pueden enviar órdenes en estado BORRADOR");
        }
        
        int totalPartidas = orden.getPartidasMaterial().size() + orden.getPartidasHoras().size();
        if (totalPartidas == 0) {
            throw new OperacionNoPermitidaException("Debe agregar al menos una partida antes de enviar");
        }
        
        orden.setEstatus(EstatusOrden.ENVIADA);

        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.ENVIO, EstatusOrden.BORRADOR, null);

        return ordenRepository.save(orden);
    }
    
    /**
     * Aprueba una orden: ENVIADA → APROBADA
     */
    public Orden aprobarOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(OrdenNoEncontradaException::new);
        
        if (!orden.getEstatus().equals(EstatusOrden.ENVIADA)) {
            throw new OperacionNoPermitidaException("Solo se pueden aprobar órdenes en estado ENVIADA");
        }
        
        orden.setEstatus(EstatusOrden.APROBADA);
        orden.setMotivoRechazo(null); // Limpiar motivo si había rechazo previo
        // S26: se registra cuándo y quién aprobó (usuario del JWT, puesto por JwtAuthenticationFilter)
        orden.setFechaAprobacion(java.time.Instant.now());
        orden.setUsuarioAprobacion(usuarioAutenticado());

        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.APROBACION, EstatusOrden.ENVIADA, null);

        return ordenRepository.save(orden);
    }
    
    /** Nombre del usuario autenticado (subject del JWT) o null si no hay autenticación. */
    private static String usuarioAutenticado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth.getName() == null || auth.getName().isBlank()
                || "anonymousUser".equals(auth.getName())) {
            return null;
        }
        return auth.getName();
    }
    
    /**
     * Rechaza una orden: ENVIADA → RECHAZADA
     * Requiere un motivo obligatorio
     */
    public Orden rechazarOrden(Long id, String motivo) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new OrdenNoEncontradaException());
        
        if (!orden.getEstatus().equals(EstatusOrden.ENVIADA)) {
            throw new OperacionNoPermitidaException("Solo se pueden rechazar órdenes en estado ENVIADA");
        }
        
        if (motivo == null || motivo.trim().isEmpty()) {
            throw new DatoInvalidoException("Debe proporcionar un motivo para rechazar la orden");
        }
        
        orden.setEstatus(EstatusOrden.RECHAZADA);
        orden.setMotivoRechazo(motivo);

        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.RECHAZO, EstatusOrden.ENVIADA, motivo);

        return ordenRepository.save(orden);
    }
    
    /**
     * Corrige una orden rechazada: RECHAZADA → BORRADOR
     * Permite editarla de nuevo
     */
    public Orden corregirOrden(Long id, Orden ordenActualizada) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new OrdenNoEncontradaException());
        
        if (!orden.getEstatus().equals(EstatusOrden.RECHAZADA)) {
            throw new OperacionNoPermitidaException("Solo se pueden corregir órdenes en estado RECHAZADA");
        }
        
        orden.setTipo(ordenActualizada.getTipo());
        orden.setProveedor(ordenActualizada.getProveedor());
        orden.setFechaSolicitud(ordenActualizada.getFechaSolicitud());
        orden.setFechaRequerida(ordenActualizada.getFechaRequerida());
        orden.setObservaciones(ordenActualizada.getObservaciones());
        
        // Limpiar y actualizar partidas (evita orphanRemoval issues)
        orden.getPartidasMaterial().clear();
        if (ordenActualizada.getPartidasMaterial() != null) {
            for (var partida : ordenActualizada.getPartidasMaterial()) {
                partida.setId(null);  // fuerza INSERT, evita "detached entity passed to persist"
                partida.setOrden(orden);
                orden.getPartidasMaterial().add(partida);
            }
        }
        
        orden.getPartidasHoras().clear();
        if (ordenActualizada.getPartidasHoras() != null) {
            for (var partida : ordenActualizada.getPartidasHoras()) {
                partida.setId(null);  // fuerza INSERT, evita "detached entity passed to persist"
                partida.setOrden(orden);
                orden.getPartidasHoras().add(partida);
            }
        }
        
        orden.setEstatus(EstatusOrden.BORRADOR);
        orden.setMotivoRechazo(null);
        calcularTotales(orden);

        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.CORRECCION, EstatusOrden.RECHAZADA, null);
        
        return ordenRepository.save(orden);
    }
    
    /**
     * Elimina una orden (solo en estado BORRADOR)
     */
    public void deleteOrden(Long id) {
        Orden orden = ordenRepository.findById(id)
                .orElseThrow(() -> new OrdenNoEncontradaException());
        
        if (!orden.getEstatus().equals(EstatusOrden.BORRADOR)) {
            throw new OperacionNoPermitidaException("Solo se pueden eliminar órdenes en estado BORRADOR");
        }
        
        bitacoraService.insertarRegistro(usuarioAutenticado(), orden, TipoOperacion.ELIMINACION, EstatusOrden.BORRADOR, null);
        ordenRepository.delete(orden);
    }
}

package com.modoc.domain.repository;

import com.modoc.domain.entity.EstatusOrden;
import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.TipoOrden;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Filtros de búsqueda de órdenes, resueltos en la consulta SQL.
 */
public final class OrdenSpecifications {

    private static final char ESCAPE = '\\';

    private OrdenSpecifications() {
    }

    /**
     * proveedor: coincidencia parcial sin distinguir mayúsculas (se recorta; en blanco = sin filtro;
     * % y _ se buscan como texto literal). estatus y tipo: exactos (null = sin filtro).
     */
    public static Specification<Orden> conFiltros(String proveedor, EstatusOrden estatus, TipoOrden tipo) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            if (proveedor != null && !proveedor.isBlank()) {
                String patron = "%" + escaparLike(proveedor.trim().toLowerCase(Locale.ROOT)) + "%";
                predicados.add(cb.like(cb.lower(root.get("proveedor")), patron, ESCAPE));
            }
            if (estatus != null) {
                predicados.add(cb.equal(root.get("estatus"), estatus));
            }
            if (tipo != null) {
                predicados.add(cb.equal(root.get("tipo"), tipo));
            }
            return cb.and(predicados.toArray(Predicate[]::new));
        };
    }

    private static String escaparLike(String texto) {
        return texto.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}

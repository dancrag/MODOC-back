package com.modoc.domain.repository;

import com.modoc.domain.entity.Bitacora;
import com.modoc.domain.entity.TipoOperacion;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Repository
public interface BitacoraRepository extends JpaRepository<Bitacora, Long>, JpaSpecificationExecutor<Bitacora> {

    /**
     * Filtros opcionales resueltos en SQL. folio y email: coincidencia parcial sin distinguir mayúsculas
     * (se recortan; en blanco = sin filtro; % y _ literales). operacion: exacta. fechaDesde (inclusive) y
     * fechaHasta (exclusive) sobre fechaActividad. null = sin filtro.
     */
    static Specification<Bitacora> conFiltros(String folio, String email, TipoOperacion operacion,
                                              Instant fechaDesde, Instant fechaHasta) {
        return (root, query, cb) -> {
            List<Predicate> predicados = new ArrayList<>();
            if (folio != null && !folio.isBlank()) {
                predicados.add(cb.like(cb.lower(root.get("folio")), patronLike(folio), '\\'));
            }
            if (email != null && !email.isBlank()) {
                predicados.add(cb.like(cb.lower(root.get("email")), patronLike(email), '\\'));
            }
            if (operacion != null) {
                predicados.add(cb.equal(root.get("operacion"), operacion));
            }
            if (fechaDesde != null) {
                predicados.add(cb.greaterThanOrEqualTo(root.get("fechaActividad"), fechaDesde));
            }
            if (fechaHasta != null) {
                predicados.add(cb.lessThan(root.get("fechaActividad"), fechaHasta));
            }
            return cb.and(predicados.toArray(Predicate[]::new));
        };
    }

    private static String patronLike(String texto) {
        String escapado = texto.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escapado + "%";
    }
}

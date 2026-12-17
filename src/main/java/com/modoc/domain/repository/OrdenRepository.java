package com.modoc.domain.repository;

import com.modoc.domain.entity.Orden;
import com.modoc.domain.entity.EstatusOrden;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface OrdenRepository extends JpaRepository<Orden, Long>, JpaSpecificationExecutor<Orden> {
    Optional<Orden> findByFolio(String folio);
    List<Orden> findByEstatus(EstatusOrden estatus);

    /** Highest folio with the given prefix (folios are zero-padded, so text order = numeric order). */
    Optional<Orden> findTopByFolioStartingWithOrderByFolioDesc(String prefijo);
}

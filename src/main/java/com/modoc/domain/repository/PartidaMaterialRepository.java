package com.modoc.domain.repository;

import com.modoc.domain.entity.PartidaMaterial;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PartidaMaterialRepository extends JpaRepository<PartidaMaterial, Long> {
}

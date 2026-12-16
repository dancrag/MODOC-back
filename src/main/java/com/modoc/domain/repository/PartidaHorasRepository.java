package com.modoc.domain.repository;

import com.modoc.domain.entity.PartidaHoras;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PartidaHorasRepository extends JpaRepository<PartidaHoras, Long> {
}

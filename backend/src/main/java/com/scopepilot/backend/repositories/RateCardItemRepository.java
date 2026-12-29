package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.RateCardItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface RateCardItemRepository extends JpaRepository<RateCardItem, Long> {

    List<RateCardItem> findByProjectIdOrderByIdAsc(Long projectId);

    Optional<RateCardItem> findByIdAndProjectId(Long id, Long projectId);

    @Modifying
    @Query("delete from RateCardItem r where r.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}

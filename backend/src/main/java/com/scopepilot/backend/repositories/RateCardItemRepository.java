package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.RateCardItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RateCardItemRepository extends JpaRepository<RateCardItem, Long> {

    List<RateCardItem> findByProjectIdOrderByIdAsc(Long projectId);
}

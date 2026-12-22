package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Message;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    boolean existsByProjectIdAndDedupHash(Long projectId, String dedupHash);

    List<Message> findByProjectIdOrderBySentAtAsc(Long projectId);
}

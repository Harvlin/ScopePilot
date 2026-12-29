package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Message;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface MessageRepository extends JpaRepository<Message, Long> {

    boolean existsByProjectIdAndDedupHash(Long projectId, String dedupHash);

    List<Message> findByProjectIdOrderBySentAtAsc(Long projectId);

    @Modifying
    @Query("delete from Message m where m.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}

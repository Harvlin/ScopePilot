package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.ApprovalToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApprovalTokenRepository extends JpaRepository<ApprovalToken, Long> {

    Optional<ApprovalToken> findByActionIdAndTokenHash(Long actionId, String tokenHash);

    List<ApprovalToken> findByActionIdAndUsedFalse(Long actionId);

    @Modifying
    @Query("delete from ApprovalToken t where t.action.id in (select a.id from Action a where a.finding.project.id = :projectId)")
    void deleteByProjectId(@Param("projectId") Long projectId);
}

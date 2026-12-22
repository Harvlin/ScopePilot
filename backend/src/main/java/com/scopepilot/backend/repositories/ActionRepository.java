package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Action;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ActionRepository extends JpaRepository<Action, Long> {

    List<Action> findByFindingProjectIdOrderByIdAsc(Long projectId);

    List<Action> findByFindingIdOrderByIdAsc(Long findingId);

    Optional<Action> findByIdAndFindingProjectId(Long id, Long projectId);

    @Query("select a from Action a join fetch a.finding f join fetch f.project where a.id = :id")
    Optional<Action> findWithProjectById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Action a join fetch a.finding f join fetch f.project where a.id = :id")
    Optional<Action> findWithLockById(@Param("id") Long id);
}

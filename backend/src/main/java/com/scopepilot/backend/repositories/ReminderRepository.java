package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    List<Reminder> findByProjectIdAndStatusOrderByScheduledAtAsc(Long projectId, ReminderStatus status);

    List<Reminder> findByProjectIdOrderByScheduledAtAsc(Long projectId);

    @Modifying
    @Query("delete from Reminder r where r.project.id = :projectId")
    void deleteByProjectId(@Param("projectId") Long projectId);
}

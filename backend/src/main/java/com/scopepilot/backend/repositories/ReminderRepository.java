package com.scopepilot.backend.repositories;

import com.scopepilot.backend.domain.entities.Reminder;
import com.scopepilot.backend.domain.enums.ReminderStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ReminderRepository extends JpaRepository<Reminder, Long> {

    List<Reminder> findByProjectIdAndStatusOrderByScheduledAtAsc(Long projectId, ReminderStatus status);

    List<Reminder> findByProjectIdOrderByScheduledAtAsc(Long projectId);
}

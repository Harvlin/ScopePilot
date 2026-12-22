package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.ReminderResponse;
import com.scopepilot.backend.domain.entities.Reminder;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface ReminderMapper {

    @Mapping(source = "project.id", target = "projectId")
    ReminderResponse toResponse(Reminder reminder);

    List<ReminderResponse> toResponses(List<Reminder> reminders);
}

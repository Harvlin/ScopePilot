package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.ActionResponse;
import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.entities.Action;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface ActionMapper {

    @Mapping(source = "finding.id", target = "findingId")
    @Mapping(target = "disclaimer", constant = AuditDisclaimer.ESTIMATE_ONLY)
    ActionResponse toResponse(Action action);

    List<ActionResponse> toResponses(List<Action> actions);
}

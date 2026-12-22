package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.AuditDisclaimer;
import com.scopepilot.backend.domain.dto.FindingResponse;
import com.scopepilot.backend.domain.entities.Finding;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface FindingMapper {

    @Mapping(source = "project.id", target = "projectId")
    @Mapping(target = "disclaimer", constant = AuditDisclaimer.ESTIMATE_ONLY)
    FindingResponse toResponse(Finding finding);

    List<FindingResponse> toResponses(List<Finding> findings);
}

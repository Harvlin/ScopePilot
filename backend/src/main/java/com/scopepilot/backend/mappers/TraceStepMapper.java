package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.TraceStepResponse;
import com.scopepilot.backend.domain.entities.TraceStep;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper
public interface TraceStepMapper {

    TraceStepResponse toResponse(TraceStep traceStep);

    List<TraceStepResponse> toResponses(List<TraceStep> traceSteps);
}

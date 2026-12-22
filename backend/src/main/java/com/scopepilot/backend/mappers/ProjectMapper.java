package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.ProjectResponse;
import com.scopepilot.backend.domain.entities.Project;
import org.mapstruct.Mapper;

import java.util.List;

@Mapper
public interface ProjectMapper {

    ProjectResponse toResponse(Project project);

    List<ProjectResponse> toResponses(List<Project> projects);
}

package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.AgreementItemResponse;
import com.scopepilot.backend.domain.entities.AgreementItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface AgreementItemMapper {

    @Mapping(source = "project.id", target = "projectId")
    AgreementItemResponse toResponse(AgreementItem agreementItem);

    List<AgreementItemResponse> toResponses(List<AgreementItem> agreementItems);
}

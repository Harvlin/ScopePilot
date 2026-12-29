package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.EffortCatalogItemResponse;
import com.scopepilot.backend.domain.dto.RateCardItemResponse;
import com.scopepilot.backend.domain.entities.RateCardItem;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface RateCardItemMapper {

    @Mapping(source = "project.id", target = "projectId")
    RateCardItemResponse toResponse(RateCardItem rateCardItem);

    List<RateCardItemResponse> toResponses(List<RateCardItem> rateCardItems);

    @Mapping(source = "project.id", target = "projectId")
    @Mapping(source = "description", target = "workType")
    EffortCatalogItemResponse toEffortCatalogResponse(RateCardItem rateCardItem);

    List<EffortCatalogItemResponse> toEffortCatalogResponses(List<RateCardItem> rateCardItems);
}

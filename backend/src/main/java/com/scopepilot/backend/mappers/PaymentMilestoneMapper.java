package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.PaymentMilestoneResponse;
import com.scopepilot.backend.domain.entities.PaymentMilestone;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface PaymentMilestoneMapper {

    @Mapping(source = "project.id", target = "projectId")
    PaymentMilestoneResponse toResponse(PaymentMilestone paymentMilestone);

    List<PaymentMilestoneResponse> toResponses(List<PaymentMilestone> paymentMilestones);
}

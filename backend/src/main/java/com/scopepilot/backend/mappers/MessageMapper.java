package com.scopepilot.backend.mappers;

import com.scopepilot.backend.domain.dto.MessageResponse;
import com.scopepilot.backend.domain.entities.Message;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

import java.util.List;

@Mapper
public interface MessageMapper {

    @Mapping(source = "project.id", target = "projectId")
    MessageResponse toResponse(Message message);

    List<MessageResponse> toResponses(List<Message> messages);
}

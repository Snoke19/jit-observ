package com.observe.controller.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.Instant;
import java.util.UUID;

@Data
@Builder
@AllArgsConstructor
public class WorkspaceDto {

    private UUID id;
    private String name;
    private String description;
    private Instant createdAt;
    private int sessionsCount;
}

package com.fenglin.workflow.web.dto;

import java.time.Instant;

public record DefinitionDetailView(
        long definitionId,
        String processKey,
        String name,
        String category,
        int defVersion,
        String status,
        String formKey,
        String bpmnXml,
        Instant updatedAt) {
}

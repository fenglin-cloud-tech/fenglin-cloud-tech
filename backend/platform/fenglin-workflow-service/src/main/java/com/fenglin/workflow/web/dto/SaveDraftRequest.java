package com.fenglin.workflow.web.dto;

public record SaveDraftRequest(
        String processKey,
        String name,
        String category,
        String bpmnXml,
        String formKey) {
}

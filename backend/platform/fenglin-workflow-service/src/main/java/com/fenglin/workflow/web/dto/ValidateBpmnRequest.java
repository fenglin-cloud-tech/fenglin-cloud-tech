package com.fenglin.workflow.web.dto;

public record ValidateBpmnRequest(
        String processKey,
        String bpmnXml) {
}

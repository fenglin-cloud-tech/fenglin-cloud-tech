package com.fenglin.workflow.web.dto;

import java.util.List;

public record WorkflowValidationResult(
        boolean valid,
        List<String> errors,
        List<String> warnings,
        int nodeCount,
        int sequenceFlowCount) {
}

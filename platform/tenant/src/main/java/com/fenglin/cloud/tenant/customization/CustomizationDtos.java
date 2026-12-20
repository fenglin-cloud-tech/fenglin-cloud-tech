package com.fenglin.cloud.tenant.customization;

import java.util.List;
import java.util.Map;

/**
 * 租户自定义 API 契约对象（对齐 contracts/suite-factory.openapi.yaml · Customization）。
 */
public final class CustomizationDtos {

    private CustomizationDtos() {
    }

    public record CustomizationDraft(String objectType, String suiteCode, String targetUnitCode,
                                     Map<String, Object> payload, String description) {
    }

    public record ValidationView(boolean passed, List<String> errors) {
    }

    public record CustomizationView(String customizationId, String tenantId, String objectType,
                                    String suiteCode, String status, int version,
                                    String effectiveAt, Map<String, Object> payload,
                                    ValidationView validation, String createdBy,
                                    String createdAt) {
    }

    public record CustomizationList(List<CustomizationView> items) {
    }

    public record RollbackRequest(Integer targetVersion, String reason) {
    }

    public record AppliedOverride(String customizationId, String objectType, int version) {
    }

    public record EffectiveConfig(String tenantId, String suiteCode, String version,
                                  String configHash, Map<String, Object> config,
                                  List<AppliedOverride> appliedOverrides) {
    }
}

package com.fenglin.cloud.tenant.customization;

import java.util.List;
import java.util.Map;

/**
 * 租户自定义 API 契约对象（对齐 contracts/suite-factory.openapi.yaml · Customization）。
 */
public final class CustomizationDtos {

    private CustomizationDtos() {
    }

    /**
     * 租户定制记录，作为租户平台域内部传递的数据载体。
     */
    public record CustomizationDraft(String objectType, String suiteCode, String targetUnitCode,
                                     Map<String, Object> payload, String description) {
    }

    /**
     * 租户平台视图对象，仅承载对外展示字段。
     */
    public record ValidationView(boolean passed, List<String> errors) {
    }

    /**
     * 租户定制视图对象，仅承载对外展示字段。
     */
    public record CustomizationView(String customizationId, String tenantId, String objectType,
                                    String suiteCode, String status, int version,
                                    String effectiveAt, Map<String, Object> payload,
                                    ValidationView validation, String createdBy,
                                    String createdAt) {
    }

    /**
     * 租户定制记录，作为租户平台域内部传递的数据载体。
     */
    public record CustomizationList(List<CustomizationView> items) {
    }

    /**
     * 租户平台请求体，字段与契约 schema 一一对应。
     */
    public record RollbackRequest(Integer targetVersion, String reason) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record AppliedOverride(String customizationId, String objectType, int version) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record EffectiveConfig(String tenantId, String suiteCode, String version,
                                  String configHash, Map<String, Object> config,
                                  List<AppliedOverride> appliedOverrides) {
    }
}

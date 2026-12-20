package com.fenglin.cloud.tenant;

import java.util.List;
import java.util.Map;

/**
 * 租户开通 / 套件 / 权益接口 DTO。
 */
public final class TenantDtos {

    private TenantDtos() {
    }

    public record AdminInput(String username, String displayName, String mobile, String email) {
    }

    public record CreateTenantRequest(String tenantCode, String tenantName, String industryCode,
                                      String planCode, Integer planVersion, List<String> suiteCodes,
                                      Integer isolationLevel, Integer seatQuota, Integer trialDays,
                                      AdminInput admin, Boolean sampleData) {
    }

    public record ProvisioningResponse(String tenantId, String provisioningId, String status,
                                       int estimatedSteps) {
    }

    public record ProvisioningView(String tenantId, String provisioningId, String status,
                                   String currentStep, List<StepView> steps, String lastError,
                                   String startedAt, String finishedAt) {
    }

    public record StepView(String stepCode, String status, int attempts, String error,
                           String startedAt, String finishedAt) {
    }

    public record EntitlementView(String tenantId, int version, String tenantStatus, String planCode,
                                  String subscriptionStatus, String subscriptionEndAt, int seatQuota,
                                  int seatUsed, List<String> units, Map<String, Boolean> features,
                                  Map<String, List<String>> routes, String effectiveAt,
                                  String expireAt) {
    }

    public record SuiteSummary(String suiteCode, String suiteName, String industryCode, String status,
                               String latestVersion, String description, String vendor) {
    }

    public record SuiteUnitView(String unitCode, List<String> appIds, boolean required,
                                boolean defaultEnabled, String configJson) {
    }

    public record FeatureFlagView(String flagKey, String defaultValue, String valueType, String unitCode) {
    }

    public record SuiteDetail(String suiteCode, String suiteName, String industryCode, String status,
                              String latestVersion, String description, String vendor,
                              String version, String checksum, String publishedAt,
                              List<SuiteUnitView> units, List<FeatureFlagView> featureFlags) {
    }

    public record SuiteInstallRequest(String suiteCode, String version, String mode, Boolean sampleData,
                                      Boolean confirmSampleData, String billingMode,
                                      Map<String, Object> options) {
    }

    public record InstallResponse(String installId, String tenantId, String suiteCode,
                                  String suiteVersion, String status, String currentStep,
                                  List<StepView> steps, List<String> units, String lastError) {
    }

    public record UpgradeRequest(String version) {
    }

    public record FeatureFlagRequest(Boolean enabled, String reason) {
    }
}

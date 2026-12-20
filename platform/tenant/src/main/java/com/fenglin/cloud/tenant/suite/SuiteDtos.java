package com.fenglin.cloud.tenant.suite;

import java.util.List;
import java.util.Map;

/**
 * 行业套件 API 契约对象（设计 04 §2.1.2–§2.1.4）。
 */
public final class SuiteDtos {

    private SuiteDtos() {
    }

    // ---------------------------------------------------------------- 目录

    public record Page<T>(List<T> items, long total, int page, int size, int pages) {
    }

    public record SuiteSummary(String suiteCode, String suiteName, String industryCode,
                               String latestVersion, String status, String description,
                               String minPlatformVersion, int unitCount, int requiredCount,
                               int optionalCount, List<String> versions) {
    }

    public record SuiteDetail(String suiteCode, String suiteName, String industryCode,
                              String latestVersion, String status, String description,
                              String vendor, String minPlatformVersion, String checksum,
                              String sourcePath, VersionView version,
                              List<UnitView> units, List<MenuView> menus, List<RoleView> roles,
                              List<KpiView> kpis, List<MasterDataView> masterData,
                              List<SampleDocumentView> sampleDocuments,
                              List<FeatureFlagView> featureFlags) {
    }

    public record VersionView(String version, String status, String checksum,
                              String publishedAt) {
    }

    public record UnitView(String unitCode, String unitName, List<String> appIds,
                           boolean required, boolean defaultEnabled, String domain,
                           String officialCode, String entryPath, Map<String, Object> config,
                           int sortOrder) {
    }

    public record MenuView(String menuId, String parentId, String name, String appId,
                           String entryPath, String permissionCode, String featureFlag,
                           int sortOrder) {
    }

    public record RoleView(String roleCode, String roleName, String roleType,
                           List<String> permissions, Map<String, Object> dataScope,
                           String description) {
    }

    public record KpiView(String kpiCode, String name, String formula, String datasetCode,
                          List<String> dimensions, Map<String, Object> target,
                          String permissionCode) {
    }

    public record MasterDataView(String dataSet, String naturalKey, String ownerDomain,
                                 Map<String, Object> row, int applyOrder) {
    }

    public record SampleDocumentView(String docType, String sampleCode, String unitCode,
                                     String scenario, Map<String, Object> document) {
    }

    public record FeatureFlagView(String flagKey, String defaultValue, String valueType,
                                  String unitCode, String description) {
    }

    public record ReloadResult(int loadedVersions, int suites, String catalogDir) {
    }

    // ---------------------------------------------------------------- 安装

    public record InstallRequest(String suiteCode, String version, String mode,
                                 Boolean sampleData, Boolean confirmSampleData,
                                 String billingMode, Map<String, Object> options) {
    }

    public record UpgradeRequest(String version, String billingMode,
                                 Map<String, Object> options) {
    }

    public record StepView(String stepCode, String status, int attempts, String error,
                           String startedAt, String finishedAt, Map<String, Object> payload) {
    }

    public record InstallResult(List<String> units, List<String> appIds, List<String> roles,
                                List<String> featureFlags, int masterDataRows,
                                int sampleDocuments) {
    }

    public record InstallView(String installId, String tenantId, String suiteCode,
                              String suiteVersion, String status, String mode, boolean sampleData,
                              String currentStep, List<StepView> steps, InstallResult result,
                              String lastError, String startedAt, String finishedAt,
                              int revision) {
    }

    // ---------------------------------------------------------------- 权益

    public record EntitlementView(String tenantId, int version, String tenantStatus,
                                  String planCode, String subscriptionStatus, int seatQuota,
                                  int seatUsed, List<String> units,
                                  Map<String, Boolean> features,
                                  Map<String, List<String>> routes, String expireAt,
                                  String dataMode) {
    }

    public record FeatureFlagUpdate(boolean enabled, String reason) {
    }

    public record FeatureFlagUpdateResult(String tenantId, String flagKey, boolean enabled,
                                          int version) {
    }

    // ---------------------------------------------------------------- 租户开通

    public record CreateTenantRequest(String tenantCode, String tenantName, String industryCode,
                                      String planCode, Integer planVersion, List<String> suiteCodes,
                                      Integer isolationLevel, Integer seatQuota, Integer trialDays,
                                      Admin admin, Boolean sampleData, Boolean confirmSampleData,
                                      Options options) {
        public record Admin(String username, String displayName, String mobile, String email) {
        }

        public record Options(String timezone, String currency, String locale) {
        }
    }

    public record ProvisioningView(String provisioningId, String tenantId, String tenantCode,
                                   String status, String currentStep,
                                   List<ProvisioningStepView> steps, String lastError,
                                   String startedAt, String finishedAt, int revision) {
    }

    public record ProvisioningStepView(String stepCode, String status, int attempts,
                                       String error, String startedAt, String finishedAt) {
    }

    public record ProvisioningAccepted(String tenantId, String provisioningId, String status,
                                       int estimatedSteps) {
    }

    /** 初始租户管理员账号与一次性激活链接（仅管理端可读）。 */
    public record AdminAccountView(String tenantId, String userId, String username,
                                   String employeeId, String status, String activationLink,
                                   String activationExpiresAt, String updatedAt) {
    }

    /**
     * 内部权益快照：在用户端视图基础上附带套餐配额（来自计费），
     * 供网关按套餐 QPS 限流；计费不可用时 quotas 为空，网关回退默认限流。
     */
    public record InternalEntitlementView(String tenantId, int version, String tenantStatus,
                                          String planCode, String subscriptionStatus,
                                          int seatQuota, int seatUsed, List<String> units,
                                          Map<String, Boolean> features,
                                          Map<String, List<String>> routes,
                                          String expireAt, String dataMode,
                                          Map<String, String> quotas) {
    }
}

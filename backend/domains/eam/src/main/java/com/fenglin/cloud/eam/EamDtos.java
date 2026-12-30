package com.fenglin.cloud.eam;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 丰麟云资产·固定资产接口出参/入参：与 ecosystem/contracts/openapi/eam.yaml 的 schema 一一对应。
 */
public final class EamDtos {

    private EamDtos() {
    }

    /** 枚举型下拉项。 */
    public record Option(String code, String name) {
    }

    /** 基础资料引用项（分类、地点、来源、使用部门）。 */
    public record NamedRef(String id, String code, String name) {
    }

    // ---------------------------------------------------------------- 分类与地点

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Category(String id, String code, String name, String parentId,
                           String depreciationMethod, String depreciationMethodLabel,
                           int usefulLifeMonths, BigDecimal residualRate, String expenseAccountCode,
                           String accumulatedAccountCode, String status, int sortOrder,
                           int assetCount) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CategoryRequest(@NotBlank String code, @NotBlank String name, String parentId,
                                  String depreciationMethod, Integer usefulLifeMonths,
                                  BigDecimal residualRate, String expenseAccountCode,
                                  String accumulatedAccountCode, String status, Integer sortOrder) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Location(String id, String code, String name, String address, String manager,
                           String status, int assetCount) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record LocationRequest(@NotBlank String code, @NotBlank String name, String address, String manager,
                                  String status) {
    }

    /**
     * 来源记录，作为资产设备域内部传递的数据载体。
     */
    public record AssetSource(String id, String code, String name, String sourceType,
                              String status) {
    }

    // ---------------------------------------------------------------- 资产卡片

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Accessory(String id, String name, String spec, int quantity, String unit,
                            BigDecimal amount, String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record AccessoryRequest(@NotBlank String name, String spec, Integer quantity, String unit,
                                   BigDecimal amount, String remark) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Asset(String id, String assetNo, String name, String categoryId,
                        String categoryCode, String categoryName, String spec, String purchaseDate,
                        BigDecimal originalCost, BigDecimal residualRate, int usefulLifeMonths,
                        String depreciationMethod, String depreciationMethodLabel,
                        String departmentId, String departmentName, String custodianId,
                        String custodianName, String locationId, String locationName,
                        String sourceId, String sourceName, String status, String statusLabel,
                        BigDecimal accumulatedDepreciation, BigDecimal netValue,
                        int depreciatedMonths, String lastDepreciationPeriod, String disposedAt,
                        String disposeType, String remark, List<Accessory> accessories,
                        String createdAt, String updatedAt) {
    }

    /**
     * 分页记录，作为资产设备域内部传递的数据载体。
     */
    public record AssetPage(List<Asset> items, int total, int page, int size,
                            Map<String, Integer> statusCounts) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CreateAssetRequest(String assetNo, @NotBlank String name, String categoryId, String spec,
                                     String purchaseDate, BigDecimal originalCost,
                                     BigDecimal residualRate, Integer usefulLifeMonths,
                                     String depreciationMethod, String departmentId,
                                     String departmentName, String custodianId, String custodianName,
                                     String locationId, String sourceId, String remark,
                                     List<AccessoryRequest> accessories) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record UpdateAssetRequest(String name, String categoryId, String spec, String purchaseDate,
                                     BigDecimal originalCost, BigDecimal residualRate,
                                     Integer usefulLifeMonths, String depreciationMethod,
                                     String departmentId, String departmentName, String custodianId,
                                     String custodianName, String locationId, String sourceId,
                                     String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record IssueRequest(String departmentId, String departmentName, String custodianId,
                               String custodianName, String locationId, String date, String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record ReturnRequest(String locationId, String date, String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record TransferRequest(@NotBlank String departmentId, String departmentName, String custodianId,
                                  String custodianName, String locationId, String date,
                                  String reason) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record BorrowRequest(@NotBlank String borrower, String borrowerDepartment, String date,
                                String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record GiveBackRequest(String date, String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record RepairRequest(String action, String vendor, BigDecimal cost, String date,
                                String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record DisposeRequest(String disposeType, String disposeDate, BigDecimal income,
                                 String reason) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record TimelineEvent(String id, String eventType, String eventTypeLabel, String eventDate,
                                String fromStatus, String toStatus, String departmentName,
                                String custodianName, String locationName, String counterpart,
                                BigDecimal amount, String operator, String remark,
                                String createdAt) {
    }

    /**
     * 明细记录，作为资产设备域内部传递的数据载体。
     */
    public record AssetDetail(Asset asset, List<TimelineEvent> timeline) {
    }

    // ---------------------------------------------------------------- 折旧

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record DepreciationLine(String assetId, String assetNo, String assetName,
                                   String categoryCode, String method, String methodLabel,
                                   BigDecimal originalCost, BigDecimal netBefore, BigDecimal amount,
                                   BigDecimal accumulatedAfter, BigDecimal netAfter) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record DepreciationPreview(String period, int assetCount, BigDecimal totalAmount,
                                      List<DepreciationLine> items, boolean alreadyRun) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record DepreciationRun(String id, String period, String status, int assetCount,
                                  BigDecimal totalAmount, String eventId, String operator,
                                  String runAt, String remark, List<DepreciationLine> items) {
    }

    /**
     * 分页记录，作为资产设备域内部传递的数据载体。
     */
    public record DepreciationRunPage(List<DepreciationRun> items, int total, int page, int size) {
    }

    /**
     * 明细分页记录，作为资产设备域内部传递的数据载体。
     */
    public record DepreciationDetailPage(List<DepreciationLine> items, int total, int page,
                                         int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record DepreciationRunRequest(String period, String remark) {
    }

    // ---------------------------------------------------------------- 盘点

    /**
     * 库存记录，作为资产设备域内部传递的数据载体。
     */
    public record InventoryPlan(String id, String planNo, String name, String startDate,
                                String endDate, String scopeDepartmentId,
                                String scopeDepartmentName, String owner, String status,
                                int taskCount, int checkedCount, int gainCount, int lossCount,
                                String closedAt, String remark, String createdAt,
                                String updatedAt) {
    }

    /**
     * 库存任务记录，作为资产设备域内部传递的数据载体。
     */
    public record InventoryTask(String id, String planId, String assetId, String assetNo,
                                String assetName, String departmentName, String expectedLocationId,
                                String expectedLocationName, String actualLocationId,
                                String actualLocationName, String result, String differenceType,
                                String surplusName, String surplusSpec, String surplusCategoryId,
                                BigDecimal surplusOriginalCost, boolean handled, String handler,
                                String handledAt, String remark, String checkedAt) {
    }

    /**
     * 库存明细记录，作为资产设备域内部传递的数据载体。
     */
    public record InventoryPlanDetail(InventoryPlan plan, List<InventoryTask> tasks) {
    }

    /**
     * 库存分页记录，作为资产设备域内部传递的数据载体。
     */
    public record InventoryPlanPage(List<InventoryPlan> items, int total, int page, int size) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record CreatePlanRequest(@NotBlank String name, String startDate, String endDate,
                                    String scopeDepartmentId, String scopeDepartmentName,
                                    String owner, List<String> assetIds, String remark) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record CheckTaskRequest(String actualLocationId, String result, @NotBlank String surplusName,
                                   String surplusSpec, String surplusCategoryId,
                                   BigDecimal surplusOriginalCost, String remark) {
    }

    /**
     * 项目记录，作为资产设备域内部传递的数据载体。
     */
    public record DifferenceItem(String taskId, String action, String remark) {
    }

    /**
     * 资产设备请求体，字段与契约 schema 一一对应。
     */
    public record DifferenceRequest(List<DifferenceItem> items) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record DifferenceResult(String planId, int handledCount, int gainCount, int lossCount,
                                   List<String> assetIds) {
    }

    // ---------------------------------------------------------------- 总览

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewTotals(int count, BigDecimal originalValue, BigDecimal netValue,
                                 BigDecimal accumulatedDepreciation, BigDecimal monthlyDepreciation,
                                 int idleCount, int repairingCount, int borrowedCount, int lostCount,
                                 int disposedCount) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewCategory(String categoryId, String name, int count,
                                   BigDecimal originalValue, BigDecimal netValue,
                                   BigDecimal ratio) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewDepartment(String departmentId, String name, int count,
                                     BigDecimal originalValue, BigDecimal netValue) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewStatus(String status, String name, int count, BigDecimal ratio) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewMovement(String id, String assetId, String assetNo, String assetName,
                                   String at, String type, String title, String operator,
                                   String detail) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewDepreciation(boolean posted) {
    }

    /**
     * 库存记录，作为资产设备域内部传递的数据载体。
     */
    public record OverviewInventory(int activePlanCount, int pendingTaskCount) {
    }

    /**
     * 资产设备记录，作为资产设备域内部传递的数据载体。
     */
    public record Overview(String period, OverviewTotals totals, List<OverviewCategory> byCategory,
                           List<OverviewDepartment> byDepartment, List<OverviewStatus> byStatus,
                           List<OverviewMovement> recentMovements,
                           OverviewDepreciation depreciation, OverviewInventory inventory) {
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 元数据记录，作为资产设备域内部传递的数据载体。
     */
    public record MetaOptions(List<NamedRef> categories, List<NamedRef> locations,
                              List<NamedRef> sources, List<NamedRef> departments,
                              List<Option> depreciationMethods, List<Option> assetStatuses,
                              List<Option> disposeTypes, List<Option> eventTypes,
                              List<Option> inventoryResults) {
    }
}

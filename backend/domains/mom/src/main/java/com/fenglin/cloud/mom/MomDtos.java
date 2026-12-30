package com.fenglin.cloud.mom;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 制造域接口数据传输对象：字段与 ecosystem/contracts/openapi/mom.yaml 一一对应。
 * 数量与工时统一使用 BigDecimal，JSON 序列化为数字。
 */
public final class MomDtos {

    private MomDtos() {
    }

    /** 通用动作请求：审批意见 / 变更原因 / 取消原因。 */
    public record MomActionRequest(String comment, String reason) {
    }

    // ---------------------------------------------------------------- 主数据

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Material(String id, String code, String name, String spec, String unit,
                           String category, String categoryLabel, String materialType,
                           String materialTypeLabel, String sourceType, String scmMaterialId,
                           String planningStrategy, int leadDays, BigDecimal safetyStock,
                           String status, String statusLabel, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record MaterialRequest(@NotBlank String code, @NotBlank String name, String spec, @NotBlank String unit,
                                  String category, @NotBlank String materialType, String sourceType,
                                  String scmMaterialId, String planningStrategy, Integer leadDays,
                                  BigDecimal safetyStock, String status) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Plant(String id, String code, String name, String address, String manager,
                        String status, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record PlantRequest(@NotBlank String code, @NotBlank String name, String address, String manager,
                               String status) {
    }

    /**
     * 车间记录，作为生产制造域内部传递的数据载体。
     */
    public record Workshop(String id, String plantId, String plantCode, String code, String name,
                           String manager, String status, String createdAt) {
    }

    /**
     * 车间请求体，字段与契约 schema 一一对应。
     */
    public record WorkshopRequest(@NotBlank String plantId, @NotBlank String code, @NotBlank String name,
                                  String manager, String status) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record WorkCenter(String id, String plantId, String workshopId, String workshopCode,
                             String code, String name, BigDecimal capacityMinutesPerDay,
                             BigDecimal efficiency, String status, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record WorkCenterRequest(@NotBlank String workshopId, @NotBlank String code, @NotBlank String name,
                                    BigDecimal capacityMinutesPerDay, BigDecimal efficiency,
                                    String status) {
    }

    /**
     * 日历记录，作为生产制造域内部传递的数据载体。
     */
    public record CalendarDay(String id, String workCenterId, String calendarDate,
                              BigDecimal availableMinutes, String status, String remark) {
    }

    /**
     * 日历请求体，字段与契约 schema 一一对应。
     */
    public record CalendarDayRequest(String calendarDate, BigDecimal availableMinutes, String status,
                                     String remark) {
    }

    /**
     * 库存记录，作为生产制造域内部传递的数据载体。
     */
    public record Inventory(String id, String materialId, String materialCode, String plantId,
                            String warehouseId, BigDecimal onHandQty, BigDecimal inTransitQty,
                            BigDecimal safetyStock, String updatedAt) {
    }

    /**
     * 库存同步记录，作为生产制造域内部传递的数据载体。
     */
    public record InventorySyncResult(int synced, String source, String message) {
    }

    // ---------------------------------------------------------------- BOM

    /**
     * 物料清单记录，作为生产制造域内部传递的数据载体。
     */
    public record BomLine(String id, int lineNo, String componentMaterialId, String componentCode,
                          String componentName, String unit, BigDecimal quantity,
                          BigDecimal lossRate, String substituteGroup, int substituteRank,
                          boolean substitute, String remark) {
    }

    /**
     * 物料清单记录，作为生产制造域内部传递的数据载体。
     */
    public record BomLineInput(String componentMaterialId, String componentCode,
                               String componentName, String unit, BigDecimal quantity,
                               BigDecimal lossRate, String substituteGroup, Integer substituteRank,
                               String remark) {
    }

    /**
     * 物料清单记录，作为生产制造域内部传递的数据载体。
     */
    public record Bom(String id, String bomNo, String materialId, String materialCode,
                      String materialName, int version, String status, String statusLabel,
                      BigDecimal baseQty, String plantId, String effectiveFrom, String effectiveTo,
                      String description, String createdBy, String releasedBy, String releasedAt,
                      String createdAt, int lineCount, List<BomLine> lines) {
    }

    /**
     * 物料清单请求体，字段与契约 schema 一一对应。
     */
    public record BomRequest(@NotBlank String materialId, String materialCode, String materialName,
                             Integer version, BigDecimal baseQty, String plantId,
                             String effectiveFrom, String effectiveTo, String description,
                             List<BomLineInput> lines) {
    }

    /**
     * 物料清单记录，作为生产制造域内部传递的数据载体。
     */
    public record BomTreeNode(String materialId, String materialCode, String materialName,
                              String unit, int level, String bomId, int bomVersion,
                              BigDecimal quantityPerParent, BigDecimal lossRate,
                              BigDecimal extendedQuantity, boolean substitute,
                              List<BomTreeNode> children) {
    }

    /**
     * 物料清单记录，作为生产制造域内部传递的数据载体。
     */
    public record BomTree(String bomId, String materialId, String materialCode, String materialName,
                          int version, List<BomTreeNode> children) {
    }

    // ---------------------------------------------------------------- 工艺路线

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record OperationParameter(String key, String value, String unit) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record OperationParameterInput(String key, String value, String unit) {
    }

    /**
     * 路由记录，作为生产制造域内部传递的数据载体。
     */
    public record RoutingOperation(String id, int seqNo, String operationCode, String name,
                                   String workCenterId, String workCenterCode,
                                   String workCenterName, BigDecimal setupMinutes,
                                   BigDecimal runMinutesPerUnit, BigDecimal queueMinutes,
                                   BigDecimal standardMinutes, String description,
                                   List<OperationParameter> parameters) {
    }

    /**
     * 路由记录，作为生产制造域内部传递的数据载体。
     */
    public record RoutingOperationInput(Integer seqNo, String operationCode, String name,
                                        String workCenterId, BigDecimal setupMinutes,
                                        BigDecimal runMinutesPerUnit, BigDecimal queueMinutes,
                                        String description,
                                        List<OperationParameterInput> parameters) {
    }

    /**
     * 路由记录，作为生产制造域内部传递的数据载体。
     */
    public record Routing(String id, String routingNo, String materialId, String materialCode,
                          String materialName, int version, String status, String statusLabel,
                          String plantId, String effectiveFrom, String effectiveTo, String description,
                          String releasedBy, String releasedAt, String createdAt,
                          List<RoutingOperation> operations) {
    }

    /**
     * 路由请求体，字段与契约 schema 一一对应。
     */
    public record RoutingRequest(@NotBlank String materialId, Integer version, String plantId,
                                 String effectiveFrom, String effectiveTo, String description,
                                 List<RoutingOperationInput> operations) {
    }

    // ---------------------------------------------------------------- 设计变更 ECN

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record EcnLine(String id, int lineNo, String changeAction, String bomLineId,
                          String componentMaterialId, String componentCode, String componentName,
                          String unit, BigDecimal quantity, BigDecimal lossRate,
                          String substituteGroup, Integer substituteRank, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record EcnLineInput(String changeAction, String bomLineId, String componentMaterialId,
                               String componentCode, String componentName, String unit,
                               BigDecimal quantity, BigDecimal lossRate, String substituteGroup,
                               Integer substituteRank, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Ecn(String id, String ecnNo, String title, String changeReason, String changeType,
                      String materialId, String materialCode, String materialName, String targetBomId,
                      String targetRoutingId, String status, String statusLabel,
                      String effectiveDate, String submittedBy, String submittedAt,
                      String approvedBy, String approvedAt, String rejectReason,
                      String effectiveAt, String createdAt, List<EcnLine> lines) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record EcnRequest(@NotBlank String title, String changeReason, String changeType,
                             @NotBlank String materialId, String targetBomId, String effectiveDate,
                             List<EcnLineInput> lines) {
    }

    // ---------------------------------------------------------------- 主生产计划 MPS

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record MpsLine(String id, int lineNo, String materialId, String materialCode,
                          String materialName, String unit, String demandDate, BigDecimal quantity,
                          int priority, String status, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record MpsLineInput(String materialId, String demandDate, BigDecimal quantity,
                               Integer priority, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Mps(String id, String mpsNo, String name, String plantId, String period,
                      String status, String statusLabel, String remark, String createdBy,
                      String releasedBy, String releasedAt, String createdAt,
                      BigDecimal totalQuantity, List<MpsLine> lines) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record MpsRequest(@NotBlank String name, @NotBlank String plantId, String period, String remark,
                             List<MpsLineInput> lines) {
    }

    // ---------------------------------------------------------------- MRP

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record MrpRun(String id, String runNo, String mpsId, String plantId, String status,
                         String runAt, String runBy, int demandCount, int plannedOrderCount,
                         String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record MrpRunRequest(@NotBlank String mpsId, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record MrpDemand(String id, int level, String materialId, String materialCode,
                            String materialName, String unit, BigDecimal grossRequirement,
                            BigDecimal onHandQty, BigDecimal inTransitQty, BigDecimal safetyStock,
                            BigDecimal netRequirement, BigDecimal plannedOrderQty,
                            String plannedStartDate, String plannedReleaseDate, String sourceType,
                            String parentMaterialCode, String bomId) {
    }

    /**
     * 订单记录，作为生产制造域内部传递的数据载体。
     */
    public record PlannedOrder(String id, String runId, String orderNo, String materialId,
                               String materialCode, String materialName, String unit,
                               String orderType, BigDecimal quantity, String startDate,
                               String dueDate, String status, String statusLabel,
                               String sourceType, String sourceRef) {
    }

    /**
     * 明细记录，作为生产制造域内部传递的数据载体。
     */
    public record MrpRunDetail(MrpRun run, List<MrpDemand> demands, List<PlannedOrder> plannedOrders) {
    }

    // ---------------------------------------------------------------- 产能与 APS

    /**
     * 产能记录，作为生产制造域内部传递的数据载体。
     */
    public record CapacityLoad(String id, String plantId, String workCenterId,
                               String workCenterCode, String workCenterName, String loadDate,
                               BigDecimal requiredMinutes, BigDecimal availableMinutes,
                               BigDecimal loadRate, String sourceType, String sourceRef) {
    }

    /**
     * 产能请求体，字段与契约 schema 一一对应。
     */
    public record CapacityLoadRequest(String mpsId, @NotBlank String runId) {
    }

    /**
     * 排班记录，作为生产制造域内部传递的数据载体。
     */
    public record Schedule(String id, String scheduleNo, String plantId, String orderId,
                           String orderNo, String materialId, String materialCode,
                           String materialName, int operationSeq, String operationCode,
                           String operationName, String workCenterId, String workCenterCode,
                           String workCenterName, String plannedStart, String plannedEnd,
                           BigDecimal requiredMinutes, int priority, String status) {
    }

    /**
     * 排班请求体，字段与契约 schema 一一对应。
     */
    public record ScheduleRequest(@NotBlank String runId, String priorityRule, String startDate,
                                  Integer horizonDays) {
    }

    /**
     * 排班记录，作为生产制造域内部传递的数据载体。
     */
    public record ScheduleResult(String scheduleNo, String priorityRule, int orderCount,
                                 int operationCount, List<Schedule> items) {
    }

    // ---------------------------------------------------------------- 工单

    /**
     * 订单记录，作为生产制造域内部传递的数据载体。
     */
    public record ProductionOrderLine(String id, int lineNo, String lineType, String materialId,
                                      String materialCode, String materialName, String unit,
                                      BigDecimal requiredQty, BigDecimal issuedQty,
                                      Integer operationSeq, String remark) {
    }

    /**
     * 订单记录，作为生产制造域内部传递的数据载体。
     */
    public record ProductionOrder(String id, String orderNo, String materialId, String materialCode,
                                  String materialName, String unit, String plantId,
                                  BigDecimal quantity, String status, String statusLabel,
                                  String plannedStartDate, String plannedEndDate, String sourceType,
                                  String sourceRef, String mpsId, String mrpRunId,
                                  String plannedOrderId, String releasedBy, String releasedAt,
                                  String remark, String createdAt,
                                  List<ProductionOrderLine> lines) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record ProductionOrderRequest(String plannedOrderId, @NotBlank String materialId, @NotBlank String plantId,
                                         BigDecimal quantity, String plannedStartDate,
                                         String plannedEndDate, String remark) {
    }

    // ---------------------------------------------------------------- MOM-02 车间执行

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Team(String id, String plantId, String workshopId, String code, String name,
                       String leader, String shift, String status, String statusLabel,
                       String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record TeamRequest(String plantId, @NotBlank String workshopId, @NotBlank String code, @NotBlank String name,
                              String leader, String shift, String status) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Workstation(String id, String plantId, String workshopId, String workCenterId,
                              String teamId, String equipmentId, String code, String name,
                              String status, String statusLabel, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record WorkstationRequest(String workshopId, @NotBlank String workCenterId, String teamId,
                                     String equipmentId, @NotBlank String code, @NotBlank String name, String status) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Dispatch(String id, String dispatchNo, String orderId, String orderNo,
                           String materialId, String materialCode, String materialName,
                           int operationSeq, String operationCode, String operationName,
                           String workCenterId, String workCenterCode, String workCenterName,
                           String workstationId, String workstationCode, String teamId,
                           String teamCode, String assignedTo, BigDecimal plannedQty,
                           BigDecimal goodQty, BigDecimal defectQty, BigDecimal runMinutesPerUnit,
                           String status, String statusLabel, String plannedStart,
                           String plannedEnd, String dispatchedBy, String dispatchedAt,
                           String startedAt, String completedAt, String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record DispatchRequest(@NotBlank String orderId, Integer operationSeq, @NotBlank String workstationId,
                                  String teamId, String assignedTo, BigDecimal plannedQty,
                                  String plannedStart, String plannedEnd, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record ProductionReport(String id, String reportNo, String dispatchId, String orderId,
                                   String orderNo, int operationSeq, String operationCode,
                                   String operationName, String workstationId, String teamId,
                                   String equipmentId, String batchNo, BigDecimal goodQty,
                                   BigDecimal defectQty, BigDecimal reworkQty,
                                   BigDecimal laborMinutes, BigDecimal standardMinutes,
                                   String shift, String defectReason, String reportedBy,
                                   String reportedAt, String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record ProductionReportRequest(@NotBlank String dispatchId, BigDecimal goodQty,
                                          BigDecimal defectQty, BigDecimal reworkQty,
                                          BigDecimal laborMinutes, String equipmentId,
                                          String batchNo, String shift, String defectReason,
                                          String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Barcode(String id, String barcode, String barcodeType, String orderId,
                          String orderNo, String batchNo, Integer operationSeq, String materialId,
                          String materialCode, BigDecimal quantity, String status,
                          String statusLabel, String printedAt, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record BarcodeRequest(String barcodeType, @NotBlank String orderId, String batchNo,
                                 Integer operationSeq, BigDecimal quantity, Boolean printed) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Wip(String id, String orderId, String orderNo, int operationSeq,
                      String operationCode, String workstationId, String batchNo,
                      BigDecimal inputQty, BigDecimal goodQty, BigDecimal defectQty,
                      BigDecimal wipQty, String status, String statusLabel, String updatedAt) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record AndonCall(String id, String callNo, String orderId, String orderNo,
                            String dispatchId, String workstationId, String workCenterId,
                            String callType, String callLevel, String description, String status,
                            String statusLabel, String raisedBy, String raisedAt,
                            String respondedBy, String respondedAt, String resolvedBy,
                            String resolvedAt, String resolution) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record AndonCallRequest(String orderId, String dispatchId, String workstationId,
                                   String callType, String callLevel, @NotBlank String description) {
    }

    /**
     * 执行订单记录，作为生产制造域内部传递的数据载体。
     */
    public record ExecutionOrderProgress(String orderId, String orderNo, String materialCode,
                                         String materialName, String status, BigDecimal plannedQty,
                                         BigDecimal goodQty, BigDecimal defectQty,
                                         BigDecimal achievementRate, int dispatchCount,
                                         int completedDispatchCount) {
    }

    /**
     * 执行记录，作为生产制造域内部传递的数据载体。
     */
    public record ExecutionDashboard(String plantId, int orderCount, int inProgressCount,
                                     int completedCount, BigDecimal plannedQty,
                                     BigDecimal goodQty, BigDecimal defectQty,
                                     BigDecimal achievementRate, int openAndonCount,
                                     List<ExecutionOrderProgress> items) {
    }

    // ---------------------------------------------------------------- MOM-03 质量管理

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record SamplingPlan(String id, String planNo, String name, String inspectionType,
                               int lotSizeMin, int lotSizeMax, int sampleSize, BigDecimal aql,
                               int acceptQty, int rejectQty, String status, String statusLabel,
                               String remark, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record SamplingPlanRequest(@NotBlank String name, String inspectionType, Integer lotSizeMin,
                                      Integer lotSizeMax, Integer sampleSize, BigDecimal aql,
                                      Integer acceptQty, Integer rejectQty, String status,
                                      String remark) {
    }

    /**
     * 项目记录，作为生产制造域内部传递的数据载体。
     */
    public record InspectionItem(String id, int itemNo, String itemName, String itemType,
                                 String standardValue, String measuredValue, int sampleQty,
                                 int defectQty, String result, String resultLabel, String remark) {
    }

    /**
     * 项目记录，作为生产制造域内部传递的数据载体。
     */
    public record InspectionItemInput(String itemName, String itemType, String standardValue,
                                      String measuredValue, Integer sampleQty, Integer defectQty,
                                      String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Inspection(String id, String inspectionNo, String inspectionType, String orderId,
                             String orderNo, String materialId, String materialCode,
                             String materialName, String batchNo, String serialNo,
                             String samplingPlanId, BigDecimal lotQty, int sampleQty,
                             int defectQty, String result, String resultLabel, String status,
                             String statusLabel, String inspector, String inspectedAt,
                             String remark, String createdAt, List<InspectionItem> items) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record InspectionRequest(String inspectionType, String orderId, @NotBlank String materialId,
                                    String batchNo, String serialNo, String samplingPlanId,
                                    BigDecimal lotQty, Integer sampleQty, String inspector,
                                    String remark, List<InspectionItemInput> items) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Ncr(String id, String ncrNo, String inspectionId, String inspectionNo,
                      String orderId, String orderNo, String materialId, String materialCode,
                      String materialName, String batchNo, BigDecimal defectQty,
                      String defectType, String defectDesc, String severity, String disposition,
                      String status, String statusLabel, String owner, String raisedBy,
                      String raisedAt, String disposedBy, String disposedAt, String closedAt,
                      String remark, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record NcrRequest(String inspectionId, String orderId, @NotBlank String materialId,
                             String batchNo, BigDecimal defectQty, String defectType,
                             @NotBlank String defectDesc, String severity, String owner, String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record NcrActionRequest(String disposition, String comment) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record EightDReport(String id, String reportNo, String ncrId, String ncrNo, String title,
                               String teamLeader, String teamMembers, String d1, String d2,
                               String d3, String d4, String d5, String d6, String d7, String d8,
                               String status, String statusLabel, String openedAt, String closedAt,
                               String createdBy, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record EightDRequest(@NotBlank String ncrId, @NotBlank String title, String teamLeader, String teamMembers,
                                String d1, String d2, String d3, String d4, String d5, String d6,
                                String d7, String d8) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record TraceabilityRecord(String id, String traceNo, String traceType, String refNo,
                                     String orderId, String orderNo, String materialId,
                                     String materialCode, Integer operationSeq, String batchNo,
                                     String serialNo, String parentRef, String eventType,
                                     BigDecimal quantity, String occurredAt, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record SpcSample(String id, String chartType, String itemName, String materialCode,
                            String batchNo, int subgroupNo, String sampleValues, int sampleSize,
                            BigDecimal meanValue, BigDecimal rangeValue, BigDecimal stdDev,
                            BigDecimal ucl, BigDecimal lcl, BigDecimal cl, String measuredAt,
                            String recordedBy) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record SpcSampleRequest(String chartType, @NotBlank String itemName, String materialCode,
                                   String batchNo, Integer subgroupNo,
                                   List<BigDecimal> sampleValues, BigDecimal ucl, BigDecimal lcl,
                                   String measuredAt) {
    }

    // ---------------------------------------------------------------- MOM-04 设备与 TPM

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record Equipment(String id, String equipmentNo, String name, String eamAssetId,
                            String eamAssetNo, String equipmentType, String model, String spec,
                            String plantId, String workCenterId, String workCenterCode,
                            String location, String status, String statusLabel,
                            String commissionedDate, String remark, String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record EquipmentRequest(@NotBlank String equipmentNo, @NotBlank String name, @NotBlank String eamAssetId,
                                   String eamAssetNo, String equipmentType, String model,
                                   String spec, @NotBlank String plantId, String workCenterId,
                                   String location, String status, String commissionedDate,
                                   String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record CheckPlan(String id, String planNo, String equipmentId, String equipmentNo,
                            String planType, String name, int cycleDays,
                            BigDecimal standardMinutes, String items, String nextDueDate,
                            String assignee, String status, String statusLabel, String remark,
                            String createdAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record CheckPlanRequest(@NotBlank String equipmentId, String planType, @NotBlank String name,
                                   Integer cycleDays, BigDecimal standardMinutes, String items,
                                   String nextDueDate, String assignee, String status,
                                   String remark) {
    }

    /**
     * 任务记录，作为生产制造域内部传递的数据载体。
     */
    public record CheckTask(String id, String taskNo, String planId, String equipmentId,
                            String equipmentNo, String planType, String plannedDate,
                            String status, String statusLabel, String result, String resultLabel,
                            String executor, String executedAt, BigDecimal consumedMinutes,
                            String remark, String createdAt) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record CheckTaskRequest(@NotBlank String planId, String plannedDate, String executor,
                                   String remark) {
    }

    /**
     * 任务请求体，字段与契约 schema 一一对应。
     */
    public record CheckTaskResultRequest(String result, BigDecimal consumedMinutes, String remark) {
    }

    /**
     * 订单记录，作为生产制造域内部传递的数据载体。
     */
    public record MaintenanceOrder(String id, String orderNo, String equipmentId,
                                   String equipmentNo, String maintenanceType, String priority,
                                   String faultDesc, String status, String statusLabel,
                                   String reportedBy, String reportedAt, String assignedTo,
                                   String startedAt, String completedAt,
                                   BigDecimal downtimeMinutes, String remark, String createdAt) {
    }

    /**
     * 订单请求体，字段与契约 schema 一一对应。
     */
    public record MaintenanceOrderRequest(@NotBlank String equipmentId, String maintenanceType,
                                          String priority, @NotBlank String faultDesc, String assignedTo,
                                          String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record MaintenanceCompleteRequest(BigDecimal downtimeMinutes, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record SparePartIssue(String id, String issueNo, String maintenanceOrderId,
                                 String equipmentId, String eamAssetId, String scmMaterialId,
                                 String materialCode, String materialName, String warehouseId,
                                 BigDecimal quantity, String unit, String status,
                                 String statusLabel, String issuedBy, String issuedAt,
                                 String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record SparePartIssueRequest(String maintenanceOrderId, @NotBlank String equipmentId,
                                        @NotBlank String scmMaterialId, @NotBlank String materialCode,
                                        String materialName, String warehouseId,
                                        BigDecimal quantity, String unit, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record EquipmentDowntime(String id, String equipmentId, String equipmentNo,
                                    String maintenanceOrderId, String orderId,
                                    String downtimeType, String reasonCode, String reason,
                                    String startAt, String endAt, BigDecimal minutes,
                                    String recordedBy, String recordedAt, String remark) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record EquipmentDowntimeRequest(@NotBlank String equipmentId, String maintenanceOrderId,
                                           String orderId, String downtimeType,
                                           @NotBlank String reasonCode, String reason, String startAt,
                                           String endAt, String remark) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record EquipmentOee(String equipmentId, String equipmentNo, String from, String to,
                               BigDecimal plannedMinutes, BigDecimal downtimeMinutes,
                               BigDecimal runMinutes, BigDecimal totalQty, BigDecimal goodQty,
                               BigDecimal availability, BigDecimal performance, BigDecimal quality,
                               BigDecimal oee) {
    }

    /**
     * 生产制造记录，作为生产制造域内部传递的数据载体。
     */
    public record IotReading(String id, String equipmentId, String equipmentNo, String metric,
                             BigDecimal value, String unit, String quality, String source,
                             String collectedAt) {
    }

    /**
     * 生产制造请求体，字段与契约 schema 一一对应。
     */
    public record IotReadingRequest(@NotBlank String equipmentId, @NotBlank String metric, BigDecimal value,
                                    String unit, String quality, String source,
                                    String collectedAt) {
    }
}

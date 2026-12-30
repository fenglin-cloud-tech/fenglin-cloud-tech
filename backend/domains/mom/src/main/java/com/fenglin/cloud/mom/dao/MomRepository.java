package com.fenglin.cloud.mom.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 制造域持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 * 业务读写 SQL 位于各领域服务，此处只保留跨服务复用的行记录与映射器。
 */
public final class MomRepository {

    private MomRepository() {
    }

    /**
     * MaterialRow 行模型。
     */
    public record MaterialRow(String id, String code, String name, String spec, String unit, String category,
                       String materialType, String sourceType, String scmMaterialId,
                       String planningStrategy, int leadDays, BigDecimal safetyStock, String status,
                       Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PlantRow 行模型。
     */
    public record PlantRow(String id, String code, String name, String address, String manager,
                    String status, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * WorkshopRow 行模型。
     */
    public record WorkshopRow(String id, String plantId, String plantCode, String code, String name,
                       String manager, String status, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * WorkCenterRow 行模型。
     */
    public record WorkCenterRow(String id, String plantId, String workshopId, String workshopCode,
                         String code, String name, BigDecimal capacityMinutesPerDay,
                         BigDecimal efficiency, String status, Timestamp createdAt,
                         Timestamp updatedAt) {
    }

    /**
     * CalendarRow 行模型。
     */
    public record CalendarRow(String id, String workCenterId, LocalDate calendarDate,
                       BigDecimal availableMinutes, String status, String remark, Timestamp createdAt,
                       Timestamp updatedAt) {
    }

    /**
     * InventoryRow 行模型。
     */
    public record InventoryRow(String id, String materialId, String materialCode, String plantId,
                        String warehouseId, BigDecimal onHandQty, BigDecimal inTransitQty,
                        BigDecimal safetyStock, Timestamp updatedAt) {
    }

    /**
     * BomRow 行模型。
     */
    public record BomRow(String id, String bomNo, String materialId, String materialCode,
                  String materialName, int version, String status, BigDecimal baseQty,
                  String plantId, LocalDate effectiveFrom, LocalDate effectiveTo, String description,
                  String createdBy, String releasedBy, Timestamp releasedAt, Timestamp createdAt,
                  Timestamp updatedAt) {
    }

    /**
     * BomLineRow 行模型。
     */
    public record BomLineRow(String id, String bomId, int lineNo, String componentMaterialId,
                      String componentCode, String componentName, String unit, BigDecimal quantity,
                      BigDecimal lossRate, String substituteGroup, int substituteRank,
                      String remark) {
    }

    /**
     * RoutingRow 行模型。
     */
    public record RoutingRow(String id, String routingNo, String materialId, String materialCode,
                      String materialName, int version, String status, String plantId,
                      LocalDate effectiveFrom, LocalDate effectiveTo, String description,
                      String createdBy, String releasedBy, Timestamp releasedAt, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    /**
     * OperationRow 行模型。
     */
    public record OperationRow(String id, String routingId, int seqNo, String operationCode, String name,
                        String workCenterId, String workCenterCode, String workCenterName,
                        BigDecimal setupMinutes, BigDecimal runMinutesPerUnit,
                        BigDecimal queueMinutes, String description) {
    }

    /**
     * ParameterRow 行模型。
     */
    public record ParameterRow(String id, String operationId, String paramKey, String paramValue,
                        String unit, String remark) {
    }

    /**
     * EcnRow 行模型。
     */
    public record EcnRow(String id, String ecnNo, String title, String changeReason, String changeType,
                  String materialId, String materialCode, String materialName, String targetBomId,
                  String targetRoutingId, String status, LocalDate effectiveDate,
                  String submittedBy, Timestamp submittedAt, String approvedBy,
                  Timestamp approvedAt, String rejectReason, Timestamp effectiveAt,
                  String createdBy, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * EcnLineRow 行模型。
     */
    public record EcnLineRow(String id, String ecnId, int lineNo, String changeAction, String bomLineId,
                      String componentMaterialId, String componentCode, String componentName,
                      String unit, BigDecimal quantity, BigDecimal lossRate, String substituteGroup,
                      Integer substituteRank, String remark) {
    }

    /**
     * MpsRow 行模型。
     */
    public record MpsRow(String id, String mpsNo, String name, String plantId, String period,
                  String status, String remark, String createdBy, String releasedBy,
                  Timestamp releasedAt, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * MpsLineRow 行模型。
     */
    public record MpsLineRow(String id, String mpsId, int lineNo, String materialId, String materialCode,
                      String materialName, String unit, LocalDate demandDate, BigDecimal quantity,
                      int priority, String status, String remark) {
    }

    /**
     * MrpRunRow 行模型。
     */
    public record MrpRunRow(String id, String runNo, String mpsId, String plantId, String status,
                     Timestamp runAt, String runBy, int demandCount, int plannedOrderCount,
                     String remark) {
    }

    /**
     * MrpDemandRow 行模型。
     */
    public record MrpDemandRow(String id, String runId, int level, String materialId, String materialCode,
                        String materialName, String unit, BigDecimal grossRequirement,
                        BigDecimal onHandQty, BigDecimal inTransitQty, BigDecimal safetyStock,
                        BigDecimal netRequirement, BigDecimal plannedOrderQty,
                        LocalDate plannedStartDate, LocalDate plannedReleaseDate, String sourceType,
                        String parentMaterialCode, String bomId) {
    }

    /**
     * PlannedOrderRow 行模型。
     */
    public record PlannedOrderRow(String id, String runId, String orderNo, String materialId,
                           String materialCode, String materialName, String unit, String orderType,
                           BigDecimal quantity, LocalDate startDate, LocalDate dueDate,
                           String status, String sourceType, String sourceRef) {
    }

    /**
     * CapacityLoadRow 行模型。
     */
    public record CapacityLoadRow(String id, String plantId, String workCenterId, String workCenterCode,
                           String workCenterName, LocalDate loadDate, BigDecimal requiredMinutes,
                           BigDecimal availableMinutes, BigDecimal loadRate, String sourceType,
                           String sourceRef) {
    }

    /**
     * ScheduleRow 行模型。
     */
    public record ScheduleRow(String id, String scheduleNo, String plantId, String orderId,
                       String orderNo, String materialId, String materialCode, String materialName,
                       int operationSeq, String operationCode, String operationName,
                       String workCenterId, String workCenterCode, String workCenterName,
                       Timestamp plannedStart, Timestamp plannedEnd, BigDecimal requiredMinutes,
                       int priority, String status) {
    }

    /**
     * OrderRow 行模型。
     */
    public record OrderRow(String id, String orderNo, String materialId, String materialCode,
                    String materialName, String unit, String plantId, BigDecimal quantity,
                    String status, LocalDate plannedStartDate, LocalDate plannedEndDate,
                    String sourceType, String sourceRef, String mpsId, String mrpRunId,
                    String plannedOrderId, String releasedBy, Timestamp releasedAt,
                    Timestamp closedAt, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * OrderLineRow 行模型。
     */
    public record OrderLineRow(String id, String orderId, int lineNo, String lineType, String materialId,
                        String materialCode, String materialName, String unit,
                        BigDecimal requiredQty, BigDecimal issuedQty, Integer operationSeq,
                        String remark) {
    }

    public static final RowMapper<MaterialRow> MATERIAL_MAPPER = (rs, i) -> new MaterialRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"), rs.getString("spec"),
            rs.getString("unit"), rs.getString("category"), rs.getString("material_type"),
            rs.getString("source_type"), rs.getString("scm_material_id"),
            rs.getString("planning_strategy"), rs.getInt("lead_days"),
            rs.getBigDecimal("safety_stock"), rs.getString("status"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<PlantRow> PLANT_MAPPER = (rs, i) -> new PlantRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("address"), rs.getString("manager"), rs.getString("status"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<WorkshopRow> WORKSHOP_MAPPER = (rs, i) -> new WorkshopRow(
            rs.getString("id"), rs.getString("plant_id"), rs.getString("plant_code"),
            rs.getString("code"), rs.getString("name"), rs.getString("manager"),
            rs.getString("status"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<WorkCenterRow> WORK_CENTER_MAPPER = (rs, i) -> new WorkCenterRow(
            rs.getString("id"), rs.getString("plant_id"), rs.getString("workshop_id"),
            rs.getString("workshop_code"), rs.getString("code"), rs.getString("name"),
            rs.getBigDecimal("capacity_minutes_per_day"), rs.getBigDecimal("efficiency"),
            rs.getString("status"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<CalendarRow> CALENDAR_MAPPER = (rs, i) -> new CalendarRow(
            rs.getString("id"), rs.getString("work_center_id"),
            localDate(rs.getDate("calendar_date")), rs.getBigDecimal("available_minutes"),
            rs.getString("status"), rs.getString("remark"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<InventoryRow> INVENTORY_MAPPER = (rs, i) -> new InventoryRow(
            rs.getString("id"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("plant_id"), rs.getString("warehouse_id"),
            rs.getBigDecimal("on_hand_qty"), rs.getBigDecimal("in_transit_qty"),
            rs.getBigDecimal("safety_stock"), rs.getTimestamp("updated_at"));

    public static final RowMapper<BomRow> BOM_MAPPER = (rs, i) -> new BomRow(
            rs.getString("id"), rs.getString("bom_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getInt("version"),
            rs.getString("status"), rs.getBigDecimal("base_qty"), rs.getString("plant_id"),
            localDate(rs.getDate("effective_from")), localDate(rs.getDate("effective_to")),
            rs.getString("description"), rs.getString("created_by"), rs.getString("released_by"),
            rs.getTimestamp("released_at"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<BomLineRow> BOM_LINE_MAPPER = (rs, i) -> new BomLineRow(
            rs.getString("id"), rs.getString("bom_id"), rs.getInt("line_no"),
            rs.getString("component_material_id"), rs.getString("component_code"),
            rs.getString("component_name"), rs.getString("unit"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("loss_rate"), rs.getString("substitute_group"),
            rs.getInt("substitute_rank"), rs.getString("remark"));

    public static final RowMapper<RoutingRow> ROUTING_MAPPER = (rs, i) -> new RoutingRow(
            rs.getString("id"), rs.getString("routing_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getInt("version"),
            rs.getString("status"), rs.getString("plant_id"),
            localDate(rs.getDate("effective_from")), localDate(rs.getDate("effective_to")),
            rs.getString("description"), rs.getString("created_by"), rs.getString("released_by"),
            rs.getTimestamp("released_at"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<OperationRow> OPERATION_MAPPER = (rs, i) -> new OperationRow(
            rs.getString("id"), rs.getString("routing_id"), rs.getInt("seq_no"),
            rs.getString("operation_code"), rs.getString("name"), rs.getString("work_center_id"),
            rs.getString("work_center_code"), rs.getString("work_center_name"),
            rs.getBigDecimal("setup_minutes"), rs.getBigDecimal("run_minutes_per_unit"),
            rs.getBigDecimal("queue_minutes"), rs.getString("description"));

    public static final RowMapper<ParameterRow> PARAMETER_MAPPER = (rs, i) -> new ParameterRow(
            rs.getString("id"), rs.getString("operation_id"), rs.getString("param_key"),
            rs.getString("param_value"), rs.getString("unit"), rs.getString("remark"));

    public static final RowMapper<EcnRow> ECN_MAPPER = (rs, i) -> new EcnRow(
            rs.getString("id"), rs.getString("ecn_no"), rs.getString("title"),
            rs.getString("change_reason"), rs.getString("change_type"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"),
            rs.getString("target_bom_id"), rs.getString("target_routing_id"), rs.getString("status"),
            localDate(rs.getDate("effective_date")), rs.getString("submitted_by"),
            rs.getTimestamp("submitted_at"), rs.getString("approved_by"),
            rs.getTimestamp("approved_at"), rs.getString("reject_reason"),
            rs.getTimestamp("effective_at"), rs.getString("created_by"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<EcnLineRow> ECN_LINE_MAPPER = (rs, i) -> new EcnLineRow(
            rs.getString("id"), rs.getString("ecn_id"), rs.getInt("line_no"),
            rs.getString("change_action"), rs.getString("bom_line_id"),
            rs.getString("component_material_id"), rs.getString("component_code"),
            rs.getString("component_name"), rs.getString("unit"), rs.getBigDecimal("quantity"),
            rs.getBigDecimal("loss_rate"), rs.getString("substitute_group"),
            (Integer) rs.getObject("substitute_rank"), rs.getString("remark"));

    public static final RowMapper<MpsRow> MPS_MAPPER = (rs, i) -> new MpsRow(
            rs.getString("id"), rs.getString("mps_no"), rs.getString("name"),
            rs.getString("plant_id"), rs.getString("period"), rs.getString("status"),
            rs.getString("remark"), rs.getString("created_by"), rs.getString("released_by"),
            rs.getTimestamp("released_at"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<MpsLineRow> MPS_LINE_MAPPER = (rs, i) -> new MpsLineRow(
            rs.getString("id"), rs.getString("mps_id"), rs.getInt("line_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"),
            localDate(rs.getDate("demand_date")), rs.getBigDecimal("quantity"),
            rs.getInt("priority"), rs.getString("status"), rs.getString("remark"));

    public static final RowMapper<MrpRunRow> MRP_RUN_MAPPER = (rs, i) -> new MrpRunRow(
            rs.getString("id"), rs.getString("run_no"), rs.getString("mps_id"),
            rs.getString("plant_id"), rs.getString("status"), rs.getTimestamp("run_at"),
            rs.getString("run_by"), rs.getInt("demand_count"), rs.getInt("planned_order_count"),
            rs.getString("remark"));

    public static final RowMapper<MrpDemandRow> MRP_DEMAND_MAPPER = (rs, i) -> new MrpDemandRow(
            rs.getString("id"), rs.getString("run_id"), rs.getInt("level"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"),
            rs.getBigDecimal("gross_requirement"), rs.getBigDecimal("on_hand_qty"),
            rs.getBigDecimal("in_transit_qty"), rs.getBigDecimal("safety_stock"),
            rs.getBigDecimal("net_requirement"), rs.getBigDecimal("planned_order_qty"),
            localDate(rs.getDate("planned_start_date")),
            localDate(rs.getDate("planned_release_date")), rs.getString("source_type"),
            rs.getString("parent_material_code"), rs.getString("bom_id"));

    public static final RowMapper<PlannedOrderRow> PLANNED_ORDER_MAPPER = (rs, i) -> new PlannedOrderRow(
            rs.getString("id"), rs.getString("run_id"), rs.getString("order_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getString("order_type"),
            rs.getBigDecimal("quantity"), localDate(rs.getDate("start_date")),
            localDate(rs.getDate("due_date")), rs.getString("status"),
            rs.getString("source_type"), rs.getString("source_ref"));

    public static final RowMapper<CapacityLoadRow> CAPACITY_LOAD_MAPPER =
            (rs, i) -> new CapacityLoadRow(rs.getString("id"), rs.getString("plant_id"),
                    rs.getString("work_center_id"), rs.getString("work_center_code"),
                    rs.getString("work_center_name"), localDate(rs.getDate("load_date")),
                    rs.getBigDecimal("required_minutes"), rs.getBigDecimal("available_minutes"),
                    rs.getBigDecimal("load_rate"), rs.getString("source_type"),
                    rs.getString("source_ref"));

    public static final RowMapper<ScheduleRow> SCHEDULE_MAPPER = (rs, i) -> new ScheduleRow(
            rs.getString("id"), rs.getString("schedule_no"), rs.getString("plant_id"),
            rs.getString("order_id"), rs.getString("order_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"),
            rs.getInt("operation_seq"), rs.getString("operation_code"),
            rs.getString("operation_name"), rs.getString("work_center_id"),
            rs.getString("work_center_code"), rs.getString("work_center_name"),
            rs.getTimestamp("planned_start"), rs.getTimestamp("planned_end"),
            rs.getBigDecimal("required_minutes"), rs.getInt("priority"), rs.getString("status"));

    public static final RowMapper<OrderRow> ORDER_MAPPER = (rs, i) -> new OrderRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("unit"),
            rs.getString("plant_id"), rs.getBigDecimal("quantity"), rs.getString("status"),
            localDate(rs.getDate("planned_start_date")),
            localDate(rs.getDate("planned_end_date")), rs.getString("source_type"),
            rs.getString("source_ref"), rs.getString("mps_id"), rs.getString("mrp_run_id"),
            rs.getString("planned_order_id"), rs.getString("released_by"),
            rs.getTimestamp("released_at"), rs.getTimestamp("closed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<OrderLineRow> ORDER_LINE_MAPPER = (rs, i) -> new OrderLineRow(
            rs.getString("id"), rs.getString("order_id"), rs.getInt("line_no"),
            rs.getString("line_type"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("unit"), rs.getBigDecimal("required_qty"),
            rs.getBigDecimal("issued_qty"), (Integer) rs.getObject("operation_seq"),
            rs.getString("remark"));

    // ---------------------------------------------------------------- MOM-02 车间执行

    /**
     * TeamRow 行模型。
     */
    public record TeamRow(String id, String plantId, String workshopId, String code, String name,
                   String leader, String shift, String status, Timestamp createdAt,
                   Timestamp updatedAt) {
    }

    /**
     * WorkstationRow 行模型。
     */
    public record WorkstationRow(String id, String plantId, String workshopId, String workCenterId,
                          String teamId, String equipmentId, String code, String name, String status,
                          Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * DispatchRow 行模型。
     */
    public record DispatchRow(String id, String dispatchNo, String orderId, String orderNo,
                       String materialId, String materialCode, String materialName,
                       int operationSeq, String operationCode, String operationName,
                       String workCenterId, String workCenterCode, String workCenterName,
                       String workstationId, String workstationCode, String teamId, String teamCode,
                       String assignedTo, BigDecimal plannedQty, BigDecimal goodQty,
                       BigDecimal defectQty, BigDecimal runMinutesPerUnit, String status,
                       Timestamp plannedStart, Timestamp plannedEnd, String dispatchedBy,
                       Timestamp dispatchedAt, Timestamp startedAt, Timestamp completedAt,
                       String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * ReportRow 行模型。
     */
    public record ReportRow(String id, String reportNo, String dispatchId, String orderId, String orderNo,
                     int operationSeq, String operationCode, String operationName,
                     String workstationId, String teamId, String equipmentId, String batchNo,
                     BigDecimal goodQty, BigDecimal defectQty, BigDecimal reworkQty,
                     BigDecimal laborMinutes, BigDecimal standardMinutes, String shift,
                     String defectReason, String reportedBy, Timestamp reportedAt, String remark) {
    }

    /**
     * WipRow 行模型。
     */
    public record WipRow(String id, String orderId, String orderNo, int operationSeq,
                  String operationCode, String workstationId, String batchNo,
                  BigDecimal inputQty, BigDecimal goodQty, BigDecimal defectQty, BigDecimal wipQty,
                  String status, Timestamp updatedAt) {
    }

    /**
     * BarcodeRow 行模型。
     */
    public record BarcodeRow(String id, String barcode, String barcodeType, String orderId, String orderNo,
                      String batchNo, Integer operationSeq, String materialId, String materialCode,
                      BigDecimal quantity, String status, Timestamp printedAt, Timestamp createdAt) {
    }

    /**
     * AndonRow 行模型。
     */
    public record AndonRow(String id, String callNo, String orderId, String orderNo, String dispatchId,
                    String workstationId, String workCenterId, String callType, String callLevel,
                    String description, String status, String raisedBy, Timestamp raisedAt,
                    String respondedBy, Timestamp respondedAt, String resolvedBy,
                    Timestamp resolvedAt, String resolution) {
    }

    // ---------------------------------------------------------------- MOM-03 质量管理

    /**
     * SamplingPlanRow 行模型。
     */
    public record SamplingPlanRow(String id, String planNo, String name, String inspectionType,
                           int lotSizeMin, int lotSizeMax, int sampleSize, BigDecimal aql,
                           int acceptQty, int rejectQty, String status, String remark,
                           Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * InspectionRow 行模型。
     */
    public record InspectionRow(String id, String inspectionNo, String inspectionType, String orderId,
                         String orderNo, String materialId, String materialCode, String materialName,
                         String batchNo, String serialNo, String samplingPlanId, BigDecimal lotQty,
                         int sampleQty, int defectQty, String result, String status,
                         String inspector, Timestamp inspectedAt, String remark,
                         Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * InspectionItemRow 行模型。
     */
    public record InspectionItemRow(String id, String inspectionId, int itemNo, String itemName,
                             String itemType, String standardValue, String measuredValue,
                             int sampleQty, int defectQty, String result, String remark) {
    }

    /**
     * NcrRow 行模型。
     */
    public record NcrRow(String id, String ncrNo, String inspectionId, String inspectionNo, String orderId,
                  String orderNo, String materialId, String materialCode, String materialName,
                  String batchNo, BigDecimal defectQty, String defectType, String defectDesc,
                  String severity, String disposition, String status, String owner,
                  String raisedBy, Timestamp raisedAt, String disposedBy, Timestamp disposedAt,
                  Timestamp closedAt, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * EightDRow 行模型。
     */
    public record EightDRow(String id, String reportNo, String ncrId, String ncrNo, String title,
                     String teamLeader, String teamMembers, String d1, String d2, String d3,
                     String d4, String d5, String d6, String d7, String d8, String status,
                     Timestamp openedAt, Timestamp closedAt, String createdBy,
                     Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * TraceRow 行模型。
     */
    public record TraceRow(String id, String traceNo, String traceType, String refNo, String orderId,
                    String orderNo, String materialId, String materialCode, Integer operationSeq,
                    String batchNo, String serialNo, String parentRef, String eventType,
                    BigDecimal quantity, Timestamp occurredAt, String remark) {
    }

    /**
     * SpcRow 行模型。
     */
    public record SpcRow(String id, String chartType, String itemName, String materialCode, String batchNo,
                  int subgroupNo, String sampleValues, int sampleSize, BigDecimal meanValue,
                  BigDecimal rangeValue, BigDecimal stdDev, BigDecimal ucl, BigDecimal lcl,
                  BigDecimal cl, Timestamp measuredAt, String recordedBy) {
    }

    // ---------------------------------------------------------------- MOM-04 设备与 TPM

    /**
     * EquipmentRow 行模型。
     */
    public record EquipmentRow(String id, String equipmentNo, String name, String eamAssetId,
                        String eamAssetNo, String equipmentType, String model, String spec,
                        String plantId, String workCenterId, String workCenterCode, String location,
                        String status, LocalDate commissionedDate, String remark,
                        Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * CheckPlanRow 行模型。
     */
    public record CheckPlanRow(String id, String planNo, String equipmentId, String equipmentNo,
                        String planType, String name, int cycleDays, BigDecimal standardMinutes,
                        String items, LocalDate nextDueDate, String assignee, String status,
                        String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * CheckTaskRow 行模型。
     */
    public record CheckTaskRow(String id, String taskNo, String planId, String equipmentId,
                        String equipmentNo, String planType, LocalDate plannedDate, String status,
                        String result, String executor, Timestamp executedAt,
                        BigDecimal consumedMinutes, String remark, Timestamp createdAt,
                        Timestamp updatedAt) {
    }

    /**
     * MaintenanceRow 行模型。
     */
    public record MaintenanceRow(String id, String orderNo, String equipmentId, String equipmentNo,
                          String maintenanceType, String priority, String faultDesc, String status,
                          String reportedBy, Timestamp reportedAt, String assignedTo,
                          Timestamp startedAt, Timestamp completedAt, BigDecimal downtimeMinutes,
                          String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * SpareIssueRow 行模型。
     */
    public record SpareIssueRow(String id, String issueNo, String maintenanceOrderId, String equipmentId,
                         String eamAssetId, String scmMaterialId, String materialCode,
                         String materialName, String warehouseId, BigDecimal quantity, String unit,
                         String status, String issuedBy, Timestamp issuedAt, String remark) {
    }

    /**
     * DowntimeRow 行模型。
     */
    public record DowntimeRow(String id, String equipmentId, String equipmentNo,
                       String maintenanceOrderId, String orderId, String downtimeType,
                       String reasonCode, String reason, Timestamp startAt, Timestamp endAt,
                       BigDecimal minutes, String recordedBy, Timestamp recordedAt, String remark) {
    }

    /**
     * IotRow 行模型。
     */
    public record IotRow(String id, String equipmentId, String equipmentNo, String metric,
                  BigDecimal metricValue, String unit, String quality, String source,
                  Timestamp collectedAt) {
    }

    public static final RowMapper<TeamRow> TEAM_MAPPER = (rs, i) -> new TeamRow(
            rs.getString("id"), rs.getString("plant_id"), rs.getString("workshop_id"),
            rs.getString("code"), rs.getString("name"), rs.getString("leader"),
            rs.getString("shift"), rs.getString("status"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<WorkstationRow> WORKSTATION_MAPPER = (rs, i) -> new WorkstationRow(
            rs.getString("id"), rs.getString("plant_id"), rs.getString("workshop_id"),
            rs.getString("work_center_id"), rs.getString("team_id"), rs.getString("equipment_id"),
            rs.getString("code"), rs.getString("name"), rs.getString("status"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<DispatchRow> DISPATCH_MAPPER = (rs, i) -> new DispatchRow(
            rs.getString("id"), rs.getString("dispatch_no"), rs.getString("order_id"),
            rs.getString("order_no"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getInt("operation_seq"),
            rs.getString("operation_code"), rs.getString("operation_name"),
            rs.getString("work_center_id"), rs.getString("work_center_code"),
            rs.getString("work_center_name"), rs.getString("workstation_id"),
            rs.getString("workstation_code"), rs.getString("team_id"), rs.getString("team_code"),
            rs.getString("assigned_to"), rs.getBigDecimal("planned_qty"),
            rs.getBigDecimal("good_qty"), rs.getBigDecimal("defect_qty"),
            rs.getBigDecimal("run_minutes_per_unit"), rs.getString("status"),
            rs.getTimestamp("planned_start"), rs.getTimestamp("planned_end"),
            rs.getString("dispatched_by"), rs.getTimestamp("dispatched_at"),
            rs.getTimestamp("started_at"), rs.getTimestamp("completed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ReportRow> REPORT_MAPPER = (rs, i) -> new ReportRow(
            rs.getString("id"), rs.getString("report_no"), rs.getString("dispatch_id"),
            rs.getString("order_id"), rs.getString("order_no"), rs.getInt("operation_seq"),
            rs.getString("operation_code"), rs.getString("operation_name"),
            rs.getString("workstation_id"), rs.getString("team_id"), rs.getString("equipment_id"),
            rs.getString("batch_no"), rs.getBigDecimal("good_qty"), rs.getBigDecimal("defect_qty"),
            rs.getBigDecimal("rework_qty"), rs.getBigDecimal("labor_minutes"),
            rs.getBigDecimal("standard_minutes"), rs.getString("shift"),
            rs.getString("defect_reason"), rs.getString("reported_by"),
            rs.getTimestamp("reported_at"), rs.getString("remark"));

    public static final RowMapper<WipRow> WIP_MAPPER = (rs, i) -> new WipRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("order_no"),
            rs.getInt("operation_seq"), rs.getString("operation_code"),
            rs.getString("workstation_id"), rs.getString("batch_no"),
            rs.getBigDecimal("input_qty"), rs.getBigDecimal("good_qty"),
            rs.getBigDecimal("defect_qty"), rs.getBigDecimal("wip_qty"), rs.getString("status"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<BarcodeRow> BARCODE_MAPPER = (rs, i) -> new BarcodeRow(
            rs.getString("id"), rs.getString("barcode"), rs.getString("barcode_type"),
            rs.getString("order_id"), rs.getString("order_no"), rs.getString("batch_no"),
            (Integer) rs.getObject("operation_seq"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getBigDecimal("quantity"), rs.getString("status"),
            rs.getTimestamp("printed_at"), rs.getTimestamp("created_at"));

    public static final RowMapper<AndonRow> ANDON_MAPPER = (rs, i) -> new AndonRow(
            rs.getString("id"), rs.getString("call_no"), rs.getString("order_id"),
            rs.getString("order_no"), rs.getString("dispatch_id"),
            rs.getString("workstation_id"), rs.getString("work_center_id"),
            rs.getString("call_type"), rs.getString("call_level"), rs.getString("description"),
            rs.getString("status"), rs.getString("raised_by"), rs.getTimestamp("raised_at"),
            rs.getString("responded_by"), rs.getTimestamp("responded_at"),
            rs.getString("resolved_by"), rs.getTimestamp("resolved_at"),
            rs.getString("resolution"));

    public static final RowMapper<SamplingPlanRow> SAMPLING_PLAN_MAPPER =
            (rs, i) -> new SamplingPlanRow(rs.getString("id"), rs.getString("plan_no"),
                    rs.getString("name"), rs.getString("inspection_type"),
                    rs.getInt("lot_size_min"), rs.getInt("lot_size_max"),
                    rs.getInt("sample_size"), rs.getBigDecimal("aql"), rs.getInt("accept_qty"),
                    rs.getInt("reject_qty"), rs.getString("status"), rs.getString("remark"),
                    rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<InspectionRow> INSPECTION_MAPPER = (rs, i) -> new InspectionRow(
            rs.getString("id"), rs.getString("inspection_no"), rs.getString("inspection_type"),
            rs.getString("order_id"), rs.getString("order_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("batch_no"),
            rs.getString("serial_no"), rs.getString("sampling_plan_id"),
            rs.getBigDecimal("lot_qty"), rs.getInt("sample_qty"), rs.getInt("defect_qty"),
            rs.getString("result"), rs.getString("status"), rs.getString("inspector"),
            rs.getTimestamp("inspected_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<InspectionItemRow> INSPECTION_ITEM_MAPPER =
            (rs, i) -> new InspectionItemRow(rs.getString("id"), rs.getString("inspection_id"),
                    rs.getInt("item_no"), rs.getString("item_name"), rs.getString("item_type"),
                    rs.getString("standard_value"), rs.getString("measured_value"),
                    rs.getInt("sample_qty"), rs.getInt("defect_qty"), rs.getString("result"),
                    rs.getString("remark"));

    public static final RowMapper<NcrRow> NCR_MAPPER = (rs, i) -> new NcrRow(
            rs.getString("id"), rs.getString("ncr_no"), rs.getString("inspection_id"),
            rs.getString("inspection_no"), rs.getString("order_id"), rs.getString("order_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("batch_no"), rs.getBigDecimal("defect_qty"),
            rs.getString("defect_type"), rs.getString("defect_desc"), rs.getString("severity"),
            rs.getString("disposition"), rs.getString("status"), rs.getString("owner"),
            rs.getString("raised_by"), rs.getTimestamp("raised_at"), rs.getString("disposed_by"),
            rs.getTimestamp("disposed_at"), rs.getTimestamp("closed_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<EightDRow> EIGHTD_MAPPER = (rs, i) -> new EightDRow(
            rs.getString("id"), rs.getString("report_no"), rs.getString("ncr_id"),
            rs.getString("ncr_no"), rs.getString("title"), rs.getString("team_leader"),
            rs.getString("team_members"), rs.getString("d1_content"), rs.getString("d2_content"),
            rs.getString("d3_content"), rs.getString("d4_content"), rs.getString("d5_content"),
            rs.getString("d6_content"), rs.getString("d7_content"), rs.getString("d8_content"),
            rs.getString("status"), rs.getTimestamp("opened_at"), rs.getTimestamp("closed_at"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<TraceRow> TRACE_MAPPER = (rs, i) -> new TraceRow(
            rs.getString("id"), rs.getString("trace_no"), rs.getString("trace_type"),
            rs.getString("ref_no"), rs.getString("order_id"), rs.getString("order_no"),
            rs.getString("material_id"), rs.getString("material_code"),
            (Integer) rs.getObject("operation_seq"), rs.getString("batch_no"),
            rs.getString("serial_no"), rs.getString("parent_ref"), rs.getString("event_type"),
            rs.getBigDecimal("quantity"), rs.getTimestamp("occurred_at"), rs.getString("remark"));

    public static final RowMapper<SpcRow> SPC_MAPPER = (rs, i) -> new SpcRow(
            rs.getString("id"), rs.getString("chart_type"), rs.getString("item_name"),
            rs.getString("material_code"), rs.getString("batch_no"), rs.getInt("subgroup_no"),
            rs.getString("sample_values"), rs.getInt("sample_size"),
            rs.getBigDecimal("mean_value"), rs.getBigDecimal("range_value"),
            rs.getBigDecimal("std_dev"), rs.getBigDecimal("ucl"), rs.getBigDecimal("lcl"),
            rs.getBigDecimal("cl"), rs.getTimestamp("measured_at"), rs.getString("recorded_by"));

    public static final RowMapper<EquipmentRow> EQUIPMENT_MAPPER = (rs, i) -> new EquipmentRow(
            rs.getString("id"), rs.getString("equipment_no"), rs.getString("name"),
            rs.getString("eam_asset_id"), rs.getString("eam_asset_no"),
            rs.getString("equipment_type"), rs.getString("model"), rs.getString("spec"),
            rs.getString("plant_id"), rs.getString("work_center_id"),
            rs.getString("work_center_code"), rs.getString("location"), rs.getString("status"),
            localDate(rs.getDate("commissioned_date")), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<CheckPlanRow> CHECK_PLAN_MAPPER = (rs, i) -> new CheckPlanRow(
            rs.getString("id"), rs.getString("plan_no"), rs.getString("equipment_id"),
            rs.getString("equipment_no"), rs.getString("plan_type"), rs.getString("name"),
            rs.getInt("cycle_days"), rs.getBigDecimal("standard_minutes"), rs.getString("items"),
            localDate(rs.getDate("next_due_date")), rs.getString("assignee"), rs.getString("status"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<CheckTaskRow> CHECK_TASK_MAPPER = (rs, i) -> new CheckTaskRow(
            rs.getString("id"), rs.getString("task_no"), rs.getString("plan_id"),
            rs.getString("equipment_id"), rs.getString("equipment_no"), rs.getString("plan_type"),
            localDate(rs.getDate("planned_date")), rs.getString("status"), rs.getString("result"),
            rs.getString("executor"), rs.getTimestamp("executed_at"),
            rs.getBigDecimal("consumed_minutes"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<MaintenanceRow> MAINTENANCE_MAPPER = (rs, i) -> new MaintenanceRow(
            rs.getString("id"), rs.getString("order_no"), rs.getString("equipment_id"),
            rs.getString("equipment_no"), rs.getString("maintenance_type"), rs.getString("priority"),
            rs.getString("fault_desc"), rs.getString("status"), rs.getString("reported_by"),
            rs.getTimestamp("reported_at"), rs.getString("assigned_to"),
            rs.getTimestamp("started_at"), rs.getTimestamp("completed_at"),
            rs.getBigDecimal("downtime_minutes"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<SpareIssueRow> SPARE_ISSUE_MAPPER = (rs, i) -> new SpareIssueRow(
            rs.getString("id"), rs.getString("issue_no"), rs.getString("maintenance_order_id"),
            rs.getString("equipment_id"), rs.getString("eam_asset_id"),
            rs.getString("scm_material_id"), rs.getString("material_code"),
            rs.getString("material_name"), rs.getString("warehouse_id"),
            rs.getBigDecimal("quantity"), rs.getString("unit"), rs.getString("status"),
            rs.getString("issued_by"), rs.getTimestamp("issued_at"), rs.getString("remark"));

    public static final RowMapper<DowntimeRow> DOWNTIME_MAPPER = (rs, i) -> new DowntimeRow(
            rs.getString("id"), rs.getString("equipment_id"), rs.getString("equipment_no"),
            rs.getString("maintenance_order_id"), rs.getString("order_id"),
            rs.getString("downtime_type"), rs.getString("reason_code"), rs.getString("reason"),
            rs.getTimestamp("start_at"), rs.getTimestamp("end_at"), rs.getBigDecimal("minutes"),
            rs.getString("recorded_by"), rs.getTimestamp("recorded_at"), rs.getString("remark"));

    public static final RowMapper<IotRow> IOT_MAPPER = (rs, i) -> new IotRow(
            rs.getString("id"), rs.getString("equipment_id"), rs.getString("equipment_no"),
            rs.getString("metric"), rs.getBigDecimal("metric_value"), rs.getString("unit"),
            rs.getString("quality"), rs.getString("source"), rs.getTimestamp("collected_at"));

    // ---------------------------------------------------------------- MOM-V01 制造成本核算

    /**
     * CostStandardRow 行模型。
     */
    public record CostStandardRow(String id, String standardNo, String materialId, String materialCode,
                           String materialName, String plantId, String periodNo, int version,
                           String status, String source, BigDecimal baseQty,
                           BigDecimal materialCost, BigDecimal laborCost,
                           BigDecimal overheadCost, BigDecimal totalCost, String currency,
                           String description, String createdBy, String releasedBy,
                           Timestamp releasedAt, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * CostStandardLineRow 行模型。
     */
    public record CostStandardLineRow(String id, String standardId, int lineNo, String element,
                               String costObject, String componentMaterialId,
                               String componentMaterialCode, Integer operationSeq,
                               String operationCode, String workCenterId, BigDecimal quantity,
                               BigDecimal rate, BigDecimal amount, String unit, String remark) {
    }

    /**
     * CostCollectRow 行模型。
     */
    public record CostCollectRow(String id, String collectNo, String orderId, String orderNo,
                          String materialId, String materialCode, String plantId, String periodNo,
                          String element, String sourceType, String sourceRef,
                          String componentMaterialId, String componentMaterialCode,
                          BigDecimal quantity, String unit, BigDecimal rate, BigDecimal amount,
                          String currency, String collectedBy, Timestamp collectedAt,
                          String remark, Timestamp createdAt) {
    }

    /**
     * CostRunRow 行模型。
     */
    public record CostRunRow(String id, String runNo, String periodNo, String plantId, String status,
                      int orderCount, BigDecimal totalActual, BigDecimal totalStandard,
                      BigDecimal totalVariance, BigDecimal totalTransferred,
                      BigDecimal totalClosingWip, String currency, String runBy, Timestamp runAt,
                      String remark) {
    }

    /**
     * CostSettlementRow 行模型。
     */
    public record CostSettlementRow(String id, String runId, String orderId, String orderNo,
                             String materialId, String materialCode, String plantId,
                             String periodNo, BigDecimal orderQty, BigDecimal completedQty,
                             BigDecimal openingWip, BigDecimal openingMaterial,
                             BigDecimal openingLabor, BigDecimal openingOverhead,
                             BigDecimal openingMaterialQty, BigDecimal openingLaborQty,
                             BigDecimal openingOverheadQty,
                             BigDecimal actualMaterial, BigDecimal actualLabor,
                             BigDecimal actualOverhead, BigDecimal actualMaterialQty,
                             BigDecimal actualLaborQty, BigDecimal actualOverheadQty,
                             BigDecimal actualTotal,
                             BigDecimal standardMaterial, BigDecimal standardLabor,
                             BigDecimal standardOverhead, BigDecimal standardTotal,
                             BigDecimal transferredMaterial, BigDecimal transferredLabor,
                             BigDecimal transferredOverhead, BigDecimal transferredCost,
                             BigDecimal closingWip, BigDecimal closingMaterial,
                             BigDecimal closingLabor, BigDecimal closingOverhead,
                             BigDecimal closingMaterialQty, BigDecimal closingLaborQty,
                             BigDecimal closingOverheadQty,
                             BigDecimal unitCost, BigDecimal varianceTotal, String standardId,
                             String status, Timestamp createdAt) {
    }

    /**
     * CostVarianceRow 行模型。
     */
    public record CostVarianceRow(String id, String settlementId, String runId, String orderId,
                           String orderNo, String periodNo, String element, String varianceType,
                           BigDecimal actualQty, BigDecimal standardQty, BigDecimal actualRate,
                           BigDecimal standardRate, BigDecimal amount, boolean favorable,
                           String remark) {
    }

    /**
     * WipBalanceRow 行模型。
     */
    public record WipBalanceRow(String id, String orderId, String orderNo, String materialId,
                         String materialCode, String plantId, String periodNo,
                         BigDecimal openingWip, BigDecimal openingMaterial,
                         BigDecimal openingLabor, BigDecimal openingOverhead,
                         BigDecimal openingMaterialQty, BigDecimal openingLaborQty,
                         BigDecimal openingOverheadQty,
                         BigDecimal currentMaterial, BigDecimal currentLabor,
                         BigDecimal currentOverhead, BigDecimal currentMaterialQty,
                         BigDecimal currentLaborQty, BigDecimal currentOverheadQty,
                         BigDecimal currentTotal,
                         BigDecimal transferredMaterial, BigDecimal transferredLabor,
                         BigDecimal transferredOverhead, BigDecimal transferredCost,
                         BigDecimal closingWip, BigDecimal closingMaterial,
                         BigDecimal closingLabor, BigDecimal closingOverhead,
                         BigDecimal closingMaterialQty, BigDecimal closingLaborQty,
                         BigDecimal closingOverheadQty, String status,
                         String runId, Timestamp updatedAt) {
    }

    public static final RowMapper<CostStandardRow> COST_STANDARD_MAPPER = (rs, i) -> new CostStandardRow(
            rs.getString("id"), rs.getString("standard_no"), rs.getString("material_id"),
            rs.getString("material_code"), rs.getString("material_name"), rs.getString("plant_id"),
            rs.getString("period_no"), rs.getInt("version"), rs.getString("status"),
            rs.getString("source"), rs.getBigDecimal("base_qty"),
            rs.getBigDecimal("material_cost"), rs.getBigDecimal("labor_cost"),
            rs.getBigDecimal("overhead_cost"), rs.getBigDecimal("total_cost"),
            rs.getString("currency"), rs.getString("description"), rs.getString("created_by"),
            rs.getString("released_by"), rs.getTimestamp("released_at"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<CostStandardLineRow> COST_STANDARD_LINE_MAPPER =
            (rs, i) -> new CostStandardLineRow(rs.getString("id"), rs.getString("standard_id"),
                    rs.getInt("line_no"), rs.getString("element"), rs.getString("cost_object"),
                    rs.getString("component_material_id"),
                    rs.getString("component_material_code"),
                    (Integer) rs.getObject("operation_seq"), rs.getString("operation_code"),
                    rs.getString("work_center_id"), rs.getBigDecimal("quantity"),
                    rs.getBigDecimal("rate"), rs.getBigDecimal("amount"), rs.getString("unit"),
                    rs.getString("remark"));

    public static final RowMapper<CostCollectRow> COST_COLLECT_MAPPER = (rs, i) -> new CostCollectRow(
            rs.getString("id"), rs.getString("collect_no"), rs.getString("order_id"),
            rs.getString("order_no"), rs.getString("material_id"), rs.getString("material_code"),
            rs.getString("plant_id"), rs.getString("period_no"), rs.getString("element"),
            rs.getString("source_type"), rs.getString("source_ref"),
            rs.getString("component_material_id"), rs.getString("component_material_code"),
            rs.getBigDecimal("quantity"), rs.getString("unit"), rs.getBigDecimal("rate"),
            rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("collected_by"),
            rs.getTimestamp("collected_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<CostRunRow> COST_RUN_MAPPER = (rs, i) -> new CostRunRow(
            rs.getString("id"), rs.getString("run_no"), rs.getString("period_no"),
            rs.getString("plant_id"), rs.getString("status"), rs.getInt("order_count"),
            rs.getBigDecimal("total_actual"), rs.getBigDecimal("total_standard"),
            rs.getBigDecimal("total_variance"), rs.getBigDecimal("total_transferred"),
            rs.getBigDecimal("total_closing_wip"), rs.getString("currency"),
            rs.getString("run_by"), rs.getTimestamp("run_at"), rs.getString("remark"));

    public static final RowMapper<CostSettlementRow> COST_SETTLEMENT_MAPPER =
            (rs, i) -> new CostSettlementRow(rs.getString("id"), rs.getString("run_id"),
                    rs.getString("order_id"), rs.getString("order_no"),
                    rs.getString("material_id"), rs.getString("material_code"),
                    rs.getString("plant_id"), rs.getString("period_no"),
                    rs.getBigDecimal("order_qty"), rs.getBigDecimal("completed_qty"),
                    rs.getBigDecimal("opening_wip"), rs.getBigDecimal("opening_material"),
                    rs.getBigDecimal("opening_labor"), rs.getBigDecimal("opening_overhead"),
                    rs.getBigDecimal("opening_material_qty"),
                    rs.getBigDecimal("opening_labor_qty"),
                    rs.getBigDecimal("opening_overhead_qty"),
                    rs.getBigDecimal("actual_material"), rs.getBigDecimal("actual_labor"),
                    rs.getBigDecimal("actual_overhead"), rs.getBigDecimal("actual_material_qty"),
                    rs.getBigDecimal("actual_labor_qty"),
                    rs.getBigDecimal("actual_overhead_qty"),
                    rs.getBigDecimal("actual_total"),
                    rs.getBigDecimal("standard_material"), rs.getBigDecimal("standard_labor"),
                    rs.getBigDecimal("standard_overhead"), rs.getBigDecimal("standard_total"),
                    rs.getBigDecimal("transferred_material"),
                    rs.getBigDecimal("transferred_labor"),
                    rs.getBigDecimal("transferred_overhead"),
                    rs.getBigDecimal("transferred_cost"), rs.getBigDecimal("closing_wip"),
                    rs.getBigDecimal("closing_material"), rs.getBigDecimal("closing_labor"),
                    rs.getBigDecimal("closing_overhead"),
                    rs.getBigDecimal("closing_material_qty"),
                    rs.getBigDecimal("closing_labor_qty"),
                    rs.getBigDecimal("closing_overhead_qty"), rs.getBigDecimal("unit_cost"),
                    rs.getBigDecimal("variance_total"), rs.getString("standard_id"),
                    rs.getString("status"), rs.getTimestamp("created_at"));

    public static final RowMapper<CostVarianceRow> COST_VARIANCE_MAPPER = (rs, i) -> new CostVarianceRow(
            rs.getString("id"), rs.getString("settlement_id"), rs.getString("run_id"),
            rs.getString("order_id"), rs.getString("order_no"), rs.getString("period_no"),
            rs.getString("element"), rs.getString("variance_type"),
            rs.getBigDecimal("actual_qty"), rs.getBigDecimal("standard_qty"),
            rs.getBigDecimal("actual_rate"), rs.getBigDecimal("standard_rate"),
            rs.getBigDecimal("amount"), rs.getBoolean("favorable"), rs.getString("remark"));

    public static final RowMapper<WipBalanceRow> WIP_BALANCE_MAPPER = (rs, i) -> new WipBalanceRow(
            rs.getString("id"), rs.getString("order_id"), rs.getString("order_no"),
            rs.getString("material_id"), rs.getString("material_code"), rs.getString("plant_id"),
            rs.getString("period_no"), rs.getBigDecimal("opening_wip"),
            rs.getBigDecimal("opening_material"), rs.getBigDecimal("opening_labor"),
            rs.getBigDecimal("opening_overhead"), rs.getBigDecimal("opening_material_qty"),
            rs.getBigDecimal("opening_labor_qty"), rs.getBigDecimal("opening_overhead_qty"),
            rs.getBigDecimal("current_material"), rs.getBigDecimal("current_labor"),
            rs.getBigDecimal("current_overhead"), rs.getBigDecimal("current_material_qty"),
            rs.getBigDecimal("current_labor_qty"), rs.getBigDecimal("current_overhead_qty"),
            rs.getBigDecimal("current_total"), rs.getBigDecimal("transferred_material"),
            rs.getBigDecimal("transferred_labor"), rs.getBigDecimal("transferred_overhead"),
            rs.getBigDecimal("transferred_cost"), rs.getBigDecimal("closing_wip"),
            rs.getBigDecimal("closing_material"), rs.getBigDecimal("closing_labor"),
            rs.getBigDecimal("closing_overhead"), rs.getBigDecimal("closing_material_qty"),
            rs.getBigDecimal("closing_labor_qty"), rs.getBigDecimal("closing_overhead_qty"),
            rs.getString("status"), rs.getString("run_id"), rs.getTimestamp("updated_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}

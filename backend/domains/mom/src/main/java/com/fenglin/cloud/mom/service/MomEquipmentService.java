package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.CheckPlanRow;
import com.fenglin.cloud.mom.dao.MomRepository.CheckTaskRow;
import com.fenglin.cloud.mom.dao.MomRepository.DowntimeRow;
import com.fenglin.cloud.mom.dao.MomRepository.EquipmentRow;
import com.fenglin.cloud.mom.dao.MomRepository.IotRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaintenanceRow;
import com.fenglin.cloud.mom.dao.MomRepository.ReportRow;
import com.fenglin.cloud.mom.dao.MomRepository.SpareIssueRow;
import com.fenglin.cloud.mom.dto.MomDtos.CheckPlan;
import com.fenglin.cloud.mom.dto.MomDtos.CheckPlanRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTask;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTaskRequest;
import com.fenglin.cloud.mom.dto.MomDtos.CheckTaskResultRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Equipment;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentDowntime;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentDowntimeRequest;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentOee;
import com.fenglin.cloud.mom.dto.MomDtos.EquipmentRequest;
import com.fenglin.cloud.mom.dto.MomDtos.IotReading;
import com.fenglin.cloud.mom.dto.MomDtos.IotReadingRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceCompleteRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceOrder;
import com.fenglin.cloud.mom.dto.MomDtos.MaintenanceOrderRequest;
import com.fenglin.cloud.mom.dto.MomDtos.SparePartIssue;
import com.fenglin.cloud.mom.dto.MomDtos.SparePartIssueRequest;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-04 设备与 TPM：设备台账（仅关联 EAM 资产 id）、点检与保养计划/任务、维修工单、
 * 备件领用（引用 SCM 物料 id）、停机记录与 OEE、IoT 采集数据接入。
 *
 * <p>资产金额/折旧等主数据仍归 EAM，备件主数据仍归 SCM，本域只保存设备运行属性与业务单据；
 * 停机记录经事务性 Outbox 投递 {@code fl.mom.equipment.downtime.v1}。</p>
 */
@Service
public class MomEquipmentService {

    private static final BigDecimal MINUTES_PER_DAY = new BigDecimal("480");

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomEquipmentService(JdbcTemplate jdbc, MomSequence sequence,
                               MomMasterDataService masterData,
                               DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 设备台账

    public List<Equipment> equipmentList(String keyword, String status, String plantId,
                                         String workCenterId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, equipment_no, name, eam_asset_id, eam_asset_no, "
                + "equipment_type, model, spec, plant_id, work_center_id, work_center_code, location, status, "
                + "commissioned_date, remark, created_at, updated_at FROM mom_equipment WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (workCenterId != null && !workCenterId.isBlank()) {
            sql.append(" AND work_center_id = ?");
            args.add(workCenterId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(equipment_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(eam_asset_id) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY equipment_no");
        return jdbc.query(sql.toString(), MomRepository.EQUIPMENT_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toEquipment).toList();
    }

    /**
     * 处理相关数据，入参依次为equipmentId 入参。
     *
     * @param equipmentId equipmentId 入参
     *
     * @return 相关数据
     */
    public Equipment equipment(String equipmentId) {
        return toEquipment(requireEquipment(MomSupport.requireTenant(), equipmentId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Equipment createEquipment(EquipmentRequest request) {
        String tenantId = MomSupport.requireTenant();
        String equipmentNo = MomSupport.requireText(request.equipmentNo(), "设备编号");
        String eamAssetId = MomSupport.requireText(request.eamAssetId(), "EAM 资产 ID");
        Integer duplicated = jdbc.queryForObject("SELECT COUNT(*) FROM mom_equipment"
                        + " WHERE tenant_id = ? AND (equipment_no = ? OR eam_asset_id = ?)",
                Integer.class, tenantId, equipmentNo, eamAssetId);
        if (duplicated != null && duplicated > 0) {
            throw MomSupport.conflict("设备编号或 EAM 资产已存在：" + equipmentNo);
        }
        var plant = masterData.requirePlant(tenantId,
                MomSupport.requireText(request.plantId(), "所属工厂"));
        var workCenter = request.workCenterId() == null || request.workCenterId().isBlank() ? null
                : masterData.requireWorkCenter(tenantId, request.workCenterId().trim());
        String id = MomSupport.id("eq");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_equipment (id, tenant_id, equipment_no, name, eam_asset_id,
                    eam_asset_no, equipment_type, model, spec, plant_id, work_center_id,
                    work_center_code, location, status, commissioned_date, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, equipmentNo, MomSupport.requireText(request.name(), "设备名称"),
                eamAssetId, MomSupport.trimToNull(request.eamAssetNo()),
                MomSupport.enumValue(request.equipmentType(), MomSupport.EQUIPMENT_TYPES,
                        "设备类型", "MACHINE"),
                MomSupport.trimToNull(request.model()), MomSupport.trimToNull(request.spec()),
                plant.id(), workCenter == null ? null : workCenter.id(),
                workCenter == null ? null : workCenter.code(),
                MomSupport.trimToNull(request.location()),
                MomSupport.enumValue(request.status(), MomSupport.EQUIPMENT_STATUSES, "设备状态",
                        "IDLE"),
                request.commissionedDate() == null ? null
                        : Date.valueOf(MomSupport.date(request.commissionedDate(),
                        "投运日期", LocalDate.now())),
                MomSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "MOM_EQUIPMENT_CREATE", id, "新增设备 " + equipmentNo);
        return toEquipment(requireEquipment(tenantId, id));
    }

    // ---------------------------------------------------------------- 点检 / 保养

    /**
     * 校验相关数据，入参依次为equipmentId 入参、planType 入参、状态。
     *
     * @param equipmentId equipmentId 入参
     *
     * @param planType planType 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<CheckPlan> checkPlans(String equipmentId, String planType, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plan_no, equipment_id, equipment_no, plan_type, "
                + "name, cycle_days, standard_minutes, items, next_due_date, assignee, status, remark, created_at, "
                + "updated_at FROM mom_equipment_check_plan"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        if (planType != null && !planType.isBlank()) {
            sql.append(" AND plan_type = ?");
            args.add(planType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY plan_no");
        return jdbc.query(sql.toString(), MomRepository.CHECK_PLAN_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toCheckPlan).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CheckPlan createCheckPlan(CheckPlanRequest request) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId,
                MomSupport.requireText(request.equipmentId(), "设备"));
        String planNo = sequence.next(tenantId, request.planType() != null
                && "MAINTENANCE".equalsIgnoreCase(request.planType().trim()) ? "MT" : "CK");
        String id = MomSupport.id("ckp");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_equipment_check_plan (id, tenant_id, plan_no, equipment_id,
                    equipment_no, plan_type, name, cycle_days, standard_minutes, items,
                    next_due_date, assignee, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, planNo, equipment.id(), equipment.equipmentNo(),
                MomSupport.enumValue(request.planType(), MomSupport.CHECK_PLAN_TYPES, "计划类型",
                        "CHECK"),
                MomSupport.requireText(request.name(), "计划名称"),
                MomSupport.intValue(request.cycleDays(), 30, "周期天数", 1, 3650),
                MomSupport.minutes(request.standardMinutes() == null
                        ? new BigDecimal("30") : request.standardMinutes()),
                MomSupport.trimToNull(request.items()),
                request.nextDueDate() == null ? Date.valueOf(LocalDate.now().plusDays(7))
                        : Date.valueOf(MomSupport.date(request.nextDueDate(), "下次到期日",
                        LocalDate.now().plusDays(7))),
                MomSupport.trimToNull(request.assignee()),
                MomSupport.enumValue(request.status(), MomSupport.CHECK_PLAN_STATUSES, "计划状态",
                        "ACTIVE"),
                MomSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "MOM_CHECK_PLAN_CREATE", id, "创建点检/保养计划 " + planNo);
        return toCheckPlan(requireCheckPlan(tenantId, id));
    }

    /**
     * 校验相关数据，入参依次为equipmentId 入参、planId 入参、状态。
     *
     * @param equipmentId equipmentId 入参
     *
     * @param planId planId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<CheckTask> checkTasks(String equipmentId, String planId, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, task_no, plan_id, equipment_id, equipment_no, "
                + "plan_type, planned_date, status, result, executor, executed_at, consumed_minutes, remark, "
                + "created_at, updated_at FROM mom_equipment_check_task"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        if (planId != null && !planId.isBlank()) {
            sql.append(" AND plan_id = ?");
            args.add(planId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY planned_date, task_no");
        return jdbc.query(sql.toString(), MomRepository.CHECK_TASK_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toCheckTask).toList();
    }

    /**
     * 创建任务，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @Transactional
    public CheckTask createCheckTask(CheckTaskRequest request) {
        String tenantId = MomSupport.requireTenant();
        CheckPlanRow plan = requireCheckPlan(tenantId,
                MomSupport.requireText(request.planId(), "点检/保养计划"));
        if (!"ACTIVE".equals(plan.status())) {
            throw MomSupport.conflict("计划已暂停，不能生成任务：" + plan.planNo());
        }
        String taskNo = sequence.next(tenantId, "CT");
        String id = MomSupport.id("ckt");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_equipment_check_task (id, tenant_id, task_no, plan_id, equipment_id,
                    equipment_no, plan_type, planned_date, status, executor, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?)
                """, id, tenantId, taskNo, plan.id(), plan.equipmentId(), plan.equipmentNo(),
                plan.planType(),
                request.plannedDate() == null ? Date.valueOf(LocalDate.now())
                        : Date.valueOf(MomSupport.date(request.plannedDate(), "计划执行日期",
                        LocalDate.now())),
                MomSupport.trimToNull(request.executor()), MomSupport.trimToNull(request.remark()),
                now, now);
        return toCheckTask(requireCheckTask(tenantId, id));
    }

    /**
     * 执行任务，入参依次为任务、请求体。
     *
     * @param taskId 任务
     *
     * @param request 请求体
     *
     * @return 任务
     */
    @Transactional
    public CheckTask executeCheckTask(String taskId, CheckTaskResultRequest request) {
        String tenantId = MomSupport.requireTenant();
        CheckTaskRow row = requireCheckTask(tenantId, taskId);
        if (!"PENDING".equals(row.status()) && !"OVERDUE".equals(row.status())) {
            throw MomSupport.conflict("只有待执行的任务可以回填结果，当前状态：" + row.status());
        }
        CheckPlanRow plan = requireCheckPlan(tenantId, row.planId());
        String result = MomSupport.enumValue(request == null ? null : request.result(),
                MomSupport.CHECK_RESULTS, "点检结果", "OK");
        BigDecimal consumed = MomSupport.minutes(request != null && request.consumedMinutes() != null
                ? request.consumedMinutes() : plan.standardMinutes());
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_equipment_check_task SET status = 'DONE', result = ?, executor = ?,
                    executed_at = ?, consumed_minutes = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, result, MomSupport.operatorId(), now, consumed,
                request == null || request.remark() == null ? row.remark() : request.remark(),
                now, tenantId, taskId);
        jdbc.update("UPDATE mom_equipment_check_plan SET next_due_date = ?, updated_at = ?"
                        + " WHERE tenant_id = ? AND id = ?",
                Date.valueOf(row.plannedDate().plusDays(plan.cycleDays())), now, tenantId, plan.id());
        if ("NG".equals(result)) {
            jdbc.update("UPDATE mom_equipment SET status = 'FAULT', updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", now, tenantId, row.equipmentId());
        }
        audit(tenantId, "MOM_CHECK_TASK_EXECUTE", taskId,
                "执行" + MomSupport.planTypeLabel(row.planType()) + "任务 " + row.taskNo());
        return toCheckTask(requireCheckTask(tenantId, taskId));
    }

    // ---------------------------------------------------------------- 维修 / 备件

    /**
     * 处理相关数据，入参依次为状态、equipmentId 入参。
     *
     * @param status 状态
     *
     * @param equipmentId equipmentId 入参
     *
     * @return 相关数据
     */
    public List<MaintenanceOrder> maintenanceOrders(String status, String equipmentId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_no, equipment_id, equipment_no, "
                + "maintenance_type, priority, fault_desc, status, reported_by, reported_at, assigned_to, "
                + "started_at, completed_at, downtime_minutes, remark, created_at, "
                + "updated_at FROM mom_maintenance_order"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        sql.append(" ORDER BY reported_at DESC");
        return jdbc.query(sql.toString(), MomRepository.MAINTENANCE_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toMaintenance).toList();
    }

    /**
     * 创建订单，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public MaintenanceOrder createMaintenanceOrder(MaintenanceOrderRequest request) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId,
                MomSupport.requireText(request.equipmentId(), "设备"));
        String orderNo = sequence.next(tenantId, "MRO");
        String id = MomSupport.id("mro");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_maintenance_order (id, tenant_id, order_no, equipment_id,
                    equipment_no, maintenance_type, priority, fault_desc, status, reported_by,
                    reported_at, assigned_to, downtime_minutes, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, 0, ?, ?, ?)
                """, id, tenantId, orderNo, equipment.id(), equipment.equipmentNo(),
                MomSupport.enumValue(request.maintenanceType(), MomSupport.MAINTENANCE_TYPES,
                        "维修类型", "REPAIR"),
                MomSupport.enumValue(request.priority(), MomSupport.MAINTENANCE_PRIORITIES,
                        "优先级", "MEDIUM"),
                MomSupport.requireText(request.faultDesc(), "故障描述"),
                MomSupport.operatorId(), now, MomSupport.trimToNull(request.assignedTo()),
                MomSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "MOM_MAINTENANCE_CREATE", id, "创建维修工单 " + orderNo);
        return toMaintenance(requireMaintenance(tenantId, id));
    }

    /**
     * 启动相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    @Transactional
    public MaintenanceOrder startMaintenance(String orderId) {
        String tenantId = MomSupport.requireTenant();
        MaintenanceRow row = requireMaintenance(tenantId, orderId);
        if (!"OPEN".equals(row.status())) {
            throw MomSupport.conflict("只有待维修工单可以开工，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_maintenance_order SET status = 'IN_PROGRESS', started_at = ?,"
                + " updated_at = ? WHERE tenant_id = ? AND id = ?", now, now, tenantId, orderId);
        jdbc.update("UPDATE mom_equipment SET status = 'MAINTENANCE', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, row.equipmentId());
        audit(tenantId, "MOM_MAINTENANCE_START", orderId, "维修开工 " + row.orderNo());
        return toMaintenance(requireMaintenance(tenantId, orderId));
    }

    @Transactional
    public MaintenanceOrder completeMaintenance(String orderId,
                                                 MaintenanceCompleteRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaintenanceRow row = requireMaintenance(tenantId, orderId);
        if (!"IN_PROGRESS".equals(row.status())) {
            throw MomSupport.conflict("只有维修中的工单可以完工，当前状态：" + row.status());
        }
        BigDecimal downtime = MomSupport.minutes(request == null ? null
                : request.downtimeMinutes());
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_maintenance_order SET status = 'COMPLETED', completed_at = ?,
                    downtime_minutes = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, downtime,
                request == null || request.remark() == null ? row.remark() : request.remark(),
                now, tenantId, orderId);
        jdbc.update("UPDATE mom_equipment SET status = 'RUNNING', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, row.equipmentId());
        audit(tenantId, "MOM_MAINTENANCE_COMPLETE", orderId, "维修完工 " + row.orderNo());
        return toMaintenance(requireMaintenance(tenantId, orderId));
    }

    /**
     * 处理相关数据，入参依次为equipmentId 入参、订单。
     *
     * @param equipmentId equipmentId 入参
     *
     * @param maintenanceOrderId 订单
     *
     * @return 相关数据
     */
    public List<SparePartIssue> sparePartIssues(String equipmentId, String maintenanceOrderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, issue_no, maintenance_order_id, equipment_id, "
                + "eam_asset_id, scm_material_id, material_code, material_name, warehouse_id, quantity, unit, "
                + "status, issued_by, issued_at, remark, created_at FROM mom_spare_part_issue"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        if (maintenanceOrderId != null && !maintenanceOrderId.isBlank()) {
            sql.append(" AND maintenance_order_id = ?");
            args.add(maintenanceOrderId.trim());
        }
        sql.append(" ORDER BY issued_at DESC");
        return jdbc.query(sql.toString(), MomRepository.SPARE_ISSUE_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toSpareIssue).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SparePartIssue createSparePartIssue(SparePartIssueRequest request) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId,
                MomSupport.requireText(request.equipmentId(), "设备"));
        MaintenanceRow maintenance = request.maintenanceOrderId() == null
                || request.maintenanceOrderId().isBlank() ? null
                : requireMaintenance(tenantId, request.maintenanceOrderId().trim());
        if (maintenance != null && !maintenance.equipmentId().equals(equipment.id())) {
            throw ApiException.badRequest("维修工单与备件领用设备不一致");
        }
        String issueNo = sequence.next(tenantId, "SPI");
        String id = MomSupport.id("spi");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_spare_part_issue (id, tenant_id, issue_no, maintenance_order_id,
                    equipment_id, eam_asset_id, scm_material_id, material_code, material_name,
                    warehouse_id, quantity, unit, status, issued_by, issued_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?, ?)
                """, id, tenantId, issueNo,
                maintenance == null ? null : maintenance.id(), equipment.id(),
                equipment.eamAssetId(),
                MomSupport.requireText(request.scmMaterialId(), "SCM 备件物料 ID"),
                MomSupport.requireText(request.materialCode(), "备件编码"),
                MomSupport.trimToNull(request.materialName()),
                MomSupport.trimToNull(request.warehouseId()),
                MomSupport.positive(request.quantity(), "领用数量"),
                MomSupport.trimToNull(request.unit()), MomSupport.operatorId(), now,
                MomSupport.trimToNull(request.remark()), now);
        audit(tenantId, "MOM_SPARE_PART_ISSUE", id, "备件领用 " + issueNo);
        return toSpareIssue(requireSpareIssue(tenantId, id));
    }

    // ---------------------------------------------------------------- 停机 / OEE / IoT

    /**
     * 处理相关数据，入参依次为equipmentId 入参、起始时间、截止时间。
     *
     * @param equipmentId equipmentId 入参
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<EquipmentDowntime> downtimes(String equipmentId, String from, String to) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, equipment_id, equipment_no, "
                + "maintenance_order_id, order_id, downtime_type, reason_code, reason, start_at, end_at, minutes, "
                + "recorded_by, recorded_at, remark, created_at FROM mom_equipment_downtime"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        if (from != null && !from.isBlank()) {
            sql.append(" AND start_at >= ?");
            args.add(Timestamp.valueOf(MomSupport.date(from, "开始日期", LocalDate.now())
                    .atStartOfDay()));
        }
        if (to != null && !to.isBlank()) {
            sql.append(" AND end_at <= ?");
            args.add(Timestamp.valueOf(MomSupport.date(to, "结束日期", LocalDate.now())
                    .plusDays(1).atStartOfDay()));
        }
        sql.append(" ORDER BY start_at DESC");
        return jdbc.query(sql.toString(), MomRepository.DOWNTIME_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toDowntime).toList();
    }

    /**
     * 停机记录：按起止时间计算分钟数，并投递 {@code fl.mom.equipment.downtime.v1}。
     */
    @Transactional
    public EquipmentDowntime createDowntime(EquipmentDowntimeRequest request) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId,
                MomSupport.requireText(request.equipmentId(), "设备"));
        Timestamp start = MomSupport.timestamp(request.startAt(), "停机开始时间", null);
        Timestamp end = MomSupport.timestamp(request.endAt(), "停机结束时间", null);
        if (start == null || end == null) {
            throw ApiException.badRequest("停机开始与结束时间不能为空");
        }
        if (!end.after(start)) {
            throw ApiException.badRequest("停机结束时间必须晚于开始时间");
        }
        BigDecimal minutes = MomSupport.minutes(BigDecimal.valueOf(
                Duration.between(start.toInstant(), end.toInstant()).toMinutes()));
        String maintenanceOrderId = MomSupport.trimToNull(request.maintenanceOrderId());
        if (maintenanceOrderId != null) {
            requireMaintenance(tenantId, maintenanceOrderId);
        }
        String id = MomSupport.id("dt");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_equipment_downtime (id, tenant_id, equipment_id, equipment_no,
                    maintenance_order_id, order_id, downtime_type, reason_code, reason, start_at,
                    end_at, minutes, recorded_by, recorded_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, equipment.id(), equipment.equipmentNo(), maintenanceOrderId,
                MomSupport.trimToNull(request.orderId()),
                MomSupport.enumValue(request.downtimeType(), MomSupport.DOWNTIME_TYPES,
                        "停机类型", "UNPLANNED"),
                MomSupport.requireText(request.reasonCode(), "停机原因编码"),
                MomSupport.trimToNull(request.reason()), start, end, minutes,
                MomSupport.operatorId(), now, MomSupport.trimToNull(request.remark()), now);
        publishDowntime(tenantId, equipment, requireDowntime(tenantId, id), now);
        audit(tenantId, "MOM_DOWNTIME_RECORD", id, "停机记录 " + equipment.equipmentNo());
        return toDowntime(requireDowntime(tenantId, id));
    }

    /**
     * OEE：可用率 = 运行分钟 / 计划分钟；性能 = 标准工时 / 运行分钟；质量 = 良品 / 总产出。
     * 计划分钟按自然日 × 480 分钟估算，生产数据取报工记录中关联该设备的行。
     */
    public EquipmentOee oee(String equipmentId, String from, String to) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId, equipmentId);
        LocalDate fromDate = MomSupport.date(from, "开始日期", LocalDate.now());
        LocalDate toDate = MomSupport.date(to, "结束日期", fromDate);
        if (toDate.isBefore(fromDate)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        long days = ChronoUnit.DAYS.between(fromDate, toDate) + 1;
        BigDecimal planned = MINUTES_PER_DAY.multiply(BigDecimal.valueOf(days));
        BigDecimal downtime = jdbc.queryForObject("SELECT COALESCE(SUM(minutes), 0)"
                        + " FROM mom_equipment_downtime WHERE tenant_id = ? AND equipment_id = ?"
                        + " AND start_at >= ? AND end_at <= ?", BigDecimal.class, tenantId,
                equipmentId, Timestamp.valueOf(fromDate.atStartOfDay()),
                Timestamp.valueOf(toDate.plusDays(1).atStartOfDay()));
        if (downtime == null) {
            downtime = BigDecimal.ZERO;
        }
        BigDecimal run = planned.subtract(downtime).max(BigDecimal.ZERO);
        List<ReportRow> reports = jdbc.query("SELECT id, tenant_id, report_no, dispatch_id, order_id, order_no, "
                + "operation_seq, operation_code, operation_name, workstation_id, team_id, equipment_id, batch_no, "
                + "good_qty, defect_qty, rework_qty, labor_minutes, standard_minutes, shift, defect_reason, "
                + "reported_by, reported_at, remark, created_at FROM mom_production_report"
                        + " WHERE tenant_id = ? AND equipment_id = ? AND reported_at >= ?"
                        + " AND reported_at < ?", MomRepository.REPORT_MAPPER, tenantId,
                equipmentId, Timestamp.valueOf(fromDate.atStartOfDay()),
                Timestamp.valueOf(toDate.plusDays(1).atStartOfDay()));
        BigDecimal totalQty = BigDecimal.ZERO;
        BigDecimal goodQty = BigDecimal.ZERO;
        BigDecimal standard = BigDecimal.ZERO;
        for (ReportRow report : reports) {
            totalQty = totalQty.add(report.goodQty()).add(report.defectQty());
            goodQty = goodQty.add(report.goodQty());
            standard = standard.add(report.standardMinutes());
        }
        BigDecimal availability = ratio(run, planned);
        BigDecimal performance = ratio(standard, run).min(new BigDecimal("100.00"));
        BigDecimal quality = ratio(goodQty, totalQty);
        BigDecimal oee = availability.multiply(performance).multiply(quality)
                .divide(new BigDecimal("10000"), 2, RoundingMode.HALF_UP);
        return new EquipmentOee(equipment.id(), equipment.equipmentNo(), fromDate.toString(),
                toDate.toString(), planned, downtime, run, totalQty, goodQty, availability,
                performance, quality, oee);
    }

    /**
     * 处理相关数据，入参依次为equipmentId 入参、metric 入参、起始时间、截止时间。
     *
     * @param equipmentId equipmentId 入参
     *
     * @param metric metric 入参
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public List<IotReading> iotReadings(String equipmentId, String metric, String from, String to) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, equipment_id, equipment_no, metric, "
                + "metric_value, unit, quality, source, collected_at, "
                + "created_at FROM mom_iot_reading WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (equipmentId != null && !equipmentId.isBlank()) {
            sql.append(" AND equipment_id = ?");
            args.add(equipmentId.trim());
        }
        if (metric != null && !metric.isBlank()) {
            sql.append(" AND metric = ?");
            args.add(metric.trim());
        }
        if (from != null && !from.isBlank()) {
            sql.append(" AND collected_at >= ?");
            args.add(Timestamp.valueOf(MomSupport.date(from, "开始日期", LocalDate.now())
                    .atStartOfDay()));
        }
        if (to != null && !to.isBlank()) {
            sql.append(" AND collected_at < ?");
            args.add(Timestamp.valueOf(MomSupport.date(to, "结束日期", LocalDate.now())
                    .plusDays(1).atStartOfDay()));
        }
        sql.append(" ORDER BY collected_at DESC");
        return jdbc.query(sql.toString(), MomRepository.IOT_MAPPER, args.toArray()).stream()
                .map(MomEquipmentService::toIot).toList();
    }

    /**
     * IoT 采集数据接入：设备网关按点位上报，落库后可被 OEE 与预测性维护消费。
     */
    @Transactional
    public IotReading ingestIot(IotReadingRequest request) {
        String tenantId = MomSupport.requireTenant();
        EquipmentRow equipment = requireEquipment(tenantId,
                MomSupport.requireText(request.equipmentId(), "设备"));
        if (request.value() == null) {
            throw ApiException.badRequest("采集值不能为空");
        }
        Timestamp collectedAt = MomSupport.timestamp(request.collectedAt(), "采集时间",
                MomSupport.now());
        String id = MomSupport.id("iot");
        jdbc.update("""
                INSERT INTO mom_iot_reading (id, tenant_id, equipment_id, equipment_no, metric,
                    metric_value, unit, quality, source, collected_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, equipment.id(), equipment.equipmentNo(),
                MomSupport.requireText(request.metric(), "采集点位"),
                request.value().setScale(4, RoundingMode.HALF_UP),
                MomSupport.trimToNull(request.unit()),
                MomSupport.enumValue(request.quality(), MomSupport.QUALITY_FLAGS, "数据质量", "GOOD"),
                MomSupport.trimToNull(request.source()), collectedAt, MomSupport.now());
        return toIot(requireIot(tenantId, id));
    }

    // ---------------------------------------------------------------- 内部读写

    EquipmentRow requireEquipment(String tenantId, String equipmentId) {
        List<EquipmentRow> rows = jdbc.query("SELECT id, tenant_id, equipment_no, name, eam_asset_id, eam_asset_no, "
                + "equipment_type, model, spec, plant_id, work_center_id, work_center_code, location, status, "
                + "commissioned_date, remark, created_at, updated_at FROM mom_equipment"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.EQUIPMENT_MAPPER,
                tenantId, equipmentId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("设备不存在：" + equipmentId);
        }
        return rows.get(0);
    }

    private CheckPlanRow requireCheckPlan(String tenantId, String planId) {
        List<CheckPlanRow> rows = jdbc.query("SELECT id, tenant_id, plan_no, equipment_id, equipment_no, plan_type, "
                + "name, cycle_days, standard_minutes, items, next_due_date, assignee, status, remark, created_at, "
                + "updated_at FROM mom_equipment_check_plan"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.CHECK_PLAN_MAPPER,
                tenantId, planId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("点检/保养计划不存在：" + planId);
        }
        return rows.get(0);
    }

    private CheckTaskRow requireCheckTask(String tenantId, String taskId) {
        List<CheckTaskRow> rows = jdbc.query("SELECT id, tenant_id, task_no, plan_id, equipment_id, equipment_no, "
                + "plan_type, planned_date, status, result, executor, executed_at, consumed_minutes, remark, "
                + "created_at, updated_at FROM mom_equipment_check_task"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.CHECK_TASK_MAPPER,
                tenantId, taskId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("点检/保养任务不存在：" + taskId);
        }
        return rows.get(0);
    }

    private MaintenanceRow requireMaintenance(String tenantId, String orderId) {
        List<MaintenanceRow> rows = jdbc.query("SELECT id, tenant_id, order_no, equipment_id, equipment_no, "
                + "maintenance_type, priority, fault_desc, status, reported_by, reported_at, assigned_to, "
                + "started_at, completed_at, downtime_minutes, remark, created_at, "
                + "updated_at FROM mom_maintenance_order"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.MAINTENANCE_MAPPER,
                tenantId, orderId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("维修工单不存在：" + orderId);
        }
        return rows.get(0);
    }

    private SpareIssueRow requireSpareIssue(String tenantId, String issueId) {
        List<SpareIssueRow> rows = jdbc.query("SELECT id, tenant_id, issue_no, maintenance_order_id, equipment_id, "
                + "eam_asset_id, scm_material_id, material_code, material_name, warehouse_id, quantity, unit, "
                + "status, issued_by, issued_at, remark, created_at FROM mom_spare_part_issue"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.SPARE_ISSUE_MAPPER,
                tenantId, issueId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("备件领用单不存在：" + issueId);
        }
        return rows.get(0);
    }

    private DowntimeRow requireDowntime(String tenantId, String downtimeId) {
        List<DowntimeRow> rows = jdbc.query("SELECT id, tenant_id, equipment_id, equipment_no, maintenance_order_id, "
                + "order_id, downtime_type, reason_code, reason, start_at, end_at, minutes, recorded_by, "
                + "recorded_at, remark, created_at FROM mom_equipment_downtime"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.DOWNTIME_MAPPER,
                tenantId, downtimeId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("停机记录不存在：" + downtimeId);
        }
        return rows.get(0);
    }

    private IotRow requireIot(String tenantId, String readingId) {
        List<IotRow> rows = jdbc.query("SELECT id, tenant_id, equipment_id, equipment_no, metric, metric_value, "
                + "unit, quality, source, collected_at, created_at FROM mom_iot_reading"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.IOT_MAPPER, tenantId,
                readingId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("IoT 采集数据不存在：" + readingId);
        }
        return rows.get(0);
    }

    private void publishDowntime(String tenantId, EquipmentRow equipment, DowntimeRow row,
                                 Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("downtimeId", row.id());
        payload.put("tenantId", tenantId);
        payload.put("equipmentId", equipment.id());
        payload.put("equipmentNo", equipment.equipmentNo());
        payload.put("eamAssetId", equipment.eamAssetId());
        payload.put("maintenanceOrderId", row.maintenanceOrderId());
        payload.put("orderId", row.orderId());
        payload.put("downtimeType", row.downtimeType());
        payload.put("reasonCode", row.reasonCode());
        payload.put("reason", row.reason());
        payload.put("startAt", row.startAt().toInstant().toString());
        payload.put("endAt", row.endAt().toInstant().toString());
        payload.put("minutes", row.minutes());
        payload.put("recordedBy", MomSupport.operatorId());
        payload.put("recordedAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.EQUIPMENT_DOWNTIME, "EQUIPMENT_DOWNTIME", payload);
    }

    private static BigDecimal ratio(BigDecimal numerator, BigDecimal denominator) {
        if (denominator == null || denominator.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return numerator.multiply(new BigDecimal("100"))
                .divide(denominator, 2, RoundingMode.HALF_UP);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_equipment",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static Equipment toEquipment(EquipmentRow row) {
        return new Equipment(row.id(), row.equipmentNo(), row.name(), row.eamAssetId(),
                row.eamAssetNo(), row.equipmentType(), row.model(), row.spec(), row.plantId(),
                row.workCenterId(), row.workCenterCode(), row.location(), row.status(),
                MomSupport.equipmentStatusLabel(row.status()),
                MomSupport.dateText(row.commissionedDate()), row.remark(),
                MomSupport.iso(row.createdAt()));
    }

    private static CheckPlan toCheckPlan(CheckPlanRow row) {
        return new CheckPlan(row.id(), row.planNo(), row.equipmentId(), row.equipmentNo(),
                MomSupport.planTypeLabel(row.planType()), row.name(), row.cycleDays(),
                row.standardMinutes(), row.items(), MomSupport.dateText(row.nextDueDate()),
                row.assignee(), row.status(), MomSupport.statusLabel(row.status()), row.remark(),
                MomSupport.iso(row.createdAt()));
    }

    private static CheckTask toCheckTask(CheckTaskRow row) {
        return new CheckTask(row.id(), row.taskNo(), row.planId(), row.equipmentId(),
                row.equipmentNo(), MomSupport.planTypeLabel(row.planType()),
                MomSupport.dateText(row.plannedDate()), row.status(),
                MomSupport.checkTaskStatusLabel(row.status()), row.result(),
                row.result() == null ? null : MomSupport.inspectionResultLabel(row.result()),
                row.executor(), MomSupport.iso(row.executedAt()), row.consumedMinutes(),
                row.remark(), MomSupport.iso(row.createdAt()));
    }

    private static MaintenanceOrder toMaintenance(MaintenanceRow row) {
        return new MaintenanceOrder(row.id(), row.orderNo(), row.equipmentId(),
                row.equipmentNo(), row.maintenanceType(), row.priority(), row.faultDesc(),
                row.status(), MomSupport.maintenanceStatusLabel(row.status()), row.reportedBy(),
                MomSupport.iso(row.reportedAt()), row.assignedTo(), MomSupport.iso(row.startedAt()),
                MomSupport.iso(row.completedAt()), row.downtimeMinutes(), row.remark(),
                MomSupport.iso(row.createdAt()));
    }

    private static SparePartIssue toSpareIssue(SpareIssueRow row) {
        return new SparePartIssue(row.id(), row.issueNo(), row.maintenanceOrderId(),
                row.equipmentId(), row.eamAssetId(), row.scmMaterialId(), row.materialCode(),
                row.materialName(), row.warehouseId(), row.quantity(), row.unit(), row.status(),
                MomSupport.statusLabel(row.status()), row.issuedBy(),
                MomSupport.iso(row.issuedAt()), row.remark());
    }

    private static EquipmentDowntime toDowntime(DowntimeRow row) {
        return new EquipmentDowntime(row.id(), row.equipmentId(), row.equipmentNo(),
                row.maintenanceOrderId(), row.orderId(), row.downtimeType(), row.reasonCode(),
                row.reason(), MomSupport.iso(row.startAt()), MomSupport.iso(row.endAt()),
                row.minutes(), row.recordedBy(), MomSupport.iso(row.recordedAt()), row.remark());
    }

    private static IotReading toIot(IotRow row) {
        return new IotReading(row.id(), row.equipmentId(), row.equipmentNo(), row.metric(),
                row.metricValue(), row.unit(), row.quality(), row.source(),
                MomSupport.iso(row.collectedAt()));
    }
}

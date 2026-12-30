package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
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
import com.fenglin.cloud.mom.dao.MomRepository.AndonRow;
import com.fenglin.cloud.mom.dao.MomRepository.BarcodeRow;
import com.fenglin.cloud.mom.dao.MomRepository.DispatchRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.ReportRow;
import com.fenglin.cloud.mom.dao.MomRepository.TeamRow;
import com.fenglin.cloud.mom.dao.MomRepository.WipRow;
import com.fenglin.cloud.mom.dao.MomRepository.WorkstationRow;
import com.fenglin.cloud.mom.dto.MomDtos;
import com.fenglin.cloud.mom.dto.MomDtos.AndonCall;
import com.fenglin.cloud.mom.dto.MomDtos.AndonCallRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Barcode;
import com.fenglin.cloud.mom.dto.MomDtos.BarcodeRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Dispatch;
import com.fenglin.cloud.mom.dto.MomDtos.DispatchRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ExecutionDashboard;
import com.fenglin.cloud.mom.dto.MomDtos.ExecutionOrderProgress;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionReport;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionReportRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Team;
import com.fenglin.cloud.mom.dto.MomDtos.TeamRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Wip;
import com.fenglin.cloud.mom.dto.MomDtos.Workstation;
import com.fenglin.cloud.mom.dto.MomDtos.WorkstationRequest;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-02 工单与车间执行：派工到工位/班组、工序报工、条码、在制 WIP、安灯异常与生产看板。
 *
 * <p>复用 MOM-01 生产工单与 MOM-05 已发布工艺路线：派工时按工单物料取最新已发布路线的工序，
 * 校验工位所属工作中心与工序工作中心一致。报工写入事务性 Outbox
 * {@code fl.mom.production.reported.v1}，并同步条码/批次的追溯记录与在制 WIP 汇总。</p>
 */
@Service
public class MomExecutionService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomWorkOrderService workOrders;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomExecutionService(JdbcTemplate jdbc, MomSequence sequence,
                               MomMasterDataService masterData, MomWorkOrderService workOrders,
                               DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.workOrders = workOrders;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 班组 / 工位

    /**
     * 处理相关数据，入参依次为plantId 入参、检索关键字。
     *
     * @param plantId plantId 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Team> teams(String plantId, String keyword) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plant_id, workshop_id, code, name, leader, "
                + "shift, status, created_at, updated_at FROM mom_team WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.TEAM_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toTeam)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Team createTeam(TeamRequest request) {
        String tenantId = MomSupport.requireTenant();
        var workshop = masterData.requireWorkshop(tenantId,
                MomSupport.requireText(request.workshopId(), "所属车间"));
        String code = MomSupport.requireText(request.code(), "班组编码");
        if (exists(tenantId, "mom_team", "code", code)) {
            throw MomSupport.conflict("班组编码已存在：" + code);
        }
        String id = MomSupport.id("team");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_team (id, tenant_id, plant_id, workshop_id, code, name, leader,
                    shift, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, workshop.plantId(), workshop.id(), code,
                MomSupport.requireText(request.name(), "班组名称"),
                MomSupport.trimToNull(request.leader()), MomSupport.trimToNull(request.shift()),
                MomSupport.enumValue(request.status(), MomSupport.TEAM_STATUSES, "班组状态", "ACTIVE"),
                now, now);
        audit(tenantId, "MOM_TEAM_CREATE", id, "创建班组 " + code);
        return toTeam(requireTeam(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为workCenterId 入参、teamId 入参、检索关键字。
     *
     * @param workCenterId workCenterId 入参
     *
     * @param teamId teamId 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Workstation> workstations(String workCenterId, String teamId, String keyword) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plant_id, workshop_id, work_center_id, team_id, "
                + "equipment_id, code, name, status, created_at, "
                + "updated_at FROM mom_workstation WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (workCenterId != null && !workCenterId.isBlank()) {
            sql.append(" AND work_center_id = ?");
            args.add(workCenterId.trim());
        }
        if (teamId != null && !teamId.isBlank()) {
            sql.append(" AND team_id = ?");
            args.add(teamId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY code");
        return jdbc.query(sql.toString(), MomRepository.WORKSTATION_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toWorkstation)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Workstation createWorkstation(WorkstationRequest request) {
        String tenantId = MomSupport.requireTenant();
        var workCenter = masterData.requireWorkCenter(tenantId,
                MomSupport.requireText(request.workCenterId(), "所属工作中心"));
        var team = request.teamId() == null || request.teamId().isBlank() ? null
                : requireTeam(tenantId, request.teamId().trim());
        if (team != null && !team.workshopId().equals(workCenter.workshopId())) {
            throw ApiException.badRequest("班组与工作中心不属于同一车间");
        }
        String code = MomSupport.requireText(request.code(), "工位编码");
        if (exists(tenantId, "mom_workstation", "code", code)) {
            throw MomSupport.conflict("工位编码已存在：" + code);
        }
        String id = MomSupport.id("wst");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_workstation (id, tenant_id, plant_id, workshop_id, work_center_id,
                    team_id, equipment_id, code, name, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, workCenter.plantId(), workCenter.workshopId(), workCenter.id(),
                team == null ? null : team.id(), MomSupport.trimToNull(request.equipmentId()), code,
                MomSupport.requireText(request.name(), "工位名称"),
                MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "工位状态", "ACTIVE"),
                now, now);
        audit(tenantId, "MOM_WORKSTATION_CREATE", id, "创建工位 " + code);
        return toWorkstation(requireWorkstation(tenantId, id));
    }

    // ---------------------------------------------------------------- 派工

    public List<Dispatch> dispatches(String orderId, String status, String teamId,
                                     String workstationId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, dispatch_no, order_id, order_no, material_id, "
                + "material_code, material_name, operation_seq, operation_code, operation_name, work_center_id, "
                + "work_center_code, work_center_name, workstation_id, workstation_code, team_id, team_code, "
                + "assigned_to, planned_qty, good_qty, defect_qty, run_minutes_per_unit, status, planned_start, "
                + "planned_end, dispatched_by, dispatched_at, started_at, completed_at, remark, created_at, "
                + "updated_at FROM mom_dispatch WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (teamId != null && !teamId.isBlank()) {
            sql.append(" AND team_id = ?");
            args.add(teamId.trim());
        }
        if (workstationId != null && !workstationId.isBlank()) {
            sql.append(" AND workstation_id = ?");
            args.add(workstationId.trim());
        }
        sql.append(" ORDER BY order_no, operation_seq");
        return jdbc.query(sql.toString(), MomRepository.DISPATCH_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toDispatch)
                .toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Dispatch dispatch(DispatchRequest request) {
        String tenantId = MomSupport.requireTenant();
        OrderRow order = workOrders.requireOrder(tenantId,
                MomSupport.requireText(request.orderId(), "生产工单"));
        if (!"RELEASED".equals(order.status()) && !"IN_PROGRESS".equals(order.status())) {
            throw MomSupport.conflict("只有已下达或执行中的工单可以派工，当前状态："
                    + order.status());
        }
        if (request.operationSeq() == null) {
            throw ApiException.badRequest("派工必须指定工序序号");
        }
        int operationSeq = MomSupport.intValue(request.operationSeq(), 10, "工序序号", 1, 9999);
        WorkstationRow station = requireWorkstation(tenantId,
                MomSupport.requireText(request.workstationId(), "派工工位"));
        OperationRowView operation = requireOperation(tenantId, order.materialId(), operationSeq);
        if (!operation.workCenterId().equals(station.workCenterId())) {
            throw ApiException.badRequest("工位 " + station.code() + " 属于工作中心 "
                    + station.workCenterId() + "，与工序 " + operation.operationCode()
                    + " 的工作中心 " + operation.workCenterId() + " 不一致");
        }
        TeamRow team = request.teamId() == null || request.teamId().isBlank() ? null
                : requireTeam(tenantId, request.teamId().trim());
        Integer duplicated = jdbc.queryForObject("SELECT COUNT(*) FROM mom_dispatch"
                        + " WHERE tenant_id = ? AND order_id = ? AND operation_seq = ?",
                Integer.class, tenantId, order.id(), operationSeq);
        if (duplicated != null && duplicated > 0) {
            throw MomSupport.conflict("该工单工序已派工：" + order.orderNo() + " / 工序 "
                    + operationSeq);
        }
        BigDecimal plannedQty = request.plannedQty() == null
                ? order.quantity() : MomSupport.positive(request.plannedQty(), "派工数量");
        Timestamp now = MomSupport.now();
        String id = MomSupport.id("dsp");
        String dispatchNo = sequence.next(tenantId, "DSP");
        jdbc.update("""
                INSERT INTO mom_dispatch (id, tenant_id, dispatch_no, order_id, order_no,
                    material_id, material_code, material_name, operation_seq, operation_code,
                    operation_name, work_center_id, work_center_code, work_center_name,
                    workstation_id, workstation_code, team_id, team_code, assigned_to, planned_qty,
                    good_qty, defect_qty, run_minutes_per_unit, status, planned_start, planned_end,
                    dispatched_by, dispatched_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, ?,
                    'DISPATCHED', ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, dispatchNo, order.id(), order.orderNo(), order.materialId(),
                order.materialCode(), order.materialName(), operationSeq, operation.operationCode(),
                operation.name(), operation.workCenterId(), operation.workCenterCode(),
                operation.workCenterName(), station.id(), station.code(),
                team == null ? null : team.id(), team == null ? null : team.code(),
                MomSupport.trimToNull(request.assignedTo()), plannedQty,
                operation.runMinutesPerUnit(),
                MomSupport.timestamp(request.plannedStart(), "计划开始时间", now),
                MomSupport.timestamp(request.plannedEnd(), "计划完成时间", now),
                MomSupport.operatorId(), now, MomSupport.trimToNull(request.remark()), now, now);
        writeTrace(tenantId, "DISPATCH", dispatchNo, order, operationSeq, null, null, null,
                MomSupport.ZERO_QTY, now, "派工至工位 " + station.code());
        audit(tenantId, "MOM_DISPATCH_CREATE", id, "派工 " + dispatchNo);
        return toDispatch(requireDispatch(tenantId, id));
    }

    /**
     * 启动相关数据，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Dispatch startDispatch(String dispatchId) {
        String tenantId = MomSupport.requireTenant();
        DispatchRow row = requireDispatch(tenantId, dispatchId);
        if (!"DISPATCHED".equals(row.status())) {
            throw MomSupport.conflict("只有已派工状态可以开工，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_dispatch SET status = 'IN_PROGRESS', started_at = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, now, tenantId, dispatchId);
        markOrderInProgress(tenantId, row.orderId(), now);
        audit(tenantId, "MOM_DISPATCH_START", dispatchId, "工序开工 " + row.dispatchNo());
        return toDispatch(requireDispatch(tenantId, dispatchId));
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Dispatch completeDispatch(String dispatchId) {
        String tenantId = MomSupport.requireTenant();
        DispatchRow row = requireDispatch(tenantId, dispatchId);
        if ("COMPLETED".equals(row.status())) {
            throw MomSupport.conflict("派工单已完工：" + row.dispatchNo());
        }
        if ("CANCELLED".equals(row.status())) {
            throw MomSupport.conflict("派工单已取消：" + row.dispatchNo());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_dispatch SET status = 'COMPLETED', completed_at = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, now, tenantId, dispatchId);
        refreshOrderStatus(tenantId, row.orderId(), now);
        audit(tenantId, "MOM_DISPATCH_COMPLETE", dispatchId, "工序完工 " + row.dispatchNo());
        return toDispatch(requireDispatch(tenantId, dispatchId));
    }

    // ---------------------------------------------------------------- 报工 / 条码 / WIP

    /**
     * 处理相关数据，入参依次为订单标识、dispatchId 入参。
     *
     * @param orderId 订单标识
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 相关数据
     */
    public List<ProductionReport> reports(String orderId, String dispatchId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, report_no, dispatch_id, order_id, order_no, "
                + "operation_seq, operation_code, operation_name, workstation_id, team_id, equipment_id, batch_no, "
                + "good_qty, defect_qty, rework_qty, labor_minutes, standard_minutes, shift, defect_reason, "
                + "reported_by, reported_at, remark, created_at FROM mom_production_report"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (dispatchId != null && !dispatchId.isBlank()) {
            sql.append(" AND dispatch_id = ?");
            args.add(dispatchId.trim());
        }
        sql.append(" ORDER BY reported_at DESC");
        return jdbc.query(sql.toString(), MomRepository.REPORT_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toReport)
                .toList();
    }

    /**
     * 工序报工：累计良品/不良/返修数量与工时，更新派工进度、在制 WIP 与工单状态，
     * 并投递 {@code fl.mom.production.reported.v1}。
     */
    @Transactional
    public ProductionReport report(ProductionReportRequest request) {
        String tenantId = MomSupport.requireTenant();
        DispatchRow dispatch = requireDispatch(tenantId,
                MomSupport.requireText(request.dispatchId(), "派工单"));
        if (!"DISPATCHED".equals(dispatch.status()) && !"IN_PROGRESS".equals(dispatch.status())) {
            throw MomSupport.conflict("只有已派工或执行中的派工单可以报工，当前状态："
                    + dispatch.status());
        }
        BigDecimal good = MomSupport.nonNegative(request.goodQty(), "良品数量");
        BigDecimal defect = MomSupport.nonNegative(request.defectQty(), "不良数量");
        BigDecimal rework = MomSupport.nonNegative(request.reworkQty(), "返修数量");
        if (good.add(defect).signum() <= 0) {
            throw ApiException.badRequest("良品与不良数量不能同时为 0");
        }
        BigDecimal labor = MomSupport.minutes(request.laborMinutes());
        String equipmentId = MomSupport.trimToNull(request.equipmentId());
        if (equipmentId != null && !exists(tenantId, "mom_equipment", "id", equipmentId)) {
            throw ApiException.notFound("设备不存在：" + equipmentId);
        }
        Timestamp now = MomSupport.now();
        String id = MomSupport.id("rpt");
        String reportNo = sequence.next(tenantId, "RPT");
        BigDecimal standard = MomSupport.minutes(dispatch.runMinutesPerUnit()
                .multiply(good.add(defect)));
        String batchNo = MomSupport.trimToNull(request.batchNo());
        jdbc.update("""
                INSERT INTO mom_production_report (id, tenant_id, report_no, dispatch_id, order_id,
                    order_no, operation_seq, operation_code, operation_name, workstation_id, team_id,
                    equipment_id, batch_no, good_qty, defect_qty, rework_qty, labor_minutes,
                    standard_minutes, shift, defect_reason, reported_by, reported_at, remark,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, reportNo, dispatch.id(), dispatch.orderId(), dispatch.orderNo(),
                dispatch.operationSeq(), dispatch.operationCode(), dispatch.operationName(),
                dispatch.workstationId(), dispatch.teamId(), equipmentId, batchNo, good, defect,
                rework, labor, standard, MomSupport.trimToNull(request.shift()),
                MomSupport.trimToNull(request.defectReason()), MomSupport.operatorId(), now,
                MomSupport.trimToNull(request.remark()), now);

        BigDecimal totalGood = dispatch.goodQty().add(good);
        BigDecimal totalDefect = dispatch.defectQty().add(defect);
        String dispatchStatus = totalGood.add(totalDefect).compareTo(dispatch.plannedQty()) >= 0
                ? "COMPLETED" : "IN_PROGRESS";
        jdbc.update("""
                UPDATE mom_dispatch SET good_qty = ?, defect_qty = ?, status = ?,
                    started_at = COALESCE(started_at, ?),
                    completed_at = CASE WHEN ? = 'COMPLETED' THEN ? ELSE completed_at END,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, totalGood, totalDefect, dispatchStatus, now, dispatchStatus, now, now, tenantId,
                dispatch.id());

        updateWip(tenantId, dispatch, totalGood, totalDefect, batchNo, now);
        if (batchNo != null) {
            writeTrace(tenantId, "PRODUCE", reportNo, orderOf(tenantId, dispatch.orderId()),
                    dispatch.operationSeq(), batchNo, null, null, good, now,
                    "工序 " + dispatch.operationCode() + " 报工");
        }
        if (dispatchStatus.equals("COMPLETED")) {
            refreshOrderStatus(tenantId, dispatch.orderId(), now);
        } else {
            markOrderInProgress(tenantId, dispatch.orderId(), now);
        }
        publishReported(tenantId, dispatch, id, reportNo, good, defect, rework, labor, standard,
                equipmentId, batchNo, now);
        audit(tenantId, "MOM_PRODUCTION_REPORT", id, "报工 " + reportNo);
        return toReport(requireReport(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为订单标识、barcodeType 入参。
     *
     * @param orderId 订单标识
     *
     * @param barcodeType barcodeType 入参
     *
     * @return 相关数据
     */
    public List<Barcode> barcodes(String orderId, String barcodeType) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, barcode, barcode_type, order_id, order_no, "
                + "batch_no, operation_seq, material_id, material_code, quantity, status, printed_at, "
                + "created_at FROM mom_barcode WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (barcodeType != null && !barcodeType.isBlank()) {
            sql.append(" AND barcode_type = ?");
            args.add(barcodeType.trim().toUpperCase());
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), MomRepository.BARCODE_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toBarcode)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Barcode createBarcode(BarcodeRequest request) {
        String tenantId = MomSupport.requireTenant();
        String type = MomSupport.enumValue(request.barcodeType(), MomSupport.BARCODE_TYPES,
                "条码类型", null);
        OrderRow order = workOrders.requireOrder(tenantId,
                MomSupport.requireText(request.orderId(), "生产工单"));
        String batchNo = MomSupport.trimToNull(request.batchNo());
        Integer operationSeq = request.operationSeq();
        String barcode = switch (type) {
            case "ORDER" -> order.orderNo();
            case "BATCH" -> batchNo == null ? sequence.next(tenantId, "BC") : batchNo;
            default -> {
                if (operationSeq == null) {
                    throw ApiException.badRequest("工序条码必须指定工序序号");
                }
                yield order.orderNo() + "-OP" + operationSeq;
            }
        };
        if (exists(tenantId, "mom_barcode", "barcode", barcode)) {
            throw MomSupport.conflict("条码已存在：" + barcode);
        }
        String id = MomSupport.id("bc");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_barcode (id, tenant_id, barcode, barcode_type, order_id, order_no,
                    batch_no, operation_seq, material_id, material_code, quantity, status, printed_at,
                    created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """, id, tenantId, barcode, type, order.id(), order.orderNo(), batchNo,
                operationSeq, order.materialId(), order.materialCode(),
                request.quantity() == null ? order.quantity()
                        : MomSupport.positive(request.quantity(), "条码数量"),
                Boolean.FALSE.equals(request.printed()) ? null : now, now);
        audit(tenantId, "MOM_BARCODE_CREATE", id, "生成条码 " + barcode);
        return toBarcode(requireBarcode(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public List<Wip> wip(String orderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_id, order_no, operation_seq, "
                + "operation_code, workstation_id, batch_no, input_qty, good_qty, defect_qty, wip_qty, status, "
                + "updated_at FROM mom_wip WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        sql.append(" ORDER BY order_no, operation_seq");
        return jdbc.query(sql.toString(), MomRepository.WIP_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toWip)
                .toList();
    }

    // ---------------------------------------------------------------- 安灯

    /**
     * 处理相关数据，入参依次为状态、订单标识。
     *
     * @param status 状态
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public List<AndonCall> andonCalls(String status, String orderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, call_no, order_id, order_no, dispatch_id, "
                + "workstation_id, work_center_id, call_type, call_level, description, status, raised_by, raised_at, "
                + "responded_by, responded_at, resolved_by, resolved_at, resolution, "
                + "created_at FROM mom_andon_call WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        sql.append(" ORDER BY raised_at DESC");
        return jdbc.query(sql.toString(), MomRepository.ANDON_MAPPER, args.toArray()).stream()
                .map(MomExecutionService::toAndon)
                .toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AndonCall createAndonCall(AndonCallRequest request) {
        String tenantId = MomSupport.requireTenant();
        OrderRow order = request.orderId() == null || request.orderId().isBlank() ? null
                : workOrders.requireOrder(tenantId, request.orderId().trim());
        DispatchRow dispatch = request.dispatchId() == null || request.dispatchId().isBlank()
                ? null : requireDispatch(tenantId, request.dispatchId().trim());
        String workstationId = MomSupport.trimToNull(request.workstationId());
        if (workstationId == null && dispatch != null) {
            workstationId = dispatch.workstationId();
        }
        String workCenterId = null;
        if (workstationId != null) {
            workCenterId = requireWorkstation(tenantId, workstationId).workCenterId();
        }
        String callNo = sequence.next(tenantId, "AND");
        String id = MomSupport.id("and");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_andon_call (id, tenant_id, call_no, order_id, order_no, dispatch_id,
                    workstation_id, work_center_id, call_type, call_level, description, status,
                    raised_by, raised_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?)
                """, id, tenantId, callNo, order == null ? null : order.id(),
                order == null ? null : order.orderNo(), dispatch == null ? null : dispatch.id(),
                workstationId, workCenterId,
                MomSupport.enumValue(request.callType(), MomSupport.ANDON_TYPES, "安灯类型", null),
                MomSupport.enumValue(request.callLevel(), MomSupport.ANDON_LEVELS, "安灯级别", "L1"),
                MomSupport.requireText(request.description(), "异常描述"),
                MomSupport.operatorId(), now, now);
        audit(tenantId, "MOM_ANDON_RAISE", id, "安灯呼叫 " + callNo);
        return toAndon(requireAndon(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为callId 入参。
     *
     * @param callId callId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AndonCall respondAndon(String callId) {
        String tenantId = MomSupport.requireTenant();
        AndonRow row = requireAndon(tenantId, callId);
        if (!"OPEN".equals(row.status())) {
            throw MomSupport.conflict("只有待处理的安灯可以响应，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_andon_call SET status = 'RESPONDED', responded_by = ?,"
                + " responded_at = ? WHERE tenant_id = ? AND id = ?",
                MomSupport.operatorId(), now, tenantId, callId);
        audit(tenantId, "MOM_ANDON_RESPOND", callId, "响应安灯 " + row.callNo());
        return toAndon(requireAndon(tenantId, callId));
    }

    /**
     * 解析相关数据，入参依次为callId 入参、请求体。
     *
     * @param callId callId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AndonCall resolveAndon(String callId, MomDtos.MomActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        AndonRow row = requireAndon(tenantId, callId);
        if ("RESOLVED".equals(row.status())) {
            throw MomSupport.conflict("安灯已解决：" + row.callNo());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_andon_call SET status = 'RESOLVED', resolved_by = ?,"
                        + " resolved_at = ?, resolution = ? WHERE tenant_id = ? AND id = ?",
                MomSupport.operatorId(), now,
                request == null || request.reason() == null ? "现场已处理" : request.reason(),
                tenantId, callId);
        audit(tenantId, "MOM_ANDON_RESOLVE", callId, "关闭安灯 " + row.callNo());
        return toAndon(requireAndon(tenantId, callId));
    }

    // ---------------------------------------------------------------- 生产看板

    /**
     * 生产看板：计划数量 vs 实际报工良品/不良、达成率、执行中/完工工单与未关闭安灯数。
     */
    public ExecutionDashboard dashboard(String plantId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_no, material_id, material_code, "
                + "material_name, unit, plant_id, quantity, status, planned_start_date, planned_end_date, "
                + "source_type, source_ref, mps_id, mrp_run_id, planned_order_id, released_by, released_at, "
                + "closed_at, remark, created_at, updated_at FROM mom_production_order WHERE tenant_id = ?"
                + " AND status IN ('RELEASED','IN_PROGRESS','COMPLETED')");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        sql.append(" ORDER BY created_at DESC");
        List<OrderRow> orders = jdbc.query(sql.toString(), MomRepository.ORDER_MAPPER,
                args.toArray());
        List<ExecutionOrderProgress> items = new ArrayList<>();
        BigDecimal plannedTotal = BigDecimal.ZERO;
        BigDecimal goodTotal = BigDecimal.ZERO;
        BigDecimal defectTotal = BigDecimal.ZERO;
        int inProgress = 0;
        int completed = 0;
        for (OrderRow order : orders) {
            BigDecimal good = sumQty(tenantId, order.id(), "good_qty");
            BigDecimal defect = sumQty(tenantId, order.id(), "defect_qty");
            int dispatchCount = count(tenantId, "mom_dispatch", "order_id", order.id());
            int completedDispatch = countCompletedDispatch(tenantId, order.id());
            plannedTotal = plannedTotal.add(order.quantity());
            goodTotal = goodTotal.add(good);
            defectTotal = defectTotal.add(defect);
            if ("IN_PROGRESS".equals(order.status())) {
                inProgress++;
            }
            if ("COMPLETED".equals(order.status())) {
                completed++;
            }
            items.add(new ExecutionOrderProgress(order.id(), order.orderNo(), order.materialCode(),
                    order.materialName(), order.status(), order.quantity(), good, defect,
                    rate(good, order.quantity()), dispatchCount, completedDispatch));
        }
        Integer openAndon = jdbc.queryForObject("SELECT COUNT(*) FROM mom_andon_call"
                        + " WHERE tenant_id = ? AND status IN ('OPEN','RESPONDED')",
                Integer.class, tenantId);
        return new ExecutionDashboard(plantId, orders.size(), inProgress, completed, plannedTotal,
                goodTotal, defectTotal, rate(goodTotal, plannedTotal),
                openAndon == null ? 0 : openAndon, items);
    }

    // ---------------------------------------------------------------- 内部读写

    TeamRow requireTeam(String tenantId, String teamId) {
        List<TeamRow> rows = jdbc.query("SELECT id, tenant_id, plant_id, workshop_id, code, name, leader, shift, "
                + "status, created_at, updated_at FROM mom_team WHERE tenant_id = ? AND id = ?",
                MomRepository.TEAM_MAPPER, tenantId, teamId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("班组不存在：" + teamId);
        }
        return rows.get(0);
    }

    WorkstationRow requireWorkstation(String tenantId, String workstationId) {
        List<WorkstationRow> rows = jdbc.query("SELECT id, tenant_id, plant_id, workshop_id, work_center_id, "
                + "team_id, equipment_id, code, name, status, created_at, updated_at FROM mom_workstation"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.WORKSTATION_MAPPER,
                tenantId, workstationId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("工位不存在：" + workstationId);
        }
        return rows.get(0);
    }

    DispatchRow requireDispatch(String tenantId, String dispatchId) {
        List<DispatchRow> rows = jdbc.query("SELECT id, tenant_id, dispatch_no, order_id, order_no, material_id, "
                + "material_code, material_name, operation_seq, operation_code, operation_name, work_center_id, "
                + "work_center_code, work_center_name, workstation_id, workstation_code, team_id, team_code, "
                + "assigned_to, planned_qty, good_qty, defect_qty, run_minutes_per_unit, status, planned_start, "
                + "planned_end, dispatched_by, dispatched_at, started_at, completed_at, remark, created_at, "
                + "updated_at FROM mom_dispatch"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.DISPATCH_MAPPER,
                tenantId, dispatchId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("派工单不存在：" + dispatchId);
        }
        return rows.get(0);
    }

    private ReportRow requireReport(String tenantId, String reportId) {
        List<ReportRow> rows = jdbc.query("SELECT id, tenant_id, report_no, dispatch_id, order_id, order_no, "
                + "operation_seq, operation_code, operation_name, workstation_id, team_id, equipment_id, batch_no, "
                + "good_qty, defect_qty, rework_qty, labor_minutes, standard_minutes, shift, defect_reason, "
                + "reported_by, reported_at, remark, created_at FROM mom_production_report"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.REPORT_MAPPER,
                tenantId, reportId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("报工记录不存在：" + reportId);
        }
        return rows.get(0);
    }

    private BarcodeRow requireBarcode(String tenantId, String barcodeId) {
        List<BarcodeRow> rows = jdbc.query("SELECT id, tenant_id, barcode, barcode_type, order_id, order_no, "
                + "batch_no, operation_seq, material_id, material_code, quantity, status, printed_at, "
                + "created_at FROM mom_barcode"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.BARCODE_MAPPER,
                tenantId, barcodeId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("条码不存在：" + barcodeId);
        }
        return rows.get(0);
    }

    private AndonRow requireAndon(String tenantId, String callId) {
        List<AndonRow> rows = jdbc.query("SELECT id, tenant_id, call_no, order_id, order_no, dispatch_id, "
                + "workstation_id, work_center_id, call_type, call_level, description, status, raised_by, raised_at, "
                + "responded_by, responded_at, resolved_by, resolved_at, resolution, created_at FROM mom_andon_call"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.ANDON_MAPPER,
                tenantId, callId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("安灯呼叫不存在：" + callId);
        }
        return rows.get(0);
    }

    private OperationRowView requireOperation(String tenantId, String materialId, int seqNo) {
        List<OperationRowView> rows = jdbc.query("""
                SELECT o.operation_code, o.name, o.work_center_id, o.work_center_code,
                       o.work_center_name, o.run_minutes_per_unit, o.setup_minutes
                FROM mom_routing_operation o
                JOIN mom_routing r ON r.id = o.routing_id
                WHERE o.tenant_id = ? AND r.material_id = ? AND r.status = 'RELEASED'
                  AND o.seq_no = ?
                ORDER BY r.version DESC
                LIMIT 1
                """, (rs, i) -> new OperationRowView(rs.getString("operation_code"),
                rs.getString("name"), rs.getString("work_center_id"),
                rs.getString("work_center_code"), rs.getString("work_center_name"),
                rs.getBigDecimal("run_minutes_per_unit"), rs.getBigDecimal("setup_minutes")),
                tenantId, materialId, seqNo);
        if (rows.isEmpty()) {
            throw ApiException.badRequest("工单物料没有已发布工艺路线的工序 " + seqNo);
        }
        return rows.get(0);
    }

    private void updateWip(String tenantId, DispatchRow dispatch, BigDecimal good,
                           BigDecimal defect, String batchNo, Timestamp now) {
        List<WipRow> existing = jdbc.query("SELECT id, tenant_id, order_id, order_no, operation_seq, operation_code, "
                + "workstation_id, batch_no, input_qty, good_qty, defect_qty, wip_qty, status, "
                + "updated_at FROM mom_wip WHERE tenant_id = ?"
                        + " AND order_id = ? AND operation_seq = ?", MomRepository.WIP_MAPPER,
                tenantId, dispatch.orderId(), dispatch.operationSeq());
        OrderRow order = orderOf(tenantId, dispatch.orderId());
        BigDecimal input = order.quantity();
        List<WipRow> previous = jdbc.query("SELECT id, tenant_id, order_id, order_no, operation_seq, operation_code, "
                + "workstation_id, batch_no, input_qty, good_qty, defect_qty, wip_qty, status, "
                + "updated_at FROM mom_wip WHERE tenant_id = ?"
                        + " AND order_id = ? AND operation_seq < ? ORDER BY operation_seq DESC"
                        + " LIMIT 1", MomRepository.WIP_MAPPER, tenantId, dispatch.orderId(),
                dispatch.operationSeq());
        if (!previous.isEmpty()) {
            input = previous.get(0).goodQty();
        }
        BigDecimal wipQty = good;
        String status = good.compareTo(order.quantity()) >= 0 ? "COMPLETED" : "WIP";
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO mom_wip (id, tenant_id, order_id, order_no, operation_seq,
                        operation_code, workstation_id, batch_no, input_qty, good_qty, defect_qty,
                        wip_qty, status, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("wip"), tenantId, dispatch.orderId(), dispatch.orderNo(),
                    dispatch.operationSeq(), dispatch.operationCode(), dispatch.workstationId(),
                    batchNo, input, good, defect, wipQty, status, now);
        } else {
            jdbc.update("""
                    UPDATE mom_wip SET good_qty = ?, defect_qty = ?, wip_qty = ?, batch_no = ?,
                        workstation_id = ?, status = ?, updated_at = ?
                    WHERE tenant_id = ? AND order_id = ? AND operation_seq = ?
                    """, good, defect, wipQty, batchNo, dispatch.workstationId(), status, now,
                    tenantId, dispatch.orderId(), dispatch.operationSeq());
        }
    }

    private void markOrderInProgress(String tenantId, String orderId, Timestamp now) {
        jdbc.update("UPDATE mom_production_order SET status = 'IN_PROGRESS', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ? AND status = 'RELEASED'", now, tenantId, orderId);
    }

    private void refreshOrderStatus(String tenantId, String orderId, Timestamp now) {
        Integer dispatchCount = jdbc.queryForObject("SELECT COUNT(*) FROM mom_dispatch"
                + " WHERE tenant_id = ? AND order_id = ?", Integer.class, tenantId, orderId);
        Integer completed = jdbc.queryForObject("SELECT COUNT(*) FROM mom_dispatch"
                        + " WHERE tenant_id = ? AND order_id = ? AND status = 'COMPLETED'",
                Integer.class, tenantId, orderId);
        if (dispatchCount != null && dispatchCount > 0 && completed != null
                && completed.equals(dispatchCount)) {
            jdbc.update("UPDATE mom_production_order SET status = 'COMPLETED', closed_at = ?,"
                    + " updated_at = ? WHERE tenant_id = ? AND id = ?",
                    now, now, tenantId, orderId);
        } else {
            markOrderInProgress(tenantId, orderId, now);
        }
    }

    private void writeTrace(String tenantId, String eventType, String refNo, OrderRow order,
                            Integer operationSeq, String batchNo, String serialNo, String parentRef,
                            BigDecimal quantity, Timestamp occurredAt, String remark) {
        jdbc.update("""
                INSERT INTO mom_traceability (id, tenant_id, trace_no, trace_type, ref_no, order_id,
                    order_no, material_id, material_code, operation_seq, batch_no, serial_no,
                    parent_ref, event_type, quantity, occurred_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, MomSupport.id("trc"), tenantId, "TRC-" + refNo,
                batchNo == null ? "SERIAL" : "BATCH", refNo, order == null ? null : order.id(),
                order == null ? null : order.orderNo(), order == null ? null : order.materialId(),
                order == null ? null : order.materialCode(), operationSeq, batchNo, serialNo,
                parentRef, eventType, quantity, occurredAt, remark, occurredAt);
    }

    private void publishReported(String tenantId, DispatchRow dispatch, String reportId,
                                 String reportNo, BigDecimal good, BigDecimal defect,
                                 BigDecimal rework, BigDecimal labor, BigDecimal standard,
                                 String equipmentId, String batchNo, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("reportId", reportId);
        payload.put("reportNo", reportNo);
        payload.put("tenantId", tenantId);
        payload.put("orderId", dispatch.orderId());
        payload.put("orderNo", dispatch.orderNo());
        payload.put("dispatchId", dispatch.id());
        payload.put("dispatchNo", dispatch.dispatchNo());
        payload.put("materialId", dispatch.materialId());
        payload.put("materialCode", dispatch.materialCode());
        payload.put("operationSeq", dispatch.operationSeq());
        payload.put("operationCode", dispatch.operationCode());
        payload.put("workstationId", dispatch.workstationId());
        payload.put("teamId", dispatch.teamId());
        payload.put("equipmentId", equipmentId);
        payload.put("batchNo", batchNo);
        payload.put("goodQty", good);
        payload.put("defectQty", defect);
        payload.put("reworkQty", rework);
        payload.put("laborMinutes", labor);
        payload.put("standardMinutes", standard);
        payload.put("reportedBy", MomSupport.operatorId());
        payload.put("reportedAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.PRODUCTION_REPORTED, "PRODUCTION_REPORTED", payload);
    }

    private OrderRow orderOf(String tenantId, String orderId) {
        return workOrders.requireOrder(tenantId, orderId);
    }

    private boolean exists(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private int count(String tenantId, String table, String column, String value) {
        Integer value0 = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return value0 == null ? 0 : value0;
    }

    private int countCompletedDispatch(String tenantId, String orderId) {
        Integer value = jdbc.queryForObject("SELECT COUNT(*) FROM mom_dispatch"
                + " WHERE tenant_id = ? AND order_id = ? AND status = 'COMPLETED'",
                Integer.class, tenantId, orderId);
        return value == null ? 0 : value;
    }

    private BigDecimal sumQty(String tenantId, String orderId, String column) {
        BigDecimal value = jdbc.queryForObject("SELECT COALESCE(SUM(" + column + "), 0)"
                + " FROM mom_production_report WHERE tenant_id = ? AND order_id = ?",
                BigDecimal.class, tenantId, orderId);
        return value == null ? BigDecimal.ZERO : value;
    }

    private static BigDecimal rate(BigDecimal actual, BigDecimal planned) {
        if (planned == null || planned.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return actual.multiply(new BigDecimal("100"))
                .divide(planned, 2, RoundingMode.HALF_UP);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_execution",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static Team toTeam(TeamRow row) {
        return new Team(row.id(), row.plantId(), row.workshopId(), row.code(), row.name(),
                row.leader(), row.shift(), row.status(), MomSupport.statusLabel(row.status()),
                MomSupport.iso(row.createdAt()));
    }

    private static Workstation toWorkstation(WorkstationRow row) {
        return new Workstation(row.id(), row.plantId(), row.workshopId(), row.workCenterId(),
                row.teamId(), row.equipmentId(), row.code(), row.name(), row.status(),
                MomSupport.statusLabel(row.status()), MomSupport.iso(row.createdAt()));
    }

    private static Dispatch toDispatch(DispatchRow row) {
        return new Dispatch(row.id(), row.dispatchNo(), row.orderId(), row.orderNo(),
                row.materialId(), row.materialCode(), row.materialName(), row.operationSeq(),
                row.operationCode(), row.operationName(), row.workCenterId(), row.workCenterCode(),
                row.workCenterName(), row.workstationId(), row.workstationCode(), row.teamId(),
                row.teamCode(), row.assignedTo(), row.plannedQty(), row.goodQty(), row.defectQty(),
                row.runMinutesPerUnit(), row.status(), MomSupport.dispatchStatusLabel(row.status()),
                MomSupport.iso(row.plannedStart()), MomSupport.iso(row.plannedEnd()),
                row.dispatchedBy(), MomSupport.iso(row.dispatchedAt()),
                MomSupport.iso(row.startedAt()), MomSupport.iso(row.completedAt()), row.remark());
    }

    private static ProductionReport toReport(ReportRow row) {
        return new ProductionReport(row.id(), row.reportNo(), row.dispatchId(), row.orderId(),
                row.orderNo(), row.operationSeq(), row.operationCode(), row.operationName(),
                row.workstationId(), row.teamId(), row.equipmentId(), row.batchNo(), row.goodQty(),
                row.defectQty(), row.reworkQty(), row.laborMinutes(), row.standardMinutes(),
                row.shift(), row.defectReason(), row.reportedBy(),
                MomSupport.iso(row.reportedAt()), row.remark());
    }

    private static Barcode toBarcode(BarcodeRow row) {
        return new Barcode(row.id(), row.barcode(), row.barcodeType(), row.orderId(), row.orderNo(),
                row.batchNo(), row.operationSeq(), row.materialId(), row.materialCode(),
                row.quantity(), row.status(), MomSupport.statusLabel(row.status()),
                MomSupport.iso(row.printedAt()), MomSupport.iso(row.createdAt()));
    }

    private static Wip toWip(WipRow row) {
        return new Wip(row.id(), row.orderId(), row.orderNo(), row.operationSeq(),
                row.operationCode(), row.workstationId(), row.batchNo(), row.inputQty(),
                row.goodQty(), row.defectQty(), row.wipQty(), row.status(),
                "WIP".equals(row.status()) ? "在制" : MomSupport.statusLabel(row.status()),
                MomSupport.iso(row.updatedAt()));
    }

    private static AndonCall toAndon(AndonRow row) {
        return new AndonCall(row.id(), row.callNo(), row.orderId(), row.orderNo(),
                row.dispatchId(), row.workstationId(), row.workCenterId(),
                MomSupport.andonTypeLabel(row.callType()), row.callLevel(), row.description(),
                row.status(), andonStatusLabel(row.status()), row.raisedBy(),
                MomSupport.iso(row.raisedAt()), row.respondedBy(),
                MomSupport.iso(row.respondedAt()), row.resolvedBy(),
                MomSupport.iso(row.resolvedAt()), row.resolution());
    }

    private static String andonStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处理";
            case "RESPONDED" -> "已响应";
            case "RESOLVED" -> "已解决";
            default -> status;
        };
    }

    private record OperationRowView(String operationCode, String name, String workCenterId,
                                    String workCenterCode, String workCenterName,
                                    BigDecimal runMinutesPerUnit, BigDecimal setupMinutes) {
    }
}

package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmConstructionRepository;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.BoqRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.ChangeOrderRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.MeasurementLineRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.MeasurementSheetRow;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.WbsRow;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.BoqItem;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.BoqItemRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.ChangeOrder;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.ChangeOrderRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementLine;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementLineInput;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementSheet;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.MeasurementSheetRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.OutputValue;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 施工计量：工程量清单（BOQ）、变更签证、月度计量单与产值确认。
 *
 * <p>关键控制：</p>
 * <ul>
 *   <li>同一项目同一计量期只允许一张计量单，重复计量返回 409；</li>
 *   <li>清单累计计量量不得超过合同工程量，变更计量不得超过已批准签证工程量；</li>
 *   <li>项目累计计量产值不得超过合同金额 + 已批准变更金额；</li>
 *   <li>审批仅允许 SUBMITTED 状态，审批时再次按行锁校验累计量，防止并发超计量；</li>
 *   <li>审批通过后更新清单/签证已计量量，并同事务发布计量审批与产值确认事件。</li>
 * </ul>
 */
@Service
public class PmMeasurementService {

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final PmProgressService progressService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PmMeasurementService(JdbcTemplate jdbc, PmProjectService projectService,
                                PmProgressService progressService,
                                DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.progressService = progressService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 工程量清单

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<BoqItem> boqItems(String projectId) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, wbs_id, item_code, name, unit, contract_quantity,
                               unit_price, amount, change_quantity, measured_quantity, status, remark, created_by,
                               created_at, updated_at FROM pm_boq_item WHERE tenant_id = ? AND project_id = ?
                        ORDER BY item_code
                        """, PmConstructionRepository.BOQ_MAPPER, tenantId, projectId).stream()
                .map(this::toBoq).toList();
    }

    /**
     * 创建项目，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public BoqItem createBoqItem(String projectId, BoqItemRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String wbsId = PmSupport.trimToNull(request.wbsId());
        if (wbsId != null) {
            requireWbs(tenantId, projectId, wbsId);
        }
        String itemCode = PmSupport.requireText(request.itemCode(), "清单编码");
        String name = PmSupport.requireText(request.name(), "清单名称");
        String unit = PmSupport.requireText(request.unit(), "计量单位");
        BigDecimal quantity = PmSupport.quantity(request.quantity(), "合同工程量");
        BigDecimal unitPrice = PmSupport.nonNegativeAmount(request.unitPrice(), "综合单价");
        BigDecimal amount = PmSupport.amount(quantity.multiply(unitPrice));
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_boq_item
                WHERE tenant_id = ? AND project_id = ? AND item_code = ?
                """, Integer.class, tenantId, projectId, itemCode);
        if (existing != null && existing > 0) {
            throw PmSupport.conflict("清单编码已存在：" + itemCode);
        }
        BigDecimal boqTotal = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_boq_item
                WHERE tenant_id = ? AND project_id = ?
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal used = boqTotal == null ? BigDecimal.ZERO : boqTotal;
        if (project.contractAmount().signum() > 0
                && used.add(amount).compareTo(project.contractAmount()) > 0) {
            throw PmSupport.conflict("工程量清单累计金额超过合同金额 " + project.contractAmount()
                    + "，已录入 " + PmSupport.amount(used));
        }
        String id = PmSupport.id("boq");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_boq_item (id, tenant_id, project_id, wbs_id, item_code, name,
                        unit, contract_quantity, unit_price, amount, change_quantity,
                        measured_quantity, status, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 'ACTIVE', ?, ?, ?, ?)
                    """, id, tenantId, projectId, wbsId, itemCode, name, unit, quantity, unitPrice,
                    amount, PmSupport.trimToNull(request.remark()), PmSupport.operatorId(), now,
                    now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("清单编码已存在：" + itemCode);
        }
        audit(tenantId, "PM_BOQ_ITEM_CREATE", id,
                "项目 " + project.projectNo() + " 新增清单 " + itemCode + " " + name);
        return toBoq(requireBoqRow(tenantId, projectId, id));
    }

    // ---------------------------------------------------------------- 变更签证

    /**
     * 处理相关数据，入参依次为项目标识、状态。
     *
     * @param projectId 项目标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<ChangeOrder> changeOrders(String projectId, String status) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        String suffix = "";
        if (status != null && !status.isBlank()) {
            suffix = " AND c.status = ?";
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("""
                        SELECT c.*, b.name AS boq_item_name
                        FROM pm_change_order c
                        LEFT JOIN pm_boq_item b
                          ON b.tenant_id = c.tenant_id AND b.id = c.boq_item_id
                        WHERE c.tenant_id = ? AND c.project_id = ?
                        """ + suffix + " ORDER BY c.created_at DESC, c.change_no",
                        PmConstructionRepository.CHANGE_ORDER_MAPPER, args.toArray()).stream()
                .map(this::toChangeOrder).toList();
    }

    /**
     * 创建订单，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 订单
     */
    @Transactional
    public ChangeOrder createChangeOrder(String projectId, ChangeOrderRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String changeType = PmSupport.enumValue(request.changeType(),
                Set.of("CHANGE", "VISA"), "变更类型", "CHANGE");
        String title = PmSupport.requireText(request.title(), "变更标题");
        String boqItemId = PmSupport.trimToNull(request.boqItemId());
        BoqRow boq = boqItemId == null ? null : requireBoqRow(tenantId, projectId, boqItemId);
        BigDecimal quantityDelta = PmSupport.nonNegativeQuantity(request.quantityDelta(),
                "变更工程量");
        if (boq == null && quantityDelta.signum() > 0) {
            throw ApiException.badRequest("涉及工程量的变更签证必须指定工程量清单项");
        }
        BigDecimal amount = request.amount() == null
                ? (boq == null ? PmSupport.ZERO_AMOUNT
                        : PmSupport.amount(quantityDelta.multiply(boq.unitPrice())))
                : PmSupport.nonNegativeAmount(request.amount(), "变更金额");
        String id = PmSupport.id("co");
        String changeNo = nextNo("pm_change_order", "change_no", "CO", tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_change_order (id, tenant_id, project_id, change_no, change_type,
                    title, reason, boq_item_id, quantity_delta, amount, measured_quantity, status,
                    requester_id, requester_name, approver, decided_at, decision_note,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'DRAFT', ?, ?, NULL, NULL, NULL, ?, ?)
                """, id, tenantId, projectId, changeNo, changeType, title,
                PmSupport.trimToNull(request.reason()), boqItemId, quantityDelta, amount,
                PmSupport.operatorId(), PmSupport.operatorName(), now, now);
        audit(tenantId, "PM_CHANGE_ORDER_CREATE", id,
                "项目 " + project.projectNo() + " 新建变更签证 " + changeNo);
        return toChangeOrder(requireChangeOrderRow(tenantId, id));
    }

    /**
     * 提交订单，入参依次为changeId 入参。
     *
     * @param changeId changeId 入参
     *
     * @return 订单
     */
    @Transactional
    public ChangeOrder submitChangeOrder(String changeId) {
        String tenantId = PmSupport.requireTenant();
        ChangeOrderRow row = requireChangeOrderRow(tenantId, changeId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿变更签证可以提交，当前状态："
                    + PmSupport.changeOrderStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE pm_change_order SET status = 'SUBMITTED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), tenantId, changeId);
        if (updated == 0) {
            throw PmSupport.conflict("变更签证状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_CHANGE_ORDER_SUBMIT", changeId, "变更签证提交 " + row.changeNo());
        return toChangeOrder(requireChangeOrderRow(tenantId, changeId));
    }

    /**
     * 变更签证审批：批准后签证工程量计入清单可用量；驳回必须填写原因，均不改变已计量量。
     */
    @Transactional
    public ChangeOrder decideChangeOrder(String changeId, boolean approve, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        ChangeOrderRow row = requireChangeOrderRow(tenantId, changeId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批变更签证可以审批，当前状态："
                    + PmSupport.changeOrderStatusLabel(row.status()));
        }
        String note = request == null ? null
                : (approve ? PmSupport.trimToNull(request.comment())
                        : PmSupport.trimToNull(request.reason()));
        if (!approve && note == null) {
            throw ApiException.badRequest("驳回原因不能为空");
        }
        String status = approve ? "APPROVED" : "REJECTED";
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_change_order SET status = ?, approver = ?, decided_at = ?,
                    decision_note = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, status, PmSupport.operatorId(), now,
                note == null ? (approve ? "变更签证审批通过" : null) : note, now, tenantId,
                changeId);
        if (updated == 0) {
            throw PmSupport.conflict("变更签证状态已变化，请刷新后重试");
        }
        if (approve && row.boqItemId() != null && row.quantityDelta().signum() > 0) {
            jdbc.update("""
                    UPDATE pm_boq_item SET change_quantity = change_quantity + ?, updated_at = ?
                    WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, row.quantityDelta(), now, tenantId, row.projectId(), row.boqItemId());
        }
        ChangeOrderRow decided = requireChangeOrderRow(tenantId, changeId);
        if (approve) {
            publishChangeOrderApproved(tenantId, decided);
        }
        audit(tenantId, approve ? "PM_CHANGE_ORDER_APPROVE" : "PM_CHANGE_ORDER_REJECT",
                changeId, "变更签证 " + row.changeNo() + (approve ? " 审批通过" : " 驳回"));
        return toChangeOrder(decided);
    }

    // ---------------------------------------------------------------- 月度计量

    /**
     * 处理相关数据，入参依次为项目标识、期间、状态。
     *
     * @param projectId 项目标识
     *
     * @param period 期间
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<MeasurementSheet> measurementSheets(String projectId, String period, String status) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        StringBuilder suffix = new StringBuilder();
        if (period != null && !period.isBlank()) {
            suffix.append(" AND s.period_no = ?");
            args.add(PmSupport.period(period, "计量期"));
        }
        if (status != null && !status.isBlank()) {
            suffix.append(" AND s.status = ?");
            args.add(status.trim().toUpperCase());
        }
        return jdbc.query("""
                        SELECT s.*, p.project_no FROM pm_measurement_sheet s
                        JOIN pm_project p ON p.tenant_id = s.tenant_id AND p.id = s.project_id
                        WHERE s.tenant_id = ? AND s.project_id = ?
                        """ + suffix + " ORDER BY s.period_no DESC, s.sheet_no DESC",
                        PmConstructionRepository.MEASUREMENT_SHEET_MAPPER, args.toArray()).stream()
                .map(row -> toMeasurement(row, lines(tenantId, row.id()))).toList();
    }

    /**
     * 处理相关数据，入参依次为sheetId 入参。
     *
     * @param sheetId sheetId 入参
     *
     * @return 相关数据
     */
    public MeasurementSheet measurementSheet(String sheetId) {
        String tenantId = PmSupport.requireTenant();
        MeasurementSheetRow row = requireSheetRow(tenantId, sheetId);
        projectService.requireProject(tenantId, row.projectId());
        return toMeasurement(row, lines(tenantId, sheetId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MeasurementSheet createMeasurementSheet(MeasurementSheetRequest request) {
        String tenantId = PmSupport.requireTenant();
        String projectId = PmSupport.requireText(request.projectId(), "项目");
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String period = PmSupport.period(request.period(), "计量期");
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, status FROM pm_measurement_sheet
                WHERE tenant_id = ? AND project_id = ? AND period_no = ?
                """, tenantId, projectId, period);
        String existingId = existing.isEmpty() ? null : String.valueOf(existing.get(0).get("id"));
        String existingStatus = existing.isEmpty() ? null
                : String.valueOf(existing.get(0).get("status"));
        if (existingId != null && !"REJECTED".equals(existingStatus)) {
            throw PmSupport.conflict("项目 " + project.projectNo() + " 在 " + period
                    + " 已存在计量单，请勿重复计量");
        }
        String contractId = resolveContract(tenantId, project, request.contractId());
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("计量明细不能为空");
        }
        BigDecimal retentionRate = request.retentionRate() == null
                ? new BigDecimal("0.05")
                : PmSupport.ratio(request.retentionRate(), "质保金比例");
        if (retentionRate.compareTo(new BigDecimal("0.20")) > 0) {
            throw ApiException.badRequest("质保金比例不得超过 20%");
        }
        List<PendingLine> pending = new ArrayList<>();
        Set<String> keys = new HashSet<>();
        BigDecimal boqAmount = PmSupport.ZERO_AMOUNT;
        BigDecimal changeAmount = PmSupport.ZERO_AMOUNT;
        for (MeasurementLineInput input : request.lines()) {
            if (input == null) {
                continue;
            }
            String boqItemId = PmSupport.requireText(input.boqItemId(), "清单项");
            BoqRow boq = requireBoqRow(tenantId, projectId, boqItemId);
            BigDecimal current = PmSupport.quantity(input.currentQuantity(), "本期工程量");
            String changeOrderId = PmSupport.trimToNull(input.changeOrderId());
            String sourceType;
            String lineKey;
            BigDecimal cumulative;
            BigDecimal unitPrice;
            if (changeOrderId == null) {
                sourceType = "BOQ";
                lineKey = "BOQ:" + boq.id();
                unitPrice = boq.unitPrice();
                cumulative = boq.measuredQuantity().add(current);
                if (cumulative.compareTo(boq.contractQuantity()) > 0) {
                    throw PmSupport.conflict("清单 " + boq.itemCode() + " 超计量：合同工程量 "
                            + boq.contractQuantity() + "，已计量 " + boq.measuredQuantity()
                            + "，本期 " + current + "，可用 "
                            + boq.contractQuantity().subtract(boq.measuredQuantity()));
                }
            } else {
                ChangeOrderRow change = requireChangeOrderRow(tenantId, changeOrderId);
                if (!projectId.equals(change.projectId())) {
                    throw ApiException.badRequest("变更签证不属于该项目：" + changeOrderId);
                }
                if (!"APPROVED".equals(change.status())) {
                    throw PmSupport.conflict("变更签证尚未批准，不能计量：" + change.changeNo());
                }
                if (!boqItemId.equals(change.boqItemId())) {
                    throw ApiException.badRequest("变更签证与清单项不匹配：" + changeOrderId);
                }
                sourceType = "CHANGE";
                lineKey = "CHANGE:" + change.id();
                cumulative = change.measuredQuantity().add(current);
                if (cumulative.compareTo(change.quantityDelta()) > 0) {
                    throw PmSupport.conflict("变更签证 " + change.changeNo() + " 超计量：批准工程量 "
                            + change.quantityDelta() + "，已计量 " + change.measuredQuantity()
                            + "，本期 " + current);
                }
                unitPrice = change.amount().divide(change.quantityDelta(), 2,
                        RoundingMode.HALF_UP);
            }
            if (!keys.add(lineKey)) {
                throw ApiException.badRequest("同一清单项/变更签证在本计量单内重复出现：" + lineKey);
            }
            BigDecimal lineAmount = PmSupport.amount(current.multiply(unitPrice));
            pending.add(new PendingLine(boq, changeOrderId, sourceType, lineKey, current,
                    cumulative, unitPrice, lineAmount, PmSupport.trimToNull(input.remark())));
            if ("CHANGE".equals(sourceType)) {
                changeAmount = changeAmount.add(lineAmount);
            } else {
                boqAmount = boqAmount.add(lineAmount);
            }
        }
        if (pending.isEmpty()) {
            throw ApiException.badRequest("计量明细不能为空");
        }
        BigDecimal grossAmount = boqAmount.add(changeAmount);
        assertProjectMeasurementCap(tenantId, project, grossAmount);
        BigDecimal retentionAmount = PmSupport.amount(grossAmount.multiply(retentionRate));
        BigDecimal payableAmount = PmSupport.amount(grossAmount.subtract(retentionAmount));
        if (existingId != null) {
            // 驳回后允许在同一计量期重新编制：复用原计量单号，清空旧明细并重置审批痕迹。
            int resubmitted = jdbc.update("""
                    UPDATE pm_measurement_sheet SET contract_id = ?, measurement_date = ?,
                        boq_amount = ?, change_amount = ?, gross_amount = ?, retention_rate = ?,
                        retention_amount = ?, payable_amount = ?, status = 'DRAFT',
                        submitted_by = NULL, submitted_at = NULL, approved_by = NULL,
                        approved_at = NULL, reject_reason = NULL, remark = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'REJECTED'
                    """, contractId,
                    PmSupport.date(request.measurementDate(), "计量日期", LocalDate.now()),
                    boqAmount, changeAmount, grossAmount, retentionRate, retentionAmount,
                    payableAmount, PmSupport.trimToNull(request.remark()),
                    Timestamp.from(Instant.now()), tenantId, existingId);
            if (resubmitted == 0) {
                throw PmSupport.conflict("计量单状态已变化，请刷新后重试");
            }
            jdbc.update("DELETE FROM pm_measurement_line WHERE tenant_id = ? AND sheet_id = ?",
                    tenantId, existingId);
            for (PendingLine line : pending) {
                insertLine(tenantId, projectId, existingId, line);
            }
            MeasurementSheetRow reused = requireSheetRow(tenantId, existingId);
            audit(tenantId, "PM_MEASUREMENT_RESUBMIT", existingId,
                    "计量单 " + reused.sheetNo() + " 重新编制，本期产值 " + grossAmount);
            return toMeasurement(reused, lines(tenantId, existingId));
        }
        MeasurementSheetRow row = insertSheet(tenantId, project, contractId, period, request,
                boqAmount, changeAmount, grossAmount, retentionRate, retentionAmount,
                payableAmount);
        for (PendingLine line : pending) {
            insertLine(tenantId, projectId, row.id(), line);
        }
        audit(tenantId, "PM_MEASUREMENT_CREATE", row.id(),
                "项目 " + project.projectNo() + " 新建计量单 " + row.sheetNo() + "，本期产值 "
                        + grossAmount);
        return toMeasurement(row, lines(tenantId, row.id()));
    }

    /**
     * 提交相关数据，入参依次为sheetId 入参。
     *
     * @param sheetId sheetId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public MeasurementSheet submitMeasurementSheet(String sheetId) {
        String tenantId = PmSupport.requireTenant();
        MeasurementSheetRow row = requireSheetRow(tenantId, sheetId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿计量单可以提交，当前状态："
                    + PmSupport.measurementStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE pm_measurement_sheet SET status = 'SUBMITTED', submitted_by = ?,
                    submitted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, PmSupport.operatorId(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()), tenantId, sheetId);
        if (updated == 0) {
            throw PmSupport.conflict("计量单状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_MEASUREMENT_SUBMIT", sheetId, "计量单提交 " + row.sheetNo());
        return toMeasurement(requireSheetRow(tenantId, sheetId), lines(tenantId, sheetId));
    }

    /**
     * 计量单审批：按行锁重新校验清单/签证累计量，更新已计量量并发布计量审批与产值确认事件。
     */
    @Transactional
    public MeasurementSheet approveMeasurementSheet(String sheetId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        MeasurementSheetRow row = requireSheetRow(tenantId, sheetId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批计量单可以审批，当前状态："
                    + PmSupport.measurementStatusLabel(row.status()));
        }
        List<MeasurementLineRow> lines = lines(tenantId, sheetId);
        Map<String, BoqRow> boqLocked = new HashMap<>();
        Map<String, ChangeOrderRow> changeLocked = new HashMap<>();
        for (MeasurementLineRow line : lines) {
            if ("CHANGE".equals(line.sourceType())) {
                ChangeOrderRow change = changeLocked.computeIfAbsent(line.changeOrderId(),
                        id -> lockChangeOrder(tenantId, id));
                if (change.measuredQuantity().add(line.currentQuantity())
                        .compareTo(change.quantityDelta()) > 0) {
                    throw PmSupport.conflict("变更签证 " + change.changeNo() + " 超计量：批准工程量 "
                            + change.quantityDelta() + "，已计量 " + change.measuredQuantity());
                }
            } else {
                BoqRow boq = boqLocked.computeIfAbsent(line.boqItemId(),
                        id -> lockBoqItem(tenantId, id));
                if (boq.measuredQuantity().add(line.currentQuantity())
                        .compareTo(boq.contractQuantity()) > 0) {
                    throw PmSupport.conflict("清单 " + boq.itemCode() + " 超计量：合同工程量 "
                            + boq.contractQuantity() + "，已计量 " + boq.measuredQuantity());
                }
            }
        }
        ProjectRow project = projectService.requireProject(tenantId, row.projectId());
        assertProjectMeasurementCap(tenantId, project, row.grossAmount());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_measurement_sheet SET status = 'APPROVED', approved_by = ?,
                    approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, PmSupport.operatorId(), now, now, tenantId, sheetId);
        if (updated == 0) {
            throw PmSupport.conflict("计量单状态已变化，请刷新后重试");
        }
        for (MeasurementLineRow line : lines) {
            BigDecimal actualCumulative;
            if ("CHANGE".equals(line.sourceType())) {
                jdbc.update("""
                        UPDATE pm_change_order SET measured_quantity = measured_quantity + ?,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, line.currentQuantity(), now, tenantId, line.changeOrderId());
                actualCumulative = changeLocked.get(line.changeOrderId()).measuredQuantity()
                        .add(line.currentQuantity());
            } else {
                jdbc.update("""
                        UPDATE pm_boq_item SET measured_quantity = measured_quantity + ?,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, line.currentQuantity(), now, tenantId, line.boqItemId());
                actualCumulative = boqLocked.get(line.boqItemId()).measuredQuantity()
                        .add(line.currentQuantity());
            }
            jdbc.update("""
                    UPDATE pm_measurement_line SET cumulative_quantity = ?
                    WHERE tenant_id = ? AND id = ?
                    """, actualCumulative, tenantId, line.id());
        }
        MeasurementSheetRow approved = requireSheetRow(tenantId, sheetId);
        publishMeasurementApproved(tenantId, project, approved);
        BigDecimal cumulative = approvedGross(tenantId, row.projectId());
        publishOutputValue(tenantId, project, approved, cumulative);
        audit(tenantId, "PM_MEASUREMENT_APPROVE", sheetId,
                "计量单 " + approved.sheetNo() + " 审批通过，本期产值 " + approved.grossAmount()
                        + "，累计 " + cumulative);
        return toMeasurement(approved, lines(tenantId, sheetId));
    }

    /**
     * 驳回相关数据，入参依次为sheetId 入参、请求体。
     *
     * @param sheetId sheetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MeasurementSheet rejectMeasurementSheet(String sheetId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        MeasurementSheetRow row = requireSheetRow(tenantId, sheetId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批计量单可以驳回，当前状态："
                    + PmSupport.measurementStatusLabel(row.status()));
        }
        String reason = request == null ? null : PmSupport.trimToNull(request.reason());
        if (reason == null) {
            throw ApiException.badRequest("驳回原因不能为空");
        }
        int updated = jdbc.update("""
                UPDATE pm_measurement_sheet SET status = 'REJECTED', reject_reason = ?,
                    approved_by = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, reason, PmSupport.operatorId(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()), tenantId, sheetId);
        if (updated == 0) {
            throw PmSupport.conflict("计量单状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_MEASUREMENT_REJECT", sheetId, "计量单驳回 " + row.sheetNo());
        return toMeasurement(requireSheetRow(tenantId, sheetId), lines(tenantId, sheetId));
    }

    // ---------------------------------------------------------------- 产值汇总

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public OutputValue outputValue(String projectId) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireProject(tenantId, projectId);
        List<BoqItem> items = boqItems(projectId);
        BigDecimal boqAmount = items.stream().map(BoqItem::amount)
                .reduce(PmSupport.ZERO_AMOUNT, BigDecimal::add);
        BigDecimal approvedChanges = approvedChangeAmount(tenantId, projectId);
        Map<String, BigDecimal> measured = measuredAmounts(tenantId, projectId);
        BigDecimal cumulative = approvedGross(tenantId, projectId);
        BigDecimal retention = jdbc.queryForObject("""
                SELECT COALESCE(SUM(retention_amount), 0) FROM pm_measurement_sheet
                WHERE tenant_id = ? AND project_id = ? AND status = 'APPROVED'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal payable = jdbc.queryForObject("""
                SELECT COALESCE(SUM(payable_amount), 0) FROM pm_measurement_sheet
                WHERE tenant_id = ? AND project_id = ? AND status = 'APPROVED'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal measuredPercent = project.contractAmount().signum() > 0
                ? cumulative.divide(project.contractAmount(), 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        Map<String, BigDecimal> subcontract = subcontractAmounts(tenantId, projectId);
        String contractId = jdbc.queryForObject("""
                SELECT contract_id FROM pm_project WHERE tenant_id = ? AND id = ?
                """, String.class, tenantId, projectId);
        return new OutputValue(project.id(), project.projectNo(), PmSupport.trimToNull(contractId),
                PmSupport.amount(project.contractAmount()), PmSupport.amount(project.budgetAmount()),
                approvedChanges, boqAmount, measured.get("BOQ"), measured.get("CHANGE"),
                PmSupport.amount(cumulative), PmSupport.amount(retention),
                PmSupport.amount(payable), measuredPercent,
                progressService.wbsProgress(tenantId, projectId),
                progressService.visualProgressPercent(tenantId, projectId),
                subcontract.get("CONTRACT"), subcontract.get("MEASURED"),
                subcontract.get("SETTLED"), subcontract.get("PAYABLE"), items);
    }

    // ---------------------------------------------------------------- 内部方法

    private record PendingLine(BoqRow boq, String changeOrderId, String sourceType,
                               String lineKey, BigDecimal currentQuantity,
                               BigDecimal cumulativeQuantity, BigDecimal unitPrice,
                               BigDecimal amount, String remark) {
    }

    private MeasurementSheetRow insertSheet(String tenantId, ProjectRow project, String contractId,
                                            String period, MeasurementSheetRequest request,
                                            BigDecimal boqAmount, BigDecimal changeAmount,
                                            BigDecimal grossAmount, BigDecimal retentionRate,
                                            BigDecimal retentionAmount, BigDecimal payableAmount) {
        String id = PmSupport.id("ms");
        String sheetNo = nextNo("pm_measurement_sheet", "sheet_no", "MS", tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_measurement_sheet (id, tenant_id, project_id, contract_id,
                        sheet_no, period_no, measurement_date, boq_amount, change_amount,
                        gross_amount, retention_rate, retention_amount, payable_amount, status,
                        submitted_by, submitted_at, approved_by, approved_at, reject_reason,
                        remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, NULL,
                        NULL, NULL, ?, ?, ?, ?)
                    """, id, tenantId, project.id(), contractId, sheetNo, period,
                    PmSupport.date(request.measurementDate(), "计量日期", LocalDate.now()),
                    boqAmount, changeAmount, grossAmount, retentionRate, retentionAmount,
                    payableAmount, PmSupport.trimToNull(request.remark()),
                    PmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("项目 " + project.projectNo() + " 在 " + period
                    + " 已存在计量单，请勿重复计量");
        }
        return requireSheetRow(tenantId, id);
    }

    private void insertLine(String tenantId, String projectId, String sheetId,
                            PendingLine line) {
        jdbc.update("""
                INSERT INTO pm_measurement_line (id, tenant_id, sheet_id, project_id, boq_item_id,
                    change_order_id, source_type, line_key, current_quantity, cumulative_quantity,
                    unit_price, amount, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, PmSupport.id("ml"), tenantId, sheetId, projectId, line.boq().id(),
                line.changeOrderId(), line.sourceType(), line.lineKey(), line.currentQuantity(),
                line.cumulativeQuantity(), line.unitPrice(), line.amount(), line.remark(),
                Timestamp.from(Instant.now()));
    }

    private String resolveContract(String tenantId, ProjectRow project, String requested) {
        String contractId = PmSupport.trimToNull(requested);
        if (contractId == null) {
            contractId = jdbc.queryForObject("""
                    SELECT contract_id FROM pm_project WHERE tenant_id = ? AND id = ?
                    """, String.class, tenantId, project.id());
            contractId = PmSupport.trimToNull(contractId);
        }
        if (contractId == null) {
            return null;
        }
        List<Map<String, Object>> contracts = jdbc.queryForList("""
                SELECT project_id, status FROM pm_project_contract
                WHERE tenant_id = ? AND contract_id = ?
                """, tenantId, contractId);
        if (contracts.isEmpty()) {
            throw ApiException.badRequest("合同不存在或尚未同步到项目域：" + contractId);
        }
        Map<String, Object> contract = contracts.get(0);
        Object contractProject = contract.get("project_id");
        if (contractProject != null && !project.id().equals(String.valueOf(contractProject))) {
            throw ApiException.badRequest("合同不属于该项目：" + contractId);
        }
        if (!"EFFECTIVE".equals(String.valueOf(contract.get("status")))) {
            throw PmSupport.conflict("合同尚未生效，不能计量：" + contractId);
        }
        return contractId;
    }

    private void assertProjectMeasurementCap(String tenantId, ProjectRow project,
                                             BigDecimal currentGross) {
        BigDecimal cap = project.contractAmount().add(approvedChangeAmount(tenantId, project.id()));
        if (cap.signum() <= 0) {
            return;
        }
        BigDecimal approved = approvedGross(tenantId, project.id());
        if (approved.add(currentGross).compareTo(cap) > 0) {
            throw PmSupport.conflict("累计计量产值超过合同金额与已批准变更合计 " + cap
                    + "，已批准 " + approved + "，本期 " + currentGross);
        }
    }

    private BigDecimal approvedGross(String tenantId, String projectId) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(gross_amount), 0) FROM pm_measurement_sheet
                WHERE tenant_id = ? AND project_id = ? AND status = 'APPROVED'
                """, BigDecimal.class, tenantId, projectId);
        return PmSupport.amount(value);
    }

    private BigDecimal approvedChangeAmount(String tenantId, String projectId) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_change_order
                WHERE tenant_id = ? AND project_id = ? AND status = 'APPROVED'
                """, BigDecimal.class, tenantId, projectId);
        return PmSupport.amount(value);
    }

    private Map<String, BigDecimal> measuredAmounts(String tenantId, String projectId) {
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        amounts.put("BOQ", PmSupport.ZERO_AMOUNT);
        amounts.put("CHANGE", PmSupport.ZERO_AMOUNT);
        jdbc.query("""
                SELECT source_type, COALESCE(SUM(amount), 0) total
                FROM pm_measurement_line l
                JOIN pm_measurement_sheet s
                  ON s.tenant_id = l.tenant_id AND s.id = l.sheet_id AND s.status = 'APPROVED'
                WHERE l.tenant_id = ? AND l.project_id = ?
                GROUP BY source_type
                """, rs -> {
                    amounts.put(rs.getString("source_type"),
                            PmSupport.amount(rs.getBigDecimal("total")));
                }, tenantId, projectId);
        return amounts;
    }

    private Map<String, BigDecimal> subcontractAmounts(String tenantId, String projectId) {
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        amounts.put("CONTRACT", PmSupport.ZERO_AMOUNT);
        amounts.put("MEASURED", PmSupport.ZERO_AMOUNT);
        amounts.put("SETTLED", PmSupport.ZERO_AMOUNT);
        amounts.put("PAYABLE", PmSupport.ZERO_AMOUNT);
        BigDecimal contract = jdbc.queryForObject("""
                SELECT COALESCE(SUM(contract_amount), 0) FROM pm_subcontract
                WHERE tenant_id = ? AND project_id = ? AND status = 'ACTIVE'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal measured = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_subcontract_measurement
                WHERE tenant_id = ? AND project_id = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal settled = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM pm_subcontract_settlement
                WHERE tenant_id = ? AND project_id = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, projectId);
        BigDecimal payable = jdbc.queryForObject("""
                SELECT COALESCE(SUM(payable_amount), 0) FROM pm_subcontract_settlement
                WHERE tenant_id = ? AND project_id = ? AND status = 'CONFIRMED'
                """, BigDecimal.class, tenantId, projectId);
        amounts.put("CONTRACT", PmSupport.amount(contract));
        amounts.put("MEASURED", PmSupport.amount(measured));
        amounts.put("SETTLED", PmSupport.amount(settled));
        amounts.put("PAYABLE", PmSupport.amount(payable));
        return amounts;
    }

    private WbsRow requireWbs(String tenantId, String projectId, String wbsId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, parent_id, code, name, wbs_level, sort_order, weight,
                               description, created_at, updated_at FROM pm_wbs_node
                        WHERE tenant_id = ? AND project_id = ? AND id = ?
                        """, PmRepository.WBS_MAPPER, tenantId, projectId, wbsId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("WBS 节点不属于该项目：" + wbsId));
    }

    private BoqRow requireBoqRow(String tenantId, String projectId, String boqItemId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, wbs_id, item_code, name, unit, contract_quantity,
                               unit_price, amount, change_quantity, measured_quantity, status, remark, created_by,
                               created_at, updated_at FROM pm_boq_item
                        WHERE tenant_id = ? AND project_id = ? AND id = ?
                        """, PmConstructionRepository.BOQ_MAPPER, tenantId, projectId, boqItemId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("工程量清单项不属于该项目："
                        + boqItemId));
    }

    private BoqRow lockBoqItem(String tenantId, String boqItemId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, wbs_id, item_code, name, unit, contract_quantity,
                               unit_price, amount, change_quantity, measured_quantity, status, remark, created_by,
                               created_at, updated_at FROM pm_boq_item WHERE tenant_id = ? AND id = ? FOR UPDATE
                        """, PmConstructionRepository.BOQ_MAPPER, tenantId, boqItemId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("工程量清单不存在：" + boqItemId));
    }

    private ChangeOrderRow requireChangeOrderRow(String tenantId, String changeId) {
        return jdbc.query("""
                        SELECT c.*, b.name AS boq_item_name FROM pm_change_order c
                        LEFT JOIN pm_boq_item b
                          ON b.tenant_id = c.tenant_id AND b.id = c.boq_item_id
                        WHERE c.tenant_id = ? AND c.id = ?
                        """, PmConstructionRepository.CHANGE_ORDER_MAPPER, tenantId, changeId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("变更签证不存在：" + changeId));
    }

    private ChangeOrderRow lockChangeOrder(String tenantId, String changeId) {
        jdbc.query("""
                        SELECT id FROM pm_change_order WHERE tenant_id = ? AND id = ? FOR UPDATE
                        """, (rs, i) -> rs.getString(1), tenantId, changeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("变更签证不存在：" + changeId));
        return requireChangeOrderRow(tenantId, changeId);
    }

    private MeasurementSheetRow requireSheetRow(String tenantId, String sheetId) {
        return jdbc.query("""
                        SELECT s.*, p.project_no FROM pm_measurement_sheet s
                        JOIN pm_project p ON p.tenant_id = s.tenant_id AND p.id = s.project_id
                        WHERE s.tenant_id = ? AND s.id = ?
                        """, PmConstructionRepository.MEASUREMENT_SHEET_MAPPER, tenantId, sheetId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("计量单不存在：" + sheetId));
    }

    private List<MeasurementLineRow> lines(String tenantId, String sheetId) {
        return jdbc.query("""
                SELECT l.*, b.item_code AS boq_item_code, b.name AS boq_item_name
                FROM pm_measurement_line l
                LEFT JOIN pm_boq_item b
                  ON b.tenant_id = l.tenant_id AND b.id = l.boq_item_id
                WHERE l.tenant_id = ? AND l.sheet_id = ?
                ORDER BY l.source_type, b.item_code
                """, PmConstructionRepository.MEASUREMENT_LINE_MAPPER, tenantId, sheetId);
    }

    private String nextNo(String table, String column, String prefix, String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(table, column, tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String table, String column, String tenantId, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?"
                + " AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private void publishMeasurementApproved(String tenantId, ProjectRow project,
                                            MeasurementSheetRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("measurementId", row.id());
        payload.put("sheetNo", row.sheetNo());
        payload.put("period", row.period());
        payload.put("contractId", row.contractId());
        payload.put("tenantId", tenantId);
        payload.put("boqAmount", PmSupport.amount(row.boqAmount()));
        payload.put("changeAmount", PmSupport.amount(row.changeAmount()));
        payload.put("grossAmount", PmSupport.amount(row.grossAmount()));
        payload.put("retentionRate", row.retentionRate());
        payload.put("retentionAmount", PmSupport.amount(row.retentionAmount()));
        payload.put("payableAmount", PmSupport.amount(row.payableAmount()));
        payload.put("currency", project.currency());
        payload.put("customerId", project.customerId());
        payload.put("customerName", project.customerName());
        payload.put("approvedBy", row.approvedBy());
        payload.put("approvedAt", PmSupport.iso(row.approvedAt()));
        eventPublisher.publish(PmTopics.MEASUREMENT_APPROVED, PmTopics.MEASUREMENT_APPROVED,
                payload);
    }

    private void publishOutputValue(String tenantId, ProjectRow project, MeasurementSheetRow row,
                                    BigDecimal cumulative) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("measurementId", row.id());
        payload.put("period", row.period());
        payload.put("tenantId", tenantId);
        payload.put("grossAmount", PmSupport.amount(row.grossAmount()));
        payload.put("cumulativeMeasuredAmount", PmSupport.amount(cumulative));
        payload.put("contractAmount", PmSupport.amount(project.contractAmount()));
        payload.put("measuredPercent", project.contractAmount().signum() > 0
                ? cumulative.divide(project.contractAmount(), 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP));
        payload.put("currency", project.currency());
        payload.put("recognizedOn", PmSupport.dateText(row.approvedAt() == null ? LocalDate.now()
                : row.approvedAt().toInstant().atZone(ZoneOffset.UTC).toLocalDate()));
        eventPublisher.publish(PmTopics.OUTPUT_VALUE_RECOGNIZED, PmTopics.OUTPUT_VALUE_RECOGNIZED,
                payload);
    }

    private void publishChangeOrderApproved(String tenantId, ChangeOrderRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", row.projectId());
        payload.put("changeOrderId", row.id());
        payload.put("changeNo", row.changeNo());
        payload.put("changeType", row.changeType());
        payload.put("tenantId", tenantId);
        payload.put("boqItemId", row.boqItemId());
        payload.put("quantityDelta", row.quantityDelta());
        payload.put("amount", PmSupport.amount(row.amount()));
        payload.put("approvedBy", row.approver());
        payload.put("approvedAt", PmSupport.iso(row.decidedAt()));
        eventPublisher.publish(PmTopics.CHANGE_ORDER_APPROVED, PmTopics.CHANGE_ORDER_APPROVED,
                payload);
    }

    private BoqItem toBoq(BoqRow row) {
        BigDecimal allowable = row.contractQuantity().add(row.changeQuantity());
        BigDecimal remaining = allowable.subtract(row.measuredQuantity());
        BigDecimal measuredPercent = allowable.signum() > 0
                ? row.measuredQuantity().divide(allowable, 4, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        return new BoqItem(row.id(), row.projectId(), row.wbsId(), row.itemCode(), row.name(),
                row.unit(), row.contractQuantity(), PmSupport.amount(row.unitPrice()),
                PmSupport.amount(row.amount()), row.changeQuantity(), row.measuredQuantity(),
                remaining.setScale(4, RoundingMode.HALF_UP), measuredPercent, row.status(),
                row.remark(), PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private ChangeOrder toChangeOrder(ChangeOrderRow row) {
        return new ChangeOrder(row.id(), row.projectId(), row.changeNo(), row.changeType(),
                PmSupport.changeOrderTypeLabel(row.changeType()), row.title(), row.reason(),
                row.boqItemId(), row.boqItemName(), row.quantityDelta(),
                PmSupport.amount(row.amount()), row.measuredQuantity(), row.status(),
                PmSupport.changeOrderStatusLabel(row.status()), row.requesterId(),
                row.requesterName(), row.approver(), PmSupport.iso(row.decidedAt()),
                row.decisionNote(), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private MeasurementSheet toMeasurement(MeasurementSheetRow row,
                                           List<MeasurementLineRow> lines) {
        List<MeasurementLine> items = lines.stream().map(line -> new MeasurementLine(line.id(),
                line.boqItemId(), line.boqItemCode(), line.boqItemName(), line.changeOrderId(),
                line.sourceType(), line.currentQuantity(), line.cumulativeQuantity(),
                PmSupport.amount(line.unitPrice()), PmSupport.amount(line.amount()),
                line.remark())).toList();
        return new MeasurementSheet(row.id(), row.projectId(), row.projectNo(), row.contractId(),
                row.sheetNo(), row.period(), PmSupport.dateText(row.measurementDate()),
                PmSupport.amount(row.boqAmount()), PmSupport.amount(row.changeAmount()),
                PmSupport.amount(row.grossAmount()), row.retentionRate(),
                PmSupport.amount(row.retentionAmount()), PmSupport.amount(row.payableAmount()),
                row.status(), PmSupport.measurementStatusLabel(row.status()), row.submittedBy(),
                PmSupport.iso(row.submittedAt()), row.approvedBy(),
                PmSupport.iso(row.approvedAt()), row.rejectReason(), row.remark(), items,
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_measurement",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

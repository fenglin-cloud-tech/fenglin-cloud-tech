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
import com.fenglin.cloud.mom.dao.MomRepository.EightDRow;
import com.fenglin.cloud.mom.dao.MomRepository.InspectionItemRow;
import com.fenglin.cloud.mom.dao.MomRepository.InspectionRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.NcrRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.SamplingPlanRow;
import com.fenglin.cloud.mom.dao.MomRepository.SpcRow;
import com.fenglin.cloud.mom.dao.MomRepository.TraceRow;
import com.fenglin.cloud.mom.dto.MomDtos.EightDReport;
import com.fenglin.cloud.mom.dto.MomDtos.EightDRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Inspection;
import com.fenglin.cloud.mom.dto.MomDtos.InspectionItem;
import com.fenglin.cloud.mom.dto.MomDtos.InspectionItemInput;
import com.fenglin.cloud.mom.dto.MomDtos.InspectionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.Ncr;
import com.fenglin.cloud.mom.dto.MomDtos.NcrActionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.NcrRequest;
import com.fenglin.cloud.mom.dto.MomDtos.SamplingPlan;
import com.fenglin.cloud.mom.dto.MomDtos.SamplingPlanRequest;
import com.fenglin.cloud.mom.dto.MomDtos.SpcSample;
import com.fenglin.cloud.mom.dto.MomDtos.SpcSampleRequest;
import com.fenglin.cloud.mom.dto.MomDtos.TraceabilityRecord;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-03 质量管理：IQC/IPQC/OQC 检验单、抽样方案、检验项判定、NCR 不良处理、8D 报告、
 * 批次/序列号追溯与 SPC 控制图数据。
 *
 * <p>检验单按检验项汇总判定；不合格可转 NCR，NCR 创建时经事务性 Outbox 投递
 * {@code fl.mom.quality.ncr.v1}；检验与报工均写入批次/序列号追溯链。</p>
 */
@Service
public class MomQualityService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomWorkOrderService workOrders;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomQualityService(JdbcTemplate jdbc, MomSequence sequence,
                             MomMasterDataService masterData, MomWorkOrderService workOrders,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.workOrders = workOrders;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 抽样方案

    /**
     * 处理相关数据，入参依次为inspectionType 入参、状态。
     *
     * @param inspectionType inspectionType 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<SamplingPlan> samplingPlans(String inspectionType, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, plan_no, name, inspection_type, lot_size_min, "
                + "lot_size_max, sample_size, aql, accept_qty, reject_qty, status, remark, created_at, "
                + "updated_at FROM mom_sampling_plan WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (inspectionType != null && !inspectionType.isBlank()) {
            sql.append(" AND inspection_type = ?");
            args.add(inspectionType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY plan_no");
        return jdbc.query(sql.toString(), MomRepository.SAMPLING_PLAN_MAPPER, args.toArray())
                .stream().map(MomQualityService::toPlan).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SamplingPlan createSamplingPlan(SamplingPlanRequest request) {
        String tenantId = MomSupport.requireTenant();
        String type = MomSupport.enumValue(request.inspectionType(), MomSupport.INSPECTION_TYPES,
                "检验类型", "IQC");
        int lotMin = MomSupport.intValue(request.lotSizeMin(), 1, "批量下限", 1, 1000000);
        int lotMax = MomSupport.intValue(request.lotSizeMax(), lotMin, "批量上限", lotMin, 1000000);
        if (lotMax < lotMin) {
            throw ApiException.badRequest("批量上限不能小于下限");
        }
        int sampleSize = MomSupport.intValue(request.sampleSize(), 5, "样本量", 1, 1000000);
        int acceptQty = MomSupport.intValue(request.acceptQty(), 0, "允收数", 0, 1000000);
        int rejectQty = MomSupport.intValue(request.rejectQty(), acceptQty + 1, "拒收数",
                acceptQty + 1, 1000000);
        String planNo = sequence.next(tenantId, "SP");
        String id = MomSupport.id("sp");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_sampling_plan (id, tenant_id, plan_no, name, inspection_type,
                    lot_size_min, lot_size_max, sample_size, aql, accept_qty, reject_qty, status,
                    remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, planNo, MomSupport.requireText(request.name(), "方案名称"), type,
                lotMin, lotMax, sampleSize,
                request.aql() == null ? new BigDecimal("1.00") : MomSupport.percent(request.aql()),
                acceptQty, rejectQty,
                MomSupport.enumValue(request.status(), MomSupport.ACTIVE_STATUSES, "方案状态",
                        "ACTIVE"),
                MomSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "MOM_SAMPLING_PLAN_CREATE", id, "创建抽样方案 " + planNo);
        return toPlan(requirePlan(tenantId, id));
    }

    // ---------------------------------------------------------------- 检验单

    public List<Inspection> inspections(String inspectionType, String status, String orderId,
                                        String batchNo) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, inspection_no, inspection_type, order_id, "
                + "order_no, material_id, material_code, material_name, batch_no, serial_no, sampling_plan_id, "
                + "lot_qty, sample_qty, defect_qty, result, status, inspector, inspected_at, remark, created_at, "
                + "updated_at FROM mom_inspection WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (inspectionType != null && !inspectionType.isBlank()) {
            sql.append(" AND inspection_type = ?");
            args.add(inspectionType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        if (batchNo != null && !batchNo.isBlank()) {
            sql.append(" AND batch_no = ?");
            args.add(batchNo.trim());
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), MomRepository.INSPECTION_MAPPER, args.toArray()).stream()
                .map(row -> toInspection(tenantId, row)).toList();
    }

    /**
     * 处理相关数据，入参依次为inspectionId 入参。
     *
     * @param inspectionId inspectionId 入参
     *
     * @return 相关数据
     */
    public Inspection inspection(String inspectionId) {
        String tenantId = MomSupport.requireTenant();
        return toInspection(tenantId, requireInspection(tenantId, inspectionId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Inspection createInspection(InspectionRequest request) {
        String tenantId = MomSupport.requireTenant();
        String type = MomSupport.enumValue(request.inspectionType(), MomSupport.INSPECTION_TYPES,
                "检验类型", null);
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "检验物料"));
        OrderRow order = request.orderId() == null || request.orderId().isBlank() ? null
                : workOrders.requireOrder(tenantId, request.orderId().trim());
        SamplingPlanRow plan = request.samplingPlanId() == null
                || request.samplingPlanId().isBlank() ? null
                : requirePlan(tenantId, request.samplingPlanId().trim());
        if (plan != null && !plan.inspectionType().equals(type)) {
            throw ApiException.badRequest("抽样方案的检验类型与检验单不一致");
        }
        List<InspectionItemInput> items = MomSupport.emptyIfNull(request.items());
        if (items.isEmpty()) {
            throw ApiException.badRequest("检验单至少需要一个检验项");
        }
        int sampleQty = request.sampleQty() != null ? request.sampleQty()
                : plan != null ? plan.sampleSize() : items.size();
        sampleQty = MomSupport.intValue(sampleQty, 1, "样本量", 1, 1000000);
        String inspectionNo = sequence.next(tenantId, "QC");
        String id = MomSupport.id("qc");
        Timestamp now = MomSupport.now();
        int defectTotal = 0;
        boolean failed = false;
        List<InspectionItemRow> saved = new ArrayList<>();
        int itemNo = 1;
        for (InspectionItemInput item : items) {
            String itemType = MomSupport.enumValue(item.itemType(), MomSupport.INSPECTION_ITEM_TYPES,
                    "检验项类型", "ATTRIBUTE");
            int itemSample = MomSupport.intValue(item.sampleQty(), sampleQty, "检验项样本量", 1,
                    1000000);
            int itemDefect = MomSupport.intValue(item.defectQty(), 0, "检验项不良数", 0, 1000000);
            if (itemDefect > itemSample) {
                throw ApiException.badRequest("检验项不良数不能大于样本量");
            }
            String result = itemDefect > 0 ? "FAIL" : "PASS";
            defectTotal += itemDefect;
            failed = failed || "FAIL".equals(result);
            String itemId = MomSupport.id("qci");
            jdbc.update("""
                    INSERT INTO mom_inspection_item (id, tenant_id, inspection_id, item_no,
                        item_name, item_type, standard_value, measured_value, sample_qty, defect_qty,
                        result, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, itemId, tenantId, id, itemNo,
                    MomSupport.requireText(item.itemName(), "检验项名称"), itemType,
                    MomSupport.trimToNull(item.standardValue()),
                    MomSupport.trimToNull(item.measuredValue()), itemSample, itemDefect, result,
                    MomSupport.trimToNull(item.remark()), now);
            saved.add(new InspectionItemRow(itemId, id, itemNo, item.itemName(), itemType,
                    item.standardValue(), item.measuredValue(), itemSample, itemDefect, result,
                    item.remark()));
            itemNo++;
        }
        String overall = failed ? "FAIL" : "PASS";
        jdbc.update("""
                INSERT INTO mom_inspection (id, tenant_id, inspection_no, inspection_type,
                    order_id, order_no, material_id, material_code, material_name, batch_no,
                    serial_no, sampling_plan_id, lot_qty, sample_qty, defect_qty, result, status,
                    inspector, inspected_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?)
                """, id, tenantId, inspectionNo, type, order == null ? null : order.id(),
                order == null ? null : order.orderNo(), material.id(), material.code(),
                material.name(), MomSupport.trimToNull(request.batchNo()),
                MomSupport.trimToNull(request.serialNo()), plan == null ? null : plan.id(),
                MomSupport.qty(request.lotQty() == null ? BigDecimal.ZERO : request.lotQty()),
                sampleQty, defectTotal, overall,
                MomSupport.trimToNull(request.inspector()) == null ? MomSupport.operatorName()
                        : request.inspector().trim(),
                now, MomSupport.trimToNull(request.remark()), now, now);
        writeTrace(tenantId, "INSPECT", inspectionNo, order, material,
                MomSupport.trimToNull(request.batchNo()), MomSupport.trimToNull(request.serialNo()),
                BigDecimal.valueOf(sampleQty), now, "检验判定 " + overall);
        audit(tenantId, "MOM_INSPECTION_COMPLETE", id, "检验单 " + inspectionNo + " 判定 " + overall);
        return toInspection(tenantId, requireInspection(tenantId, id));
    }

    // ---------------------------------------------------------------- NCR / 8D

    /**
     * 处理相关数据，入参依次为状态、订单标识。
     *
     * @param status 状态
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    public List<Ncr> ncrs(String status, String orderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, ncr_no, inspection_id, inspection_no, order_id, "
                + "order_no, material_id, material_code, material_name, batch_no, defect_qty, defect_type, "
                + "defect_desc, severity, disposition, status, owner, raised_by, raised_at, disposed_by, "
                + "disposed_at, closed_at, remark, created_at, updated_at FROM mom_ncr WHERE tenant_id = ?");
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
        return jdbc.query(sql.toString(), MomRepository.NCR_MAPPER, args.toArray()).stream()
                .map(MomQualityService::toNcr).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ncr createNcr(NcrRequest request) {
        String tenantId = MomSupport.requireTenant();
        InspectionRow inspection = null;
        MaterialRow material;
        OrderRow order = null;
        String batchNo = MomSupport.trimToNull(request.batchNo());
        BigDecimal defectQty = MomSupport.positive(request.defectQty(), "不良数量");
        if (request.inspectionId() != null && !request.inspectionId().isBlank()) {
            inspection = requireInspection(tenantId, request.inspectionId().trim());
            if (!"FAIL".equals(inspection.result()) && !"CONDITIONAL".equals(inspection.result())) {
                throw MomSupport.conflict("只有不合格或让步接收的检验单可以开 NCR");
            }
            material = masterData.requireMaterial(tenantId, inspection.materialId());
            if (batchNo == null) {
                batchNo = inspection.batchNo();
            }
            if (inspection.orderId() != null) {
                order = workOrders.requireOrder(tenantId, inspection.orderId());
            }
        } else {
            material = masterData.requireMaterial(tenantId,
                    MomSupport.requireText(request.materialId(), "不良物料"));
            if (request.orderId() != null && !request.orderId().isBlank()) {
                order = workOrders.requireOrder(tenantId, request.orderId().trim());
            }
        }
        String ncrNo = sequence.next(tenantId, "NCR");
        String id = MomSupport.id("ncr");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_ncr (id, tenant_id, ncr_no, inspection_id, inspection_no, order_id,
                    order_no, material_id, material_code, material_name, batch_no, defect_qty,
                    defect_type, defect_desc, severity, disposition, status, owner, raised_by,
                    raised_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, 'OPEN', ?, ?, ?, ?, ?, ?)
                """, id, tenantId, ncrNo, inspection == null ? null : inspection.id(),
                inspection == null ? null : inspection.inspectionNo(),
                order == null ? null : order.id(), order == null ? null : order.orderNo(),
                material.id(), material.code(), material.name(), batchNo, defectQty,
                MomSupport.enumValue(request.defectType(), MomSupport.NCR_DEFECT_TYPES,
                        "不良类型", "PROCESS"),
                MomSupport.requireText(request.defectDesc(), "不良描述"),
                MomSupport.enumValue(request.severity(), MomSupport.NCR_SEVERITIES, "严重度",
                        "MAJOR"),
                MomSupport.trimToNull(request.owner()), MomSupport.operatorId(), now,
                MomSupport.trimToNull(request.remark()), now, now);
        publishNcr(tenantId, requireNcr(tenantId, id), now);
        audit(tenantId, "MOM_NCR_CREATE", id, "创建 NCR " + ncrNo);
        return toNcr(requireNcr(tenantId, id));
    }

    /**
     * 处理相关数据，入参依次为ncrId 入参、请求体。
     *
     * @param ncrId ncrId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ncr disposeNcr(String ncrId, NcrActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        NcrRow row = requireNcr(tenantId, ncrId);
        if (!"OPEN".equals(row.status())) {
            throw MomSupport.conflict("只有待处置的 NCR 可以处置，当前状态：" + row.status());
        }
        String disposition = MomSupport.enumValue(request == null ? null : request.disposition(),
                MomSupport.NCR_DISPOSITIONS, "处置方式", null);
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_ncr SET disposition = ?, status = 'DISPOSED', disposed_by = ?,
                    disposed_at = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, disposition, MomSupport.operatorId(), now,
                request != null && request.comment() != null ? request.comment() : row.remark(),
                now, tenantId, ncrId);
        audit(tenantId, "MOM_NCR_DISPOSE", ncrId, "处置 NCR " + row.ncrNo() + "：" + disposition);
        return toNcr(requireNcr(tenantId, ncrId));
    }

    /**
     * 关闭相关数据，入参依次为ncrId 入参。
     *
     * @param ncrId ncrId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Ncr closeNcr(String ncrId) {
        String tenantId = MomSupport.requireTenant();
        NcrRow row = requireNcr(tenantId, ncrId);
        if (!"DISPOSED".equals(row.status())) {
            throw MomSupport.conflict("只有已处置的 NCR 可以关闭，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_ncr SET status = 'CLOSED', closed_at = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, now, tenantId, ncrId);
        audit(tenantId, "MOM_NCR_CLOSE", ncrId, "关闭 NCR " + row.ncrNo());
        return toNcr(requireNcr(tenantId, ncrId));
    }

    /**
     * 处理相关数据，入参依次为ncrId 入参、状态。
     *
     * @param ncrId ncrId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<EightDReport> eightDReports(String ncrId, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, report_no, ncr_id, ncr_no, title, team_leader, "
                + "team_members, d1_content, d2_content, d3_content, d4_content, d5_content, d6_content, d7_content, "
                + "d8_content, status, opened_at, closed_at, created_by, created_at, "
                + "updated_at FROM mom_8d_report WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (ncrId != null && !ncrId.isBlank()) {
            sql.append(" AND ncr_id = ?");
            args.add(ncrId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), MomRepository.EIGHTD_MAPPER, args.toArray()).stream()
                .map(MomQualityService::toEightD).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public EightDReport createEightD(EightDRequest request) {
        String tenantId = MomSupport.requireTenant();
        NcrRow ncr = requireNcr(tenantId, MomSupport.requireText(request.ncrId(), "NCR"));
        String reportNo = sequence.next(tenantId, "8D");
        String id = MomSupport.id("8d");
        Timestamp now = MomSupport.now();
        String status = hasContent(request) ? "IN_PROGRESS" : "DRAFT";
        jdbc.update("""
                INSERT INTO mom_8d_report (id, tenant_id, report_no, ncr_id, ncr_no, title,
                    team_leader, team_members, d1_content, d2_content, d3_content, d4_content,
                    d5_content, d6_content, d7_content, d8_content, status, opened_at, created_by,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, reportNo, ncr.id(), ncr.ncrNo(),
                MomSupport.requireText(request.title(), "8D 标题"),
                MomSupport.trimToNull(request.teamLeader()),
                MomSupport.trimToNull(request.teamMembers()), MomSupport.trimToNull(request.d1()),
                MomSupport.trimToNull(request.d2()), MomSupport.trimToNull(request.d3()),
                MomSupport.trimToNull(request.d4()), MomSupport.trimToNull(request.d5()),
                MomSupport.trimToNull(request.d6()), MomSupport.trimToNull(request.d7()),
                MomSupport.trimToNull(request.d8()), status, now, MomSupport.operatorId(), now,
                now);
        audit(tenantId, "MOM_8D_CREATE", id, "创建 8D 报告 " + reportNo);
        return toEightD(requireEightD(tenantId, id));
    }

    /**
     * 关闭相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public EightDReport closeEightD(String reportId) {
        String tenantId = MomSupport.requireTenant();
        EightDRow row = requireEightD(tenantId, reportId);
        if ("CLOSED".equals(row.status())) {
            throw MomSupport.conflict("8D 报告已关闭：" + row.reportNo());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("UPDATE mom_8d_report SET status = 'CLOSED', closed_at = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, now, tenantId, reportId);
        audit(tenantId, "MOM_8D_CLOSE", reportId, "关闭 8D 报告 " + row.reportNo());
        return toEightD(requireEightD(tenantId, reportId));
    }

    // ---------------------------------------------------------------- 追溯 / SPC

    public List<TraceabilityRecord> traceability(String traceType, String batchNo, String serialNo,
                                                 String orderId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, trace_no, trace_type, ref_no, order_id, "
                + "order_no, material_id, material_code, operation_seq, batch_no, serial_no, parent_ref, event_type, "
                + "quantity, occurred_at, remark, created_at FROM mom_traceability WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (traceType != null && !traceType.isBlank()) {
            sql.append(" AND trace_type = ?");
            args.add(traceType.trim().toUpperCase());
        }
        if (batchNo != null && !batchNo.isBlank()) {
            sql.append(" AND batch_no = ?");
            args.add(batchNo.trim());
        }
        if (serialNo != null && !serialNo.isBlank()) {
            sql.append(" AND serial_no = ?");
            args.add(serialNo.trim());
        }
        if (orderId != null && !orderId.isBlank()) {
            sql.append(" AND order_id = ?");
            args.add(orderId.trim());
        }
        sql.append(" ORDER BY occurred_at");
        return jdbc.query(sql.toString(), MomRepository.TRACE_MAPPER, args.toArray()).stream()
                .map(MomQualityService::toTrace).toList();
    }

    /**
     * 处理样本，入参依次为项目、chartType 入参。
     *
     * @param itemName 项目
     *
     * @param chartType chartType 入参
     *
     * @return 样本
     */
    public List<SpcSample> spcSamples(String itemName, String chartType) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, chart_type, item_name, material_code, batch_no, "
                + "subgroup_no, sample_values, sample_size, mean_value, range_value, std_dev, ucl, lcl, cl, "
                + "measured_at, recorded_by, created_at FROM mom_spc_sample WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (itemName != null && !itemName.isBlank()) {
            sql.append(" AND item_name = ?");
            args.add(itemName.trim());
        }
        if (chartType != null && !chartType.isBlank()) {
            sql.append(" AND chart_type = ?");
            args.add(chartType.trim().toUpperCase());
        }
        sql.append(" ORDER BY measured_at");
        return jdbc.query(sql.toString(), MomRepository.SPC_MAPPER, args.toArray()).stream()
                .map(MomQualityService::toSpc).toList();
    }

    /**
     * 记录 SPC 子组：计算均值/极差/标准差，未给控制限时按 均值 ± 3σ 生成。
     */
    @Transactional
    public SpcSample recordSpc(SpcSampleRequest request) {
        String tenantId = MomSupport.requireTenant();
        List<BigDecimal> values = request.sampleValues();
        if (values == null || values.isEmpty()) {
            throw ApiException.badRequest("SPC 子组样本不能为空");
        }
        BigDecimal sum = BigDecimal.ZERO;
        BigDecimal min = values.get(0);
        BigDecimal max = values.get(0);
        for (BigDecimal value : values) {
            if (value == null) {
                throw ApiException.badRequest("SPC 样本值不能为空");
            }
            sum = sum.add(value);
            min = min.min(value);
            max = max.max(value);
        }
        int size = values.size();
        BigDecimal mean = sum.divide(BigDecimal.valueOf(size), 4, RoundingMode.HALF_UP);
        BigDecimal variance = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            BigDecimal diff = value.subtract(mean);
            variance = variance.add(diff.multiply(diff));
        }
        BigDecimal std = sqrt(variance.divide(BigDecimal.valueOf(size), 8, RoundingMode.HALF_UP));
        BigDecimal threeSigma = std.multiply(new BigDecimal("3"));
        BigDecimal cl = mean;
        BigDecimal ucl = request.ucl() == null ? mean.add(threeSigma) : request.ucl();
        BigDecimal lcl = request.lcl() == null ? mean.subtract(threeSigma) : request.lcl();
        String chartType = MomSupport.enumValue(request.chartType(), MomSupport.SPC_CHART_TYPES,
                "控制图类型", "XBAR_R");
        Timestamp measuredAt = MomSupport.timestamp(request.measuredAt(), "测量时间",
                MomSupport.now());
        String id = MomSupport.id("spc");
        jdbc.update("""
                INSERT INTO mom_spc_sample (id, tenant_id, chart_type, item_name, material_code,
                    batch_no, subgroup_no, sample_values, sample_size, mean_value, range_value,
                    std_dev, ucl, lcl, cl, measured_at, recorded_by, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, chartType, MomSupport.requireText(request.itemName(), "检验项名称"),
                MomSupport.trimToNull(request.materialCode()), MomSupport.trimToNull(request.batchNo()),
                MomSupport.intValue(request.subgroupNo(), 1, "子组号", 1, 1000000),
                values.stream().map(BigDecimal::stripTrailingZeros).map(BigDecimal::toPlainString)
                        .reduce((a, b) -> a + "," + b).orElse(""),
                size, mean, max.subtract(min), std, MomSupport.qty(ucl), MomSupport.qty(lcl),
                MomSupport.qty(cl), measuredAt, MomSupport.operatorId(), MomSupport.now());
        audit(tenantId, "MOM_SPC_RECORD", id, "记录 SPC 子组 " + request.itemName());
        return toSpc(requireSpc(tenantId, id));
    }

    // ---------------------------------------------------------------- 内部读写

    private SamplingPlanRow requirePlan(String tenantId, String planId) {
        List<SamplingPlanRow> rows = jdbc.query("SELECT id, tenant_id, plan_no, name, inspection_type, lot_size_min, "
                + "lot_size_max, sample_size, aql, accept_qty, reject_qty, status, remark, created_at, "
                + "updated_at FROM mom_sampling_plan"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.SAMPLING_PLAN_MAPPER,
                tenantId, planId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("抽样方案不存在：" + planId);
        }
        return rows.get(0);
    }

    InspectionRow requireInspection(String tenantId, String inspectionId) {
        List<InspectionRow> rows = jdbc.query("SELECT id, tenant_id, inspection_no, inspection_type, order_id, "
                + "order_no, material_id, material_code, material_name, batch_no, serial_no, sampling_plan_id, "
                + "lot_qty, sample_qty, defect_qty, result, status, inspector, inspected_at, remark, created_at, "
                + "updated_at FROM mom_inspection"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.INSPECTION_MAPPER,
                tenantId, inspectionId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("检验单不存在：" + inspectionId);
        }
        return rows.get(0);
    }

    private NcrRow requireNcr(String tenantId, String ncrId) {
        List<NcrRow> rows = jdbc.query("SELECT id, tenant_id, ncr_no, inspection_id, inspection_no, order_id, "
                + "order_no, material_id, material_code, material_name, batch_no, defect_qty, defect_type, "
                + "defect_desc, severity, disposition, status, owner, raised_by, raised_at, disposed_by, "
                + "disposed_at, closed_at, remark, created_at, "
                + "updated_at FROM mom_ncr WHERE tenant_id = ? AND id = ?",
                MomRepository.NCR_MAPPER, tenantId, ncrId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("NCR 不存在：" + ncrId);
        }
        return rows.get(0);
    }

    private EightDRow requireEightD(String tenantId, String reportId) {
        List<EightDRow> rows = jdbc.query("SELECT id, tenant_id, report_no, ncr_id, ncr_no, title, team_leader, "
                + "team_members, d1_content, d2_content, d3_content, d4_content, d5_content, d6_content, d7_content, "
                + "d8_content, status, opened_at, closed_at, created_by, created_at, updated_at FROM mom_8d_report"
                        + " WHERE tenant_id = ? AND id = ?", MomRepository.EIGHTD_MAPPER, tenantId,
                reportId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("8D 报告不存在：" + reportId);
        }
        return rows.get(0);
    }

    private SpcRow requireSpc(String tenantId, String id) {
        List<SpcRow> rows = jdbc.query("SELECT id, tenant_id, chart_type, item_name, material_code, batch_no, "
                + "subgroup_no, sample_values, sample_size, mean_value, range_value, std_dev, ucl, lcl, cl, "
                + "measured_at, recorded_by, created_at FROM mom_spc_sample WHERE tenant_id = ? AND id = ?",
                MomRepository.SPC_MAPPER, tenantId, id);
        if (rows.isEmpty()) {
            throw ApiException.notFound("SPC 数据不存在：" + id);
        }
        return rows.get(0);
    }

    private List<InspectionItemRow> itemsOf(String tenantId, String inspectionId) {
        return jdbc.query("SELECT id, tenant_id, inspection_id, item_no, item_name, item_type, standard_value, "
                + "measured_value, sample_qty, defect_qty, result, remark, "
                + "created_at FROM mom_inspection_item WHERE tenant_id = ?"
                + " AND inspection_id = ? ORDER BY item_no", MomRepository.INSPECTION_ITEM_MAPPER,
                tenantId, inspectionId);
    }

    private void publishNcr(String tenantId, NcrRow row, Timestamp now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("ncrId", row.id());
        payload.put("ncrNo", row.ncrNo());
        payload.put("tenantId", tenantId);
        payload.put("inspectionId", row.inspectionId());
        payload.put("inspectionNo", row.inspectionNo());
        payload.put("orderId", row.orderId());
        payload.put("orderNo", row.orderNo());
        payload.put("materialId", row.materialId());
        payload.put("materialCode", row.materialCode());
        payload.put("batchNo", row.batchNo());
        payload.put("defectQty", row.defectQty());
        payload.put("defectType", row.defectType());
        payload.put("severity", row.severity());
        payload.put("defectDesc", row.defectDesc());
        payload.put("status", row.status());
        payload.put("raisedBy", MomSupport.operatorId());
        payload.put("raisedAt", now.toInstant().toString());
        eventPublisher.publish(MomTopics.QUALITY_NCR, "QUALITY_NCR", payload);
    }

    private void writeTrace(String tenantId, String eventType, String refNo, OrderRow order,
                            MaterialRow material, String batchNo, String serialNo,
                            BigDecimal quantity, Timestamp occurredAt, String remark) {
        jdbc.update("""
                INSERT INTO mom_traceability (id, tenant_id, trace_no, trace_type, ref_no, order_id,
                    order_no, material_id, material_code, operation_seq, batch_no, serial_no,
                    parent_ref, event_type, quantity, occurred_at, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, NULL, ?, ?, ?, ?, ?)
                """, MomSupport.id("trc"), tenantId, "TRC-" + refNo,
                batchNo == null ? "SERIAL" : "BATCH", refNo, order == null ? null : order.id(),
                order == null ? null : order.orderNo(), material == null ? null : material.id(),
                material == null ? null : material.code(), batchNo, serialNo, eventType, quantity,
                occurredAt, remark, occurredAt);
    }

    private static boolean hasContent(EightDRequest request) {
        return request.d1() != null || request.d2() != null || request.d3() != null
                || request.d4() != null || request.d5() != null || request.d6() != null
                || request.d7() != null || request.d8() != null;
    }

    private static BigDecimal sqrt(BigDecimal value) {
        if (value.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(Math.sqrt(value.doubleValue())).setScale(4, RoundingMode.HALF_UP);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_quality",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private Inspection toInspection(String tenantId, InspectionRow row) {
        List<InspectionItem> items = itemsOf(tenantId, row.id()).stream()
                .map(item -> new InspectionItem(item.id(), item.itemNo(), item.itemName(),
                        item.itemType(), item.standardValue(), item.measuredValue(),
                        item.sampleQty(), item.defectQty(), item.result(),
                        MomSupport.inspectionResultLabel(item.result()), item.remark()))
                .toList();
        return new Inspection(row.id(), row.inspectionNo(),
                MomSupport.inspectionTypeLabel(row.inspectionType()), row.orderId(), row.orderNo(),
                row.materialId(), row.materialCode(), row.materialName(), row.batchNo(),
                row.serialNo(), row.samplingPlanId(), row.lotQty(), row.sampleQty(),
                row.defectQty(), row.result(), MomSupport.inspectionResultLabel(row.result()),
                row.status(), MomSupport.statusLabel(row.status()), row.inspector(),
                MomSupport.iso(row.inspectedAt()), row.remark(), MomSupport.iso(row.createdAt()),
                items);
    }

    private static SamplingPlan toPlan(SamplingPlanRow row) {
        return new SamplingPlan(row.id(), row.planNo(), row.name(),
                MomSupport.inspectionTypeLabel(row.inspectionType()), row.lotSizeMin(),
                row.lotSizeMax(), row.sampleSize(), row.aql(), row.acceptQty(), row.rejectQty(),
                row.status(), MomSupport.statusLabel(row.status()), row.remark(),
                MomSupport.iso(row.createdAt()));
    }

    private static Ncr toNcr(NcrRow row) {
        return new Ncr(row.id(), row.ncrNo(), row.inspectionId(), row.inspectionNo(),
                row.orderId(), row.orderNo(), row.materialId(), row.materialCode(),
                row.materialName(), row.batchNo(), row.defectQty(), row.defectType(),
                row.defectDesc(), row.severity(), row.disposition(), row.status(),
                MomSupport.ncrStatusLabel(row.status()), row.owner(), row.raisedBy(),
                MomSupport.iso(row.raisedAt()), row.disposedBy(), MomSupport.iso(row.disposedAt()),
                MomSupport.iso(row.closedAt()), row.remark(), MomSupport.iso(row.createdAt()));
    }

    private static EightDReport toEightD(EightDRow row) {
        return new EightDReport(row.id(), row.reportNo(), row.ncrId(), row.ncrNo(), row.title(),
                row.teamLeader(), row.teamMembers(), row.d1(), row.d2(), row.d3(), row.d4(),
                row.d5(), row.d6(), row.d7(), row.d8(), row.status(),
                MomSupport.statusLabel(row.status()), MomSupport.iso(row.openedAt()),
                MomSupport.iso(row.closedAt()), row.createdBy(),
                MomSupport.iso(row.createdAt()));
    }

    private static TraceabilityRecord toTrace(TraceRow row) {
        return new TraceabilityRecord(row.id(), row.traceNo(), row.traceType(), row.refNo(),
                row.orderId(), row.orderNo(), row.materialId(), row.materialCode(),
                row.operationSeq(), row.batchNo(), row.serialNo(), row.parentRef(),
                MomSupport.traceEventLabel(row.eventType()), row.quantity(),
                MomSupport.iso(row.occurredAt()), row.remark());
    }

    private static SpcSample toSpc(SpcRow row) {
        return new SpcSample(row.id(), row.chartType(), row.itemName(), row.materialCode(),
                row.batchNo(), row.subgroupNo(), row.sampleValues(), row.sampleSize(),
                row.meanValue(), row.rangeValue(), row.stdDev(), row.ucl(), row.lcl(), row.cl(),
                MomSupport.iso(row.measuredAt()), row.recordedBy());
    }
}

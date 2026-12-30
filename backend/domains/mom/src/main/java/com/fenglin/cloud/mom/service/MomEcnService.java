package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.BomLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.BomRow;
import com.fenglin.cloud.mom.dao.MomRepository.EcnLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.EcnRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dto.MomDtos.Ecn;
import com.fenglin.cloud.mom.dto.MomDtos.EcnLine;
import com.fenglin.cloud.mom.dto.MomDtos.EcnLineInput;
import com.fenglin.cloud.mom.dto.MomDtos.EcnRequest;
import com.fenglin.cloud.mom.dto.MomDtos.MomActionRequest;

/**
 * MOM-05 设计变更 ECN：发起 → 提交 → 审批 → 生效。
 *
 * <p>变更明细以 ADD/UPDATE/REMOVE 描述对目标 BOM 的影响；审批通过后由「生效」动作落到
 * 目标 BOM 行（为保证已发布版本可追溯，只允许对草稿版本生效）。</p>
 */
@Service
public class MomEcnService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomBomService bomService;
    private final AuditClient auditClient;

    public MomEcnService(JdbcTemplate jdbc, MomSequence sequence, MomMasterDataService masterData,
                         MomBomService bomService, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.bomService = bomService;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Ecn> ecns(String keyword, String status) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, ecn_no, title, change_reason, change_type, "
                + "material_id, material_code, material_name, target_bom_id, target_routing_id, status, "
                + "effective_date, submitted_by, submitted_at, approved_by, approved_at, reject_reason, "
                + "effective_at, created_by, created_at, updated_at FROM mom_ecn WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(ecn_no) LIKE ? OR LOWER(title) LIKE ? OR LOWER(material_code) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), MomRepository.ECN_MAPPER, args.toArray()).stream()
                .map(row -> toEcn(tenantId, row))
                .toList();
    }

    /**
     * 处理相关数据，入参依次为ecnId 入参。
     *
     * @param ecnId ecnId 入参
     *
     * @return 相关数据
     */
    public Ecn ecn(String ecnId) {
        String tenantId = MomSupport.requireTenant();
        return toEcn(tenantId, requireEcn(tenantId, ecnId));
    }

    private EcnRow requireEcn(String tenantId, String ecnId) {
        List<EcnRow> rows = jdbc.query("SELECT id, tenant_id, ecn_no, title, change_reason, change_type, "
                + "material_id, material_code, material_name, target_bom_id, target_routing_id, status, "
                + "effective_date, submitted_by, submitted_at, approved_by, approved_at, reject_reason, "
                + "effective_at, created_by, created_at, updated_at FROM mom_ecn WHERE tenant_id = ? AND id = ?",
                MomRepository.ECN_MAPPER, tenantId, ecnId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("设计变更单不存在：" + ecnId);
        }
        return rows.get(0);
    }

    private List<EcnLineRow> linesOf(String tenantId, String ecnId) {
        return jdbc.query("SELECT id, tenant_id, ecn_id, line_no, change_action, bom_line_id, component_material_id, "
                + "component_code, component_name, unit, quantity, loss_rate, substitute_group, substitute_rank, "
                + "remark, created_at FROM mom_ecn_line WHERE tenant_id = ? AND ecn_id = ?"
                + " ORDER BY line_no", MomRepository.ECN_LINE_MAPPER, tenantId, ecnId);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ecn create(EcnRequest request) {
        String tenantId = MomSupport.requireTenant();
        MaterialRow material = masterData.requireMaterial(tenantId,
                MomSupport.requireText(request.materialId(), "变更物料"));
        String changeType = MomSupport.enumValue(request.changeType(), MomSupport.ECN_TYPES,
                "变更类型", "BOM");
        String targetBomId = MomSupport.trimToNull(request.targetBomId());
        if (!"ROUTING".equals(changeType)) {
            if (targetBomId == null) {
                throw ApiException.badRequest("BOM 变更必须指定目标 BOM");
            }
            BomRow bom = bomService.requireBom(tenantId, targetBomId);
            if (!bom.materialId().equals(material.id())) {
                throw ApiException.badRequest("目标 BOM 与变更物料不一致");
            }
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("设计变更至少需要一条变更明细");
        }
        String id = MomSupport.id("ecn");
        String ecnNo = sequence.next(tenantId, "ECN");
        Timestamp now = MomSupport.now();
        jdbc.update("""
                INSERT INTO mom_ecn (id, tenant_id, ecn_no, title, change_reason, change_type,
                    material_id, material_code, material_name, target_bom_id, status, effective_date,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?)
                """, id, tenantId, ecnNo, MomSupport.requireText(request.title(), "变更标题"),
                MomSupport.trimToNull(request.changeReason()), changeType, material.id(),
                material.code(), material.name(), targetBomId,
                MomSupport.date(request.effectiveDate(), "生效日期", LocalDate.now()),
                MomSupport.operatorId(), now, now);
        int lineNo = 1;
        for (EcnLineInput input : request.lines()) {
            if (input == null) {
                continue;
            }
            String action = MomSupport.enumValue(input.changeAction(), MomSupport.ECN_ACTIONS,
                    "变更动作", "ADD");
            MaterialRow component = null;
            if (!"REMOVE".equals(action)) {
                if (input.componentMaterialId() != null && !input.componentMaterialId().isBlank()) {
                    component = masterData.requireMaterial(tenantId, input.componentMaterialId());
                } else if (input.componentCode() != null && !input.componentCode().isBlank()) {
                    component = masterData.findMaterialByCode(tenantId, input.componentCode());
                    if (component == null) {
                        throw ApiException.notFound("组件物料不存在：" + input.componentCode());
                    }
                } else {
                    throw ApiException.badRequest("变更明细缺少组件物料");
                }
                if (input.quantity() == null || input.quantity().signum() <= 0) {
                    throw ApiException.badRequest("变更明细用量必须大于 0");
                }
            } else if (input.bomLineId() == null || input.bomLineId().isBlank()) {
                throw ApiException.badRequest("移除动作必须指定 BOM 行");
            }
            jdbc.update("""
                    INSERT INTO mom_ecn_line (id, tenant_id, ecn_id, line_no, change_action,
                        bom_line_id, component_material_id, component_code, component_name, unit,
                        quantity, loss_rate, substitute_group, substitute_rank, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, MomSupport.id("ecnl"), tenantId, id, lineNo++, action,
                    MomSupport.trimToNull(input.bomLineId()),
                    component == null ? null : component.id(),
                    component == null ? null : component.code(),
                    component == null ? null : component.name(),
                    component == null ? null : (input.unit() == null ? component.unit()
                            : input.unit()),
                    input.quantity() == null ? null : MomSupport.qty(input.quantity()),
                    input.lossRate() == null ? null : MomSupport.percent(input.lossRate()),
                    MomSupport.trimToNull(input.substituteGroup()),
                    input.substituteRank(), MomSupport.trimToNull(input.remark()), now);
        }
        audit(tenantId, "MOM_ECN_CREATE", id, "发起设计变更 " + ecnNo);
        return ecn(id);
    }

    /**
     * 提交相关数据，入参依次为ecnId 入参、请求体。
     *
     * @param ecnId ecnId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ecn submit(String ecnId, MomActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        EcnRow row = requireEcn(tenantId, ecnId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿状态的设计变更可以提交，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_ecn SET status = 'PENDING', submitted_by = ?, submitted_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, ecnId);
        audit(tenantId, "MOM_ECN_SUBMIT", ecnId, "提交设计变更 " + row.ecnNo());
        return ecn(ecnId);
    }

    /**
     * 审批通过相关数据，入参依次为ecnId 入参、请求体。
     *
     * @param ecnId ecnId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ecn approve(String ecnId, MomActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        EcnRow row = requireEcn(tenantId, ecnId);
        if (!"PENDING".equals(row.status())) {
            throw MomSupport.conflict("只有待审批状态的设计变更可以审批，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_ecn SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, ecnId);
        audit(tenantId, "MOM_ECN_APPROVE", ecnId, "审批通过设计变更 " + row.ecnNo());
        return ecn(ecnId);
    }

    /**
     * 驳回相关数据，入参依次为ecnId 入参、请求体。
     *
     * @param ecnId ecnId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Ecn reject(String ecnId, MomActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        EcnRow row = requireEcn(tenantId, ecnId);
        if (!"PENDING".equals(row.status())) {
            throw MomSupport.conflict("只有待审批状态的设计变更可以驳回，当前状态：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_ecn SET status = 'REJECTED', approved_by = ?, approved_at = ?,
                    reject_reason = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now,
                request == null ? null : MomSupport.trimToNull(request.reason()), now, tenantId, ecnId);
        audit(tenantId, "MOM_ECN_REJECT", ecnId, "驳回了设计变更 " + row.ecnNo());
        return ecn(ecnId);
    }

    /**
     * 生效：把审批通过的变更明细落到目标 BOM（仅草稿版本），并记录生效时间。
     */
    @Transactional
    public Ecn apply(String ecnId) {
        String tenantId = MomSupport.requireTenant();
        EcnRow row = requireEcn(tenantId, ecnId);
        if (!"APPROVED".equals(row.status())) {
            throw MomSupport.conflict("只有已审批状态的设计变更可以生效，当前状态：" + row.status());
        }
        if (row.targetBomId() == null) {
            throw ApiException.badRequest("该变更单未指定目标 BOM，无法生效");
        }
        BomRow bom = bomService.requireBom(tenantId, row.targetBomId());
        if (!"DRAFT".equals(bom.status())) {
            throw MomSupport.conflict("目标 BOM 不是草稿版本，无法应用设计变更：" + bom.bomNo());
        }
        Timestamp now = MomSupport.now();
        LocalDate effectiveDate = row.effectiveDate() == null ? LocalDate.now() : row.effectiveDate();
        for (EcnLineRow line : linesOf(tenantId, ecnId)) {
            switch (line.changeAction()) {
                case "ADD" -> insertLine(tenantId, bom, line);
                case "UPDATE" -> updateLine(tenantId, bom, line);
                case "REMOVE" -> removeLine(tenantId, bom, line);
                default -> throw ApiException.badRequest("未知变更动作：" + line.changeAction());
            }
        }
        jdbc.update("""
                UPDATE mom_ecn SET status = 'EFFECTIVE', effective_date = ?, effective_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, Date.valueOf(effectiveDate), now, now, tenantId, ecnId);
        audit(tenantId, "MOM_ECN_EFFECTIVE", ecnId, "设计变更生效 " + row.ecnNo());
        return ecn(ecnId);
    }

    private void insertLine(String tenantId, BomRow bom, EcnLineRow line) {
        Integer max = jdbc.queryForObject("SELECT MAX(line_no) FROM mom_bom_line"
                + " WHERE tenant_id = ? AND bom_id = ?", Integer.class, tenantId, bom.id());
        int lineNo = (max == null ? 0 : max) + 1;
        jdbc.update("""
                INSERT INTO mom_bom_line (id, tenant_id, bom_id, line_no, component_material_id,
                    component_code, component_name, unit, quantity, loss_rate, substitute_group,
                    substitute_rank, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, MomSupport.id("boml"), tenantId, bom.id(), lineNo, line.componentMaterialId(),
                line.componentCode(), line.componentName(), line.unit() == null ? "个" : line.unit(),
                MomSupport.positive(line.quantity(), "组件用量"),
                MomSupport.percent(line.lossRate() == null ? BigDecimal.ZERO : line.lossRate()),
                line.substituteGroup(), line.substituteRank() == null ? 0 : line.substituteRank(),
                line.remark(), MomSupport.now(), MomSupport.now());
    }

    private void updateLine(String tenantId, BomRow bom, EcnLineRow line) {
        BomLineRow existing = requireBomLine(tenantId, bom.id(), line.bomLineId());
        jdbc.update("""
                UPDATE mom_bom_line SET quantity = ?, loss_rate = ?, substitute_group = ?,
                    substitute_rank = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                line.quantity() == null ? existing.quantity()
                        : MomSupport.positive(line.quantity(), "组件用量"),
                line.lossRate() == null ? existing.lossRate() : MomSupport.percent(line.lossRate()),
                line.substituteGroup() == null ? existing.substituteGroup() : line.substituteGroup(),
                line.substituteRank() == null ? existing.substituteRank() : line.substituteRank(),
                line.remark() == null ? existing.remark() : line.remark(), MomSupport.now(), tenantId,
                existing.id());
    }

    private void removeLine(String tenantId, BomRow bom, EcnLineRow line) {
        BomLineRow existing = requireBomLine(tenantId, bom.id(), line.bomLineId());
        jdbc.update("DELETE FROM mom_bom_line WHERE tenant_id = ? AND id = ?", tenantId, existing.id());
    }

    private BomLineRow requireBomLine(String tenantId, String bomId, String bomLineId) {
        if (bomLineId == null || bomLineId.isBlank()) {
            throw ApiException.badRequest("变更明细缺少目标 BOM 行");
        }
        List<BomLineRow> rows = jdbc.query("SELECT id, tenant_id, bom_id, line_no, component_material_id, "
                + "component_code, component_name, unit, quantity, loss_rate, substitute_group, substitute_rank, "
                + "remark, created_at, updated_at FROM mom_bom_line"
                        + " WHERE tenant_id = ? AND bom_id = ? AND id = ?",
                MomRepository.BOM_LINE_MAPPER, tenantId, bomId, bomLineId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("BOM 行不存在：" + bomLineId);
        }
        return rows.get(0);
    }

    private Ecn toEcn(String tenantId, EcnRow row) {
        List<EcnLine> lines = linesOf(tenantId, row.id()).stream()
                .map(line -> new EcnLine(line.id(), line.lineNo(), line.changeAction(),
                        line.bomLineId(), line.componentMaterialId(), line.componentCode(),
                        line.componentName(), line.unit(), line.quantity(), line.lossRate(),
                        line.substituteGroup(), line.substituteRank(), line.remark()))
                .toList();
        return new Ecn(row.id(), row.ecnNo(), row.title(), row.changeReason(), row.changeType(),
                row.materialId(), row.materialCode(), row.materialName(), row.targetBomId(),
                row.targetRoutingId(), row.status(), MomSupport.statusLabel(row.status()),
                MomSupport.dateText(row.effectiveDate()), row.submittedBy(),
                MomSupport.iso(row.submittedAt()), row.approvedBy(), MomSupport.iso(row.approvedAt()),
                row.rejectReason(), MomSupport.iso(row.effectiveAt()), MomSupport.iso(row.createdAt()),
                lines);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_ecn", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

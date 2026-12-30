package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.grc.dao.GrcRepository;
import com.fenglin.cloud.grc.dao.GrcRepository.MilestoneRow;
import com.fenglin.cloud.grc.dto.GrcDtos.Milestone;
import com.fenglin.cloud.grc.dto.GrcDtos.MilestoneCompleteRequest;
import com.fenglin.cloud.grc.dto.GrcDtos.MilestoneRequest;

/**
 * 履约里程碑：按合同维护交付/验收/结算节点，支持完成登记与逾期识别。
 */
@Service
public class GrcMilestoneService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public GrcMilestoneService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为合同。
     *
     * @param contractId 合同
     *
     * @return 相关数据
     */
    public List<Milestone> milestones(String contractId) {
        String tenantId = GrcSupport.requireTenant();
        requireContract(tenantId, contractId);
        refreshOverdue(tenantId, contractId);
        return jdbc.query("""
                        SELECT id, contract_id, name, sequence, due_date, status, owner, amount,
                               completed_at, remark, created_at, updated_at
                        FROM grc_contract_milestone WHERE tenant_id = ? AND contract_id = ?
                        ORDER BY sequence, due_date, id
                        """, GrcRepository.MILESTONE_MAPPER, tenantId, contractId).stream()
                .map(this::toMilestone)
                .toList();
    }

    /**
     * 新增相关数据，入参依次为合同、请求体。
     *
     * @param contractId 合同
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Milestone add(String contractId, MilestoneRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ContractStatus status = requireContract(tenantId, contractId);
        if (GrcSupport.STATUS_ARCHIVED.equals(status.status())) {
            throw GrcSupport.conflict("已归档合同不允许新增履约里程碑");
        }
        String name = GrcSupport.requireText(request.name(), "里程碑名称");
        LocalDate dueDate = GrcSupport.requireDate(request.dueDate(), "里程碑到期日");
        int sequence = request.sequence() == null ? nextSequence(tenantId, contractId)
                : GrcSupport.intValue(request.sequence(), nextSequence(tenantId, contractId),
                "里程碑顺序", 1, 9999);
        String id = GrcSupport.id("mil");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO grc_contract_milestone (id, tenant_id, contract_id, name, sequence,
                    due_date, status, owner, amount, completed_at, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, NULL, ?, ?, ?)
                """,
                id, tenantId, contractId, name, sequence, dueDate,
                GrcSupport.trimToNull(request.owner()) == null ? GrcSupport.operatorName()
                        : request.owner().trim(),
                GrcSupport.money(request.amount()), GrcSupport.trimToNull(request.remark()), now,
                now);
        audit(tenantId, "GRC_MILESTONE_CREATE", contractId, "新增履约里程碑 " + name);
        return toMilestone(requireMilestone(tenantId, contractId, id));
    }

    /**
     * 更新相关数据，入参依次为合同、milestoneId 入参、请求体。
     *
     * @param contractId 合同
     *
     * @param milestoneId milestoneId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Milestone update(String contractId, String milestoneId, MilestoneRequest request) {
        String tenantId = GrcSupport.requireTenant();
        requireContract(tenantId, contractId);
        MilestoneRow row = requireMilestone(tenantId, contractId, milestoneId);
        jdbc.update("""
                        UPDATE grc_contract_milestone SET name = ?, sequence = ?, due_date = ?,
                            owner = ?, amount = ?, remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND contract_id = ? AND id = ?
                        """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.sequence() == null ? row.sequence()
                        : GrcSupport.intValue(request.sequence(), row.sequence(), "里程碑顺序", 1,
                        9999),
                request.dueDate() == null || request.dueDate().isBlank() ? row.dueDate()
                        : GrcSupport.requireDate(request.dueDate(), "里程碑到期日"),
                request.owner() == null ? row.owner() : GrcSupport.trimToNull(request.owner()),
                request.amount() == null ? row.amount() : GrcSupport.money(request.amount()),
                request.remark() == null ? row.remark() : GrcSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, contractId, milestoneId);
        refreshOverdue(tenantId, contractId);
        audit(tenantId, "GRC_MILESTONE_UPDATE", contractId, "修改履约里程碑 " + row.name());
        return toMilestone(requireMilestone(tenantId, contractId, milestoneId));
    }

    @Transactional
    public Milestone complete(String contractId, String milestoneId,
                              MilestoneCompleteRequest request) {
        String tenantId = GrcSupport.requireTenant();
        requireContract(tenantId, contractId);
        MilestoneRow row = requireMilestone(tenantId, contractId, milestoneId);
        if ("DONE".equals(row.status())) {
            throw GrcSupport.conflict("履约里程碑已完成，请勿重复登记");
        }
        Instant completedAt = GrcSupport.instant(request == null ? null : request.completedAt(),
                Instant.now());
        String remark = request == null || request.remark() == null ? row.remark()
                : GrcSupport.trimToNull(request.remark());
        jdbc.update("""
                        UPDATE grc_contract_milestone SET status = 'DONE', completed_at = ?,
                            remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND contract_id = ? AND id = ?
                        """,
                Timestamp.from(completedAt), remark, Timestamp.from(Instant.now()), tenantId,
                contractId, milestoneId);
        audit(tenantId, "GRC_MILESTONE_COMPLETE", contractId, "完成履约里程碑 " + row.name());
        return toMilestone(requireMilestone(tenantId, contractId, milestoneId));
    }

    /** 合同剩余待完成里程碑数，供列表与总览使用。 */
    public int pendingCount(String tenantId, String contractId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM grc_contract_milestone
                WHERE tenant_id = ? AND contract_id = ? AND status <> 'DONE'
                """, Integer.class, tenantId, contractId);
        return count == null ? 0 : count;
    }

    void refreshOverdue(String tenantId, String contractId) {
        jdbc.update("""
                UPDATE grc_contract_milestone SET status = 'OVERDUE', updated_at = ?
                WHERE tenant_id = ? AND contract_id = ? AND status = 'PENDING' AND due_date < ?
                """, Timestamp.from(Instant.now()), tenantId, contractId, LocalDate.now());
    }

    private int nextSequence(String tenantId, String contractId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(sequence), 0) FROM grc_contract_milestone
                WHERE tenant_id = ? AND contract_id = ?
                """, Integer.class, tenantId, contractId);
        return (max == null ? 0 : max) + 10;
    }

    private MilestoneRow requireMilestone(String tenantId, String contractId, String milestoneId) {
        return jdbc.query("""
                        SELECT id, contract_id, name, sequence, due_date, status, owner, amount,
                               completed_at, remark, created_at, updated_at
                        FROM grc_contract_milestone
                        WHERE tenant_id = ? AND contract_id = ? AND id = ?
                        """, GrcRepository.MILESTONE_MAPPER, tenantId, contractId, milestoneId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("履约里程碑不存在：" + milestoneId));
    }

    private ContractStatus requireContract(String tenantId, String contractId) {
        return jdbc.query("SELECT status FROM grc_contract WHERE tenant_id = ? AND id = ?",
                        (rs, index) -> new ContractStatus(rs.getString("status")),
                        tenantId, contractId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("合同不存在：" + contractId));
    }

    private Milestone toMilestone(MilestoneRow row) {
        BigDecimal amount = GrcSupport.money(row.amount());
        return new Milestone(row.id(), row.contractId(), row.name(), row.sequence(),
                GrcSupport.localDateText(row.dueDate()), row.status(),
                GrcSupport.milestoneStatusLabel(row.status()), row.owner(), amount,
                GrcSupport.iso(row.completedAt()), row.remark());
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_contract",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record ContractStatus(String status) {
    }
}

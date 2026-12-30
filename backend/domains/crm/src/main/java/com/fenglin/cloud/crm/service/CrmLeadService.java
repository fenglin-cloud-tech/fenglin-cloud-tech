package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRepository;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dao.CrmRepository.LeadRow;
import com.fenglin.cloud.crm.dto.CrmDtos;
import com.fenglin.cloud.crm.dto.CrmDtos.Account;
import com.fenglin.cloud.crm.dto.CrmDtos.AccountRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Conversion;
import com.fenglin.cloud.crm.dto.CrmDtos.ConvertRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Lead;
import com.fenglin.cloud.crm.dto.CrmDtos.LeadPage;
import com.fenglin.cloud.crm.dto.CrmDtos.LeadRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Opportunity;
import com.fenglin.cloud.crm.dto.CrmDtos.OpportunityRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 线索管理：来源/状态/负责人，确认有效后转化为客户与商机。
 *
 * <p>状态机：{@code NEW → QUALIFIED → CONVERTED}；{@code NEW/QUALIFIED → INVALID}。
 * 转化在同一事务内创建客户与商机，并发布 {@code fl.crm.lead.converted.v1}；
 * 重复转化返回 409，不重复投递事件。指定已有客户时不再新建客户。</p>
 */
@Service
public class CrmLeadService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final CrmOpportunityService opportunityService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmLeadService(JdbcTemplate jdbc, CrmAccountService accountService,
                          CrmOpportunityService opportunityService,
                          DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.opportunityService = opportunityService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public LeadPage leads(String keyword, String status, String source, String ownerId,
                          String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(lead_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(contact_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        if (ownerId != null && !ownerId.isBlank()) {
            where.append(" AND owner_id = ?");
            args.add(ownerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_lead" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Lead> items = jdbc.query("SELECT id, tenant_id, lead_no, name, contact_name, contact_phone, "
                + "contact_email, source, status, owner_id, owner_name, industry, region, company_scale, "
                + "estimated_amount, account_id, opportunity_id, converted_at, converted_by, invalid_reason, remark, "
                + "created_by, created_at, updated_at FROM crm_lead" + where
                        + " ORDER BY lead_no DESC LIMIT ? OFFSET ?", CrmRepository.LEAD_MAPPER,
                pageArgs.toArray()).stream().map(this::toLead).toList();
        return new LeadPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为leadId 入参。
     *
     * @param leadId leadId 入参
     *
     * @return 明细
     */
    public Lead detail(String leadId) {
        String tenantId = CrmSupport.requireTenant();
        return toLead(requireLead(tenantId, leadId));
    }

    // ---------------------------------------------------------------- 建档与维护

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Lead create(LeadRequest request) {
        String tenantId = CrmSupport.requireTenant();
        String name = CrmSupport.requireText(request.name(), "线索名称");
        String source = CrmSupport.enumValue(request.source(), CrmSupport.LEAD_SOURCES, "线索来源",
                "OTHER");
        String scale = CrmSupport.optionalEnumValue(request.scale(), CrmSupport.ACCOUNT_SCALES,
                "企业规模");
        BigDecimal estimated = CrmSupport.amount(request.estimatedAmount());
        if (estimated.signum() < 0) {
            throw ApiException.badRequest("预计金额不能为负数");
        }
        String id = CrmSupport.id("lead");
        String leadNo = nextLeadNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_lead (id, tenant_id, lead_no, name, contact_name, contact_phone,
                        contact_email, source, status, owner_id, owner_name, industry, region,
                        company_scale, estimated_amount, account_id, opportunity_id, converted_at,
                        converted_by, invalid_reason, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'NEW', ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, NULL,
                        NULL, ?, ?, ?, ?)
                    """, id, tenantId, leadNo, name,
                    CrmSupport.trimToNull(request.contactName()),
                    CrmSupport.trimToNull(request.contactPhone()),
                    CrmSupport.trimToNull(request.contactEmail()), source,
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.industry()), CrmSupport.trimToNull(request.region()),
                    scale, estimated, CrmSupport.trimToNull(request.remark()),
                    CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("线索编号已存在：" + leadNo);
        }
        audit(tenantId, "CRM_LEAD_CREATE", id, "新建线索 " + leadNo + " " + name);
        return toLead(requireLead(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为leadId 入参、请求体。
     *
     * @param leadId leadId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Lead update(String leadId, LeadRequest request) {
        String tenantId = CrmSupport.requireTenant();
        LeadRow row = requireLead(tenantId, leadId);
        if (!"NEW".equals(row.status()) && !"QUALIFIED".equals(row.status())) {
            throw CrmSupport.conflict("线索已关闭（" + CrmSupport.leadStatusLabel(row.status())
                    + "），不允许修改");
        }
        jdbc.update("""
                UPDATE crm_lead SET name = ?, contact_name = ?, contact_phone = ?, contact_email = ?,
                    source = ?, owner_id = ?, owner_name = ?, industry = ?, region = ?,
                    company_scale = ?, estimated_amount = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.contactName() == null ? row.contactName()
                        : CrmSupport.trimToNull(request.contactName()),
                request.contactPhone() == null ? row.contactPhone()
                        : CrmSupport.trimToNull(request.contactPhone()),
                request.contactEmail() == null ? row.contactEmail()
                        : CrmSupport.trimToNull(request.contactEmail()),
                request.source() == null ? row.source()
                        : CrmSupport.enumValue(request.source(), CrmSupport.LEAD_SOURCES,
                        "线索来源", row.source()),
                request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.industry() == null ? row.industry()
                        : CrmSupport.trimToNull(request.industry()),
                request.region() == null ? row.region()
                        : CrmSupport.trimToNull(request.region()),
                request.scale() == null ? row.scale()
                        : CrmSupport.enumValue(request.scale(), CrmSupport.ACCOUNT_SCALES,
                        "企业规模", row.scale()),
                request.estimatedAmount() == null ? row.estimatedAmount()
                        : CrmSupport.amount(request.estimatedAmount()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, leadId);
        audit(tenantId, "CRM_LEAD_UPDATE", leadId, "修改线索 " + row.leadNo());
        return toLead(requireLead(tenantId, leadId));
    }

    // ---------------------------------------------------------------- 状态机

    /** 线索确认：NEW → QUALIFIED。 */
    @Transactional
    public Lead qualify(String leadId) {
        String tenantId = CrmSupport.requireTenant();
        LeadRow row = requireLead(tenantId, leadId);
        if (!"NEW".equals(row.status())) {
            throw CrmSupport.conflict("只有新线索可以确认，当前状态："
                    + CrmSupport.leadStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE crm_lead SET status = 'QUALIFIED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'NEW'
                """, Timestamp.from(Instant.now()), tenantId, leadId);
        if (updated == 0) {
            throw CrmSupport.conflict("线索状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_LEAD_QUALIFY", leadId, "线索确认 " + row.leadNo());
        return toLead(requireLead(tenantId, leadId));
    }

    /** 线索作废：NEW/QUALIFIED → INVALID，必须记录原因。 */
    @Transactional
    public Lead invalidate(String leadId, CrmDtos.CrmActionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        LeadRow row = requireLead(tenantId, leadId);
        if (!"NEW".equals(row.status()) && !"QUALIFIED".equals(row.status())) {
            throw CrmSupport.conflict("线索已关闭（" + CrmSupport.leadStatusLabel(row.status())
                    + "），不允许作废");
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(), "作废原因");
        int updated = jdbc.update("""
                UPDATE crm_lead SET status = 'INVALID', invalid_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('NEW', 'QUALIFIED')
                """, reason, Timestamp.from(Instant.now()), tenantId, leadId);
        if (updated == 0) {
            throw CrmSupport.conflict("线索状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_LEAD_INVALID", leadId, "线索作废 " + row.leadNo() + "，原因：" + reason);
        return toLead(requireLead(tenantId, leadId));
    }

    /**
     * 线索转化：创建（或关联）客户 + 新建资格阶段商机，线索置为已转化。
     */
    @Transactional
    public Conversion convert(String leadId, ConvertRequest request) {
        String tenantId = CrmSupport.requireTenant();
        LeadRow lead = requireLead(tenantId, leadId);
        if (!"NEW".equals(lead.status()) && !"QUALIFIED".equals(lead.status())) {
            throw CrmSupport.conflict("只有新线索或已确认线索可以转化，当前状态："
                    + CrmSupport.leadStatusLabel(lead.status()));
        }
        ConvertRequest payload = request == null ? new ConvertRequest(null, null, null, null,
                null, null, null) : request;
        String ownerId = payload.ownerId() == null || payload.ownerId().isBlank()
                ? lead.ownerId() : payload.ownerId().trim();
        String ownerName = payload.ownerName() == null || payload.ownerName().isBlank()
                ? lead.ownerName() : payload.ownerName().trim();

        Account account;
        String requestedAccountId = CrmSupport.trimToNull(payload.accountId());
        if (requestedAccountId == null) {
            account = accountService.create(new AccountRequest(
                    null,
                    payload.accountName() == null || payload.accountName().isBlank()
                            ? lead.name() : payload.accountName().trim(),
                    null,
                    lead.industry(),
                    lead.scale(),
                    lead.region(),
                    "B",
                    "ACTIVE",
                    ownerId,
                    ownerName,
                    null,
                    List.of("线索转化"),
                    lead.contactPhone(),
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    lead.source(),
                    "由线索 " + lead.leadNo() + " 转化"));
        } else {
            AccountRow row = accountService.requireAccount(tenantId, requestedAccountId);
            account = accountService.toAccount(row);
        }

        BigDecimal amount = payload.amount() == null ? lead.estimatedAmount()
                : CrmSupport.amount(payload.amount());
        Opportunity opportunity = opportunityService.create(new OpportunityRequest(
                payload.opportunityName() == null || payload.opportunityName().isBlank()
                        ? lead.name() + " 商机" : payload.opportunityName().trim(),
                account.id(), lead.id(), amount, null, null, ownerId, ownerName, null,
                payload.remark()));

        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_lead SET status = 'CONVERTED', account_id = ?, opportunity_id = ?,
                    converted_at = ?, converted_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('NEW', 'QUALIFIED')
                """, account.id(), opportunity.id(), now, CrmSupport.operatorId(), now, tenantId,
                leadId);
        if (updated == 0) {
            throw CrmSupport.conflict("线索状态已变化，请刷新后重试");
        }

        Map<String, Object> event = new LinkedHashMap<>();
        event.put("leadId", lead.id());
        event.put("leadNo", lead.leadNo());
        event.put("leadName", lead.name());
        event.put("tenantId", tenantId);
        event.put("accountId", account.id());
        event.put("accountName", account.name());
        event.put("opportunityId", opportunity.id());
        event.put("opportunityNo", opportunity.opportunityNo());
        event.put("convertedBy", CrmSupport.operatorId());
        event.put("convertedAt", CrmSupport.iso(now));
        eventPublisher.publish(CrmTopics.LEAD_CONVERTED, CrmTopics.LEAD_CONVERTED, event);
        audit(tenantId, "CRM_LEAD_CONVERT", leadId,
                "线索转化 " + lead.leadNo() + " → 客户 " + account.code() + "，商机 "
                        + opportunity.opportunityNo());
        return new Conversion(lead.id(), lead.leadNo(), "CONVERTED", account, opportunity);
    }

    // ---------------------------------------------------------------- 内部方法

    private LeadRow requireLead(String tenantId, String leadId) {
        return jdbc.query("SELECT id, tenant_id, lead_no, name, contact_name, contact_phone, contact_email, source, "
                + "status, owner_id, owner_name, industry, region, company_scale, estimated_amount, account_id, "
                + "opportunity_id, converted_at, converted_by, invalid_reason, remark, created_by, created_at, "
                + "updated_at FROM crm_lead WHERE tenant_id = ? AND id = ?",
                        CrmRepository.LEAD_MAPPER, tenantId, leadId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("线索不存在：" + leadId));
    }

    private String nextLeadNo(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_lead WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "LEAD-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsLeadNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "LEAD-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsLeadNo(String tenantId, String leadNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = ? AND lead_no = ?", Integer.class,
                tenantId, leadNo);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("NEW", "QUALIFIED", "CONVERTED", "INVALID")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_lead WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Lead toLead(LeadRow row) {
        return new Lead(row.id(), row.leadNo(), row.name(), row.contactName(), row.contactPhone(),
                row.contactEmail(), row.source(), CrmSupport.leadSourceLabel(row.source()),
                row.status(), CrmSupport.leadStatusLabel(row.status()), row.ownerId(),
                row.ownerName(), row.industry(), row.region(), row.scale(),
                CrmSupport.accountScaleLabel(row.scale()), CrmSupport.amount(row.estimatedAmount()),
                row.accountId(), row.opportunityId(), CrmSupport.iso(row.convertedAt()),
                row.convertedBy(), row.invalidReason(), row.remark(),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_lead", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

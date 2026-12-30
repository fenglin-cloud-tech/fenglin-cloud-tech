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
import com.fenglin.cloud.crm.dao.CrmRepository.OpportunityRow;
import com.fenglin.cloud.crm.dao.CrmRepository.QuoteLineRow;
import com.fenglin.cloud.crm.dao.CrmRepository.QuoteRow;
import com.fenglin.cloud.crm.dto.CrmDtos.CrmActionRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Quote;
import com.fenglin.cloud.crm.dto.CrmDtos.QuoteLine;
import com.fenglin.cloud.crm.dto.CrmDtos.QuoteLineInput;
import com.fenglin.cloud.crm.dto.CrmDtos.QuotePage;
import com.fenglin.cloud.crm.dto.CrmDtos.QuoteRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 报价管理：多版本报价单、行项目、折扣与审批、转销售合同。
 *
 * <p>版本口径：同一 {@code quoteNo} 下版本号递增，仅最新版本可提交、审批与转合同。
 * 折扣率为小数；折扣率不超过 10% 的报价提交后自动审批，超过 10% 必须由具备
 * {@code crm:quote:approve} 的审批人批准。审批通过发布 {@code fl.crm.quote.approved.v1}，
 * 重复审批返回 409，不重复投递事件。</p>
 */
@Service
public class CrmQuoteService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final CrmOpportunityService opportunityService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmQuoteService(JdbcTemplate jdbc, CrmAccountService accountService,
                           CrmOpportunityService opportunityService,
                           DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.opportunityService = opportunityService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public QuotePage quotes(String keyword, String status, String accountId, String opportunityId,
                            String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(quote_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        if (opportunityId != null && !opportunityId.isBlank()) {
            where.append(" AND opportunity_id = ?");
            args.add(opportunityId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_quote" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Quote> items = jdbc.query("SELECT id, tenant_id, quote_no, quote_version, latest, name, account_id, "
                + "account_name, opportunity_id, opportunity_name, status, currency, subtotal_amount, discount_rate, "
                + "discount_amount, total_amount, valid_until, owner_id, owner_name, approval_note, approved_by, "
                + "approved_at, reject_reason, converted_contract_id, remark, created_by, created_at, "
                + "updated_at FROM crm_quote" + where
                        + " ORDER BY quote_no DESC, quote_version DESC LIMIT ? OFFSET ?",
                CrmRepository.QUOTE_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toQuote(row, null)).toList();
        return new QuotePage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为报价。
     *
     * @param quoteId 报价
     *
     * @return 明细
     */
    public Quote detail(String quoteId) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow row = requireQuote(tenantId, quoteId);
        return toQuote(row, lines(tenantId, quoteId));
    }

    // ---------------------------------------------------------------- 建档

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Quote create(QuoteRequest request) {
        String tenantId = CrmSupport.requireTenant();
        AccountRow account = accountService.requireAccount(tenantId, request.accountId());
        String opportunityId = CrmSupport.trimToNull(request.opportunityId());
        OpportunityRow opportunity = null;
        if (opportunityId != null) {
            opportunity = opportunityService.requireOpportunity(tenantId, opportunityId);
            if (!account.id().equals(opportunity.accountId())) {
                throw ApiException.badRequest("商机不属于该客户，请检查客户与商机关联");
            }
        }
        List<QuoteLineInput> inputs = request.lines();
        if (inputs == null || inputs.isEmpty()) {
            throw ApiException.badRequest("报价单至少需要一条行项目");
        }
        List<PreparedLine> prepared = new ArrayList<>();
        BigDecimal subtotal = CrmSupport.ZERO_AMOUNT;
        int lineNo = 1;
        for (QuoteLineInput input : inputs) {
            PreparedLine line = prepareLine(lineNo++, input);
            prepared.add(line);
            subtotal = subtotal.add(line.amount());
        }
        subtotal = CrmSupport.amount(subtotal);
        BigDecimal discountRate = CrmSupport.rate(request.discountRate(), "折扣率");
        BigDecimal discountAmount = CrmSupport.amount(subtotal.multiply(discountRate));
        BigDecimal total = CrmSupport.amount(subtotal.subtract(discountAmount));
        String name = CrmSupport.trimToNull(request.name());
        if (name == null) {
            name = (opportunity == null ? account.name() : opportunity.name()) + " 报价";
        }
        String quoteNo = CrmSupport.trimToNull(request.quoteNo());
        if (quoteNo == null) {
            quoteNo = nextQuoteNo(tenantId);
        }
        String id = CrmSupport.id("quote");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_quote (id, tenant_id, quote_no, quote_version, latest, name,
                        account_id, account_name, opportunity_id, opportunity_name, status, currency,
                        subtotal_amount, discount_rate, discount_amount, total_amount, valid_until,
                        owner_id, owner_name, approval_note, approved_by, approved_at,
                        reject_reason, converted_contract_id, remark, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, 1, TRUE, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, NULL,
                        NULL, NULL, NULL, NULL, ?, ?, ?, ?)
                    """, id, tenantId, quoteNo, name, account.id(), account.name(), opportunityId,
                    opportunity == null ? null : opportunity.name(), CrmSupport.CURRENCY, subtotal,
                    discountRate, discountAmount, total,
                    CrmSupport.date(request.validUntil(), "有效期至", null),
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("报价单号已存在：" + quoteNo);
        }
        insertLines(tenantId, id, prepared, now);
        audit(tenantId, "CRM_QUOTE_CREATE", id, "新建报价单 " + quoteNo + " v1，金额 " + total);
        return toQuote(requireQuote(tenantId, id), lines(tenantId, id));
    }

    /** 基于当前最新版本升版：原版本保留审批痕迹，新版本为草稿。 */
    @Transactional
    public Quote newVersion(String quoteId) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow row = requireQuote(tenantId, quoteId);
        if (!row.latest()) {
            throw CrmSupport.conflict("仅最新版本可以升版，请刷新后重试");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int marked = jdbc.update("""
                UPDATE crm_quote SET latest = FALSE, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND latest = TRUE
                """, now, tenantId, quoteId);
        if (marked == 0) {
            throw CrmSupport.conflict("报价版本已变化，请刷新后重试");
        }
        String id = CrmSupport.id("quote");
        jdbc.update("""
                INSERT INTO crm_quote (id, tenant_id, quote_no, quote_version, latest, name,
                    account_id, account_name, opportunity_id, opportunity_name, status, currency,
                    subtotal_amount, discount_rate, discount_amount, total_amount, valid_until,
                    owner_id, owner_name, approval_note, approved_by, approved_at, reject_reason,
                    converted_contract_id, remark, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, TRUE, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL,
                    NULL, NULL, NULL, ?, ?, ?, ?)
                """, id, tenantId, row.quoteNo(), row.quoteVersion() + 1, row.name(), row.accountId(),
                row.accountName(), row.opportunityId(), row.opportunityName(), row.currency(),
                row.subtotalAmount(), row.discountRate(), row.discountAmount(), row.totalAmount(),
                row.validUntil(), row.ownerId(), row.ownerName(), row.remark(),
                CrmSupport.operatorId(), now, now);
        List<QuoteLineRow> source = lines(tenantId, quoteId);
        int lineNo = 1;
        for (QuoteLineRow line : source) {
            jdbc.update("""
                    INSERT INTO crm_quote_line (id, tenant_id, quote_id, line_no, product_code,
                        product_name, spec, unit, quantity, list_price, unit_price, amount, remark,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("quotel"), tenantId, id, lineNo++, line.productCode(),
                    line.productName(), line.spec(), line.unit(), line.quantity(), line.listPrice(),
                    line.unitPrice(), line.amount(), line.remark(), now);
        }
        audit(tenantId, "CRM_QUOTE_VERSION", id,
                "报价单 " + row.quoteNo() + " 升版至 v" + (row.quoteVersion() + 1));
        return toQuote(requireQuote(tenantId, id), lines(tenantId, id));
    }

    // ---------------------------------------------------------------- 折扣审批

    /**
     * 提交报价：折扣未超阈值自动审批；超过阈值进入待审批并需具备审批权限的人批准。
     */
    @Transactional
    public Quote submit(String quoteId) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow row = requireLatestDraft(tenantId, quoteId, "提交");
        Timestamp now = Timestamp.from(Instant.now());
        boolean autoApprove = row.discountRate().compareTo(CrmSupport.DISCOUNT_APPROVAL_THRESHOLD)
                <= 0;
        if (autoApprove) {
            int updated = jdbc.update("""
                    UPDATE crm_quote SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                        approval_note = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'DRAFT' AND latest = TRUE
                    """, CrmSupport.operatorId(), now, "折扣未超 10%，系统自动审批", now, tenantId,
                    quoteId);
            if (updated == 0) {
                throw CrmSupport.conflict("报价单状态已变化，请刷新后重试");
            }
            QuoteRow approved = requireQuote(tenantId, quoteId);
            publishApproved(tenantId, approved);
            audit(tenantId, "CRM_QUOTE_AUTO_APPROVE", quoteId,
                    "报价单 " + row.quoteNo() + " 折扣未超阈值自动审批");
            return toQuote(approved, lines(tenantId, quoteId));
        }
        int updated = jdbc.update("""
                UPDATE crm_quote SET status = 'PENDING', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT' AND latest = TRUE
                """, now, tenantId, quoteId);
        if (updated == 0) {
            throw CrmSupport.conflict("报价单状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_QUOTE_SUBMIT", quoteId,
                "报价单 " + row.quoteNo() + " 提交审批，折扣率 " + row.discountRate());
        return toQuote(requireQuote(tenantId, quoteId), lines(tenantId, quoteId));
    }

    /**
     * 审批通过相关数据，入参依次为报价、请求体。
     *
     * @param quoteId 报价
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Quote approve(String quoteId, CrmActionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow row = requireQuote(tenantId, quoteId);
        if (!row.latest()) {
            throw CrmSupport.conflict("仅最新版本可以审批，请刷新后重试");
        }
        if (!"PENDING".equals(row.status())) {
            throw CrmSupport.conflict("只有待审批报价可以审批，当前状态："
                    + CrmSupport.quoteStatusLabel(row.status()));
        }
        String note = request == null || CrmSupport.trimToNull(request.comment()) == null
                ? "审批通过" : request.comment().trim();
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_quote SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                    approval_note = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING' AND latest = TRUE
                """, CrmSupport.operatorId(), now, note, now, tenantId, quoteId);
        if (updated == 0) {
            throw CrmSupport.conflict("报价单状态已变化，请刷新后重试");
        }
        QuoteRow approved = requireQuote(tenantId, quoteId);
        publishApproved(tenantId, approved);
        audit(tenantId, "CRM_QUOTE_APPROVE", quoteId, "报价单审批通过 " + row.quoteNo());
        return toQuote(approved, lines(tenantId, quoteId));
    }

    /**
     * 驳回相关数据，入参依次为报价、请求体。
     *
     * @param quoteId 报价
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Quote reject(String quoteId, CrmActionRequest request) {
        String tenantId = CrmSupport.requireTenant();
        QuoteRow row = requireQuote(tenantId, quoteId);
        if (!row.latest()) {
            throw CrmSupport.conflict("仅最新版本可以驳回，请刷新后重试");
        }
        if (!"PENDING".equals(row.status())) {
            throw CrmSupport.conflict("只有待审批报价可以驳回，当前状态："
                    + CrmSupport.quoteStatusLabel(row.status()));
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(), "驳回原因");
        int updated = jdbc.update("""
                UPDATE crm_quote SET status = 'REJECTED', reject_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING' AND latest = TRUE
                """, reason, Timestamp.from(Instant.now()), tenantId, quoteId);
        if (updated == 0) {
            throw CrmSupport.conflict("报价单状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_QUOTE_REJECT", quoteId, "报价单驳回 " + row.quoteNo() + "，原因：" + reason);
        return toQuote(requireQuote(tenantId, quoteId), lines(tenantId, quoteId));
    }

    // ---------------------------------------------------------------- 转合同支持

    /** 转销售合同前置校验：最新版本、已审批、且尚未转合同。 */
    QuoteRow requireConvertible(String tenantId, String quoteId) {
        QuoteRow row = requireQuote(tenantId, quoteId);
        if (!row.latest()) {
            throw CrmSupport.conflict("仅最新版本报价可以转合同");
        }
        if (!"APPROVED".equals(row.status())) {
            throw CrmSupport.conflict("只有已审批报价可以转合同，当前状态："
                    + CrmSupport.quoteStatusLabel(row.status()));
        }
        if (row.convertedContractId() != null) {
            throw CrmSupport.conflict("该报价已转合同：" + row.convertedContractId());
        }
        return row;
    }

    void markConverted(String tenantId, String quoteId, String contractId) {
        int updated = jdbc.update("""
                UPDATE crm_quote SET converted_contract_id = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND converted_contract_id IS NULL
                """, contractId, Timestamp.from(Instant.now()), tenantId, quoteId);
        if (updated == 0) {
            throw CrmSupport.conflict("该报价已转合同，请刷新后重试");
        }
    }

    // ---------------------------------------------------------------- 内部方法

    private QuoteRow requireLatestDraft(String tenantId, String quoteId, String action) {
        QuoteRow row = requireQuote(tenantId, quoteId);
        if (!row.latest()) {
            throw CrmSupport.conflict("仅最新版本可以" + action + "，请刷新后重试");
        }
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿报价可以" + action + "，当前状态："
                    + CrmSupport.quoteStatusLabel(row.status()));
        }
        return row;
    }

    QuoteRow requireQuote(String tenantId, String quoteId) {
        return jdbc.query("SELECT id, tenant_id, quote_no, quote_version, latest, name, account_id, account_name, "
                + "opportunity_id, opportunity_name, status, currency, subtotal_amount, discount_rate, "
                + "discount_amount, total_amount, valid_until, owner_id, owner_name, approval_note, approved_by, "
                + "approved_at, reject_reason, converted_contract_id, remark, created_by, created_at, "
                + "updated_at FROM crm_quote WHERE tenant_id = ? AND id = ?",
                        CrmRepository.QUOTE_MAPPER, tenantId, quoteId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("报价单不存在：" + quoteId));
    }

    private List<QuoteLineRow> lines(String tenantId, String quoteId) {
        return jdbc.query("""
                        SELECT id, tenant_id, quote_id, line_no, product_code, product_name, spec, unit, quantity,
                               list_price, unit_price, amount, remark,
                               created_at FROM crm_quote_line WHERE tenant_id = ? AND quote_id = ?
                        ORDER BY line_no
                        """, CrmRepository.QUOTE_LINE_MAPPER, tenantId, quoteId);
    }

    private PreparedLine prepareLine(int lineNo, QuoteLineInput input) {
        String productCode = CrmSupport.requireText(input.productCode(), "行项目编码");
        String productName = CrmSupport.requireText(input.productName(), "行项目名称");
        String unit = CrmSupport.requireText(input.unit(), "计量单位");
        BigDecimal quantity = CrmSupport.qty(input.quantity());
        if (quantity.signum() <= 0) {
            throw ApiException.badRequest("行项目数量必须大于 0：" + productCode);
        }
        BigDecimal listPrice = CrmSupport.unitPrice(input.listPrice(), "标准价");
        BigDecimal unitPrice = CrmSupport.unitPrice(input.unitPrice(), "成交单价");
        if (unitPrice.compareTo(listPrice) > 0) {
            throw ApiException.badRequest("成交单价不能高于标准价：" + productCode);
        }
        return new PreparedLine(lineNo, productCode, productName,
                CrmSupport.trimToNull(input.spec()), unit, quantity, listPrice, unitPrice,
                CrmSupport.money(quantity, unitPrice), CrmSupport.trimToNull(input.remark()));
    }

    private void insertLines(String tenantId, String quoteId, List<PreparedLine> prepared,
                             Timestamp now) {
        for (PreparedLine line : prepared) {
            jdbc.update("""
                    INSERT INTO crm_quote_line (id, tenant_id, quote_id, line_no, product_code,
                        product_name, spec, unit, quantity, list_price, unit_price, amount, remark,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("quotel"), tenantId, quoteId, line.lineNo(),
                    line.productCode(), line.productName(), line.spec(), line.unit(),
                    line.quantity(), line.listPrice(), line.unitPrice(), line.amount(),
                    line.remark(), now);
        }
    }

    private void publishApproved(String tenantId, QuoteRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("quoteId", row.id());
        payload.put("quoteNo", row.quoteNo());
        payload.put("quoteVersion", row.quoteVersion());
        payload.put("name", row.name());
        payload.put("accountId", row.accountId());
        payload.put("accountName", row.accountName());
        payload.put("opportunityId", row.opportunityId());
        payload.put("tenantId", tenantId);
        payload.put("totalAmount", CrmSupport.amount(row.totalAmount()));
        payload.put("currency", row.currency());
        payload.put("discountRate", row.discountRate());
        payload.put("approvedBy", row.approvedBy());
        payload.put("approvedAt", CrmSupport.iso(row.approvedAt()));
        eventPublisher.publish(CrmTopics.QUOTE_APPROVED, CrmTopics.QUOTE_APPROVED, payload);
    }

    private String nextQuoteNo(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_quote WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "QT-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsQuoteNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "QT-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsQuoteNo(String tenantId, String quoteNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_quote WHERE tenant_id = ? AND quote_no = ?",
                Integer.class, tenantId, quoteNo);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "APPROVED", "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_quote WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    Quote toQuote(QuoteRow row, List<QuoteLineRow> lines) {
        List<QuoteLine> lineViews = lines == null ? null : lines.stream()
                .map(line -> new QuoteLine(line.id(), line.lineNo(), line.productCode(),
                        line.productName(), line.spec(), line.unit(), line.quantity(),
                        line.listPrice(), line.unitPrice(), line.amount(), line.remark()))
                .toList();
        return new Quote(row.id(), row.quoteNo(), row.quoteVersion(), row.latest(), row.name(),
                row.accountId(), row.accountName(), row.opportunityId(), row.opportunityName(),
                row.status(), CrmSupport.quoteStatusLabel(row.status()), row.currency(),
                CrmSupport.amount(row.subtotalAmount()), row.discountRate(),
                CrmSupport.amount(row.discountAmount()), CrmSupport.amount(row.totalAmount()),
                CrmSupport.dateText(row.validUntil()), row.ownerId(), row.ownerName(),
                row.approvalNote(), row.approvedBy(), CrmSupport.iso(row.approvedAt()),
                row.rejectReason(), row.convertedContractId(), row.remark(), lineViews,
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_quote", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedLine(int lineNo, String productCode, String productName, String spec,
                                String unit, BigDecimal quantity, BigDecimal listPrice,
                                BigDecimal unitPrice, BigDecimal amount, String remark) {
    }
}

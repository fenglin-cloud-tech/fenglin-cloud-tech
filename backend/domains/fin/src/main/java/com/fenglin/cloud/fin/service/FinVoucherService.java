package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Attachment;
import com.fenglin.cloud.fin.dto.FinDtos.AttachmentRequest;
import com.fenglin.cloud.fin.dto.FinDtos.CreateVoucherRequest;
import com.fenglin.cloud.fin.dto.FinDtos.UpdateVoucherRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.dto.FinDtos.VoucherLine;
import com.fenglin.cloud.fin.dto.FinDtos.VoucherLineRequest;
import com.fenglin.cloud.fin.dto.FinDtos.VoucherPage;
import com.fenglin.cloud.fin.event.FinTopics;

/**
 * 凭证录入、提交、审核、记账、红冲与自动凭证。
 *
 * <p>三权分离：制单人、审核人、记账人必须为三个不同用户；同一人不能兼任。
 * 关账后禁止录入与记账，跨期业务按 {@link FinCalendar} 的期间规则处理。</p>
 */
@Service
public class FinVoucherService {

    private static final RowMapper<VoucherRow> VOUCHER_MAPPER = FinVoucherService::mapVoucher;
    private static final RowMapper<LineRow> LINE_MAPPER = FinVoucherService::mapLine;

    private static final String VOUCHER_COLUMNS = """
            id, tenant_id, voucher_no, voucher_date, period_id, period_no, status, source,
            source_ref, summary, memo, currency, total_debit, total_credit,
            attachment_file_name, attachment_content_type, attachment_size_bytes,
            attachment_storage_key, created_by, created_by_name, reviewed_by, reviewed_by_name,
            reviewed_at, posted_by, posted_by_name, posted_at, reversed_by, reversed_by_name,
            reversed_at, reversal_of, cross_period, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final FinCalendar calendar;
    private final FinAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinVoucherService(JdbcTemplate jdbc, FinCalendar calendar,
                             FinAccountService accountService,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record VoucherRow(String id, String tenantId, String voucherNo, LocalDate voucherDate,
                      String periodId, String periodNo, String status, String source,
                      String sourceRef, String summary, String memo, String currency,
                      BigDecimal totalDebit, BigDecimal totalCredit, String attachmentFileName,
                      String attachmentContentType, Long attachmentSizeBytes,
                      String attachmentStorageKey, String createdBy, String createdByName,
                      String reviewedBy, String reviewedByName, Timestamp reviewedAt,
                      String postedBy, String postedByName, Timestamp postedAt,
                      String reversedBy, String reversedByName, Timestamp reversedAt,
                      String reversalOf, boolean crossPeriod, Timestamp createdAt,
                      Timestamp updatedAt) {
    }

    record LineRow(String id, String accountId, String accountCode, String accountName,
                   String summary, BigDecimal debitAmount, BigDecimal creditAmount,
                   String legalEntity, String department, String costCenter, String project) {
    }

    record ValidatedLines(List<LineRow> lines, BigDecimal totalDebit, BigDecimal totalCredit) {
    }

    record SystemVoucher(String tenantId, String summary, String memo, String currency,
                         String source, String sourceRef, String periodId, String periodNo,
                         LocalDate voucherDate, boolean crossPeriod, List<LineRow> lines) {
    }

    // ---------------------------------------------------------------- 查询

    public VoucherPage list(String status, String periodId, String periodNo, String source,
                            String keyword, String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (periodId != null && !periodId.isBlank()) {
            where.append(" AND period_id = ?");
            args.add(periodId.trim());
        } else if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        if (source != null && !source.isBlank()) {
            where.append(" AND source = ?");
            args.add(source.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(voucher_no) LIKE ? OR LOWER(summary) LIKE ?"
                    + " OR LOWER(source_ref) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_voucher" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Voucher> items = jdbc.query("SELECT " + VOUCHER_COLUMNS + " FROM fin_voucher"
                                + where + " ORDER BY voucher_date DESC, voucher_no DESC LIMIT ? OFFSET ?",
                        VOUCHER_MAPPER, pageArgs.toArray()).stream()
                .map(this::toVoucher)
                .toList();
        return new VoucherPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId, periodNo));
    }

    /**
     * 处理明细，入参依次为voucherId 入参。
     *
     * @param voucherId voucherId 入参
     *
     * @return 明细
     */
    public Voucher detail(String voucherId) {
        String tenantId = FinSupport.requireTenant();
        return toVoucher(requireRow(tenantId, voucherId));
    }

    /**
     * 查询来源，入参依次为租户标识、来源、来源。
     *
     * @param tenantId 租户标识
     *
     * @param source 来源
     *
     * @param sourceRef 来源
     *
     * @return 来源
     */
    public Optional<Voucher> findBySource(String tenantId, String source, String sourceRef) {
        return jdbc.query("SELECT " + VOUCHER_COLUMNS
                                + " FROM fin_voucher WHERE tenant_id = ? AND source = ? AND source_ref = ?",
                        VOUCHER_MAPPER, tenantId, source, sourceRef).stream().findFirst()
                .map(this::toVoucher);
    }

    // ---------------------------------------------------------------- 录入与修改

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Voucher create(CreateVoucherRequest request) {
        String tenantId = FinSupport.requireTenant();
        LocalDate voucherDate = FinSupport.date(request.voucherDate(), "凭证日期");
        FinCalendar.PeriodRow period = calendar.requireOpenPeriod(tenantId, request.periodId(),
                null, voucherDate);
        ValidatedLines validated = validateLines(tenantId, request.lines());
        String id = FinSupport.id("vch");
        String summary = requireSummary(request.summary());
        Timestamp now = Timestamp.from(Instant.now());
        insertVoucher(tenantId, id, period, voucherDate, "MANUAL", id, summary, request.memo(),
                currency(request.currency()), validated, "DRAFT", FinSupport.operatorId(),
                FinSupport.operatorName(), null, null, null, null, null, null, false,
                request.attachment(), now);
        audit(tenantId, "FIN_VOUCHER_CREATE", id,
                "录入手工凭证 " + summary + "，借方合计=" + validated.totalDebit());
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为voucherId 入参、请求体。
     *
     * @param voucherId voucherId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Voucher update(String voucherId, UpdateVoucherRequest request) {
        String tenantId = FinSupport.requireTenant();
        VoucherRow row = requireRow(tenantId, voucherId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿状态的凭证可以修改，当前状态：" + row.status());
        }
        LocalDate voucherDate = request.voucherDate() == null
                ? row.voucherDate() : FinSupport.date(request.voucherDate(), "凭证日期");
        FinCalendar.PeriodRow period = calendar.requireOpenPeriod(tenantId,
                request.periodId() == null || request.periodId().isBlank()
                        ? row.periodId() : request.periodId(), null, voucherDate);
        ValidatedLines validated = validateLines(tenantId, request.lines());
        String summary = request.summary() == null || request.summary().isBlank()
                ? row.summary() : request.summary().trim();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_voucher SET voucher_date = ?, period_id = ?, period_no = ?, summary = ?,
                    memo = ?, currency = ?, total_debit = ?, total_credit = ?,
                    attachment_file_name = ?, attachment_content_type = ?,
                    attachment_size_bytes = ?, attachment_storage_key = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, voucherDate, period.id(), period.periodNo(), summary,
                request.memo() == null ? row.memo() : request.memo(),
                currency(request.currency()), validated.totalDebit(), validated.totalCredit(),
                attachmentValue(request.attachment(), row.attachmentFileName()),
                attachmentContentType(request.attachment(), row.attachmentContentType()),
                attachmentSize(request.attachment(), row.attachmentSizeBytes()),
                attachmentStorageKey(request.attachment(), row.attachmentStorageKey()),
                now, tenantId, voucherId);
        jdbc.update("DELETE FROM fin_voucher_line WHERE tenant_id = ? AND voucher_id = ?",
                tenantId, voucherId);
        insertLines(tenantId, voucherId, validated.lines(), now);
        audit(tenantId, "FIN_VOUCHER_UPDATE", voucherId, "修改凭证 " + row.voucherNo());
        return detail(voucherId);
    }

    // ---------------------------------------------------------------- 流程

    /**
     * 提交相关数据，入参依次为voucherId 入参。
     *
     * @param voucherId voucherId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Voucher submit(String voucherId) {
        String tenantId = FinSupport.requireTenant();
        VoucherRow row = requireRow(tenantId, voucherId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿凭证可以提交审核，当前状态：" + row.status());
        }
        requireOpen(tenantId, row);
        if (row.totalDebit().compareTo(row.totalCredit()) != 0) {
            throw ApiException.unprocessable("借贷不平衡，禁止提交审核");
        }
        jdbc.update("""
                UPDATE fin_voucher SET status = 'SUBMITTED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), tenantId, voucherId);
        audit(tenantId, "FIN_VOUCHER_SUBMIT", voucherId, "提交凭证 " + row.voucherNo() + " 审核");
        return detail(voucherId);
    }

    /**
     * 处理审阅，入参依次为voucherId 入参、请求体。
     *
     * @param voucherId voucherId 入参
     *
     * @param request 请求体
     *
     * @return 审阅
     */
    @Transactional
    public Voucher review(String voucherId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        VoucherRow row = requireRow(tenantId, voucherId);
        if (!"SUBMITTED".equals(row.status())) {
            throw ApiException.conflict("只有待审核凭证可以审核，当前状态：" + row.status());
        }
        requireOpen(tenantId, row);
        String reviewer = FinSupport.operatorId();
        if (reviewer.equals(row.createdBy())) {
            throw ApiException.forbidden("制单人与审核人不能为同一人，请由其他财务人员审核");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_voucher SET status = 'REVIEWED', reviewed_by = ?, reviewed_by_name = ?,
                    reviewed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, reviewer, FinSupport.operatorName(), now, now, tenantId, voucherId);
        audit(tenantId, "FIN_VOUCHER_REVIEW", voucherId, "审核凭证 " + row.voucherNo()
                + (request == null || request.comment() == null ? "" : "，意见：" + request.comment()));
        return detail(voucherId);
    }

    /**
     * 处理相关数据，入参依次为voucherId 入参、请求体。
     *
     * @param voucherId voucherId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Voucher post(String voucherId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        VoucherRow row = requireRow(tenantId, voucherId);
        if (!"REVIEWED".equals(row.status())) {
            throw ApiException.conflict("只有已审核凭证可以记账，当前状态：" + row.status());
        }
        FinCalendar.PeriodRow period = requireOpen(tenantId, row);
        String poster = FinSupport.operatorId();
        if (poster.equals(row.createdBy())) {
            throw ApiException.forbidden("制单人与记账人不能为同一人");
        }
        if (poster.equals(row.reviewedBy())) {
            throw ApiException.forbidden("审核人与记账人不能为同一人");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_voucher SET status = 'POSTED', posted_by = ?, posted_by_name = ?,
                    posted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'REVIEWED'
                """, poster, FinSupport.operatorName(), now, now, tenantId, voucherId);
        if (updated == 0) {
            throw ApiException.conflict("凭证状态已变化，请刷新后重试");
        }
        publishPosted(tenantId, requireRow(tenantId, voucherId));
        audit(tenantId, "FIN_VOUCHER_POST", voucherId, "记账凭证 " + row.voucherNo()
                + "，期间=" + period.periodNo()
                + (request == null || request.comment() == null ? "" : "，备注：" + request.comment()));
        return detail(voucherId);
    }

    /**
     * 红冲：按原凭证生成同科目、负数金额的红字凭证并直接记账，原凭证标记为已红冲。
     */
    @Transactional
    public Voucher reverse(String voucherId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        VoucherRow row = requireRow(tenantId, voucherId);
        if (!"POSTED".equals(row.status())) {
            throw ApiException.conflict("只有已记账凭证可以红冲，当前状态：" + row.status());
        }
        if (row.reversalOf() != null) {
            throw ApiException.conflict("红字凭证不允许再次红冲");
        }
        Long reversed = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND reversal_of = ?
                """, Long.class, tenantId, voucherId);
        if (reversed != null && reversed > 0) {
            throw ApiException.conflict("该凭证已红冲，不能重复红冲");
        }

        LocalDate reversalDate = LocalDate.now();
        FinCalendar.PostingPeriod posting = calendar.resolveForEvent(tenantId, reversalDate);
        List<LineRow> originalLines = loadLines(tenantId, voucherId);
        List<LineRow> redLines = new ArrayList<>();
        for (LineRow line : originalLines) {
            redLines.add(new LineRow(FinSupport.id("vln"), line.accountId(), line.accountCode(),
                    line.accountName(), "红冲：" + (line.summary() == null ? "" : line.summary()),
                    line.debitAmount().negate(), line.creditAmount().negate(),
                    line.legalEntity(), line.department(), line.costCenter(), line.project()));
        }
        ValidatedLines validated = new ValidatedLines(redLines,
                FinSupport.money(row.totalDebit().negate()),
                FinSupport.money(row.totalCredit().negate()));
        String newId = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        String comment = request == null || request.comment() == null ? "" : request.comment().trim();
        String memo = "红冲凭证 " + row.voucherNo() + (comment.isEmpty() ? "" : "：" + comment)
                + (posting.adjusted() ? "；原期间 " + posting.original().periodNo()
                + " 已关账，红冲记入 " + posting.period().periodNo() : "");
        insertVoucher(tenantId, newId, posting.period(), reversalDate, "MANUAL", newId,
                "红冲 " + row.voucherNo(), memo, row.currency(), validated, "POSTED",
                FinSupport.operatorId(), FinSupport.operatorName(), null, null, null,
                FinSupport.operatorId(), FinSupport.operatorName(), row.id(), false, null, now);
        jdbc.update("""
                UPDATE fin_voucher SET status = 'REVERSED', reversed_by = ?, reversed_by_name = ?,
                    reversed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'POSTED'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                voucherId);
        publishPosted(tenantId, requireRow(tenantId, newId));
        audit(tenantId, "FIN_VOUCHER_REVERSE", voucherId,
                "红冲凭证 " + row.voucherNo() + "，红字凭证=" + requireRow(tenantId, newId).voucherNo()
                        + (comment.isEmpty() ? "" : "，原因：" + comment));
        return detail(newId);
    }

    // ---------------------------------------------------------------- 自动凭证

    /**
     * 费用报销审批通过自动生成凭证：借费用科目、贷其他应付款—员工报销款。
     * 按 (tenant, EXPENSE, reportId) 幂等，重复事件不会重复生成。
     */
    @Transactional
    public Voucher createExpenseVoucher(String tenantId, String reportId, String reportNo,
                                        String applicant, BigDecimal amount, String currency,
                                        String category, LocalDate businessDate) {
        Optional<Voucher> existing = findBySource(tenantId, "EXPENSE", reportId);
        if (existing.isPresent()) {
            return existing.get();
        }
        BigDecimal expenseAmount = FinSupport.money(amount);
        if (expenseAmount.signum() <= 0) {
            throw ApiException.unprocessable("报销金额必须大于 0，无法生成凭证");
        }
        ExpenseAccounts mapping = expenseAccounts(tenantId, category);
        FinCalendar.PostingPeriod posting = calendar.resolveForEvent(tenantId, businessDate);
        String voucherSummary = "费用报销自动凭证 " + reportNo
                + (applicant == null || applicant.isBlank() ? "" : "（" + applicant + "）");

        List<LineRow> lines = List.of(
                new LineRow(FinSupport.id("vln"), mapping.expenseAccountId(),
                        mapping.expenseAccountCode(), mapping.expenseAccountName(),
                        voucherSummary, expenseAmount, FinSupport.ZERO, null, null, null, null),
                new LineRow(FinSupport.id("vln"), mapping.payableAccountId(),
                        mapping.payableAccountCode(), mapping.payableAccountName(),
                        voucherSummary, FinSupport.ZERO, expenseAmount, null, null, null, null));
        String memo = "来源费用报销单 " + reportNo
                + (posting.adjusted() ? "；跨期：审批日期 " + businessDate + " 所属期间 "
                + posting.original().periodNo() + " 已关账，按期间规则记入 "
                + posting.period().periodNo() : "");
        String id = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            insertVoucher(tenantId, id, posting.period(), businessDate, "EXPENSE", reportId,
                    voucherSummary, memo, currency(currency), new ValidatedLines(lines,
                            expenseAmount, expenseAmount), "DRAFT", FinSupport.SYSTEM_ACTOR,
                    "费用报销自动生成", null, null, null, null, null, null,
                    posting.adjusted(), null, now);
        } catch (DuplicateKeyException ex) {
            return findBySource(tenantId, "EXPENSE", reportId)
                    .orElseThrow(() -> ApiException.conflict("自动凭证生成冲突，请重试"));
        }
        audit(tenantId, "FIN_VOUCHER_CREATE", id, "费用报销审批通过自动生成凭证，报销单="
                + reportNo + "，金额=" + expenseAmount + "，费用科目=" + mapping.expenseAccountCode());
        return detail(id);
    }

    /**
     * 固定资产折旧计提凭证：按费用科目汇总借方、累计折旧科目贷方，直接记账。
     *
     * <p>来源固定为 {@code EAM_DEPRECIATION}、来源单号取折旧批次 ID，
     * 由唯一索引 {@code uk_fin_voucher_source} 保证同一批次只生成一张凭证，
     * 重复事件投递返回已有凭证。</p>
     */
    @Transactional
    public Voucher createDepreciationVoucher(String tenantId, String runId, String periodNo,
                                             String currency, List<DepreciationEntry> entries,
                                             LocalDate businessDate) {
        Optional<Voucher> existing = findBySource(tenantId, "EAM_DEPRECIATION", runId);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (entries == null || entries.isEmpty()) {
            throw ApiException.unprocessable("折旧计提批次没有可入账的明细");
        }
        Map<String, BigDecimal> expenseAmounts = new LinkedHashMap<>();
        String accumulatedCode = null;
        BigDecimal total = FinSupport.ZERO;
        for (DepreciationEntry entry : entries) {
            BigDecimal amount = FinSupport.money(entry.amount());
            if (amount.signum() <= 0) {
                continue;
            }
            String expenseCode = entry.expenseAccountCode() == null
                    || entry.expenseAccountCode().isBlank()
                    ? "660206" : entry.expenseAccountCode().trim();
            expenseAmounts.merge(expenseCode, amount, FinSupport::sum);
            if (accumulatedCode == null && entry.accumulatedAccountCode() != null
                    && !entry.accumulatedAccountCode().isBlank()) {
                accumulatedCode = entry.accumulatedAccountCode().trim();
            }
            total = FinSupport.sum(total, amount);
        }
        if (total.signum() <= 0) {
            throw ApiException.unprocessable("折旧计提金额必须大于 0，无法生成凭证");
        }
        String accumulated = accumulatedCode == null ? "1602" : accumulatedCode;
        String summary = "固定资产折旧计提 " + periodNo;
        List<LineRow> lines = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> entry : expenseAmounts.entrySet()) {
            FinAccountService.AccountRow account = accountService.requirePostableAccount(
                    tenantId, null, entry.getKey());
            lines.add(new LineRow(FinSupport.id("vln"), account.id(), account.code(),
                    account.name(), summary, entry.getValue(), FinSupport.ZERO, null, null, null,
                    null));
        }
        FinAccountService.AccountRow accumulatedAccount = accountService.requirePostableAccount(
                tenantId, null, accumulated);
        lines.add(new LineRow(FinSupport.id("vln"), accumulatedAccount.id(),
                accumulatedAccount.code(), accumulatedAccount.name(), summary, FinSupport.ZERO,
                total, null, null, null, null));
        FinCalendar.PostingPeriod posting = calendar.resolveForEvent(tenantId, businessDate);
        String memo = "来源固定资产折旧批次 " + runId + "，期间 " + periodNo
                + (posting.adjusted() ? "；跨期：原期间 " + posting.original().periodNo()
                + " 已关账，按期间规则记入 " + posting.period().periodNo() : "");
        String id = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            insertVoucher(tenantId, id, posting.period(), businessDate, "EAM_DEPRECIATION", runId,
                    summary, memo, currency(currency), new ValidatedLines(lines, total, total),
                    "POSTED", FinSupport.SYSTEM_ACTOR, "折旧自动计提", FinSupport.SYSTEM_ACTOR,
                    "系统自动审核", now, FinSupport.SYSTEM_ACTOR, "系统自动记账", null,
                    posting.adjusted(), null, now);
        } catch (DuplicateKeyException ex) {
            return findBySource(tenantId, "EAM_DEPRECIATION", runId)
                    .orElseThrow(() -> ApiException.conflict("折旧凭证生成冲突，请重试"));
        }
        VoucherRow row = requireRow(tenantId, id);
        publishPosted(tenantId, row);
        audit(tenantId, "FIN_VOUCHER_CREATE", id, "固定资产折旧计提生成凭证 " + row.voucherNo()
                + "，批次=" + runId + "，金额=" + total);
        return detail(id);
    }

    /**
     * DepreciationEntry 类型。
     */
    public record DepreciationEntry(String expenseAccountCode, String accumulatedAccountCode,
                                    BigDecimal amount) {
    }

    /**
     * PayrollAmounts 类型。
     */
    public record PayrollAmounts(BigDecimal grossTotal, BigDecimal socialEmployeeTotal,
                                 BigDecimal socialEmployerTotal, BigDecimal fundEmployeeTotal,
                                 BigDecimal fundEmployerTotal, BigDecimal taxTotal, BigDecimal netTotal) {
    }

    /**
     * 应收应付等子账单据的自动凭证行：按科目编码记账，辅助核算维度由调用方按科目要求填写。
     */
    public record SubledgerLine(String accountCode, String summary, BigDecimal debitAmount,
                                BigDecimal creditAmount, String legalEntity) {
    }

    /**
     * 子账单据自动凭证：应收/应付发票、收款/付款单统一走这里。
     *
     * <p>直接生成已记账凭证（系统制单、系统审核、系统记账），按
     * {@code (tenant, source, source_ref)} 幂等：同一单据重复调用返回已有凭证，
     * 不会重复记账或重复投递事件。</p>
     */
    @Transactional
    public Voucher createSubledgerVoucher(String tenantId, String source, String sourceRef,
                                          String summary, String memo, String currency,
                                          LocalDate businessDate,
                                          List<SubledgerLine> lineSpecs) {
        Optional<Voucher> existing = findBySource(tenantId, source, sourceRef);
        if (existing.isPresent()) {
            return existing.get();
        }
        if (lineSpecs == null || lineSpecs.size() < 2) {
            throw ApiException.unprocessable("自动凭证至少需要两条分录");
        }
        List<LineRow> lines = new ArrayList<>();
        BigDecimal totalDebit = FinSupport.ZERO;
        BigDecimal totalCredit = FinSupport.ZERO;
        for (SubledgerLine spec : lineSpecs) {
            BigDecimal debit = FinSupport.money(spec.debitAmount());
            BigDecimal credit = FinSupport.money(spec.creditAmount());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw ApiException.unprocessable("自动凭证金额不能为负数");
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                continue;
            }
            if (debit.signum() > 0 && credit.signum() > 0) {
                throw ApiException.unprocessable("同一分录不能同时有借方和贷方金额");
            }
            FinAccountService.AccountRow account = accountService.requirePostableAccount(
                    tenantId, null, spec.accountCode());
            for (String dimension : account.dimensions()) {
                if ("LEGAL_ENTITY".equals(dimension)
                        && (spec.legalEntity() == null || spec.legalEntity().isBlank())) {
                    throw ApiException.unprocessable("科目 " + account.code()
                            + " 要求辅助核算维度 LEGAL_ENTITY，自动凭证未提供");
                }
            }
            totalDebit = FinSupport.sum(totalDebit, debit);
            totalCredit = FinSupport.sum(totalCredit, credit);
            lines.add(new LineRow(FinSupport.id("vln"), account.id(), account.code(),
                    account.name(), spec.summary(), debit, credit, spec.legalEntity(), null,
                    null, null));
        }
        if (lines.size() < 2) {
            throw ApiException.unprocessable("自动凭证有效分录不足两条");
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            throw ApiException.unprocessable("自动凭证借贷不平衡：借方=" + totalDebit
                    + "，贷方=" + totalCredit);
        }
        if (totalDebit.signum() <= 0) {
            throw ApiException.unprocessable("自动凭证金额必须大于 0");
        }
        LocalDate voucherDate = businessDate == null ? LocalDate.now() : businessDate;
        FinCalendar.PostingPeriod posting = calendar.resolveForEvent(tenantId, voucherDate);
        String id = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        String voucherMemo = memo
                + (posting.adjusted() ? "；跨期：原期间 " + posting.original().periodNo()
                + " 已关账，按期间规则记入 " + posting.period().periodNo() : "");
        try {
            insertVoucher(tenantId, id, posting.period(), voucherDate, source, sourceRef,
                    summary, voucherMemo, currency(currency),
                    new ValidatedLines(lines, totalDebit, totalCredit), "POSTED",
                    FinSupport.SYSTEM_ACTOR, "应收应付自动生成", FinSupport.SYSTEM_ACTOR,
                    "系统自动审核", now, FinSupport.SYSTEM_ACTOR, "系统自动记账", null,
                    posting.adjusted(), null, now);
        } catch (DuplicateKeyException ex) {
            return findBySource(tenantId, source, sourceRef)
                    .orElseThrow(() -> ApiException.conflict("自动凭证生成冲突，请重试"));
        }
        VoucherRow row = requireRow(tenantId, id);
        publishPosted(tenantId, row);
        audit(tenantId, "FIN_VOUCHER_CREATE", id, "子账单据自动生成凭证 " + row.voucherNo()
                + "，来源=" + source + "，来源单号=" + sourceRef + "，金额=" + totalDebit);
        return detail(id);
    }

    /**
     * 项目维度自动凭证：在子账凭证基础上回填项目/成本中心辅助核算，
     * 供项目损益与总账项目维度余额对账（C7）。
     */
    @Transactional
    public Voucher createProjectVoucher(String tenantId, String source, String sourceRef,
                                        String summary, String memo, String currency,
                                        LocalDate businessDate, String projectId,
                                        String costCenterId,
                                        List<SubledgerLine> lineSpecs) {
        Voucher voucher = createSubledgerVoucher(tenantId, source, sourceRef, summary, memo,
                currency, businessDate, lineSpecs);
        if (projectId != null || costCenterId != null) {
            jdbc.update("""
                    UPDATE fin_voucher_line SET aux_project = COALESCE(?, aux_project),
                        aux_cost_center = COALESCE(?, aux_cost_center)
                    WHERE tenant_id = ? AND voucher_id = ?
                    """, projectId, costCenterId, tenantId, voucher.id());
        }
        return voucher;
    }

    /**
     * 工资表审批通过自动生成工资凭证：借职工薪酬费用，贷社保、公积金、个税与银行存款。
     *
     * <p>来源固定为 {@code PAYROLL}、来源单号取算薪批次 ID；借贷按各分项精确配平，
     * 由唯一索引 {@code uk_fin_voucher_source} 保证同一批次只生成一张凭证。</p>
     */
    @Transactional
    public Voucher createPayrollVoucher(String tenantId, String batchId, String batchNo,
                                        String periodNo, PayrollAmounts amounts,
                                        LocalDate businessDate) {
        Optional<Voucher> existing = findBySource(tenantId, "PAYROLL", batchId);
        if (existing.isPresent()) {
            return existing.get();
        }
        BigDecimal gross = FinSupport.money(amounts.grossTotal());
        BigDecimal socialEmployee = FinSupport.money(amounts.socialEmployeeTotal());
        BigDecimal socialEmployer = FinSupport.money(amounts.socialEmployerTotal());
        BigDecimal fundEmployee = FinSupport.money(amounts.fundEmployeeTotal());
        BigDecimal fundEmployer = FinSupport.money(amounts.fundEmployerTotal());
        BigDecimal tax = FinSupport.money(amounts.taxTotal());
        BigDecimal net = FinSupport.money(amounts.netTotal());
        if (gross.signum() <= 0) {
            throw ApiException.unprocessable("工资表应发合计必须大于 0，无法生成凭证");
        }
        BigDecimal debit = FinSupport.sum(gross, FinSupport.sum(socialEmployer, fundEmployer));
        BigDecimal socialCredit = FinSupport.sum(socialEmployee, socialEmployer);
        BigDecimal fundCredit = FinSupport.sum(fundEmployee, fundEmployer);
        BigDecimal bankCredit = FinSupport.money(debit.subtract(socialCredit)
                .subtract(fundCredit).subtract(tax));
        if (bankCredit.signum() < 0) {
            throw ApiException.unprocessable("工资表借贷不平衡，无法生成凭证");
        }
        String summary = "工资发放自动凭证 " + batchNo + "（" + periodNo + "）";
        List<LineRow> lines = new ArrayList<>();
        FinAccountService.AccountRow expenseAccount = accountService.requirePostableAccount(
                tenantId, null, "660207");
        lines.add(new LineRow(FinSupport.id("vln"), expenseAccount.id(), expenseAccount.code(),
                expenseAccount.name(), summary, debit, FinSupport.ZERO, null, null, null, null));
        lines.addAll(creditLines(tenantId, summary, "2212", socialCredit));
        lines.addAll(creditLines(tenantId, summary, "2213", fundCredit));
        lines.addAll(creditLines(tenantId, summary, "2222", tax));
        lines.addAll(creditLines(tenantId, summary, "1002", bankCredit));
        FinCalendar.PostingPeriod posting = calendar.resolveForEvent(tenantId, businessDate);
        String memo = "来源薪酬算薪批次 " + batchNo + "，期间 " + periodNo
                + "，员工实发合计 " + net.toPlainString()
                + (posting.adjusted() ? "；跨期：原期间 " + posting.original().periodNo()
                + " 已关账，按期间规则记入 " + posting.period().periodNo() : "");
        String id = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            insertVoucher(tenantId, id, posting.period(), businessDate, "PAYROLL", batchId,
                    summary, memo, FinSupport.DEFAULT_CURRENCY,
                    new ValidatedLines(lines, debit, debit), "POSTED", FinSupport.SYSTEM_ACTOR,
                    "薪酬自动生成", FinSupport.SYSTEM_ACTOR, "系统自动审核", now,
                    FinSupport.SYSTEM_ACTOR, "系统自动记账", null, posting.adjusted(), null, now);
        } catch (DuplicateKeyException ex) {
            return findBySource(tenantId, "PAYROLL", batchId)
                    .orElseThrow(() -> ApiException.conflict("工资凭证生成冲突，请重试"));
        }
        VoucherRow row = requireRow(tenantId, id);
        publishPosted(tenantId, row);
        audit(tenantId, "FIN_VOUCHER_CREATE", id, "工资审批通过生成凭证 " + row.voucherNo()
                + "，批次=" + batchNo + "，应发=" + gross + "，实发=" + net);
        return detail(id);
    }

    private List<LineRow> creditLines(String tenantId, String summary, String accountCode,
                                      BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            return List.of();
        }
        FinAccountService.AccountRow account = accountService.requirePostableAccount(
                tenantId, null, accountCode);
        return List.of(new LineRow(FinSupport.id("vln"), account.id(), account.code(),
                account.name(), summary, FinSupport.ZERO, amount, null, null, null, null));
    }

    /**
     * 期末结转损益：系统生成的已记账凭证，按科目净额结转至本年利润。
     */
    @Transactional
    public Voucher createClosingVoucher(String tenantId, FinCalendar.PeriodRow period,
                                        String summary, List<LineRow> lines) {
        BigDecimal totalDebit = lines.stream().map(LineRow::debitAmount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        BigDecimal totalCredit = lines.stream().map(LineRow::creditAmount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        String id = FinSupport.id("vch");
        Timestamp now = Timestamp.from(Instant.now());
        // 同一期间可反关账后再次关账，来源标识需按次唯一（uk_fin_voucher_source）
        String sourceRef = period.id() + ":CLOSE:" + now.toInstant().toEpochMilli();
        insertVoucher(tenantId, id, period, period.endDate(), "PERIOD_CLOSE", sourceRef,
                summary, "期末结转损益，期间=" + period.periodNo(), FinSupport.DEFAULT_CURRENCY,
                new ValidatedLines(lines, totalDebit, totalCredit), "POSTED",
                FinSupport.SYSTEM_ACTOR, "期末结转", FinSupport.SYSTEM_ACTOR, "系统自动审核",
                now, FinSupport.SYSTEM_ACTOR, "系统自动记账", null, false,
                null, now);
        VoucherRow row = requireRow(tenantId, id);
        publishPosted(tenantId, row);
        audit(tenantId, "FIN_VOUCHER_CREATE", id, "期末结转损益生成凭证 " + row.voucherNo()
                + "，期间=" + period.periodNo());
        return detail(id);
    }

    record ExpenseAccounts(String expenseAccountId, String expenseAccountCode,
                           String expenseAccountName, String payableAccountId,
                           String payableAccountCode, String payableAccountName) {
    }

    ExpenseAccounts expenseAccounts(String tenantId, String category) {
        String resolved = category == null || category.isBlank()
                ? "OTHER" : category.trim().toUpperCase();
        List<ExpenseAccounts> rows = jdbc.query("""
                        SELECT ea.id expense_account_id, ea.code expense_account_code,
                               ea.name expense_account_name, pa.id payable_account_id,
                               pa.code payable_account_code, pa.name payable_account_name
                        FROM fin_expense_category_account m
                        JOIN fin_account ea ON ea.tenant_id = m.tenant_id
                            AND ea.id = m.expense_account_id
                        JOIN fin_account pa ON pa.tenant_id = m.tenant_id
                            AND pa.id = m.payable_account_id
                        WHERE m.tenant_id = ? AND m.category = ?
                        """,
                (rs, index) -> new ExpenseAccounts(rs.getString("expense_account_id"),
                        rs.getString("expense_account_code"),
                        rs.getString("expense_account_name"),
                        rs.getString("payable_account_id"),
                        rs.getString("payable_account_code"),
                        rs.getString("payable_account_name")),
                tenantId, resolved);
        if (rows.isEmpty()) {
            throw ApiException.unprocessable("费用类别未配置会计科目映射：" + resolved);
        }
        ExpenseAccounts mapping = rows.get(0);
        // 复用统一的末级/启用校验，避免映射指向非末级科目。
        accountService.requirePostableAccount(tenantId, mapping.expenseAccountId(), null);
        accountService.requirePostableAccount(tenantId, mapping.payableAccountId(), null);
        return mapping;
    }

    // ---------------------------------------------------------------- 内部

    VoucherRow requireRow(String tenantId, String voucherId) {
        return jdbc.query("SELECT " + VOUCHER_COLUMNS
                                + " FROM fin_voucher WHERE tenant_id = ? AND id = ?",
                        VOUCHER_MAPPER, tenantId, voucherId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("凭证不存在：" + voucherId));
    }

    private FinCalendar.PeriodRow requireOpen(String tenantId, VoucherRow row) {
        FinCalendar.PeriodRow period = calendar.findByPeriodNo(tenantId, row.periodNo())
                .orElseThrow(() -> ApiException.notFound("会计期间不存在：" + row.periodNo()));
        if ("CLOSED".equals(period.status())) {
            throw ApiException.unprocessable("会计期间 " + period.periodNo() + " 已关账，禁止提交或记账");
        }
        return period;
    }

    private ValidatedLines validateLines(String tenantId, List<VoucherLineRequest> requests) {
        if (requests == null || requests.size() < 2) {
            throw ApiException.badRequest("凭证至少需要两条分录");
        }
        List<LineRow> lines = new ArrayList<>();
        BigDecimal totalDebit = FinSupport.ZERO;
        BigDecimal totalCredit = FinSupport.ZERO;
        for (VoucherLineRequest request : requests) {
            FinAccountService.AccountRow account = accountService.requirePostableAccount(
                    tenantId, request.accountId(), request.accountCode());
            BigDecimal debit = FinSupport.money(request.debitAmount());
            BigDecimal credit = FinSupport.money(request.creditAmount());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw ApiException.badRequest("凭证金额不能为负数，红冲请使用红冲接口");
            }
            if (debit.signum() > 0 && credit.signum() > 0) {
                throw ApiException.badRequest("同一分录不能同时有借方和贷方金额");
            }
            if (debit.signum() == 0 && credit.signum() == 0) {
                throw ApiException.badRequest("分录金额不能为零：" + account.code());
            }
            requireAuxiliary(account, request);
            totalDebit = FinSupport.sum(totalDebit, debit);
            totalCredit = FinSupport.sum(totalCredit, credit);
            lines.add(new LineRow(FinSupport.id("vln"), account.id(), account.code(),
                    account.name(), request.summary(), debit, credit,
                    request.legalEntity(), request.department(), request.costCenter(),
                    request.project()));
        }
        if (totalDebit.compareTo(totalCredit) != 0) {
            throw ApiException.badRequest("借贷不平衡：借方合计=" + totalDebit
                    + "，贷方合计=" + totalCredit);
        }
        if (totalDebit.signum() <= 0) {
            throw ApiException.badRequest("凭证金额必须大于 0");
        }
        return new ValidatedLines(lines, totalDebit, totalCredit);
    }

    private static void requireAuxiliary(FinAccountService.AccountRow account,
                                         VoucherLineRequest line) {
        for (String dimension : account.dimensions()) {
            String value = switch (dimension) {
                case "LEGAL_ENTITY" -> line.legalEntity();
                case "DEPARTMENT" -> line.department();
                case "COST_CENTER" -> line.costCenter();
                case "PROJECT" -> line.project();
                default -> null;
            };
            if (value == null || value.isBlank()) {
                throw ApiException.unprocessable("科目 " + account.code() + " 要求辅助核算维度 "
                        + dimension + "，分录未填写");
            }
        }
    }

    private void insertVoucher(String tenantId, String id, FinCalendar.PeriodRow period,
                               LocalDate voucherDate, String source, String sourceRef,
                               String summary, String memo, String currency,
                               ValidatedLines validated, String status, String createdBy,
                               String createdByName, String reviewedBy, String reviewedByName,
                               Timestamp reviewedAt, String postedBy, String postedByName,
                               String reversalOf, boolean crossPeriod,
                               AttachmentRequest attachment, Timestamp now) {
        String voucherNo = nextVoucherNo(tenantId, period.periodNo());
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_voucher (id, tenant_id, voucher_no, voucher_date, period_id,
                            period_no, status, source, source_ref, summary, memo, currency,
                            total_debit, total_credit, attachment_file_name,
                            attachment_content_type, attachment_size_bytes,
                            attachment_storage_key, created_by, created_by_name, reviewed_by,
                            reviewed_by_name, reviewed_at, posted_by, posted_by_name, posted_at,
                            reversal_of, cross_period, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        id, tenantId, voucherNo, voucherDate, period.id(), period.periodNo(),
                        status, source, sourceRef, FinSupport.clip(summary, 200),
                        FinSupport.clip(memo, 500), currency, validated.totalDebit(),
                        validated.totalCredit(), attachment == null ? null : attachment.fileName(),
                        attachment == null ? null : attachment.contentType(),
                        attachment == null ? null : attachment.sizeBytes(),
                        attachment == null ? null : attachment.storageKey(), createdBy,
                        createdByName, reviewedBy, reviewedByName, reviewedAt, postedBy,
                        postedByName, postedBy == null ? null : now, reversalOf, crossPeriod,
                        now, now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5) {
                    throw ApiException.conflict("凭证号生成冲突，请重试");
                }
                voucherNo = nextVoucherNo(tenantId, period.periodNo());
            }
        }
        insertLines(tenantId, id, validated.lines(), now);
    }

    private void insertLines(String tenantId, String voucherId, List<LineRow> lines,
                             Timestamp now) {
        int lineNo = 1;
        for (LineRow line : lines) {
            jdbc.update("""
                    INSERT INTO fin_voucher_line (id, tenant_id, voucher_id, line_no, account_id,
                        account_code, account_name, summary, debit_amount, credit_amount,
                        aux_legal_entity, aux_department, aux_cost_center, aux_project, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    line.id(), tenantId, voucherId, lineNo++, line.accountId(), line.accountCode(),
                    line.accountName(), FinSupport.clip(line.summary(), 200), line.debitAmount(),
                    line.creditAmount(), line.legalEntity(), line.department(), line.costCenter(),
                    line.project(), now);
        }
    }

    private String nextVoucherNo(String tenantId, String periodNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND period_no = ?
                """, Integer.class, tenantId, periodNo);
        int sequence = (count == null ? 0 : count) + 1;
        return "记-" + periodNo.replace("-", "") + "-" + String.format("%04d", sequence);
    }

    private void publishPosted(String tenantId, VoucherRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("voucherId", row.id());
        payload.put("voucherNo", row.voucherNo());
        payload.put("tenantId", tenantId);
        payload.put("periodId", row.periodId());
        payload.put("periodNo", row.periodNo());
        payload.put("voucherDate", row.voucherDate().toString());
        payload.put("currency", row.currency());
        payload.put("source", row.source());
        payload.put("sourceRef", row.sourceRef());
        payload.put("totalDebit", row.totalDebit());
        payload.put("totalCredit", row.totalCredit());
        payload.put("postedBy", row.postedBy());
        payload.put("postedAt", FinSupport.iso(row.postedAt()));
        eventPublisher.publish(FinTopics.VOUCHER_POSTED, FinTopics.VOUCHER_POSTED, payload);
    }

    private Map<String, Integer> statusCounts(String tenantId, String periodNo) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "REVIEWED", "POSTED", "REVERSED")) {
            counts.put(status, 0);
        }
        if (periodNo == null || periodNo.isBlank()) {
            jdbc.query("SELECT status, COUNT(*) total FROM fin_voucher WHERE tenant_id = ?"
                            + " GROUP BY status",
                    rs -> {
                        counts.put(rs.getString("status"), rs.getInt("total"));
                    }, tenantId);
        } else {
            jdbc.query("SELECT status, COUNT(*) total FROM fin_voucher"
                            + " WHERE tenant_id = ? AND period_no = ? GROUP BY status",
                    rs -> {
                        counts.put(rs.getString("status"), rs.getInt("total"));
                    }, tenantId, periodNo);
        }
        return counts;
    }

    private List<LineRow> loadLines(String tenantId, String voucherId) {
        return jdbc.query("""
                        SELECT id, account_id, account_code, account_name, summary, debit_amount,
                               credit_amount, aux_legal_entity, aux_department, aux_cost_center,
                               aux_project
                        FROM fin_voucher_line WHERE tenant_id = ? AND voucher_id = ?
                        ORDER BY line_no
                        """, LINE_MAPPER, tenantId, voucherId);
    }

    private Voucher toVoucher(VoucherRow row) {
        List<LineRow> rows = loadLines(row.tenantId(), row.id());
        List<VoucherLine> lines = new ArrayList<>();
        int lineNo = 1;
        for (LineRow line : rows) {
            lines.add(new VoucherLine(line.id(), lineNo++, line.accountId(), line.accountCode(),
                    line.accountName(), line.summary(), line.debitAmount(), line.creditAmount(),
                    line.legalEntity(), line.department(), line.costCenter(), line.project()));
        }
        Attachment attachment = row.attachmentFileName() == null ? null
                : new Attachment(row.attachmentFileName(), row.attachmentContentType(),
                row.attachmentSizeBytes(), row.attachmentStorageKey());
        return new Voucher(row.id(), row.voucherNo(), row.voucherDate().toString(), row.periodId(),
                row.periodNo(), row.status(), row.source(), row.sourceRef(), row.summary(),
                row.memo(), row.currency(), row.totalDebit(), row.totalCredit(), lines,
                attachment, row.createdBy(), row.createdByName(), row.reviewedBy(),
                row.reviewedByName(), FinSupport.iso(row.reviewedAt()), row.postedBy(),
                row.postedByName(), FinSupport.iso(row.postedAt()), row.reversedBy(),
                row.reversedByName(), FinSupport.iso(row.reversedAt()), row.reversalOf(),
                row.crossPeriod(), FinSupport.iso(row.createdAt()),
                FinSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "fin_voucher",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static String requireSummary(String summary) {
        if (summary == null || summary.isBlank()) {
            throw ApiException.badRequest("凭证摘要不能为空");
        }
        return summary.trim();
    }

    private static String currency(String value) {
        return value == null || value.isBlank() ? FinSupport.DEFAULT_CURRENCY
                : value.trim().toUpperCase();
    }

    private static String attachmentValue(AttachmentRequest attachment, String fallback) {
        return attachment == null ? fallback : attachment.fileName();
    }

    private static String attachmentContentType(AttachmentRequest attachment, String fallback) {
        return attachment == null ? fallback : attachment.contentType();
    }

    private static Long attachmentSize(AttachmentRequest attachment, Long fallback) {
        return attachment == null ? fallback : attachment.sizeBytes();
    }

    private static String attachmentStorageKey(AttachmentRequest attachment, String fallback) {
        return attachment == null ? fallback : attachment.storageKey();
    }

    private static VoucherRow mapVoucher(ResultSet rs, int index) throws SQLException {
        Date date = rs.getDate("voucher_date");
        return new VoucherRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("voucher_no"), date == null ? null : date.toLocalDate(),
                rs.getString("period_id"), rs.getString("period_no"),
                rs.getString("status"), rs.getString("source"), rs.getString("source_ref"),
                rs.getString("summary"), rs.getString("memo"), rs.getString("currency"),
                rs.getBigDecimal("total_debit"), rs.getBigDecimal("total_credit"),
                rs.getString("attachment_file_name"), rs.getString("attachment_content_type"),
                rs.getObject("attachment_size_bytes") == null ? null
                        : rs.getLong("attachment_size_bytes"),
                rs.getString("attachment_storage_key"), rs.getString("created_by"),
                rs.getString("created_by_name"), rs.getString("reviewed_by"),
                rs.getString("reviewed_by_name"), rs.getTimestamp("reviewed_at"),
                rs.getString("posted_by"), rs.getString("posted_by_name"),
                rs.getTimestamp("posted_at"), rs.getString("reversed_by"),
                rs.getString("reversed_by_name"), rs.getTimestamp("reversed_at"),
                rs.getString("reversal_of"), rs.getBoolean("cross_period"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static LineRow mapLine(ResultSet rs, int index) throws SQLException {
        return new LineRow(rs.getString("id"), rs.getString("account_id"),
                rs.getString("account_code"), rs.getString("account_name"),
                rs.getString("summary"), rs.getBigDecimal("debit_amount"),
                rs.getBigDecimal("credit_amount"), rs.getString("aux_legal_entity"),
                rs.getString("aux_department"), rs.getString("aux_cost_center"),
                rs.getString("aux_project"));
    }
}

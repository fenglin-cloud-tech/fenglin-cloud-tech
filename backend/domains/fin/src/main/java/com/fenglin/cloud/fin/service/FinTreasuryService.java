package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.BankTransferCommand;
import com.fenglin.cloud.fin.dto.BankTransferResult;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.AccountPosition;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccount;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountUpdate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.Bill;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillStatusChange;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashPool;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashPoolCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashPoolMember;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashSweep;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashSweepResult;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlan;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanItem;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanItemRequest;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanUpdate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentExecuteRequest;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstruction;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstructionCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstructionPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.TreasuryPosition;
import com.fenglin.cloud.fin.event.FinTopics;

/**
 * 资金与银企：银行账户、周/月资金计划、收付款指令、银企直联适配器执行、资金归集、
 * 头寸与余额、票据管理。
 *
 * <p>收付款指令经 {@link BankDirectAdapter}（默认 mock 报文）执行，成功后更新账户余额并发布
 * {@code fl.fin.treasury.payment.executed.v1}；同一指令重复执行返回已有结果，不重复扣款或
 * 重复投递事件。</p>
 */
@Service
public class FinTreasuryService {

    private static final Set<String> ACCOUNT_TYPES = Set.of("BASIC", "GENERAL", "SPECIAL");
    private static final Set<String> PLAN_TYPES = Set.of("WEEKLY", "MONTHLY");
    private static final Set<String> PLAN_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "APPROVED", "CLOSED");
    private static final Set<String> DIRECTIONS = Set.of("INFLOW", "OUTFLOW");
    private static final Set<String> INSTRUCTION_DIRECTIONS = Set.of("PAYMENT", "RECEIPT");
    private static final Set<String> INSTRUCTION_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "EXECUTED", "FAILED", "CANCELLED");
    private static final Set<String> METHODS = Set.of("BANK_DIRECT", "TRANSFER", "CHECK");
    private static final Set<String> BILL_TYPES =
            Set.of("BANK_ACCEPTANCE", "COMMERCIAL_ACCEPTANCE", "CHECK");
    private static final Set<String> BILL_DIRECTIONS = Set.of("RECEIVED", "ISSUED");
    private static final Set<String> BILL_STATUSES =
            Set.of("IN_HOUSE", "DISCOUNTED", "ENDORSED", "MATURED", "VOID");
    private static final Pattern WEEK_PERIOD = Pattern.compile("\\d{4}-W\\d{2}");
    private static final Pattern MONTH_PERIOD = Pattern.compile("\\d{4}-\\d{2}");

    private static final String ACCOUNT_COLUMNS = """
            id, tenant_id, account_no, account_name, bank_name, bank_code, account_type, currency,
            entity_code, opening_balance, current_balance, status, created_at, updated_at
            """;
    private static final String PLAN_COLUMNS = """
            id, tenant_id, plan_no, name, period_type, period_no, entity_code, currency, status,
            inflow_total, outflow_total, net_amount, description, created_by, created_by_name,
            submitted_at, approved_by, approved_by_name, approved_at, created_at, updated_at
            """;
    private static final String INSTRUCTION_COLUMNS = """
            id, tenant_id, instruction_no, plan_id, direction, account_id, account_no,
            counterpart_name, amount, currency, method, status, bank_ref, bank_message,
            fail_reason, executed_at, executed_by, executed_by_name, created_by, created_by_name,
            created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final BankDirectAdapter bankAdapter;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinTreasuryService(JdbcTemplate jdbc, BankDirectAdapter bankAdapter,
                              DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.bankAdapter = bankAdapter;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record AccountRow(String id, String tenantId, String accountNo, String accountName,
                      String bankName, String bankCode, String accountType, String currency,
                      String entityCode, BigDecimal openingBalance, BigDecimal currentBalance,
                      String status, Timestamp createdAt, Timestamp updatedAt) {
    }

    // ---------------------------------------------------------------- 银行账户

    /**
     * 处理相关数据，入参依次为类型、状态、检索关键字。
     *
     * @param type 类型
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public BankAccountPage accounts(String type, String status, String keyword) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (type != null && !type.isBlank()) {
            where.append(" AND account_type = ?");
            args.add(normalizeAccountType(type));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(account_no) LIKE ? OR LOWER(account_name) LIKE ?"
                    + " OR LOWER(bank_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        List<BankAccount> items = jdbc.query("SELECT " + ACCOUNT_COLUMNS
                        + " FROM fin_bank_account" + where + " ORDER BY account_type, account_no",
                FinTreasuryService::mapAccount, args.toArray()).stream().map(this::toAccount)
                .toList();
        BigDecimal total = items.stream().map(BankAccount::currentBalance)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        Map<String, Integer> typeCounts = new LinkedHashMap<>();
        for (String value : List.of("BASIC", "GENERAL", "SPECIAL")) {
            typeCounts.put(value, 0);
        }
        jdbc.query("SELECT account_type, COUNT(*) total FROM fin_bank_account WHERE tenant_id = ?"
                + " GROUP BY account_type", rs -> {
            typeCounts.put(rs.getString("account_type"), rs.getInt("total"));
        }, tenantId);
        return new BankAccountPage(items, items.size(), total, typeCounts);
    }

    /**
     * 处理账号，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 账号
     */
    public BankAccount account(String accountId) {
        String tenantId = FinSupport.requireTenant();
        return toAccount(requireAccount(tenantId, accountId));
    }

    /**
     * 创建账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @Transactional
    public BankAccount createAccount(BankAccountCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String accountNo = requireText(request.accountNo(), "银行账号");
        String accountName = requireText(request.accountName(), "账户名称");
        String bankName = requireText(request.bankName(), "开户银行");
        String accountType = normalizeAccountType(request.accountType());
        String currency = currency(request.currency());
        BigDecimal opening = FinSupport.money(request.openingBalance());
        String id = FinSupport.id("ba");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_bank_account (id, tenant_id, account_no, account_name,
                        bank_name, bank_code, account_type, currency, entity_code,
                        opening_balance, current_balance, status, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, tenantId, accountNo, accountName, bankName,
                    FinSupport.clip(text(request.bankCode()), 32), accountType, currency,
                    FinSupport.clip(text(request.entityCode()), 64), opening, opening, now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("银行账号已存在：" + accountNo);
        }
        audit(tenantId, "FIN_TREASURY_ACCOUNT_CREATE", id,
                "新增银行账户 " + accountName + "（" + accountNo + "）");
        return account(id);
    }

    /**
     * 更新账号，入参依次为账号、请求体。
     *
     * @param accountId 账号
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @Transactional
    public BankAccount updateAccount(String accountId, BankAccountUpdate request) {
        String tenantId = FinSupport.requireTenant();
        AccountRow row = requireAccount(tenantId, accountId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        BigDecimal balance = request.currentBalance() == null ? row.currentBalance()
                : FinSupport.money(request.currentBalance());
        jdbc.update("""
                UPDATE fin_bank_account SET account_name = ?, bank_name = ?, bank_code = ?,
                    account_type = ?, entity_code = ?, current_balance = ?, status = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """,
                request.accountName() == null || request.accountName().isBlank() ? row.accountName()
                        : request.accountName().trim(),
                request.bankName() == null || request.bankName().isBlank() ? row.bankName()
                        : request.bankName().trim(),
                request.bankCode() == null ? row.bankCode()
                        : FinSupport.clip(text(request.bankCode()), 32),
                request.accountType() == null || request.accountType().isBlank() ? row.accountType()
                        : normalizeAccountType(request.accountType()),
                request.entityCode() == null ? row.entityCode()
                        : FinSupport.clip(text(request.entityCode()), 64),
                balance,
                request.status() == null || request.status().isBlank() ? row.status()
                        : request.status().trim().toUpperCase(),
                Timestamp.from(Instant.now()), tenantId, accountId);
        audit(tenantId, "FIN_TREASURY_ACCOUNT_UPDATE", accountId, "修改银行账户 " + row.accountNo());
        return account(accountId);
    }

    // ---------------------------------------------------------------- 资金计划

    public FundPlanPage plans(String periodType, String periodNo, String status, String page,
                              String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (periodType != null && !periodType.isBlank()) {
            where.append(" AND period_type = ?");
            args.add(normalizePlanType(periodType));
        }
        if (periodNo != null && !periodNo.isBlank()) {
            where.append(" AND period_no = ?");
            args.add(periodNo.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizePlanStatus(status));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_fund_plan" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<FundPlan> items = jdbc.query("SELECT " + PLAN_COLUMNS + " FROM fin_fund_plan" + where
                        + " ORDER BY period_no DESC, plan_no DESC LIMIT ? OFFSET ?",
                FinTreasuryService::mapPlan, pageArgs.toArray()).stream()
                .map(row -> toPlan(row, false)).toList();
        return new FundPlanPage(items, total == null ? 0 : total, currentPage, pageSize,
                planStatusCounts(tenantId));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    public FundPlan plan(String planId) {
        String tenantId = FinSupport.requireTenant();
        return toPlan(requirePlanRow(tenantId, planId), true);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FundPlan createPlan(FundPlanCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String name = requireText(request.name(), "计划名称");
        String periodType = normalizePlanType(request.periodType());
        String periodNo = normalizePlanPeriod(periodType, request.periodNo());
        List<FundPlanItem> items = validatePlanItems(request.items());
        if (items.isEmpty()) {
            throw ApiException.badRequest("资金计划明细不能为空");
        }
        BigDecimal inflow = items.stream().filter(item -> "INFLOW".equals(item.direction()))
                .map(FundPlanItem::amount).reduce(FinSupport.ZERO, FinSupport::sum);
        BigDecimal outflow = items.stream().filter(item -> "OUTFLOW".equals(item.direction()))
                .map(FundPlanItem::amount).reduce(FinSupport.ZERO, FinSupport::sum);
        String planId = FinSupport.id("fp");
        String planNo = nextPlanNo(tenantId, periodNo);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_fund_plan (id, tenant_id, plan_no, name, period_type, period_no,
                    entity_code, currency, status, inflow_total, outflow_total, net_amount,
                    description, created_by, created_by_name, submitted_at, approved_by,
                    approved_by_name, approved_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, NULL, NULL, NULL,
                        NULL, ?, ?)
                """, planId, tenantId, planNo, name, periodType, periodNo,
                FinSupport.clip(text(request.entityCode()), 64), currency(request.currency()),
                inflow, outflow, FinSupport.money(inflow.subtract(outflow)),
                FinSupport.clip(text(request.description()), 500), FinSupport.operatorId(),
                FinSupport.operatorName(), now, now);
        insertPlanItems(tenantId, planId, items, now);
        audit(tenantId, "FIN_TREASURY_PLAN_CREATE", planId, "新建资金计划 " + planNo
                + "，流入 " + inflow + "，流出 " + outflow);
        return plan(planId);
    }

    /**
     * 更新相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FundPlan updatePlan(String planId, FundPlanUpdate request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requirePlanRow(tenantId, planId);
        if (!"DRAFT".equals(row.get("status"))) {
            throw ApiException.conflict("只有草稿资金计划可以修改，当前状态：" + row.get("status"));
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal inflow = FinSupport.money((BigDecimal) row.get("inflow_total"));
        BigDecimal outflow = FinSupport.money((BigDecimal) row.get("outflow_total"));
        if (request.items() != null) {
            List<FundPlanItem> items = validatePlanItems(request.items());
            if (items.isEmpty()) {
                throw ApiException.badRequest("资金计划明细不能为空");
            }
            inflow = items.stream().filter(item -> "INFLOW".equals(item.direction()))
                    .map(FundPlanItem::amount).reduce(FinSupport.ZERO, FinSupport::sum);
            outflow = items.stream().filter(item -> "OUTFLOW".equals(item.direction()))
                    .map(FundPlanItem::amount).reduce(FinSupport.ZERO, FinSupport::sum);
            jdbc.update("DELETE FROM fin_fund_plan_item WHERE tenant_id = ? AND plan_id = ?",
                    tenantId, planId);
            insertPlanItems(tenantId, planId, items, now);
        }
        jdbc.update("""
                UPDATE fin_fund_plan SET name = ?, description = ?, inflow_total = ?,
                    outflow_total = ?, net_amount = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, request.name() == null || request.name().isBlank()
                                ? row.get("name") : request.name().trim(),
                request.description() == null ? row.get("description")
                        : FinSupport.clip(text(request.description()), 500),
                inflow, outflow, FinSupport.money(inflow.subtract(outflow)), now, tenantId,
                planId);
        audit(tenantId, "FIN_TREASURY_PLAN_UPDATE", planId, "修改资金计划 " + row.get("plan_no"));
        return plan(planId);
    }

    /**
     * 提交相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FundPlan submitPlan(String planId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requirePlanRow(tenantId, planId);
        if (!"DRAFT".equals(row.get("status"))) {
            throw ApiException.conflict("只有草稿资金计划可以提交，当前状态：" + row.get("status"));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_fund_plan SET status = 'SUBMITTED', submitted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, now, tenantId, planId);
        if (updated == 0) {
            throw ApiException.conflict("资金计划状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_TREASURY_PLAN_SUBMIT", planId, "提交资金计划 " + row.get("plan_no"));
        return plan(planId);
    }

    /**
     * 审批通过相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FundPlan approvePlan(String planId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requirePlanRow(tenantId, planId);
        if (!"SUBMITTED".equals(row.get("status"))) {
            throw ApiException.conflict("只有已提交资金计划可以批准，当前状态：" + row.get("status"));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_fund_plan SET status = 'APPROVED', approved_by = ?,
                    approved_by_name = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                planId);
        if (updated == 0) {
            throw ApiException.conflict("资金计划状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_TREASURY_PLAN_APPROVE", planId, "批准资金计划 "
                + row.get("plan_no") + (request == null || request.comment() == null ? ""
                : "，意见：" + request.comment()));
        return plan(planId);
    }

    /**
     * 关闭相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public FundPlan closePlan(String planId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requirePlanRow(tenantId, planId);
        if (!"APPROVED".equals(row.get("status"))) {
            throw ApiException.conflict("只有已批准资金计划可以关闭，当前状态：" + row.get("status"));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_fund_plan SET status = 'CLOSED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, now, tenantId, planId);
        if (updated == 0) {
            throw ApiException.conflict("资金计划状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_TREASURY_PLAN_CLOSE", planId, "关闭资金计划 " + row.get("plan_no"));
        return plan(planId);
    }

    // ---------------------------------------------------------------- 收付款指令

    public PaymentInstructionPage payments(String direction, String status, String planId,
                                           String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            where.append(" AND direction = ?");
            args.add(normalizeInstructionDirection(direction));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizeInstructionStatus(status));
        }
        if (planId != null && !planId.isBlank()) {
            where.append(" AND plan_id = ?");
            args.add(planId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_payment_instruction" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PaymentInstruction> items = jdbc.query("SELECT " + INSTRUCTION_COLUMNS
                        + " FROM fin_payment_instruction" + where
                        + " ORDER BY created_at DESC, instruction_no DESC LIMIT ? OFFSET ?",
                FinTreasuryService::mapInstruction, pageArgs.toArray()).stream()
                .map(this::toInstruction).toList();
        BigDecimal executedTotal = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_payment_instruction
                WHERE tenant_id = ? AND status = 'EXECUTED'
                """, BigDecimal.class, tenantId);
        return new PaymentInstructionPage(items, total == null ? 0 : total, currentPage, pageSize,
                instructionStatusCounts(tenantId), FinSupport.money(executedTotal));
    }

    /**
     * 处理支付，入参依次为instructionId 入参。
     *
     * @param instructionId instructionId 入参
     *
     * @return 支付
     */
    public PaymentInstruction payment(String instructionId) {
        String tenantId = FinSupport.requireTenant();
        return toInstruction(mapInstructionRow(requireInstructionRow(tenantId, instructionId)));
    }

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public PaymentInstruction createPayment(PaymentInstructionCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String direction = normalizeInstructionDirection(request.direction());
        AccountRow account = requireAccount(tenantId,
                requireText(request.accountId(), "银行账户"));
        if (!"ACTIVE".equals(account.status())) {
            throw ApiException.conflict("银行账户已停用，不能发起收付款：" + account.accountNo());
        }
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("收付款金额必须大于 0");
        }
        String planId = text(request.planId());
        if (planId != null) {
            Map<String, Object> plan = requirePlanRow(tenantId, planId);
            if (!"APPROVED".equals(plan.get("status")) && !"CLOSED".equals(plan.get("status"))) {
                throw ApiException.conflict("资金计划未批准，不能关联收付款指令：" + planId);
            }
        }
        String method = normalizeMethod(request.method());
        String instructionNo = nextInstructionNo(tenantId, direction);
        String id = FinSupport.id("pi");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_payment_instruction (id, tenant_id, instruction_no, plan_id,
                    direction, account_id, account_no, counterpart_name, amount, currency, method,
                    status, bank_ref, bank_message, fail_reason, executed_at, executed_by,
                    executed_by_name, created_by, created_by_name, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', NULL, NULL, NULL, NULL, NULL,
                        NULL, ?, ?, ?, ?)
                """, id, tenantId, instructionNo, planId, direction, account.id(),
                account.accountNo(), requireText(request.counterpartName(), "对手方名称"), amount,
                currency(request.currency()), method, FinSupport.operatorId(),
                FinSupport.operatorName(), now, now);
        audit(tenantId, "FIN_TREASURY_PAYMENT_CREATE", id, "新建"
                + ("PAYMENT".equals(direction) ? "付款" : "收款") + "指令 " + instructionNo
                + "，金额 " + amount);
        return payment(id);
    }

    /**
     * 执行收付款指令：调用银企直联适配器（默认 mock 报文），成功后更新账户余额并发布
     * {@code fl.fin.treasury.payment.executed.v1}；已执行指令直接返回，不重复扣款。
     */
    @Transactional
    public PaymentInstruction executePayment(String instructionId, PaymentExecuteRequest request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requireInstructionRow(tenantId, instructionId);
        if ("EXECUTED".equals(row.get("status"))) {
            return payment(instructionId);
        }
        if ("CANCELLED".equals(row.get("status"))) {
            throw ApiException.conflict("已取消指令不能执行");
        }
        AccountRow account = requireAccount(tenantId, String.valueOf(row.get("account_id")));
        String method = request == null || request.method() == null || request.method().isBlank()
                ? String.valueOf(row.get("method")) : normalizeMethod(request.method());
        BankTransferResult result = bankAdapter.execute(new BankTransferCommand(
                String.valueOf(row.get("instruction_no")), String.valueOf(row.get("direction")),
                account.accountNo(), account.bankCode(), String.valueOf(row.get("counterpart_name")),
                FinSupport.money((BigDecimal) row.get("amount")),
                String.valueOf(row.get("currency")), method));
        Timestamp now = Timestamp.from(Instant.now());
        if (!result.success()) {
            jdbc.update("""
                    UPDATE fin_payment_instruction SET status = 'FAILED', bank_message = ?,
                        fail_reason = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status <> 'EXECUTED'
                    """, result.message(), FinSupport.clip(result.failReason(), 500), now, tenantId,
                    instructionId);
            audit(tenantId, "FIN_TREASURY_PAYMENT_FAILED", instructionId, "指令 "
                    + row.get("instruction_no") + " 执行失败：" + result.failReason());
            return payment(instructionId);
        }
        BigDecimal amount = FinSupport.money((BigDecimal) row.get("amount"));
        int delta = "PAYMENT".equals(row.get("direction")) ? -1 : 1;
        jdbc.update("""
                UPDATE fin_bank_account SET current_balance = current_balance + ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, FinSupport.money(amount.multiply(BigDecimal.valueOf(delta))), now, tenantId,
                account.id());
        jdbc.update("""
                UPDATE fin_payment_instruction SET status = 'EXECUTED', bank_ref = ?,
                    bank_message = ?, fail_reason = NULL, executed_at = ?, executed_by = ?,
                    executed_by_name = ?, method = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, result.bankRef(), FinSupport.clip(result.message(), 2000), now,
                FinSupport.operatorId(), FinSupport.operatorName(), method, now, tenantId,
                instructionId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("instructionId", instructionId);
        payload.put("instructionNo", row.get("instruction_no"));
        payload.put("tenantId", tenantId);
        payload.put("accountId", account.id());
        payload.put("accountNo", account.accountNo());
        payload.put("direction", row.get("direction"));
        payload.put("counterpartName", row.get("counterpart_name"));
        payload.put("amount", amount);
        payload.put("currency", row.get("currency"));
        payload.put("method", method);
        payload.put("bankRef", result.bankRef());
        payload.put("executedAt", FinSupport.iso(now));
        payload.put("executedBy", FinSupport.operatorId());
        eventPublisher.publish(FinTopics.TREASURY_PAYMENT_EXECUTED,
                FinTopics.TREASURY_PAYMENT_EXECUTED, payload);
        audit(tenantId, "FIN_TREASURY_PAYMENT_EXECUTE", instructionId, "指令 "
                + row.get("instruction_no") + " 执行成功，银行流水 " + result.bankRef());
        return payment(instructionId);
    }

    /**
     * 取消支付，入参依次为instructionId 入参、请求体。
     *
     * @param instructionId instructionId 入参
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public PaymentInstruction cancelPayment(String instructionId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requireInstructionRow(tenantId, instructionId);
        if ("EXECUTED".equals(row.get("status"))) {
            throw ApiException.conflict("已执行指令不能取消");
        }
        if ("CANCELLED".equals(row.get("status"))) {
            return payment(instructionId);
        }
        jdbc.update("""
                UPDATE fin_payment_instruction SET status = 'CANCELLED', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now()), tenantId, instructionId);
        audit(tenantId, "FIN_TREASURY_PAYMENT_CANCEL", instructionId, "取消指令 "
                + row.get("instruction_no") + (request == null || request.comment() == null ? ""
                : "，原因：" + request.comment()));
        return payment(instructionId);
    }

    // ---------------------------------------------------------------- 头寸

    /**
     * 头寸与余额：账户实时余额合计 + 当月已批准资金计划的流入/流出，给出预计头寸。
     */
    public TreasuryPosition position(String asOfDate, String entityCode) {
        String tenantId = FinSupport.requireTenant();
        LocalDate date = asOfDate == null || asOfDate.isBlank() ? LocalDate.now()
                : FinSupport.date(asOfDate, "头寸日期");
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (entityCode != null && !entityCode.isBlank()) {
            where.append(" AND entity_code = ?");
            args.add(entityCode.trim());
        }
        List<AccountPosition> accounts = jdbc.query("SELECT " + ACCOUNT_COLUMNS
                        + " FROM fin_bank_account" + where + " ORDER BY account_no",
                FinTreasuryService::mapAccount, args.toArray()).stream()
                .map(account -> new AccountPosition(account.id(), account.accountNo(),
                        account.accountName(), account.bankName(), account.currency(),
                        account.currentBalance(), account.status())).toList();
        BigDecimal total = accounts.stream().map(AccountPosition::balance)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        String periodNo = YearMonth.from(date).toString();
        List<Object> planArgs = new ArrayList<>(List.of(tenantId, periodNo));
        StringBuilder planWhere = new StringBuilder();
        if (entityCode != null && !entityCode.isBlank()) {
            planWhere.append(" AND p.entity_code = ?");
            planArgs.add(entityCode.trim());
        }
        Map<String, Object> flows = jdbc.queryForMap("""
                SELECT COALESCE(SUM(CASE WHEN i.direction = 'INFLOW' THEN i.amount ELSE 0 END), 0)
                           AS inflow,
                       COALESCE(SUM(CASE WHEN i.direction = 'OUTFLOW' THEN i.amount ELSE 0 END), 0)
                           AS outflow
                FROM fin_fund_plan_item i
                JOIN fin_fund_plan p ON p.tenant_id = i.tenant_id AND p.id = i.plan_id
                WHERE p.tenant_id = ? AND p.period_type = 'MONTHLY' AND p.period_no = ?
                  AND p.status = 'APPROVED'""" + planWhere, planArgs.toArray());
        BigDecimal inflow = FinSupport.money((BigDecimal) flows.get("inflow"));
        BigDecimal outflow = FinSupport.money((BigDecimal) flows.get("outflow"));
        return new TreasuryPosition(date.toString(),
                entityCode == null || entityCode.isBlank() ? null : entityCode.trim(),
                FinSupport.DEFAULT_CURRENCY, total, total, inflow, outflow,
                FinSupport.money(total.add(inflow).subtract(outflow)), accounts,
                accounts.size());
    }

    // ---------------------------------------------------------------- 资金归集

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<CashPool> pools() {
        String tenantId = FinSupport.requireTenant();
        return jdbc.query("""
                        SELECT id, tenant_id, pool_no, name, main_account_id, threshold_amount,
                               status, created_at, updated_at
                        FROM fin_cash_pool WHERE tenant_id = ? ORDER BY pool_no
                        """, FinTreasuryService::mapPool, tenantId).stream().map(this::toPool)
                .toList();
    }

    /**
     * 处理相关数据，入参依次为poolId 入参。
     *
     * @param poolId poolId 入参
     *
     * @return 相关数据
     */
    public CashPool pool(String poolId) {
        String tenantId = FinSupport.requireTenant();
        return toPool(requirePool(tenantId, poolId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CashPool createPool(CashPoolCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String name = requireText(request.name(), "归集池名称");
        AccountRow main = requireAccount(tenantId,
                requireText(request.mainAccountId(), "主账户"));
        String poolId = FinSupport.id("cp");
        String poolNo = nextPoolNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_cash_pool (id, tenant_id, pool_no, name, main_account_id,
                    threshold_amount, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """, poolId, tenantId, poolNo, name, main.id(),
                FinSupport.money(request.thresholdAmount()), now, now);
        if (request.memberAccountIds() != null) {
            for (String accountId : request.memberAccountIds()) {
                if (accountId == null || accountId.isBlank() || accountId.equals(main.id())) {
                    continue;
                }
                requireAccount(tenantId, accountId);
                // 成员重复加入归集池时由唯一约束兜底跳过，不捕获异常以免事务进入 aborted
                jdbc.update("""
                        INSERT INTO fin_cash_pool_member (id, tenant_id, pool_id, account_id,
                            created_at)
                        VALUES (?, ?, ?, ?, ?)
                        ON CONFLICT DO NOTHING
                        """, FinSupport.id("cpm"), tenantId, poolId, accountId.trim(), now);
            }
        }
        audit(tenantId, "FIN_TREASURY_POOL_CREATE", poolId, "新建资金归集池 " + poolNo);
        return pool(poolId);
    }

    /**
     * 资金归集：成员账户余额超过保留阈值的部分上划到主账户，逐笔记录归集流水。
     */
    @Transactional
    public CashSweepResult sweep(String poolId) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> pool = requirePool(tenantId, poolId);
        String mainAccountId = String.valueOf(pool.get("main_account_id"));
        BigDecimal threshold = FinSupport.money((BigDecimal) pool.get("threshold_amount"));
        AccountRow main = requireAccount(tenantId, mainAccountId);
        List<AccountRow> members = jdbc.query("SELECT " + ACCOUNT_COLUMNS
                        + " FROM fin_bank_account WHERE tenant_id = ? AND id IN (SELECT account_id"
                        + " FROM fin_cash_pool_member WHERE tenant_id = ? AND pool_id = ?)"
                        + " AND status = 'ACTIVE' ORDER BY account_no",
                FinTreasuryService::mapAccount, tenantId, tenantId, poolId);
        Timestamp now = Timestamp.from(Instant.now());
        List<CashSweep> sweeps = new ArrayList<>();
        BigDecimal swept = FinSupport.ZERO;
        for (AccountRow member : members) {
            BigDecimal amount = FinSupport.money(member.currentBalance().subtract(threshold));
            if (amount.signum() <= 0) {
                continue;
            }
            jdbc.update("""
                    UPDATE fin_bank_account SET current_balance = current_balance - ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, amount, now, tenantId, member.id());
            jdbc.update("""
                    UPDATE fin_bank_account SET current_balance = current_balance + ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, amount, now, tenantId, main.id());
            String sweepId = FinSupport.id("csw");
            jdbc.update("""
                    INSERT INTO fin_cash_sweep (id, tenant_id, pool_id, from_account_id,
                        to_account_id, amount, currency, status, swept_at, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'SUCCESS', ?, ?)
                    """, sweepId, tenantId, poolId, member.id(), main.id(), amount,
                    member.currency(), now, now);
            sweeps.add(new CashSweep(sweepId, poolId, member.id(), main.id(), amount,
                    member.currency(), "SUCCESS", FinSupport.iso(now)));
            swept = FinSupport.sum(swept, amount);
        }
        BigDecimal mainBalance = requireAccount(tenantId, main.id()).currentBalance();
        audit(tenantId, "FIN_TREASURY_POOL_SWEEP", poolId, "资金归集 "
                + String.valueOf(pool.get("pool_no")) + "，上划 " + sweeps.size() + " 笔，合计 "
                + swept);
        return new CashSweepResult(poolId, sweeps.size(), swept, sweeps, mainBalance);
    }

    // ---------------------------------------------------------------- 票据

    /**
     * 处理相关数据，入参依次为direction 入参、状态、检索关键字。
     *
     * @param direction direction 入参
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public BillPage bills(String direction, String status, String keyword) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (direction != null && !direction.isBlank()) {
            where.append(" AND direction = ?");
            args.add(normalizeBillDirection(direction));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizeBillStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(bill_no) LIKE ? OR LOWER(drawer) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        List<Bill> items = jdbc.query("""
                        SELECT id, tenant_id, bill_no, bill_type, direction, drawer, amount,
                               currency, issue_date, due_date, status, account_id, remark,
                               created_at, updated_at
                        FROM fin_bill""" + where + " ORDER BY due_date, bill_no",
                FinTreasuryService::mapBill, args.toArray()).stream().map(this::toBill).toList();
        Map<String, Integer> statusCounts = new LinkedHashMap<>();
        for (String value : List.of("IN_HOUSE", "DISCOUNTED", "ENDORSED", "MATURED", "VOID")) {
            statusCounts.put(value, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_bill WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            statusCounts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        BigDecimal received = items.stream().filter(bill -> "RECEIVED".equals(bill.direction()))
                .map(Bill::amount).reduce(FinSupport.ZERO, FinSupport::sum);
        BigDecimal issued = items.stream().filter(bill -> "ISSUED".equals(bill.direction()))
                .map(Bill::amount).reduce(FinSupport.ZERO, FinSupport::sum);
        return new BillPage(items, items.size(), statusCounts, received, issued);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Bill createBill(BillCreate request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String billNo = requireText(request.billNo(), "票据号");
        String billType = normalizeBillType(request.billType());
        String direction = normalizeBillDirection(request.direction());
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("票据金额必须大于 0");
        }
        LocalDate issue = requireDate(request.issueDate(), "出票日期");
        LocalDate due = requireDate(request.dueDate(), "到期日期");
        if (due.isBefore(issue)) {
            throw ApiException.badRequest("到期日期不能早于出票日期");
        }
        String accountId = text(request.accountId());
        if (accountId != null) {
            requireAccount(tenantId, accountId);
        }
        String id = FinSupport.id("bill");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO fin_bill (id, tenant_id, bill_no, bill_type, direction, drawer,
                        amount, currency, issue_date, due_date, status, account_id, remark,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'IN_HOUSE', ?, ?, ?, ?)
                    """, id, tenantId, billNo, billType, direction,
                    requireText(request.drawer(), "出票人"), amount, currency(request.currency()),
                    Date.valueOf(issue), Date.valueOf(due), accountId,
                    FinSupport.clip(text(request.remark()), 500), now, now);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("票据号已存在：" + billNo);
        }
        audit(tenantId, "FIN_TREASURY_BILL_CREATE", id, "登记票据 " + billNo + "，金额 " + amount);
        return requireBill(tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为billId 入参、请求体。
     *
     * @param billId billId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Bill changeBillStatus(String billId, BillStatusChange request) {
        String tenantId = FinSupport.requireTenant();
        Map<String, Object> row = requireBillRow(tenantId, billId);
        if (request == null || request.status() == null || request.status().isBlank()) {
            throw ApiException.badRequest("票据状态不能为空");
        }
        String status = normalizeBillStatus(request.status());
        if ("VOID".equals(row.get("status"))) {
            throw ApiException.conflict("已作废票据不能变更状态");
        }
        jdbc.update("""
                UPDATE fin_bill SET status = ?, remark = COALESCE(?, remark), updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, status, FinSupport.clip(text(request.remark()), 500),
                Timestamp.from(Instant.now()), tenantId, billId);
        audit(tenantId, "FIN_TREASURY_BILL_STATUS", billId, "票据 "
                + row.get("bill_no") + " 状态变更为 " + status);
        return requireBill(tenantId, billId);
    }

    // ---------------------------------------------------------------- 内部

    private AccountRow requireAccount(String tenantId, String accountId) {
        return jdbc.query("SELECT " + ACCOUNT_COLUMNS + " FROM fin_bank_account"
                                + " WHERE tenant_id = ? AND id = ?", FinTreasuryService::mapAccount,
                        tenantId, accountId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("银行账户不存在：" + accountId));
    }

    private Map<String, Object> requirePlanRow(String tenantId, String planId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT " + PLAN_COLUMNS
                + " FROM fin_fund_plan WHERE tenant_id = ? AND id = ?", tenantId, planId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("资金计划不存在：" + planId);
        }
        return rows.get(0);
    }

    private Map<String, Object> requireInstructionRow(String tenantId, String instructionId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT " + INSTRUCTION_COLUMNS
                + " FROM fin_payment_instruction WHERE tenant_id = ? AND id = ?", tenantId,
                instructionId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("收付款指令不存在：" + instructionId);
        }
        return rows.get(0);
    }

    private Map<String, Object> requirePool(String tenantId, String poolId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, pool_no, name, main_account_id, threshold_amount, status,
                       created_at, updated_at
                FROM fin_cash_pool WHERE tenant_id = ? AND id = ?
                """, tenantId, poolId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("资金归集池不存在：" + poolId);
        }
        return rows.get(0);
    }

    private Bill requireBill(String tenantId, String billId) {
        return toBill(mapBillRow(jdbc.queryForMap("""
                SELECT id, tenant_id, bill_no, bill_type, direction, drawer, amount, currency,
                       issue_date, due_date, status, account_id, remark, created_at, updated_at
                FROM fin_bill WHERE tenant_id = ? AND id = ?
                """, tenantId, billId)));
    }

    private Map<String, Object> requireBillRow(String tenantId, String billId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, tenant_id, bill_no, bill_type, direction, drawer, amount, currency,
                       issue_date, due_date, status, account_id, remark, created_at, updated_at
                FROM fin_bill WHERE tenant_id = ? AND id = ?
                """, tenantId, billId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("票据不存在：" + billId);
        }
        return rows.get(0);
    }

    private List<FundPlanItem> validatePlanItems(List<FundPlanItemRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }
        List<FundPlanItem> items = new ArrayList<>();
        int lineNo = 1;
        for (FundPlanItemRequest request : requests) {
            if (request == null) {
                continue;
            }
            String direction = normalizeDirection(request.direction());
            BigDecimal amount = FinSupport.money(request.amount());
            if (amount.signum() <= 0) {
                throw ApiException.badRequest("资金计划明细金额必须大于 0");
            }
            items.add(new FundPlanItem(FinSupport.id("fpi"), lineNo++, direction,
                    requireText(request.category(), "资金类别"),
                    requireDate(request.expectedDate(), "预计日期").toString(), amount,
                    text(request.accountId()), FinSupport.clip(text(request.description()), 500)));
        }
        return items;
    }

    private void insertPlanItems(String tenantId, String planId, List<FundPlanItem> items,
                                 Timestamp now) {
        for (FundPlanItem item : items) {
            jdbc.update("""
                    INSERT INTO fin_fund_plan_item (id, tenant_id, plan_id, line_no, direction,
                        category, expected_date, amount, account_id, description, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, item.id(), tenantId, planId, item.lineNo(), item.direction(),
                    item.category(), Date.valueOf(item.expectedDate()), item.amount(),
                    item.accountId(), item.description(), now);
        }
    }

    private List<FundPlanItem> planItems(String tenantId, String planId) {
        return jdbc.query("""
                        SELECT id, line_no, direction, category, expected_date, amount, account_id,
                               description
                        FROM fin_fund_plan_item WHERE tenant_id = ? AND plan_id = ?
                        ORDER BY line_no
                        """, (rs, index) -> new FundPlanItem(rs.getString("id"),
                        rs.getInt("line_no"), rs.getString("direction"), rs.getString("category"),
                        rs.getDate("expected_date").toLocalDate().toString(),
                        rs.getBigDecimal("amount"), rs.getString("account_id"),
                        rs.getString("description")), tenantId, planId);
    }

    private FundPlan toPlan(Map<String, Object> row, boolean includeItems) {
        String tenantId = String.valueOf(row.get("tenant_id"));
        String planId = String.valueOf(row.get("id"));
        List<FundPlanItem> items = includeItems ? planItems(tenantId, planId) : List.of();
        return new FundPlan(planId, String.valueOf(row.get("plan_no")),
                String.valueOf(row.get("name")), String.valueOf(row.get("period_type")),
                String.valueOf(row.get("period_no")), (String) row.get("entity_code"),
                String.valueOf(row.get("currency")), String.valueOf(row.get("status")),
                FinSupport.money((BigDecimal) row.get("inflow_total")),
                FinSupport.money((BigDecimal) row.get("outflow_total")),
                FinSupport.money((BigDecimal) row.get("net_amount")),
                (String) row.get("description"), String.valueOf(row.get("created_by")),
                (String) row.get("created_by_name"),
                FinSupport.iso((Timestamp) row.get("submitted_at")),
                (String) row.get("approved_by"), (String) row.get("approved_by_name"),
                FinSupport.iso((Timestamp) row.get("approved_at")), items,
                FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private CashPool toPool(Map<String, Object> row) {
        String tenantId = String.valueOf(row.get("tenant_id"));
        String poolId = String.valueOf(row.get("id"));
        String mainAccountId = String.valueOf(row.get("main_account_id"));
        AccountRow main = requireAccount(tenantId, mainAccountId);
        List<CashPoolMember> members = jdbc.query("SELECT " + ACCOUNT_COLUMNS
                        + " FROM fin_bank_account WHERE tenant_id = ? AND id IN (SELECT account_id"
                        + " FROM fin_cash_pool_member WHERE tenant_id = ? AND pool_id = ?)"
                        + " ORDER BY account_no", FinTreasuryService::mapAccount, tenantId,
                tenantId, poolId).stream()
                .map(account -> new CashPoolMember(account.id(), account.id(),
                        account.accountNo(), account.accountName(), account.currentBalance()))
                .toList();
        BigDecimal memberBalance = members.stream().map(CashPoolMember::balance)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        return new CashPool(poolId, String.valueOf(row.get("pool_no")),
                String.valueOf(row.get("name")), mainAccountId, main.accountNo(),
                FinSupport.money((BigDecimal) row.get("threshold_amount")),
                String.valueOf(row.get("status")), main.currentBalance(), memberBalance, members,
                FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private Bill toBill(Bill bill) {
        return bill;
    }

    private Bill mapBillRow(Map<String, Object> row) {
        return new Bill(String.valueOf(row.get("id")), String.valueOf(row.get("bill_no")),
                String.valueOf(row.get("bill_type")), String.valueOf(row.get("direction")),
                String.valueOf(row.get("drawer")),
                FinSupport.money((BigDecimal) row.get("amount")),
                String.valueOf(row.get("currency")),
                row.get("issue_date") == null ? null : row.get("issue_date").toString(),
                row.get("due_date") == null ? null : row.get("due_date").toString(),
                String.valueOf(row.get("status")), (String) row.get("account_id"),
                (String) row.get("remark"), FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private PaymentInstruction toInstruction(PaymentInstruction row) {
        return row;
    }

    private PaymentInstruction mapInstructionRow(Map<String, Object> row) {
        return new PaymentInstruction(String.valueOf(row.get("id")),
                String.valueOf(row.get("instruction_no")), (String) row.get("plan_id"),
                String.valueOf(row.get("direction")), String.valueOf(row.get("account_id")),
                String.valueOf(row.get("account_no")),
                String.valueOf(row.get("counterpart_name")),
                FinSupport.money((BigDecimal) row.get("amount")),
                String.valueOf(row.get("currency")), String.valueOf(row.get("method")),
                String.valueOf(row.get("status")), (String) row.get("bank_ref"),
                (String) row.get("bank_message"), (String) row.get("fail_reason"),
                FinSupport.iso((Timestamp) row.get("executed_at")),
                (String) row.get("executed_by"), (String) row.get("executed_by_name"),
                (String) row.get("created_by"), (String) row.get("created_by_name"),
                FinSupport.iso((Timestamp) row.get("created_at")),
                FinSupport.iso((Timestamp) row.get("updated_at")));
    }

    private BankAccount toAccount(AccountRow row) {
        return new BankAccount(row.id(), row.accountNo(), row.accountName(), row.bankName(),
                row.bankCode(), row.accountType(), row.currency(), row.entityCode(),
                row.openingBalance(), row.currentBalance(), row.status(),
                FinSupport.iso(row.createdAt()), FinSupport.iso(row.updatedAt()));
    }

    private Map<String, Integer> planStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "APPROVED", "CLOSED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_fund_plan WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private Map<String, Integer> instructionStatusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "EXECUTED", "FAILED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_payment_instruction"
                + " WHERE tenant_id = ? GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private String nextPlanNo(String tenantId, String periodNo) {
        String prefix = "FP-" + periodNo + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_fund_plan"
                + " WHERE tenant_id = ? AND plan_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%02d", (count == null ? 0 : count) + 1);
    }

    private String nextInstructionNo(String tenantId, String direction) {
        String prefix = ("PAYMENT".equals(direction) ? "PAY-" : "REC-")
                + YearMonth.now().toString().replace("-", "") + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_payment_instruction"
                + " WHERE tenant_id = ? AND instruction_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%04d", (count == null ? 0 : count) + 1);
    }

    private String nextPoolNo(String tenantId) {
        String prefix = "CP-" + LocalDate.now().getYear() + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_cash_pool"
                + " WHERE tenant_id = ? AND pool_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        return prefix + String.format("%03d", (count == null ? 0 : count) + 1);
    }

    private static String normalizeAccountType(String value) {
        if (value == null || value.isBlank()) {
            return "GENERAL";
        }
        String normalized = value.trim().toUpperCase();
        if (!ACCOUNT_TYPES.contains(normalized)) {
            throw ApiException.badRequest("账户类型仅支持 BASIC/GENERAL/SPECIAL：" + value);
        }
        return normalized;
    }

    private static String normalizePlanType(String value) {
        if (value == null || value.isBlank()) {
            return "MONTHLY";
        }
        String normalized = value.trim().toUpperCase();
        if (!PLAN_TYPES.contains(normalized)) {
            throw ApiException.badRequest("资金计划类型仅支持 WEEKLY/MONTHLY：" + value);
        }
        return normalized;
    }

    private static String normalizePlanStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!PLAN_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("资金计划状态取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizePlanPeriod(String periodType, String value) {
        String period = requireText(value, "计划期间").toUpperCase();
        boolean matched = "WEEKLY".equals(periodType) ? WEEK_PERIOD.matcher(period).matches()
                : MONTH_PERIOD.matcher(period).matches();
        if (!matched) {
            throw ApiException.badRequest("资金计划期间格式非法（周计划 2026-W51、月计划 2026-12）："
                    + value);
        }
        return period;
    }

    private static String normalizeDirection(String value) {
        String normalized = requireText(value, "资金方向").toUpperCase();
        if (!DIRECTIONS.contains(normalized)) {
            throw ApiException.badRequest("资金方向仅支持 INFLOW/OUTFLOW：" + value);
        }
        return normalized;
    }

    private static String normalizeInstructionDirection(String value) {
        if (value == null || value.isBlank()) {
            return "PAYMENT";
        }
        String normalized = value.trim().toUpperCase();
        if (!INSTRUCTION_DIRECTIONS.contains(normalized)) {
            throw ApiException.badRequest("收付方向仅支持 PAYMENT/RECEIPT：" + value);
        }
        return normalized;
    }

    private static String normalizeInstructionStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!INSTRUCTION_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("收付款指令状态取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizeMethod(String value) {
        if (value == null || value.isBlank()) {
            return "BANK_DIRECT";
        }
        String normalized = value.trim().toUpperCase();
        if (!METHODS.contains(normalized)) {
            throw ApiException.badRequest("结算方式仅支持 BANK_DIRECT/TRANSFER/CHECK：" + value);
        }
        return normalized;
    }

    private static String normalizeBillType(String value) {
        String normalized = requireText(value, "票据类型").toUpperCase();
        if (!BILL_TYPES.contains(normalized)) {
            throw ApiException.badRequest("票据类型仅支持 BANK_ACCEPTANCE/COMMERCIAL_ACCEPTANCE"
                    + "/CHECK：" + value);
        }
        return normalized;
    }

    private static String normalizeBillDirection(String value) {
        String normalized = requireText(value, "票据方向").toUpperCase();
        if (!BILL_DIRECTIONS.contains(normalized)) {
            throw ApiException.badRequest("票据方向仅支持 RECEIVED/ISSUED：" + value);
        }
        return normalized;
    }

    private static String normalizeBillStatus(String value) {
        String normalized = requireText(value, "票据状态").toUpperCase();
        if (!BILL_STATUSES.contains(normalized)) {
            throw ApiException.badRequest("票据状态仅支持 IN_HOUSE/DISCOUNTED/ENDORSED/MATURED"
                    + "/VOID：" + value);
        }
        return normalized;
    }

    private static LocalDate requireDate(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return FinSupport.date(value, field);
    }

    private static String currency(String value) {
        if (value == null || value.isBlank()) {
            return FinSupport.DEFAULT_CURRENCY;
        }
        String code = value.trim().toUpperCase();
        if (!code.matches("[A-Z]{3}")) {
            throw ApiException.badRequest("币种必须为 3 位字母代码：" + value);
        }
        return code;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return value.trim();
    }

    private static String text(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "fin_treasury",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private static AccountRow mapAccount(ResultSet rs, int index) throws SQLException {
        return new AccountRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("account_no"), rs.getString("account_name"),
                rs.getString("bank_name"), rs.getString("bank_code"), rs.getString("account_type"),
                rs.getString("currency"), rs.getString("entity_code"),
                rs.getBigDecimal("opening_balance"), rs.getBigDecimal("current_balance"),
                rs.getString("status"), rs.getTimestamp("created_at"),
                rs.getTimestamp("updated_at"));
    }

    private static Map<String, Object> mapPlan(ResultSet rs, int index) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getString("id"));
        row.put("tenant_id", rs.getString("tenant_id"));
        row.put("plan_no", rs.getString("plan_no"));
        row.put("name", rs.getString("name"));
        row.put("period_type", rs.getString("period_type"));
        row.put("period_no", rs.getString("period_no"));
        row.put("entity_code", rs.getString("entity_code"));
        row.put("currency", rs.getString("currency"));
        row.put("status", rs.getString("status"));
        row.put("inflow_total", rs.getBigDecimal("inflow_total"));
        row.put("outflow_total", rs.getBigDecimal("outflow_total"));
        row.put("net_amount", rs.getBigDecimal("net_amount"));
        row.put("description", rs.getString("description"));
        row.put("created_by", rs.getString("created_by"));
        row.put("created_by_name", rs.getString("created_by_name"));
        row.put("submitted_at", rs.getTimestamp("submitted_at"));
        row.put("approved_by", rs.getString("approved_by"));
        row.put("approved_by_name", rs.getString("approved_by_name"));
        row.put("approved_at", rs.getTimestamp("approved_at"));
        row.put("created_at", rs.getTimestamp("created_at"));
        row.put("updated_at", rs.getTimestamp("updated_at"));
        return row;
    }

    private static Map<String, Object> mapPool(ResultSet rs, int index) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", rs.getString("id"));
        row.put("tenant_id", rs.getString("tenant_id"));
        row.put("pool_no", rs.getString("pool_no"));
        row.put("name", rs.getString("name"));
        row.put("main_account_id", rs.getString("main_account_id"));
        row.put("threshold_amount", rs.getBigDecimal("threshold_amount"));
        row.put("status", rs.getString("status"));
        row.put("created_at", rs.getTimestamp("created_at"));
        row.put("updated_at", rs.getTimestamp("updated_at"));
        return row;
    }

    private static Bill mapBill(ResultSet rs, int index) throws SQLException {
        return new Bill(rs.getString("id"), rs.getString("bill_no"), rs.getString("bill_type"),
                rs.getString("direction"), rs.getString("drawer"), rs.getBigDecimal("amount"),
                rs.getString("currency"),
                rs.getDate("issue_date") == null ? null
                        : rs.getDate("issue_date").toLocalDate().toString(),
                rs.getDate("due_date") == null ? null
                        : rs.getDate("due_date").toLocalDate().toString(),
                rs.getString("status"), rs.getString("account_id"), rs.getString("remark"),
                FinSupport.iso(rs.getTimestamp("created_at")),
                FinSupport.iso(rs.getTimestamp("updated_at")));
    }

    private static PaymentInstruction mapInstruction(ResultSet rs, int index) throws SQLException {
        return new PaymentInstruction(rs.getString("id"), rs.getString("instruction_no"),
                rs.getString("plan_id"), rs.getString("direction"), rs.getString("account_id"),
                rs.getString("account_no"), rs.getString("counterpart_name"),
                rs.getBigDecimal("amount"), rs.getString("currency"), rs.getString("method"),
                rs.getString("status"), rs.getString("bank_ref"), rs.getString("bank_message"),
                rs.getString("fail_reason"), FinSupport.iso(rs.getTimestamp("executed_at")),
                rs.getString("executed_by"), rs.getString("executed_by_name"),
                rs.getString("created_by"), rs.getString("created_by_name"),
                FinSupport.iso(rs.getTimestamp("created_at")),
                FinSupport.iso(rs.getTimestamp("updated_at")));
    }
}

package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.Budget;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetAlert;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetAlertPage;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckResult;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetExecution;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetItem;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetItemRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetPage;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetSummary;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.CreateBudgetRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.ExecutionRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.UpdateBudgetRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.VarianceItem;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.VarianceReport;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.event.FinTopics;

/**
 * 全面预算：年度/季度/月度预算模型、法人/部门/成本中心/项目/科目维度、版本状态机
 * （草稿 → 提交 → 批准 → 锁定）、按期间预算项、执行数（占用/实际）、差异分析与预警，
 * 并提供预算检查接口供费用/应付调用。
 *
 * <p>预算检查默认只提示不拦截，可通过 {@code fl.fin.budget.check-enabled=true} 开启强控；
 * 执行数按业务单据幂等，同一预算项同一期间同一预警等级只保留一条预警并只投递一次事件。</p>
 */
@Service
public class FinBudgetService {

    private static final Set<String> PERIOD_TYPES = Set.of("ANNUAL", "QUARTERLY", "MONTHLY");
    private static final Set<String> EXECUTION_TYPES = Set.of("COMMITTED", "ACTUAL");
    private static final Pattern MONTH_PERIOD = Pattern.compile("(\\d{4})-(\\d{2})");
    private static final Pattern QUARTER_PERIOD = Pattern.compile("(\\d{4})-Q([1-4])");

    private static final String BUDGET_COLUMNS = """
            id, tenant_id, budget_no, name, fiscal_year, period_type, period_no, version_no,
            status, currency, total_amount, description, created_by, created_by_name,
            submitted_by, submitted_by_name, submitted_at, approved_by, approved_by_name,
            approved_at, locked_by, locked_by_name, locked_at, created_at, updated_at
            """;

    private static final String ITEM_COLUMNS = """
            id, tenant_id, budget_id, line_no, account_id, account_code, account_name,
            legal_entity, department, cost_center, project, period_no, amount
            """;

    @Value("${fl.fin.budget.check-enabled:false}")
    private boolean checkEnabled;

    @Value("${fl.fin.budget.alert-threshold:0.9}")
    private BigDecimal alertThreshold;

    private final JdbcTemplate jdbc;
    private final FinAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinBudgetService(JdbcTemplate jdbc, FinAccountService accountService,
                            DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    record BudgetRow(String id, String tenantId, String budgetNo, String name, int fiscalYear,
                     String periodType, String periodNo, int versionNo, String status,
                     String currency, BigDecimal totalAmount, String description,
                     String createdBy, String createdByName, String submittedBy,
                     String submittedByName, Timestamp submittedAt, String approvedBy,
                     String approvedByName, Timestamp approvedAt, String lockedBy,
                     String lockedByName, Timestamp lockedAt, Timestamp createdAt,
                     Timestamp updatedAt) {
    }

    record ItemRow(String id, String tenantId, String budgetId, int lineNo, String accountId,
                   String accountCode, String accountName, String legalEntity, String department,
                   String costCenter, String project, String periodNo, BigDecimal amount) {
    }

    record Usage(BigDecimal committed, BigDecimal actual) {

        BigDecimal used() {
            return FinSupport.sum(committed, actual);
        }
    }

    // ---------------------------------------------------------------- 查询

    public BudgetPage list(String fiscalYear, String periodType, String status, String keyword,
                           String page, String size) {
        String tenantId = FinSupport.requireTenant();
        int currentPage = FinSupport.page(page);
        int pageSize = FinSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (fiscalYear != null && !fiscalYear.isBlank()) {
            where.append(" AND fiscal_year = ?");
            args.add(FinSupport.intValue(fiscalYear, 0, "fiscalYear"));
        }
        if (periodType != null && !periodType.isBlank()) {
            where.append(" AND period_type = ?");
            args.add(normalizePeriodType(periodType));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(normalizeStatus(status));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(budget_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_budget" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Budget> items = jdbc.query("SELECT " + BUDGET_COLUMNS + " FROM fin_budget" + where
                        + " ORDER BY fiscal_year DESC, budget_no DESC, version_no DESC"
                        + " LIMIT ? OFFSET ?", FinBudgetService::mapBudget, pageArgs.toArray())
                .stream().map(row -> toBudget(row, false)).toList();
        return new BudgetPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理预算，入参依次为预算。
     *
     * @param budgetId 预算
     *
     * @return 预算
     */
    public Budget budget(String budgetId) {
        String tenantId = FinSupport.requireTenant();
        return toBudget(requireBudget(tenantId, budgetId), true);
    }

    // ---------------------------------------------------------------- 编制与版本

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Budget create(CreateBudgetRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String name = requireText(request.name(), "预算名称");
        int fiscalYear = request.fiscalYear() == null ? LocalDate.now().getYear()
                : request.fiscalYear();
        if (fiscalYear < 2000 || fiscalYear > 2100) {
            throw ApiException.badRequest("预算年度取值非法：" + fiscalYear);
        }
        String periodType = normalizePeriodType(request.periodType());
        String budgetPeriod = validateBudgetPeriod(periodType, fiscalYear, request.periodNo());
        String currency = currency(request.currency());
        List<ItemRow> items = validateItems(tenantId, periodType, fiscalYear, request.items());
        if (items.isEmpty()) {
            throw ApiException.badRequest("预算项不能为空");
        }
        String budgetNo = request.budgetNo() == null || request.budgetNo().isBlank()
                ? nextBudgetNo(tenantId, fiscalYear)
                : request.budgetNo().trim().toUpperCase();
        int versionNo = nextVersion(tenantId, budgetNo);
        String id = FinSupport.id("bud");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal total = items.stream().map(ItemRow::amount).reduce(FinSupport.ZERO,
                FinSupport::sum);
        int attempts = 0;
        while (true) {
            try {
                jdbc.update("""
                        INSERT INTO fin_budget (id, tenant_id, budget_no, name, fiscal_year,
                            period_type, period_no, version_no, status, currency, total_amount,
                            description, created_by, created_by_name, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?)
                        """, id, tenantId, budgetNo, name, fiscalYear, periodType, budgetPeriod,
                        versionNo, currency, total, FinSupport.clip(text(request.description()),
                                500), FinSupport.operatorId(), FinSupport.operatorName(), now,
                        now);
                break;
            } catch (DuplicateKeyException ex) {
                attempts++;
                if (attempts >= 5 || (request.budgetNo() != null
                        && !request.budgetNo().isBlank())) {
                    throw ApiException.conflict("预算编号或版本冲突，请重试");
                }
                budgetNo = nextBudgetNo(tenantId, fiscalYear);
                versionNo = nextVersion(tenantId, budgetNo);
            }
        }
        insertItems(tenantId, id, items, now);
        audit(tenantId, "FIN_BUDGET_CREATE", id, "新建预算 " + budgetNo + "（V" + versionNo
                + "），期间=" + budgetPeriod + "，项目数=" + items.size() + "，合计=" + total);
        return budget(id);
    }

    /**
     * 更新相关数据，入参依次为预算、请求体。
     *
     * @param budgetId 预算
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Budget update(String budgetId, UpdateBudgetRequest request) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow row = requireBudget(tenantId, budgetId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿预算可以修改，当前状态：" + row.status());
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String name = request.name() == null || request.name().isBlank() ? row.name()
                : request.name().trim();
        String currency = request.currency() == null || request.currency().isBlank()
                ? row.currency() : currency(request.currency());
        String description = request.description() == null ? row.description()
                : FinSupport.clip(text(request.description()), 500);
        List<ItemRow> items = request.items() == null ? null
                : validateItems(tenantId, row.periodType(), row.fiscalYear(), request.items());
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal total = row.totalAmount();
        if (items != null) {
            if (items.isEmpty()) {
                throw ApiException.badRequest("预算项不能为空");
            }
            total = items.stream().map(ItemRow::amount).reduce(FinSupport.ZERO, FinSupport::sum);
            jdbc.update("DELETE FROM fin_budget_item WHERE tenant_id = ? AND budget_id = ?",
                    tenantId, budgetId);
            insertItems(tenantId, budgetId, items, now);
        }
        jdbc.update("""
                UPDATE fin_budget SET name = ?, currency = ?, total_amount = ?, description = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, name, currency, total, description, now, tenantId, budgetId);
        audit(tenantId, "FIN_BUDGET_UPDATE", budgetId, "修改预算 " + row.budgetNo()
                + "，合计=" + total);
        return budget(budgetId);
    }

    /**
     * 提交相关数据，入参依次为预算、请求体。
     *
     * @param budgetId 预算
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Budget submit(String budgetId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow row = requireBudget(tenantId, budgetId);
        if (!"DRAFT".equals(row.status())) {
            throw ApiException.conflict("只有草稿预算可以提交，当前状态：" + row.status());
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_budget_item"
                + " WHERE tenant_id = ? AND budget_id = ?", Integer.class, tenantId, budgetId);
        if (count == null || count == 0) {
            throw ApiException.unprocessable("预算没有预算项，不能提交");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_budget SET status = 'SUBMITTED', submitted_by = ?,
                    submitted_by_name = ?, submitted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                budgetId);
        if (updated == 0) {
            throw ApiException.conflict("预算状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_BUDGET_SUBMIT", budgetId, "提交预算 " + row.budgetNo()
                + (request == null || request.comment() == null ? "" : "，说明：" + request.comment()));
        return budget(budgetId);
    }

    /**
     * 预算批准：SUBMITTED → APPROVED，写入批准人与时间并发布
     * {@code fl.fin.budget.approved.v1}；重复批准返回 409，不会重复投递事件。
     */
    @Transactional
    public Budget approve(String budgetId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow row = requireBudget(tenantId, budgetId);
        if (!"SUBMITTED".equals(row.status())) {
            throw ApiException.conflict("只有已提交预算可以批准，当前状态：" + row.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_budget SET status = 'APPROVED', approved_by = ?, approved_by_name = ?,
                    approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                budgetId);
        if (updated == 0) {
            throw ApiException.conflict("预算状态已变化，请刷新后重试");
        }
        BudgetRow approved = requireBudget(tenantId, budgetId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("budgetId", approved.id());
        payload.put("budgetNo", approved.budgetNo());
        payload.put("tenantId", tenantId);
        payload.put("name", approved.name());
        payload.put("fiscalYear", approved.fiscalYear());
        payload.put("periodType", approved.periodType());
        payload.put("periodNo", approved.periodNo());
        payload.put("versionNo", approved.versionNo());
        payload.put("currency", approved.currency());
        payload.put("totalAmount", approved.totalAmount());
        payload.put("approvedBy", approved.approvedBy());
        payload.put("approvedAt", FinSupport.iso(approved.approvedAt()));
        eventPublisher.publish(FinTopics.BUDGET_APPROVED, FinTopics.BUDGET_APPROVED, payload);
        audit(tenantId, "FIN_BUDGET_APPROVE", budgetId, "批准预算 " + approved.budgetNo()
                + "，合计=" + approved.totalAmount()
                + (request == null || request.comment() == null ? "" : "，意见：" + request.comment()));
        return budget(budgetId);
    }

    /**
     * 锁定相关数据，入参依次为预算、请求体。
     *
     * @param budgetId 预算
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Budget lock(String budgetId, ActionRequest request) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow row = requireBudget(tenantId, budgetId);
        if (!"APPROVED".equals(row.status())) {
            throw ApiException.conflict("只有已批准预算可以锁定，当前状态：" + row.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE fin_budget SET status = 'LOCKED', locked_by = ?, locked_by_name = ?,
                    locked_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, FinSupport.operatorId(), FinSupport.operatorName(), now, now, tenantId,
                budgetId);
        if (updated == 0) {
            throw ApiException.conflict("预算状态已变化，请刷新后重试");
        }
        audit(tenantId, "FIN_BUDGET_LOCK", budgetId, "锁定预算 " + row.budgetNo()
                + (request == null || request.comment() == null ? "" : "，说明：" + request.comment()));
        return budget(budgetId);
    }

    // ---------------------------------------------------------------- 执行数

    /**
     * 登记执行数：APPROVED/LOCKED 预算可按预算项登记占用（COMMITTED）或实际（ACTUAL）。
     * 当累计执行达到阈值时生成预警并发布 {@code fl.fin.budget.alert.v1}；
     * 相同业务单据（businessType + businessId）重复登记返回已有执行记录。
     */
    @Transactional
    public BudgetExecution recordExecution(String budgetId, ExecutionRequest request) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow budget = requireBudget(tenantId, budgetId);
        if (!"APPROVED".equals(budget.status()) && !"LOCKED".equals(budget.status())) {
            throw ApiException.conflict("只有已批准或已锁定预算可以登记执行数，当前状态："
                    + budget.status());
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        ItemRow item = requireItem(tenantId, budgetId,
                requireText(request.itemId(), "预算项"));
        String executionType = normalizeExecutionType(request.executionType());
        BigDecimal amount = FinSupport.money(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("执行金额必须大于 0");
        }
        String businessType = text(request.businessType());
        String businessId = text(request.businessId());
        if (businessType != null && businessId != null) {
            List<BudgetExecution> existing = jdbc.query("""
                            SELECT id, tenant_id, budget_id, item_id, execution_type, period_no,
                                   amount, business_type, business_id, business_no, description,
                                   occurred_at, created_by, created_at
                            FROM fin_budget_execution
                            WHERE tenant_id = ? AND business_type = ? AND business_id = ?
                            """, FinBudgetService::mapExecution, tenantId, businessType, businessId)
                    .stream().map(this::toExecution).toList();
            if (!existing.isEmpty()) {
                return existing.get(0);
            }
        }
        String periodNo = request.periodNo() == null || request.periodNo().isBlank()
                ? item.periodNo() : validateItemPeriod(budget.periodType(), budget.fiscalYear(),
                request.periodNo());
        LocalDate occurred = request.occurredAt() == null || request.occurredAt().isBlank()
                ? LocalDate.now() : FinSupport.date(request.occurredAt(), "发生日期");
        String id = FinSupport.id("bex");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO fin_budget_execution (id, tenant_id, budget_id, item_id,
                    execution_type, period_no, amount, business_type, business_id, business_no,
                    description, occurred_at, created_by, created_by_name, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, budgetId, item.id(), executionType, periodNo, amount,
                businessType, businessId, FinSupport.clip(text(request.businessNo()), 64),
                FinSupport.clip(text(request.description()), 500),
                Timestamp.valueOf(occurred.atStartOfDay()), FinSupport.operatorId(),
                FinSupport.operatorName(), now);
        evaluateAlert(tenantId, budget, item);
        audit(tenantId, "FIN_BUDGET_EXECUTION", id, "登记预算执行 " + item.accountCode()
                + " / " + periodNo + "，类型=" + executionType + "，金额=" + amount);
        return jdbc.query("""
                        SELECT id, tenant_id, budget_id, item_id, execution_type, period_no,
                               amount, business_type, business_id, business_no, description,
                               occurred_at, created_by, created_at
                        FROM fin_budget_execution WHERE tenant_id = ? AND id = ?
                        """, FinBudgetService::mapExecution, tenantId, id).stream().findFirst()
                .map(this::toExecution)
                .orElseThrow(() -> ApiException.notFound("预算执行记录不存在：" + id));
    }

    // ---------------------------------------------------------------- 差异与预警

    /**
     * 处理相关数据，入参依次为预算。
     *
     * @param budgetId 预算
     *
     * @return 相关数据
     */
    public VarianceReport variance(String budgetId) {
        String tenantId = FinSupport.requireTenant();
        BudgetRow budget = requireBudget(tenantId, budgetId);
        List<ItemRow> items = itemRows(tenantId, budgetId);
        Map<String, Usage> usages = usagesOfBudget(tenantId, budgetId);
        List<VarianceItem> rows = new ArrayList<>();
        BigDecimal budgetTotal = FinSupport.ZERO;
        BigDecimal committedTotal = FinSupport.ZERO;
        BigDecimal actualTotal = FinSupport.ZERO;
        for (ItemRow item : items) {
            Usage usage = usages.getOrDefault(item.id(), new Usage(FinSupport.ZERO,
                    FinSupport.ZERO));
            BigDecimal budgetAmount = FinSupport.money(item.amount());
            BigDecimal used = usage.used();
            BigDecimal available = FinSupport.money(budgetAmount.subtract(used));
            BigDecimal rate = rate(used, budgetAmount);
            rows.add(new VarianceItem(item.id(), item.lineNo(), item.accountCode(),
                    item.accountName(), item.legalEntity(), item.department(), item.costCenter(),
                    item.project(), item.periodNo(), budgetAmount, usage.committed(),
                    usage.actual(), used, available,
                    FinSupport.money(budgetAmount.subtract(used)), rate,
                    levelOf(used, budgetAmount)));
            budgetTotal = FinSupport.sum(budgetTotal, budgetAmount);
            committedTotal = FinSupport.sum(committedTotal, usage.committed());
            actualTotal = FinSupport.sum(actualTotal, usage.actual());
        }
        BigDecimal usedTotal = FinSupport.sum(committedTotal, actualTotal);
        return new VarianceReport(budget.id(), budget.budgetNo(), budget.name(), budget.status(),
                budget.periodType(), budget.periodNo(), budgetTotal, committedTotal, actualTotal,
                usedTotal, FinSupport.money(budgetTotal.subtract(usedTotal)),
                rate(usedTotal, budgetTotal), items.size(), openAlertCount(tenantId, budgetId),
                rows);
    }

    /**
     * 处理相关数据，入参依次为预算、level 入参、状态。
     *
     * @param budgetId 预算
     *
     * @param level level 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public BudgetAlertPage alerts(String budgetId, String level, String status) {
        String tenantId = FinSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (budgetId != null && !budgetId.isBlank()) {
            where.append(" AND budget_id = ?");
            args.add(budgetId.trim());
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(level.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        List<BudgetAlert> items = jdbc.query("""
                        SELECT id, tenant_id, budget_id, budget_no, item_id, account_code,
                               period_no, level, budget_amount, used_amount, usage_rate, message,
                               status, created_at
                        FROM fin_budget_alert""" + where + " ORDER BY created_at DESC, id DESC",
                FinBudgetService::mapAlert, args.toArray()).stream().map(this::toAlert).toList();
        return new BudgetAlertPage(items, items.size(), alertLevelCounts(tenantId, budgetId));
    }

    // ---------------------------------------------------------------- 预算检查

    /**
     * 预算检查：按科目 + 维度 + 期间匹配已批准/已锁定预算项，返回可用余额。
     * 默认只提示（enforced=false）；开启强控后预算不足返回 422。
     */
    public BudgetCheckResult check(BudgetCheckRequest request) {
        String tenantId = FinSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String accountCode = requireText(request.accountCode(), "会计科目");
        accountService.requirePostableAccount(tenantId, null, accountCode);
        String periodNo = requireText(request.periodNo(), "预算期间");
        BigDecimal requestAmount = request.amount() == null ? FinSupport.ZERO
                : FinSupport.money(request.amount());
        if (requestAmount.signum() < 0) {
            throw ApiException.badRequest("检查金额不能为负数");
        }

        StringBuilder sql = new StringBuilder("""
                SELECT i.id, i.budget_id, b.budget_no, i.amount, i.period_no
                FROM fin_budget_item i
                JOIN fin_budget b ON b.tenant_id = i.tenant_id AND b.id = i.budget_id
                WHERE i.tenant_id = ? AND i.account_code = ? AND i.period_no = ?
                  AND b.status IN ('APPROVED', 'LOCKED')
                """);
        List<Object> args = new ArrayList<>(List.of(tenantId, accountCode.trim(), periodNo.trim()));
        appendDimension(sql, args, "i.legal_entity", request.legalEntity());
        appendDimension(sql, args, "i.department", request.department());
        appendDimension(sql, args, "i.cost_center", request.costCenter());
        appendDimension(sql, args, "i.project", request.project());
        sql.append(" ORDER BY b.fiscal_year DESC, i.line_no");
        List<Map<String, Object>> rows = jdbc.queryForList(sql.toString(), args.toArray());

        BigDecimal budgetAmount = FinSupport.ZERO;
        BigDecimal usedAmount = FinSupport.ZERO;
        String budgetId = null;
        String budgetNo = null;
        String itemId = null;
        for (Map<String, Object> row : rows) {
            String currentItemId = String.valueOf(row.get("id"));
            budgetAmount = FinSupport.sum(budgetAmount,
                    FinSupport.money((BigDecimal) row.get("amount")));
            usedAmount = FinSupport.sum(usedAmount, usedOfItem(tenantId, currentItemId));
            if (itemId == null) {
                itemId = currentItemId;
                budgetId = String.valueOf(row.get("budget_id"));
                budgetNo = String.valueOf(row.get("budget_no"));
            }
        }
        boolean found = !rows.isEmpty();
        BigDecimal available = FinSupport.money(budgetAmount.subtract(usedAmount));
        BigDecimal remainingAfter = FinSupport.money(available.subtract(requestAmount));
        boolean sufficient = !found || requestAmount.compareTo(available) <= 0;
        String message;
        if (!found) {
            message = "未找到匹配的已批准预算，按无预算控制放行";
        } else if (sufficient) {
            message = "预算充足，可用余额 " + available.toPlainString();
        } else {
            message = "预算不足：可用 " + available.toPlainString() + "，本次申请 "
                    + requestAmount.toPlainString();
        }
        if (checkEnabled && found && !sufficient) {
            throw ApiException.unprocessable(message);
        }
        return new BudgetCheckResult(checkEnabled, found, sufficient, budgetId, budgetNo, itemId,
                accountCode.trim(), periodNo.trim(), budgetAmount, usedAmount, available,
                requestAmount, remainingAfter, message);
    }

    // ---------------------------------------------------------------- 内部

    private List<ItemRow> validateItems(String tenantId, String periodType, int fiscalYear,
                                        List<BudgetItemRequest> requests) {
        if (requests == null || requests.isEmpty()) {
            return List.of();
        }
        List<ItemRow> items = new ArrayList<>();
        int lineNo = 1;
        for (BudgetItemRequest request : requests) {
            if (request == null) {
                continue;
            }
            FinAccountService.AccountRow account = accountService.requirePostableAccount(tenantId,
                    null, requireText(request.accountCode(), "预算科目"));
            String periodNo = validateItemPeriod(periodType, fiscalYear, request.periodNo());
            BigDecimal amount = FinSupport.money(request.amount());
            if (amount.signum() <= 0) {
                throw ApiException.badRequest("预算项金额必须大于 0：" + account.code());
            }
            items.add(new ItemRow(FinSupport.id("bit"), tenantId, null, lineNo++, account.id(),
                    account.code(), account.name(),
                    dimension(tenantId, "LEGAL_ENTITY", request.legalEntity(), "法人"),
                    dimension(tenantId, "DEPARTMENT", request.department(), "部门"),
                    dimension(tenantId, "COST_CENTER", request.costCenter(), "成本中心"),
                    dimension(tenantId, "PROJECT", request.project(), "项目"), periodNo, amount));
        }
        return items;
    }

    private List<ItemRow> itemRows(String tenantId, String budgetId) {
        return jdbc.query("SELECT " + ITEM_COLUMNS + " FROM fin_budget_item"
                + " WHERE tenant_id = ? AND budget_id = ? ORDER BY line_no", FinBudgetService::mapItem,
                tenantId, budgetId);
    }

    private Map<String, Usage> usagesOfBudget(String tenantId, String budgetId) {
        Map<String, Usage> usages = new LinkedHashMap<>();
        jdbc.query("""
                SELECT item_id,
                       SUM(CASE WHEN execution_type = 'COMMITTED' THEN amount ELSE 0 END)
                           AS committed_amount,
                       SUM(CASE WHEN execution_type = 'ACTUAL' THEN amount ELSE 0 END)
                           AS actual_amount
                FROM fin_budget_execution
                WHERE tenant_id = ? AND budget_id = ?
                GROUP BY item_id
                """, rs -> {
            usages.put(rs.getString("item_id"), new Usage(
                    FinSupport.money(rs.getBigDecimal("committed_amount")),
                    FinSupport.money(rs.getBigDecimal("actual_amount"))));
        }, tenantId, budgetId);
        return usages;
    }

    private BigDecimal usedOfItem(String tenantId, String itemId) {
        BigDecimal committed = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN execution_type = 'COMMITTED' THEN amount ELSE 0 END), 0)
                FROM fin_budget_execution WHERE tenant_id = ? AND item_id = ?
                """, BigDecimal.class, tenantId, itemId);
        BigDecimal actual = jdbc.queryForObject("""
                SELECT COALESCE(SUM(CASE WHEN execution_type = 'ACTUAL' THEN amount ELSE 0 END), 0)
                FROM fin_budget_execution WHERE tenant_id = ? AND item_id = ?
                """, BigDecimal.class, tenantId, itemId);
        return FinSupport.sum(FinSupport.money(committed), FinSupport.money(actual));
    }

    private void evaluateAlert(String tenantId, BudgetRow budget, ItemRow item) {
        BigDecimal used = usedOfItem(tenantId, item.id());
        BigDecimal budgetAmount = FinSupport.money(item.amount());
        String level = levelOf(used, budgetAmount);
        if (level == null) {
            return;
        }
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_budget_alert
                WHERE tenant_id = ? AND budget_id = ? AND item_id = ? AND period_no = ? AND level = ?
                """, Integer.class, tenantId, budget.id(), item.id(), item.periodNo(), level);
        if (existing != null && existing > 0) {
            return;
        }
        String id = FinSupport.id("bal");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal rate = rate(used, budgetAmount);
        String message = "EXCEEDED".equals(level)
                ? "预算超支：" + item.accountCode() + " " + item.periodNo() + " 已用 "
                + used.toPlainString() + "，预算 " + budgetAmount.toPlainString()
                : "预算预警：" + item.accountCode() + " " + item.periodNo() + " 使用率 "
                + rate.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP)
                + "%，已用 " + used.toPlainString() + "，预算 " + budgetAmount.toPlainString();
        jdbc.update("""
                INSERT INTO fin_budget_alert (id, tenant_id, budget_id, budget_no, item_id,
                    account_code, period_no, level, budget_amount, used_amount, usage_rate,
                    message, status, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?)
                """, id, tenantId, budget.id(), budget.budgetNo(), item.id(), item.accountCode(),
                item.periodNo(), level, budgetAmount, used, rate, FinSupport.clip(message, 500),
                now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("alertId", id);
        payload.put("budgetId", budget.id());
        payload.put("budgetNo", budget.budgetNo());
        payload.put("tenantId", tenantId);
        payload.put("itemId", item.id());
        payload.put("accountCode", item.accountCode());
        payload.put("periodNo", item.periodNo());
        payload.put("level", level);
        payload.put("budgetAmount", budgetAmount);
        payload.put("usedAmount", used);
        payload.put("usageRate", rate);
        payload.put("message", message);
        payload.put("createdAt", FinSupport.iso(now));
        eventPublisher.publish(FinTopics.BUDGET_ALERT, FinTopics.BUDGET_ALERT, payload);
    }

    private String levelOf(BigDecimal used, BigDecimal budgetAmount) {
        if (budgetAmount.signum() <= 0) {
            return used.signum() > 0 ? "EXCEEDED" : null;
        }
        if (used.compareTo(budgetAmount) > 0) {
            return "EXCEEDED";
        }
        BigDecimal threshold = alertThreshold == null ? new BigDecimal("0.9") : alertThreshold;
        if (rate(used, budgetAmount).compareTo(threshold) >= 0) {
            return "WARNING";
        }
        return null;
    }

    private static BigDecimal rate(BigDecimal used, BigDecimal budgetAmount) {
        if (budgetAmount == null || budgetAmount.signum() <= 0) {
            return used != null && used.signum() > 0 ? BigDecimal.ONE.setScale(6,
                    RoundingMode.HALF_UP) : FinSupport.ZERO;
        }
        return FinSupport.money(used).divide(budgetAmount, 6, RoundingMode.HALF_UP);
    }

    private BudgetRow requireBudget(String tenantId, String budgetId) {
        return jdbc.query("SELECT " + BUDGET_COLUMNS + " FROM fin_budget"
                                + " WHERE tenant_id = ? AND id = ?", FinBudgetService::mapBudget,
                        tenantId, budgetId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("预算不存在：" + budgetId));
    }

    private ItemRow requireItem(String tenantId, String budgetId, String itemId) {
        return jdbc.query("SELECT " + ITEM_COLUMNS + " FROM fin_budget_item"
                                + " WHERE tenant_id = ? AND budget_id = ? AND id = ?",
                        FinBudgetService::mapItem, tenantId, budgetId, itemId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("预算项不存在：" + itemId));
    }

    private void insertItems(String tenantId, String budgetId, List<ItemRow> items,
                             Timestamp now) {
        for (ItemRow item : items) {
            jdbc.update("""
                    INSERT INTO fin_budget_item (id, tenant_id, budget_id, line_no, account_id,
                        account_code, account_name, legal_entity, department, cost_center, project,
                        period_no, amount, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, item.id(), tenantId, budgetId, item.lineNo(), item.accountId(),
                    item.accountCode(), item.accountName(), item.legalEntity(), item.department(),
                    item.costCenter(), item.project(), item.periodNo(), item.amount(), now, now);
        }
    }

    private Budget toBudget(BudgetRow row, boolean includeItems) {
        List<BudgetItem> items = includeItems ? itemRows(row.tenantId(), row.id()).stream()
                .map(item -> new BudgetItem(item.id(), item.lineNo(), item.accountCode(),
                        item.accountName(), item.legalEntity(), item.department(),
                        item.costCenter(), item.project(), item.periodNo(), item.amount()))
                .toList() : List.of();
        return new Budget(row.id(), row.budgetNo(), row.name(), row.fiscalYear(), row.periodType(),
                row.periodNo(), row.versionNo(), row.status(), row.currency(), row.totalAmount(),
                row.description(), row.createdBy(), row.createdByName(),
                FinSupport.iso(row.createdAt()), row.submittedBy(), row.submittedByName(),
                FinSupport.iso(row.submittedAt()), row.approvedBy(), row.approvedByName(),
                FinSupport.iso(row.approvedAt()), row.lockedBy(), row.lockedByName(),
                FinSupport.iso(row.lockedAt()), items, summaryOf(row.tenantId(), row.id()));
    }

    private BudgetSummary summaryOf(String tenantId, String budgetId) {
        BigDecimal budgetAmount = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_budget_item
                WHERE tenant_id = ? AND budget_id = ?
                """, BigDecimal.class, tenantId, budgetId);
        Map<String, Usage> usages = usagesOfBudget(tenantId, budgetId);
        BigDecimal committed = FinSupport.ZERO;
        BigDecimal actual = FinSupport.ZERO;
        for (Usage usage : usages.values()) {
            committed = FinSupport.sum(committed, usage.committed());
            actual = FinSupport.sum(actual, usage.actual());
        }
        BigDecimal total = FinSupport.money(budgetAmount);
        BigDecimal used = FinSupport.sum(committed, actual);
        Integer itemCount = jdbc.queryForObject("SELECT COUNT(*) FROM fin_budget_item"
                + " WHERE tenant_id = ? AND budget_id = ?", Integer.class, tenantId, budgetId);
        return new BudgetSummary(total, committed, actual, used,
                FinSupport.money(total.subtract(used)), rate(used, total),
                itemCount == null ? 0 : itemCount);
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "SUBMITTED", "APPROVED", "LOCKED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM fin_budget WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private Map<String, Integer> alertLevelCounts(String tenantId, String budgetId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String level : List.of("WARNING", "EXCEEDED")) {
            counts.put(level, 0);
        }
        if (budgetId == null || budgetId.isBlank()) {
            jdbc.query("SELECT level, COUNT(*) total FROM fin_budget_alert WHERE tenant_id = ?"
                    + " GROUP BY level", rs -> {
                counts.put(rs.getString("level"), rs.getInt("total"));
            }, tenantId);
        } else {
            jdbc.query("SELECT level, COUNT(*) total FROM fin_budget_alert"
                    + " WHERE tenant_id = ? AND budget_id = ? GROUP BY level", rs -> {
                counts.put(rs.getString("level"), rs.getInt("total"));
            }, tenantId, budgetId);
        }
        return counts;
    }

    private int openAlertCount(String tenantId, String budgetId) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM fin_budget_alert"
                + " WHERE tenant_id = ? AND budget_id = ? AND status = 'OPEN'", Integer.class,
                tenantId, budgetId);
        return count == null ? 0 : count;
    }

    private static void appendDimension(StringBuilder sql, List<Object> args, String column,
                                        String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        sql.append(" AND ").append(column).append(" = ?");
        args.add(value.trim());
    }

    private String dimension(String tenantId, String dimType, String code, String label) {
        if (code == null || code.isBlank()) {
            return null;
        }
        String normalized = code.trim();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_dimension
                WHERE tenant_id = ? AND dim_type = ? AND code = ? AND status = 'ACTIVE'
                """, Integer.class, tenantId, dimType, normalized);
        if (count == null || count == 0) {
            throw ApiException.unprocessable(label + "维度不存在：" + normalized);
        }
        return normalized;
    }

    private String nextBudgetNo(String tenantId, int fiscalYear) {
        String prefix = "BG-" + fiscalYear + "-";
        Integer count = jdbc.queryForObject("SELECT COUNT(DISTINCT budget_no) FROM fin_budget"
                + " WHERE tenant_id = ? AND budget_no LIKE ?", Integer.class, tenantId,
                prefix + "%");
        int sequence = (count == null ? 0 : count) + 1;
        return prefix + String.format("%04d", sequence);
    }

    private int nextVersion(String tenantId, String budgetNo) {
        Integer max = jdbc.queryForObject("SELECT COALESCE(MAX(version_no), 0) FROM fin_budget"
                + " WHERE tenant_id = ? AND budget_no = ?", Integer.class, tenantId, budgetNo);
        return (max == null ? 0 : max) + 1;
    }

    private static String normalizePeriodType(String value) {
        if (value == null || value.isBlank()) {
            return "ANNUAL";
        }
        String normalized = value.trim().toUpperCase();
        if (!PERIOD_TYPES.contains(normalized)) {
            throw ApiException.badRequest("预算模型取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizeStatus(String value) {
        String normalized = value.trim().toUpperCase();
        if (!Set.of("DRAFT", "SUBMITTED", "APPROVED", "LOCKED").contains(normalized)) {
            throw ApiException.badRequest("预算状态取值非法：" + value);
        }
        return normalized;
    }

    private static String normalizeExecutionType(String value) {
        if (value == null || value.isBlank()) {
            return "ACTUAL";
        }
        String normalized = value.trim().toUpperCase();
        if (!EXECUTION_TYPES.contains(normalized)) {
            throw ApiException.badRequest("执行类型取值非法：" + value);
        }
        return normalized;
    }

    private static String validateBudgetPeriod(String periodType, int fiscalYear, String value) {
        if (value == null || value.isBlank()) {
            if ("ANNUAL".equals(periodType)) {
                return String.valueOf(fiscalYear);
            }
            throw ApiException.badRequest("季度/月度预算必须指定预算期间");
        }
        String period = value.trim().toUpperCase();
        if ("ANNUAL".equals(periodType)) {
            if (!period.equals(String.valueOf(fiscalYear))) {
                throw ApiException.badRequest("年度预算期间必须为预算年度：" + fiscalYear);
            }
            return period;
        }
        Matcher matcher = "QUARTERLY".equals(periodType) ? QUARTER_PERIOD.matcher(period)
                : MONTH_PERIOD.matcher(period);
        if (!matcher.matches() || Integer.parseInt(matcher.group(1)) != fiscalYear) {
            throw ApiException.badRequest("预算期间与预算模型/年度不匹配：" + value);
        }
        return period;
    }

    private static String validateItemPeriod(String periodType, int fiscalYear, String value) {
        String period = requireText(value, "预算项期间").toUpperCase();
        Matcher matcher = "QUARTERLY".equals(periodType) ? QUARTER_PERIOD.matcher(period)
                : MONTH_PERIOD.matcher(period);
        if (!matcher.matches()) {
            throw ApiException.badRequest("预算项期间格式非法：" + value);
        }
        if (Integer.parseInt(matcher.group(1)) != fiscalYear) {
            throw ApiException.badRequest("预算项期间必须属于预算年度 " + fiscalYear + "：" + value);
        }
        if (!"QUARTERLY".equals(periodType)) {
            int month = Integer.parseInt(matcher.group(2));
            if (month < 1 || month > 12) {
                throw ApiException.badRequest("预算项月份非法：" + value);
            }
        }
        return period;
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
                TenantContext.userName(), TenantContext.clientId(), action, "fin_budget",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private BudgetAlert toAlert(BudgetAlert row) {
        return row;
    }

    private BudgetExecution toExecution(BudgetExecution row) {
        return row;
    }

    private static BudgetRow mapBudget(ResultSet rs, int index) throws SQLException {
        return new BudgetRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("budget_no"), rs.getString("name"), rs.getInt("fiscal_year"),
                rs.getString("period_type"), rs.getString("period_no"), rs.getInt("version_no"),
                rs.getString("status"), rs.getString("currency"), rs.getBigDecimal("total_amount"),
                rs.getString("description"), rs.getString("created_by"),
                rs.getString("created_by_name"), rs.getString("submitted_by"),
                rs.getString("submitted_by_name"), rs.getTimestamp("submitted_at"),
                rs.getString("approved_by"), rs.getString("approved_by_name"),
                rs.getTimestamp("approved_at"), rs.getString("locked_by"),
                rs.getString("locked_by_name"), rs.getTimestamp("locked_at"),
                rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));
    }

    private static ItemRow mapItem(ResultSet rs, int index) throws SQLException {
        return new ItemRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("budget_id"), rs.getInt("line_no"), rs.getString("account_id"),
                rs.getString("account_code"), rs.getString("account_name"),
                rs.getString("legal_entity"), rs.getString("department"),
                rs.getString("cost_center"), rs.getString("project"), rs.getString("period_no"),
                rs.getBigDecimal("amount"));
    }

    private static BudgetExecution mapExecution(ResultSet rs, int index) throws SQLException {
        return new BudgetExecution(rs.getString("id"), rs.getString("budget_id"),
                rs.getString("item_id"), rs.getString("execution_type"),
                rs.getString("period_no"), rs.getBigDecimal("amount"),
                rs.getString("business_type"), rs.getString("business_id"),
                rs.getString("business_no"), rs.getString("description"),
                FinSupport.iso(rs.getTimestamp("occurred_at")), rs.getString("created_by"),
                FinSupport.iso(rs.getTimestamp("created_at")));
    }

    private static BudgetAlert mapAlert(ResultSet rs, int index) throws SQLException {
        return new BudgetAlert(rs.getString("id"), rs.getString("budget_id"),
                rs.getString("budget_no"), rs.getString("item_id"),
                rs.getString("account_code"), rs.getString("period_no"), rs.getString("level"),
                rs.getBigDecimal("budget_amount"), rs.getBigDecimal("used_amount"),
                rs.getBigDecimal("usage_rate"), rs.getString("message"), rs.getString("status"),
                FinSupport.iso(rs.getTimestamp("created_at")));
    }
}

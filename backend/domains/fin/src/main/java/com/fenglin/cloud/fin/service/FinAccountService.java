package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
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

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.fin.dto.FinDtos.Account;
import com.fenglin.cloud.fin.dto.FinDtos.AccountNode;
import com.fenglin.cloud.fin.dto.FinDtos.AccountTree;
import com.fenglin.cloud.fin.dto.FinDtos.CreateAccountRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Currency;
import com.fenglin.cloud.fin.dto.FinDtos.Dimension;
import com.fenglin.cloud.fin.dto.FinDtos.ExchangeRate;
import com.fenglin.cloud.fin.dto.FinDtos.ExchangeRateRequest;
import com.fenglin.cloud.fin.dto.FinDtos.ExpenseCategoryMapping;
import com.fenglin.cloud.fin.dto.FinDtos.MetaOptions;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalance;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalancePage;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalanceRequest;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalanceUpsertRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Option;
import com.fenglin.cloud.fin.dto.FinDtos.Period;
import com.fenglin.cloud.fin.dto.FinDtos.UpdateAccountRequest;

/**
 * 科目表、币种与汇率、核算维度、期初余额与元数据。
 * 科目编码在同一租户内唯一；只有末级科目允许在凭证上使用。
 */
@Service
public class FinAccountService {

    static final Map<String, String> ACCOUNT_TYPES = new LinkedHashMap<>();
    static final Map<String, String> BALANCE_DIRECTIONS = new LinkedHashMap<>();
    static final Map<String, String> DIMENSION_LABELS = new LinkedHashMap<>();

    static {
        ACCOUNT_TYPES.put("ASSET", "资产");
        ACCOUNT_TYPES.put("LIABILITY", "负债");
        ACCOUNT_TYPES.put("EQUITY", "所有者权益");
        ACCOUNT_TYPES.put("COST", "成本");
        ACCOUNT_TYPES.put("REVENUE", "收入");
        ACCOUNT_TYPES.put("EXPENSE", "费用");

        BALANCE_DIRECTIONS.put("DEBIT", "借方");
        BALANCE_DIRECTIONS.put("CREDIT", "贷方");

        DIMENSION_LABELS.put("LEGAL_ENTITY", "法人");
        DIMENSION_LABELS.put("DEPARTMENT", "部门");
        DIMENSION_LABELS.put("COST_CENTER", "成本中心");
        DIMENSION_LABELS.put("PROJECT", "项目");
    }

    record AccountRow(String id, String tenantId, String code, String name, String parentId,
                      int level, String accountType, String balanceDirection, String auxiliaryDims,
                      String status, int sortOrder, Timestamp createdAt) {

        List<String> dimensions() {
            return FinSupport.dimensions(auxiliaryDims);
        }
    }

    private final JdbcTemplate jdbc;
    private final FinCalendar calendar;
    private final AuditClient auditClient;

    public FinAccountService(JdbcTemplate jdbc, FinCalendar calendar, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 科目

    /**
     * 处理相关数据，入参依次为检索关键字、账号、includeDisabled 入参。
     *
     * @param keyword 检索关键字
     *
     * @param accountType 账号
     *
     * @param includeDisabled includeDisabled 入参
     *
     * @return 相关数据
     */
    public AccountTree tree(String keyword, String accountType, Boolean includeDisabled) {
        String tenantId = FinSupport.requireTenant();
        List<AccountRow> rows = listRows(tenantId, keyword, accountType, includeDisabled);
        Map<String, List<AccountRow>> children = new LinkedHashMap<>();
        for (AccountRow row : rows) {
            children.computeIfAbsent(row.parentId() == null ? "" : row.parentId(),
                    key -> new ArrayList<>()).add(row);
        }
        List<AccountNode> roots = children.getOrDefault("", List.of()).stream()
                .map(row -> node(row, children))
                .toList();
        int leafCount = (int) rows.stream().filter(row -> !children.containsKey(row.id())).count();
        int maxLevel = rows.stream().mapToInt(AccountRow::level).max().orElse(0);
        return new AccountTree(tenantId, roots, rows.size(), leafCount, maxLevel);
    }

    /**
     * 处理相关数据，入参依次为检索关键字、账号、状态。
     *
     * @param keyword 检索关键字
     *
     * @param accountType 账号
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Account> accounts(String keyword, String accountType, String status) {
        String tenantId = FinSupport.requireTenant();
        List<AccountRow> rows = listRows(tenantId, keyword, accountType, null);
        List<Account> result = new ArrayList<>();
        for (AccountRow row : rows) {
            if (status != null && !status.isBlank() && !status.equalsIgnoreCase(row.status())) {
                continue;
            }
            result.add(toAccount(row));
        }
        return result;
    }

    /**
     * 创建账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @Transactional
    public Account createAccount(CreateAccountRequest request) {
        String tenantId = FinSupport.requireTenant();
        String code = request.code() == null ? "" : request.code().trim();
        if (!code.matches("[0-9]{4}([0-9]{2})?")) {
            throw ApiException.badRequest("科目编码必须为 4 位或 6 位数字");
        }
        String name = request.name() == null ? "" : request.name().trim();
        if (name.isEmpty()) {
            throw ApiException.badRequest("科目名称不能为空");
        }
        if (findRowByCode(tenantId, code).isPresent()) {
            throw ApiException.conflict("科目编码已存在：" + code);
        }
        AccountRow parent = null;
        int level = 1;
        if (request.parentId() != null && !request.parentId().isBlank()) {
            parent = requireRow(tenantId, request.parentId());
            level = parent.level() + 1;
        }
        String accountType = upper(request.accountType());
        if (accountType == null) {
            accountType = parent == null ? null : parent.accountType();
        }
        if (accountType == null || !ACCOUNT_TYPES.containsKey(accountType)) {
            throw ApiException.badRequest("科目类型非法：" + request.accountType());
        }
        String direction = upper(request.balanceDirection());
        if (direction == null) {
            direction = parent == null ? null : parent.balanceDirection();
        }
        if (direction == null || !BALANCE_DIRECTIONS.containsKey(direction)) {
            throw ApiException.badRequest("余额方向非法：" + request.balanceDirection());
        }
        List<String> dimensions = FinSupport.normalizeDimensions(request.auxiliaryDimensions());
        String id = FinSupport.id("acc");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO fin_account (id, tenant_id, code, name, parent_id, level_no,
                            account_type, balance_direction, auxiliary_dims, status, sort_order,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)
                        """,
                id, tenantId, code, name, parent == null ? null : parent.id(), level,
                accountType, direction, FinSupport.dimensionsCsv(dimensions),
                request.sortOrder() == null ? 0 : request.sortOrder(), now, now);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "FIN_ACCOUNT_CREATE",
                "fin_account", id, "SUCCESS", "新增会计科目 " + code + " " + name,
                null, null, Instant.now()));
        return toAccount(requireRow(tenantId, id));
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
    public Account updateAccount(String accountId, UpdateAccountRequest request) {
        String tenantId = FinSupport.requireTenant();
        AccountRow row = requireRow(tenantId, accountId);
        String name = request.name() == null || request.name().isBlank()
                ? row.name() : request.name().trim();
        String status = upper(request.status());
        if (status == null) {
            status = row.status();
        }
        if (!"ACTIVE".equals(status) && !"DISABLED".equals(status)) {
            throw ApiException.badRequest("科目状态非法：" + request.status());
        }
        List<String> dimensions = request.auxiliaryDimensions() == null
                ? row.dimensions()
                : FinSupport.normalizeDimensions(request.auxiliaryDimensions());
        int sortOrder = request.sortOrder() == null ? row.sortOrder() : request.sortOrder();
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE fin_account SET name = ?, status = ?, auxiliary_dims = ?, sort_order = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, status, FinSupport.dimensionsCsv(dimensions), sortOrder, now,
                tenantId, accountId);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "FIN_ACCOUNT_UPDATE",
                "fin_account", accountId, "SUCCESS",
                "更新会计科目 " + row.code() + " " + name + "，状态=" + status,
                null, null, Instant.now()));
        return toAccount(requireRow(tenantId, accountId));
    }

    AccountRow requireRow(String tenantId, String accountId) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, parent_id, level_no, account_type,
                               balance_direction, auxiliary_dims, status, sort_order, created_at
                        FROM fin_account WHERE tenant_id = ? AND id = ?
                        """, this::mapAccount, tenantId, accountId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("会计科目不存在：" + accountId));
    }

    Optional<AccountRow> findRowByCode(String tenantId, String code) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, parent_id, level_no, account_type,
                               balance_direction, auxiliary_dims, status, sort_order, created_at
                        FROM fin_account WHERE tenant_id = ? AND code = ?
                        """, this::mapAccount, tenantId, code).stream().findFirst();
    }

    /**
     * 凭证只能使用启用状态的末级科目。
     */
    AccountRow requirePostableAccount(String tenantId, String accountId, String accountCode) {
        AccountRow row;
        if (accountId != null && !accountId.isBlank()) {
            row = requireRow(tenantId, accountId);
        } else if (accountCode != null && !accountCode.isBlank()) {
            row = findRowByCode(tenantId, accountCode.trim())
                    .orElseThrow(() -> ApiException.unprocessable(
                            "会计科目不存在：" + accountCode));
        } else {
            throw ApiException.badRequest("分录必须指定会计科目");
        }
        if (!"ACTIVE".equals(row.status())) {
            throw ApiException.unprocessable("会计科目已停用：" + row.code() + " " + row.name());
        }
        Long childCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_account WHERE tenant_id = ? AND parent_id = ?
                """, Long.class, tenantId, row.id());
        if (childCount != null && childCount > 0) {
            throw ApiException.unprocessable("只能使用末级科目记账：" + row.code() + " " + row.name());
        }
        return row;
    }

    // ---------------------------------------------------------------- 币种与汇率

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Currency> currencies() {
        String tenantId = FinSupport.requireTenant();
        return jdbc.query("""
                        SELECT code, name, symbol, decimal_places, base_currency, status
                        FROM fin_currency WHERE tenant_id = ? ORDER BY base_currency DESC, code
                        """,
                (rs, index) -> new Currency(rs.getString("code"), rs.getString("name"),
                        rs.getString("symbol"), rs.getInt("decimal_places"),
                        rs.getBoolean("base_currency"), rs.getString("status")),
                tenantId);
    }

    /**
     * 处理相关数据，入参依次为fromCurrency 入参。
     *
     * @param fromCurrency fromCurrency 入参
     *
     * @return 相关数据
     */
    public List<ExchangeRate> exchangeRates(String fromCurrency) {
        String tenantId = FinSupport.requireTenant();
        if (fromCurrency == null || fromCurrency.isBlank()) {
            return jdbc.query("""
                            SELECT id, from_currency, to_currency, rate_date, rate
                            FROM fin_exchange_rate WHERE tenant_id = ?
                            ORDER BY rate_date DESC, from_currency
                            """,
                    (rs, index) -> new ExchangeRate(rs.getString("id"),
                            rs.getString("from_currency"), rs.getString("to_currency"),
                            rs.getDate("rate_date").toLocalDate().toString(),
                            rs.getBigDecimal("rate")),
                    tenantId);
        }
        return jdbc.query("""
                        SELECT id, from_currency, to_currency, rate_date, rate
                        FROM fin_exchange_rate WHERE tenant_id = ? AND from_currency = ?
                        ORDER BY rate_date DESC
                        """,
                (rs, index) -> new ExchangeRate(rs.getString("id"),
                        rs.getString("from_currency"), rs.getString("to_currency"),
                        rs.getDate("rate_date").toLocalDate().toString(),
                        rs.getBigDecimal("rate")),
                tenantId, fromCurrency.trim().toUpperCase());
    }

    /**
     * 新增速率，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 速率
     */
    @Transactional
    public ExchangeRate addExchangeRate(ExchangeRateRequest request) {
        String tenantId = FinSupport.requireTenant();
        String from = upper(request.fromCurrency());
        String to = upper(request.toCurrency());
        if (from == null || to == null) {
            throw ApiException.badRequest("币种不能为空");
        }
        if (from.equals(to)) {
            throw ApiException.badRequest("原币与目标币不能相同");
        }
        requireCurrency(tenantId, from);
        requireCurrency(tenantId, to);
        BigDecimal rate = FinSupport.decimal(request.rate(), "汇率");
        if (rate.compareTo(BigDecimal.ZERO) <= 0) {
            throw ApiException.badRequest("汇率必须大于 0");
        }
        LocalDate rateDate = FinSupport.date(request.rateDate(), "汇率日期");
        Timestamp now = Timestamp.from(Instant.now());
        Optional<String> existing = jdbc.query("""
                        SELECT id FROM fin_exchange_rate
                        WHERE tenant_id = ? AND from_currency = ? AND to_currency = ? AND rate_date = ?
                        """,
                (rs, index) -> rs.getString("id"), tenantId, from, to, rateDate)
                .stream().findFirst();
        String id = existing.orElseGet(() -> FinSupport.id("fx"));
        if (existing.isPresent()) {
            jdbc.update("""
                    UPDATE fin_exchange_rate SET rate = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, rate, now, tenantId, id);
        } else {
            jdbc.update("""
                    INSERT INTO fin_exchange_rate (id, tenant_id, from_currency, to_currency,
                        rate_date, rate, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, from, to, rateDate, rate, now, now);
        }
        return new ExchangeRate(id, from, to, rateDate.toString(), rate);
    }

    // ---------------------------------------------------------------- 核算维度

    /**
     * 处理相关数据，入参依次为类型。
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    public List<Dimension> dimensions(String type) {
        String tenantId = FinSupport.requireTenant();
        String resolved = upper(type);
        if (resolved != null && !FinSupport.DIMENSION_TYPES.contains(resolved)) {
            throw ApiException.badRequest("不支持的核算维度类型：" + type);
        }
        if (resolved == null) {
            return jdbc.query("""
                            SELECT id, dim_type, code, name, status FROM fin_dimension
                            WHERE tenant_id = ? ORDER BY dim_type, code
                            """,
                    (rs, index) -> new Dimension(rs.getString("id"), rs.getString("dim_type"),
                            rs.getString("code"), rs.getString("name"), rs.getString("status")),
                    tenantId);
        }
        return jdbc.query("""
                        SELECT id, dim_type, code, name, status FROM fin_dimension
                        WHERE tenant_id = ? AND dim_type = ? ORDER BY code
                        """,
                (rs, index) -> new Dimension(rs.getString("id"), rs.getString("dim_type"),
                        rs.getString("code"), rs.getString("name"), rs.getString("status")),
                tenantId, resolved);
    }

    // ---------------------------------------------------------------- 期初余额

    /**
     * 处理相关数据，入参依次为fiscalYear 入参。
     *
     * @param fiscalYear fiscalYear 入参
     *
     * @return 相关数据
     */
    public OpeningBalancePage openingBalances(Integer fiscalYear) {
        String tenantId = FinSupport.requireTenant();
        int year = fiscalYear == null ? 2026 : fiscalYear;
        List<OpeningBalance> items = jdbc.query("""
                        SELECT a.id, a.code, a.name, a.account_type, a.balance_direction,
                               COALESCE(ob.debit_amount, 0) debit_amount,
                               COALESCE(ob.credit_amount, 0) credit_amount
                        FROM fin_account a
                        LEFT JOIN fin_opening_balance ob ON ob.tenant_id = a.tenant_id
                            AND ob.account_id = a.id AND ob.fiscal_year = ?
                        WHERE a.tenant_id = ?
                          AND NOT EXISTS (SELECT 1 FROM fin_account c
                                          WHERE c.tenant_id = a.tenant_id AND c.parent_id = a.id)
                        ORDER BY a.code
                        """,
                (rs, index) -> new OpeningBalance(rs.getString("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("account_type"),
                        rs.getString("balance_direction"), rs.getBigDecimal("debit_amount"),
                        rs.getBigDecimal("credit_amount")),
                year, tenantId);
        BigDecimal totalDebit = items.stream().map(OpeningBalance::debitAmount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        BigDecimal totalCredit = items.stream().map(OpeningBalance::creditAmount)
                .reduce(FinSupport.ZERO, FinSupport::sum);
        return new OpeningBalancePage(year, items, totalDebit, totalCredit,
                totalDebit.compareTo(totalCredit) == 0);
    }

    /**
     * 保存相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OpeningBalancePage upsertOpeningBalances(OpeningBalanceUpsertRequest request) {
        String tenantId = FinSupport.requireTenant();
        int year = request.fiscalYear() == null ? 2026 : request.fiscalYear();
        if (request.items() == null || request.items().isEmpty()) {
            throw ApiException.badRequest("期初余额明细不能为空");
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (OpeningBalanceRequest item : request.items()) {
            AccountRow account = requirePostableAccount(tenantId, item.accountId(),
                    item.accountCode());
            BigDecimal debit = FinSupport.money(item.debitAmount());
            BigDecimal credit = FinSupport.money(item.creditAmount());
            if (debit.signum() < 0 || credit.signum() < 0) {
                throw ApiException.badRequest("期初余额不能为负数：" + account.code());
            }
            if (debit.signum() != 0 && credit.signum() != 0) {
                throw ApiException.badRequest("同一科目的期初余额不能同时有借方和贷方：" + account.code());
            }
            Optional<String> existing = jdbc.query("""
                            SELECT id FROM fin_opening_balance
                            WHERE tenant_id = ? AND fiscal_year = ? AND account_id = ?
                            """,
                    (rs, index) -> rs.getString("id"), tenantId, year, account.id())
                    .stream().findFirst();
            if (existing.isPresent()) {
                jdbc.update("""
                        UPDATE fin_opening_balance SET debit_amount = ?, credit_amount = ?,
                            updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, debit, credit, now, tenantId, existing.get());
            } else {
                jdbc.update("""
                        INSERT INTO fin_opening_balance (id, tenant_id, fiscal_year, account_id,
                            debit_amount, credit_amount, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, FinSupport.id("ob"), tenantId, year, account.id(), debit, credit,
                        now, now);
            }
        }
        OpeningBalancePage page = openingBalances(year);
        if (!page.balanced()) {
            throw ApiException.unprocessable("期初余额借贷合计不相等，借方=" + page.totalDebit()
                    + "，贷方=" + page.totalCredit());
        }
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "FIN_OPENING_BALANCE_UPSERT",
                "fin_opening_balance", String.valueOf(year), "SUCCESS",
                "维护 " + year + " 年期初余额，借方合计=" + page.totalDebit()
                        + "，贷方合计=" + page.totalCredit(), null, null, Instant.now()));
        return page;
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public MetaOptions metaOptions() {
        String tenantId = FinSupport.requireTenant();
        List<Period> periods = calendar.list(tenantId, null).stream()
                .map(row -> new Period(row.id(), row.year(), row.month(), row.periodNo(),
                        row.startDate().toString(), row.endDate().toString(), row.status(),
                        FinSupport.iso(row.closedAt()), row.closedBy()))
                .toList();
        return new MetaOptions(options(ACCOUNT_TYPES), options(BALANCE_DIRECTIONS),
                options(DIMENSION_LABELS),
                List.of(new Option("DRAFT", "草稿"), new Option("SUBMITTED", "待审核"),
                        new Option("REVIEWED", "已审核"), new Option("POSTED", "已记账"),
                        new Option("REVERSED", "已红冲")),
                List.of(new Option("MANUAL", "手工录入"), new Option("EXPENSE", "费用报销"),
                        new Option("PERIOD_CLOSE", "期末结转")),
                currencies(), dimensions(null), periods, expenseCategoryMappings(tenantId));
    }

    private List<ExpenseCategoryMapping> expenseCategoryMappings(String tenantId) {
        Map<String, String> labels = Map.of("TRAVEL", "差旅费", "MEAL", "业务招待费",
                "MEETING", "会议费", "EQUIPMENT", "办公设备费", "OTHER", "其他费用");
        return jdbc.query("""
                        SELECT m.category, ea.id expense_account_id, ea.code expense_account_code,
                               ea.name expense_account_name, pa.id payable_account_id,
                               pa.code payable_account_code, pa.name payable_account_name
                        FROM fin_expense_category_account m
                        JOIN fin_account ea ON ea.tenant_id = m.tenant_id
                            AND ea.id = m.expense_account_id
                        JOIN fin_account pa ON pa.tenant_id = m.tenant_id
                            AND pa.id = m.payable_account_id
                        WHERE m.tenant_id = ? ORDER BY m.category
                        """,
                (rs, index) -> new ExpenseCategoryMapping(rs.getString("category"),
                        labels.getOrDefault(rs.getString("category"), rs.getString("category")),
                        rs.getString("expense_account_id"), rs.getString("expense_account_code"),
                        rs.getString("expense_account_name"), rs.getString("payable_account_id"),
                        rs.getString("payable_account_code"),
                        rs.getString("payable_account_name")),
                tenantId);
    }

    private void requireCurrency(String tenantId, String code) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_currency WHERE tenant_id = ? AND code = ?
                """, Long.class, tenantId, code);
        if (count == null || count == 0) {
            throw ApiException.unprocessable("币种不存在：" + code);
        }
    }

    private static List<Option> options(Map<String, String> source) {
        return source.entrySet().stream()
                .map(entry -> new Option(entry.getKey(), entry.getValue()))
                .toList();
    }

    private List<AccountRow> listRows(String tenantId, String keyword, String accountType,
                                      Boolean includeDisabled) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, tenant_id, code, name, parent_id, level_no, account_type,
                       balance_direction, auxiliary_dims, status, sort_order, created_at
                FROM fin_account WHERE tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        String resolvedType = upper(accountType);
        if (resolvedType != null) {
            if (!ACCOUNT_TYPES.containsKey(resolvedType)) {
                throw ApiException.badRequest("科目类型非法：" + accountType);
            }
            sql.append(" AND account_type = ?");
            args.add(resolvedType);
        }
        if (!Boolean.TRUE.equals(includeDisabled)) {
            sql.append(" AND status = 'ACTIVE'");
        }
        sql.append(" ORDER BY sort_order, code");
        return jdbc.query(sql.toString(), this::mapAccount, args.toArray());
    }

    private AccountNode node(AccountRow row, Map<String, List<AccountRow>> children) {
        List<AccountNode> childNodes = children.getOrDefault(row.id(), List.of()).stream()
                .map(child -> node(child, children))
                .toList();
        return new AccountNode(row.id(), row.code(), row.name(), row.parentId(), row.level(),
                row.accountType(), ACCOUNT_TYPES.get(row.accountType()), row.balanceDirection(),
                row.dimensions(), childNodes.isEmpty(), row.status(), row.sortOrder(), childNodes);
    }

    private Account toAccount(AccountRow row) {
        Long childCount = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_account WHERE tenant_id = ? AND parent_id = ?
                """, Long.class, row.tenantId(), row.id());
        String parentName = row.parentId() == null ? null
                : jdbc.query("SELECT name FROM fin_account WHERE tenant_id = ? AND id = ?",
                        (rs, index) -> rs.getString("name"), row.tenantId(), row.parentId())
                .stream().findFirst().orElse(null);
        return new Account(row.id(), row.code(), row.name(), row.parentId(), parentName,
                row.level(), row.accountType(), ACCOUNT_TYPES.get(row.accountType()),
                row.balanceDirection(), row.dimensions(), childCount == null || childCount == 0,
                row.status(), row.sortOrder(), FinSupport.iso(row.createdAt()));
    }

    private AccountRow mapAccount(ResultSet rs, int index) throws SQLException {
        return new AccountRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("code"), rs.getString("name"), rs.getString("parent_id"),
                rs.getInt("level_no"), rs.getString("account_type"),
                rs.getString("balance_direction"), rs.getString("auxiliary_dims"),
                rs.getString("status"), rs.getInt("sort_order"), rs.getTimestamp("created_at"));
    }

    private static String upper(String value) {
        return value == null || value.isBlank() ? null : value.trim().toUpperCase();
    }

    static String accountTypeLabel(String type) {
        return ACCOUNT_TYPES.getOrDefault(type, type);
    }
}

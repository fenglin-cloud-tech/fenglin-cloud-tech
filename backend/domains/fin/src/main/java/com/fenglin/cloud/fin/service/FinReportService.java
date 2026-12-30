package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.fin.dto.FinDtos.BalanceSheet;
import com.fenglin.cloud.fin.dto.FinDtos.CashFlow;
import com.fenglin.cloud.fin.dto.FinDtos.CashFlowItem;
import com.fenglin.cloud.fin.dto.FinDtos.Ledger;
import com.fenglin.cloud.fin.dto.FinDtos.LedgerAccountRow;
import com.fenglin.cloud.fin.dto.FinDtos.LedgerEntry;
import com.fenglin.cloud.fin.dto.FinDtos.ProfitLoss;
import com.fenglin.cloud.fin.dto.FinDtos.ProfitLossLine;
import com.fenglin.cloud.fin.dto.FinDtos.ProfitLossSection;
import com.fenglin.cloud.fin.dto.FinDtos.StatementLine;
import com.fenglin.cloud.fin.dto.FinDtos.StatementSection;

/**
 * 财务报表：资产负债表、利润表、现金流量表（直接法简版）与科目余额表/明细账。
 * 所有取数均来自已记账凭证，保证账、证、表一致。
 */
@Service
public class FinReportService {

    private static final List<String> CASH_PREFIXES = List.of("1001", "1002", "1012");
    private static final BigDecimal TOLERANCE = new BigDecimal("0.0001");

    private final JdbcTemplate jdbc;
    private final FinCalendar calendar;
    /** 期初/发生额聚合缓存 TTL：默认 10s，可由 fl.fin.report.balance-cache-ttl-ms 调整（0=关闭）。 */
    private final long balanceCacheTtlMillis;
    private final Map<String, CachedBalances> balanceCache =
            new ConcurrentHashMap<>();
    /** 单飞锁：同一期间在 TTL 边界上只允许一个请求回源，避免缓存击穿把 PG CPU 打满。 */
    private final Map<String, Object> balanceLocks =
            new ConcurrentHashMap<>();
    private static final int BALANCE_CACHE_MAX_ENTRIES = 256;

    public FinReportService(JdbcTemplate jdbc, FinCalendar calendar) {
        this(jdbc, calendar, 10_000);
    }

    @Autowired
    public FinReportService(JdbcTemplate jdbc, FinCalendar calendar,
                            @Value(
                                    "${fl.fin.report.balance-cache-ttl-ms:10000}")
                            long balanceCacheTtlMillis) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.balanceCacheTtlMillis = Math.max(0, balanceCacheTtlMillis);
    }

    record AccountBalance(String id, String code, String name, String type, String direction,
                          BigDecimal openingDebit, BigDecimal openingCredit,
                          BigDecimal periodDebit, BigDecimal periodCredit,
                          BigDecimal yearDebit, BigDecimal yearCredit) {

        BigDecimal openingNet() {
            return openingDebit.subtract(openingCredit);
        }

        BigDecimal yearNet() {
            return openingNet().add(yearDebit).subtract(yearCredit);
        }

        BigDecimal periodNet() {
            return periodDebit.subtract(periodCredit);
        }
    }

    /**
     * 处理相关数据，入参依次为periodId 入参、periodNo 入参。
     *
     * @param periodId periodId 入参
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public BalanceSheet balanceSheet(String periodId, String periodNo) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.periodOf(tenantId, periodId, periodNo);
        List<AccountBalance> balances = balances(tenantId, period, true);

        List<StatementLine> assetLines = new ArrayList<>();
        List<StatementLine> liabilityLines = new ArrayList<>();
        List<StatementLine> equityLines = new ArrayList<>();
        BigDecimal totalAssets = FinSupport.ZERO;
        BigDecimal totalLiabilities = FinSupport.ZERO;
        BigDecimal totalEquity = FinSupport.ZERO;

        for (AccountBalance balance : balances) {
            BigDecimal net = balance.yearNet();
            switch (balance.type()) {
                case "ASSET" -> {
                    if (nonZero(net)) {
                        assetLines.add(new StatementLine(balance.code(), balance.name(), net));
                        totalAssets = FinSupport.sum(totalAssets, net);
                    }
                }
                case "LIABILITY" -> {
                    BigDecimal amount = net.negate();
                    if (nonZero(amount)) {
                        liabilityLines.add(new StatementLine(balance.code(), balance.name(), amount));
                        totalLiabilities = FinSupport.sum(totalLiabilities, amount);
                    }
                }
                case "EQUITY" -> {
                    BigDecimal amount = net.negate();
                    if (nonZero(amount)) {
                        equityLines.add(new StatementLine(balance.code(), balance.name(), amount));
                        totalEquity = FinSupport.sum(totalEquity, amount);
                    }
                }
                default -> {
                }
            }
        }

        BigDecimal unclosedProfit = unclosedProfit(balances);
        if (nonZero(unclosedProfit)) {
            equityLines.add(new StatementLine("PL", "未结转损益", unclosedProfit));
            totalEquity = FinSupport.sum(totalEquity, unclosedProfit);
        }
        BigDecimal totalLiabilitiesAndEquity = FinSupport.sum(totalLiabilities, totalEquity);
        boolean balanced = totalAssets.subtract(totalLiabilitiesAndEquity).abs()
                .compareTo(TOLERANCE) <= 0;

        List<StatementSection> sections = List.of(
                new StatementSection("ASSET", "资产", assetLines, totalAssets),
                new StatementSection("LIABILITY", "负债", liabilityLines, totalLiabilities),
                new StatementSection("EQUITY", "所有者权益", equityLines, totalEquity));
        return new BalanceSheet(period.id(), period.periodNo(), period.endDate().toString(),
                sections, totalAssets, totalLiabilities, totalEquity, unclosedProfit,
                totalLiabilitiesAndEquity, balanced);
    }

    /**
     * 处理相关数据，入参依次为periodId 入参、periodNo 入参。
     *
     * @param periodId periodId 入参
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public ProfitLoss profitLoss(String periodId, String periodNo) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.periodOf(tenantId, periodId, periodNo);
        List<AccountBalance> balances = balances(tenantId, period, false);

        List<ProfitLossLine> revenue = new ArrayList<>();
        List<ProfitLossLine> cost = new ArrayList<>();
        List<ProfitLossLine> expense = new ArrayList<>();
        BigDecimal currentRevenue = FinSupport.ZERO;
        BigDecimal currentCost = FinSupport.ZERO;
        BigDecimal currentExpense = FinSupport.ZERO;
        BigDecimal yearRevenue = FinSupport.ZERO;
        BigDecimal yearCost = FinSupport.ZERO;
        BigDecimal yearExpense = FinSupport.ZERO;

        for (AccountBalance balance : balances) {
            if ("REVENUE".equals(balance.type())) {
                BigDecimal current = balance.periodCredit().subtract(balance.periodDebit());
                BigDecimal year = balance.yearCredit().subtract(balance.yearDebit());
                if (nonZero(current) || nonZero(year)) {
                    revenue.add(new ProfitLossLine(balance.code(), balance.name(), current, year));
                }
                currentRevenue = FinSupport.sum(currentRevenue, current);
                yearRevenue = FinSupport.sum(yearRevenue, year);
            } else if ("EXPENSE".equals(balance.type())) {
                BigDecimal current = balance.periodDebit().subtract(balance.periodCredit());
                BigDecimal year = balance.yearDebit().subtract(balance.yearCredit());
                boolean operatingCost = balance.code().startsWith("6401");
                if (operatingCost) {
                    if (nonZero(current) || nonZero(year)) {
                        cost.add(new ProfitLossLine(balance.code(), balance.name(), current, year));
                    }
                    currentCost = FinSupport.sum(currentCost, current);
                    yearCost = FinSupport.sum(yearCost, year);
                } else {
                    if (nonZero(current) || nonZero(year)) {
                        expense.add(new ProfitLossLine(balance.code(), balance.name(), current, year));
                    }
                    currentExpense = FinSupport.sum(currentExpense, current);
                    yearExpense = FinSupport.sum(yearExpense, year);
                }
            }
        }

        BigDecimal currentProfit = currentRevenue.subtract(currentCost).subtract(currentExpense);
        BigDecimal yearProfit = yearRevenue.subtract(yearCost).subtract(yearExpense);
        List<ProfitLossSection> sections = List.of(
                new ProfitLossSection("REVENUE", "营业收入", revenue, currentRevenue, yearRevenue),
                new ProfitLossSection("COST", "营业成本", cost, currentCost, yearCost),
                new ProfitLossSection("EXPENSE", "期间费用", expense, currentExpense, yearExpense));
        return new ProfitLoss(period.id(), period.periodNo(), sections, currentRevenue,
                currentCost, currentExpense, FinSupport.money(currentProfit), yearRevenue,
                yearCost, yearExpense, FinSupport.money(yearProfit));
    }

    /**
     * 处理相关数据，入参依次为periodId 入参、periodNo 入参。
     *
     * @param periodId periodId 入参
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public CashFlow cashFlow(String periodId, String periodNo) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.periodOf(tenantId, periodId, periodNo);
        String yearStart = period.year() + "-01";

        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT v.id AS voucher_id, a.code AS account_code,
                       l.debit_amount, l.credit_amount
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                JOIN fin_account a ON a.tenant_id = l.tenant_id AND a.id = l.account_id
                WHERE v.tenant_id = ? AND v.period_no = ? AND v.status = 'POSTED'
                """, tenantId, period.periodNo());

        Map<String, CashMovement> movements = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            String voucherId = String.valueOf(row.get("voucher_id"));
            CashMovement movement = movements.computeIfAbsent(voucherId,
                    key -> new CashMovement());
            String code = String.valueOf(row.get("account_code"));
            BigDecimal debit = FinSupport.money((BigDecimal) row.get("debit_amount"));
            BigDecimal credit = FinSupport.money((BigDecimal) row.get("credit_amount"));
            if (isCash(code)) {
                movement.inflow = movement.inflow.add(debit);
                movement.outflow = movement.outflow.add(credit);
                movement.hasCash = true;
            } else if (code.startsWith("1601") || code.startsWith("1602")
                    || code.startsWith("1701")) {
                movement.investing = true;
            } else if (code.startsWith("2001") || code.startsWith("2501")
                    || code.startsWith("4001") || code.startsWith("4002")
                    || code.startsWith("4103")) {
                movement.financing = true;
            }
        }

        BigDecimal operatingIn = FinSupport.ZERO;
        BigDecimal operatingOut = FinSupport.ZERO;
        BigDecimal investingIn = FinSupport.ZERO;
        BigDecimal investingOut = FinSupport.ZERO;
        BigDecimal financingIn = FinSupport.ZERO;
        BigDecimal financingOut = FinSupport.ZERO;
        for (CashMovement movement : movements.values()) {
            if (!movement.hasCash) {
                continue;
            }
            if (movement.investing) {
                investingIn = investingIn.add(movement.inflow);
                investingOut = investingOut.add(movement.outflow);
            } else if (movement.financing) {
                financingIn = financingIn.add(movement.inflow);
                financingOut = financingOut.add(movement.outflow);
            } else {
                operatingIn = operatingIn.add(movement.inflow);
                operatingOut = operatingOut.add(movement.outflow);
            }
        }
        operatingIn = FinSupport.money(operatingIn);
        operatingOut = FinSupport.money(operatingOut);
        investingIn = FinSupport.money(investingIn);
        investingOut = FinSupport.money(investingOut);
        financingIn = FinSupport.money(financingIn);
        financingOut = FinSupport.money(financingOut);

        BigDecimal operatingNet = operatingIn.subtract(operatingOut);
        BigDecimal investingNet = investingIn.subtract(investingOut);
        BigDecimal financingNet = financingIn.subtract(financingOut);
        BigDecimal netIncrease = operatingNet.add(investingNet).add(financingNet);

        BigDecimal openingCash = cashBalance(tenantId, yearStart, period.periodNo(), false);
        BigDecimal closingCash = cashBalance(tenantId, yearStart, period.periodNo(), true);
        boolean reconciled = openingCash.add(netIncrease).subtract(closingCash).abs()
                .compareTo(TOLERANCE) <= 0;

        List<CashFlowItem> operating = List.of(
                new CashFlowItem("OPERATING_IN", "经营活动现金流入", operatingIn),
                new CashFlowItem("OPERATING_OUT", "经营活动现金流出", operatingOut));
        List<CashFlowItem> investing = List.of(
                new CashFlowItem("INVESTING_IN", "投资活动现金流入", investingIn),
                new CashFlowItem("INVESTING_OUT", "投资活动现金流出", investingOut));
        List<CashFlowItem> financing = List.of(
                new CashFlowItem("FINANCING_IN", "筹资活动现金流入", financingIn),
                new CashFlowItem("FINANCING_OUT", "筹资活动现金流出", financingOut));
        return new CashFlow(period.id(), period.periodNo(), operating, investing, financing,
                operatingNet, investingNet, financingNet, netIncrease, openingCash, closingCash,
                reconciled);
    }

    /**
     * 处理相关数据，入参依次为periodId 入参、periodNo 入参、账号。
     *
     * @param periodId periodId 入参
     *
     * @param periodNo periodNo 入参
     *
     * @param accountId 账号
     *
     * @return 相关数据
     */
    public Ledger ledger(String periodId, String periodNo, String accountId) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.periodOf(tenantId, periodId, periodNo);
        List<AccountBalance> balances = balances(tenantId, period, true);

        List<LedgerAccountRow> accounts = new ArrayList<>();
        BigDecimal totalOpeningDebit = FinSupport.ZERO;
        BigDecimal totalOpeningCredit = FinSupport.ZERO;
        BigDecimal totalPeriodDebit = FinSupport.ZERO;
        BigDecimal totalPeriodCredit = FinSupport.ZERO;
        BigDecimal totalClosingDebit = FinSupport.ZERO;
        BigDecimal totalClosingCredit = FinSupport.ZERO;
        for (AccountBalance balance : balances) {
            BigDecimal opening = balance.openingNet();
            BigDecimal closing = balance.yearNet();
            if (!nonZero(opening) && !nonZero(balance.periodDebit())
                    && !nonZero(balance.periodCredit()) && !nonZero(closing)) {
                continue;
            }
            BigDecimal openingDebit = opening.signum() >= 0 ? opening : FinSupport.ZERO;
            BigDecimal openingCredit = opening.signum() < 0 ? opening.negate() : FinSupport.ZERO;
            BigDecimal closingDebit = closing.signum() >= 0 ? closing : FinSupport.ZERO;
            BigDecimal closingCredit = closing.signum() < 0 ? closing.negate() : FinSupport.ZERO;
            accounts.add(new LedgerAccountRow(balance.id(), balance.code(), balance.name(),
                    balance.type(), balance.direction(), openingDebit, openingCredit,
                    balance.periodDebit(), balance.periodCredit(), closingDebit, closingCredit));
            totalOpeningDebit = FinSupport.sum(totalOpeningDebit, openingDebit);
            totalOpeningCredit = FinSupport.sum(totalOpeningCredit, openingCredit);
            totalPeriodDebit = FinSupport.sum(totalPeriodDebit, balance.periodDebit());
            totalPeriodCredit = FinSupport.sum(totalPeriodCredit, balance.periodCredit());
            totalClosingDebit = FinSupport.sum(totalClosingDebit, closingDebit);
            totalClosingCredit = FinSupport.sum(totalClosingCredit, closingCredit);
        }
        boolean balanced = totalPeriodDebit.subtract(totalPeriodCredit).abs()
                .compareTo(TOLERANCE) <= 0;

        String resolvedAccountId = accountId == null || accountId.isBlank() ? null : accountId.trim();
        List<LedgerEntry> entries = resolvedAccountId == null
                ? List.of() : ledgerEntries(tenantId, period, resolvedAccountId);
        return new Ledger(period.id(), period.periodNo(), resolvedAccountId, accounts,
                totalOpeningDebit, totalOpeningCredit, totalPeriodDebit, totalPeriodCredit,
                totalClosingDebit, totalClosingCredit, balanced, entries, entries.size());
    }

    private List<LedgerEntry> ledgerEntries(String tenantId, FinCalendar.PeriodRow period,
                                            String accountId) {
        AccountBalance balance = balances(tenantId, period, true).stream()
                .filter(item -> item.id().equals(accountId))
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("会计科目不存在：" + accountId));
        BigDecimal running = balance.openingNet();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT v.id, v.voucher_no, v.voucher_date, COALESCE(l.summary, v.summary) summary,
                       l.debit_amount, l.credit_amount
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                WHERE v.tenant_id = ? AND v.period_no = ? AND v.status = 'POSTED'
                  AND l.account_id = ?
                ORDER BY v.voucher_date, v.voucher_no, l.line_no
                """, tenantId, period.periodNo(), accountId);
        List<LedgerEntry> entries = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            BigDecimal debit = FinSupport.money((BigDecimal) row.get("debit_amount"));
            BigDecimal credit = FinSupport.money((BigDecimal) row.get("credit_amount"));
            running = running.add(debit).subtract(credit);
            entries.add(new LedgerEntry(String.valueOf(row.get("id")),
                    String.valueOf(row.get("voucher_no")),
                    String.valueOf(row.get("voucher_date")),
                    row.get("summary") == null ? "" : String.valueOf(row.get("summary")),
                    debit, credit, FinSupport.money(running),
                    running.signum() >= 0 ? "DEBIT" : "CREDIT"));
        }
        return entries;
    }

    /**
     * 科目余额聚合（带「期初余额 + 发生额」缓存）。
     *
     * <p>压测证据（docs/perf/10 §4.3）：资产负债表每次请求都要把本年度全部已记账凭证行
     * （2 万凭证 / 4 万分录）重新聚合一次，50 VU 下 P95 704ms、100/200 VU 尾延迟 13s。
     * 报表不需要毫秒级强一致，因此按「租户 + 年度 + 期间 + 是否含结转」缓存聚合结果，
     * 并用 {@code MAX(fin_voucher.updated_at)} 作为数据版本：
     * 任何凭证新增/审核/记账/冲销都会改变版本，缓存立即失效（比手工在 10 个写入方法里
     * 挂失效钩子更可靠），TTL 默认 10s，0 表示关闭缓存。TTL 只限制无写入场景的驻留时间，
     * 正确性由版本键保证；同一期间的回源用单飞锁串行化，避免到期瞬间几十个请求同时聚合
     * （50 VU 实测的 606ms 尾延迟正是缓存击穿，而不是查询本身慢）。</p>
     */
    private List<AccountBalance> balances(String tenantId, FinCalendar.PeriodRow period,
                                          boolean includeClosingVouchers) {
        if (balanceCacheTtlMillis <= 0) {
            return loadBalances(tenantId, period, includeClosingVouchers);
        }
        String key = tenantId + "|" + period.year() + "|" + period.periodNo()
                + "|" + includeClosingVouchers;
        long version = voucherVersion(tenantId);
        CachedBalances cached = balanceCache.get(key);
        if (cached != null && cached.expiresAt() > System.currentTimeMillis()
                && cached.version() == version) {
            return cached.rows();
        }
        if (balanceLocks.size() >= BALANCE_CACHE_MAX_ENTRIES) {
            balanceLocks.clear();
        }
        Object lock = balanceLocks.computeIfAbsent(key, ignored -> new Object());
        synchronized (lock) {
            long now = System.currentTimeMillis();
            CachedBalances again = balanceCache.get(key);
            if (again != null && again.expiresAt() > now && again.version() == version) {
                return again.rows();
            }
            List<AccountBalance> rows = loadBalances(tenantId, period, includeClosingVouchers);
            if (balanceCache.size() >= BALANCE_CACHE_MAX_ENTRIES) {
                balanceCache.clear();
            }
            balanceCache.put(key, new CachedBalances(version, now + balanceCacheTtlMillis, rows));
            return rows;
        }
    }

    /** 数据版本：本租户凭证最后更新时间（毫秒），走 (tenant_id, updated_at) 索引，单次索引查找。 */
    private long voucherVersion(String tenantId) {
        Timestamp max = jdbc.queryForObject(
                "SELECT MAX(updated_at) FROM fin_voucher WHERE tenant_id = ?",
                Timestamp.class, tenantId);
        return max == null ? 0L : max.toInstant().toEpochMilli();
    }

    private List<AccountBalance> loadBalances(String tenantId, FinCalendar.PeriodRow period,
                                              boolean includeClosingVouchers) {
        String yearStart = period.year() + "-01";
        String closingFilter = includeClosingVouchers
                ? "" : "AND v.source <> 'PERIOD_CLOSE'";
        String sql = """
                SELECT a.id, a.code, a.name, a.account_type, a.balance_direction,
                       COALESCE(ob.debit_amount, 0) AS opening_debit,
                       COALESCE(ob.credit_amount, 0) AS opening_credit,
                       COALESCE(agg.period_debit, 0) AS period_debit,
                       COALESCE(agg.period_credit, 0) AS period_credit,
                       COALESCE(agg.year_debit, 0) AS year_debit,
                       COALESCE(agg.year_credit, 0) AS year_credit
                FROM fin_account a
                LEFT JOIN fin_opening_balance ob ON ob.tenant_id = a.tenant_id
                    AND ob.account_id = a.id AND ob.fiscal_year = ?
                LEFT JOIN (SELECT l.account_id,
                                  SUM(l.debit_amount) FILTER (WHERE v.period_no = ?) AS period_debit,
                                  SUM(l.credit_amount) FILTER (WHERE v.period_no = ?) AS period_credit,
                                  SUM(l.debit_amount) AS year_debit,
                                  SUM(l.credit_amount) AS year_credit
                           FROM fin_voucher_line l
                           JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                           WHERE v.tenant_id = ? AND v.status = 'POSTED' %s
                             AND v.period_no >= ? AND v.period_no <= ?
                           GROUP BY l.account_id) agg ON agg.account_id = a.id
                WHERE a.tenant_id = ?
                  AND NOT EXISTS (SELECT 1 FROM fin_account c
                                  WHERE c.tenant_id = a.tenant_id AND c.parent_id = a.id)
                ORDER BY a.code
                """.formatted(closingFilter);
        return jdbc.query(sql, this::mapBalance, period.year(),
                period.periodNo(), period.periodNo(),
                tenantId, yearStart, period.periodNo(), tenantId);
    }

    private BigDecimal unclosedProfit(List<AccountBalance> balances) {
        BigDecimal revenue = FinSupport.ZERO;
        BigDecimal expense = FinSupport.ZERO;
        for (AccountBalance balance : balances) {
            if ("REVENUE".equals(balance.type())) {
                revenue = FinSupport.sum(revenue,
                        balance.yearCredit().subtract(balance.yearDebit()));
            } else if ("EXPENSE".equals(balance.type())) {
                expense = FinSupport.sum(expense,
                        balance.yearDebit().subtract(balance.yearCredit()));
            }
        }
        return FinSupport.money(revenue.subtract(expense));
    }

    private BigDecimal cashBalance(String tenantId, String yearStart, String periodNo,
                                   boolean includePeriod) {
        String range = includePeriod
                ? "v.period_no >= ? AND v.period_no <= ?"
                : "v.period_no >= ? AND v.period_no < ?";
        BigDecimal movement = jdbc.queryForObject("""
                SELECT COALESCE(SUM(l.debit_amount - l.credit_amount), 0)
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                JOIN fin_account a ON a.tenant_id = l.tenant_id AND a.id = l.account_id
                WHERE v.tenant_id = ? AND v.status = 'POSTED' AND %s
                  AND (a.code LIKE '1001%%' OR a.code LIKE '1002%%' OR a.code LIKE '1012%%')
                """.formatted(range), BigDecimal.class, tenantId, yearStart, periodNo);
        BigDecimal opening = jdbc.queryForObject("""
                SELECT COALESCE(SUM(ob.debit_amount - ob.credit_amount), 0)
                FROM fin_opening_balance ob
                JOIN fin_account a ON a.tenant_id = ob.tenant_id AND a.id = ob.account_id
                WHERE ob.tenant_id = ? AND ob.fiscal_year = ?
                  AND (a.code LIKE '1001%%' OR a.code LIKE '1002%%' OR a.code LIKE '1012%%')
                """, BigDecimal.class, tenantId, Integer.parseInt(yearStart.substring(0, 4)));
        return FinSupport.money((movement == null ? FinSupport.ZERO : movement)
                .add(opening == null ? FinSupport.ZERO : opening));
    }

    private AccountBalance mapBalance(ResultSet rs, int index) throws SQLException {
        return new AccountBalance(rs.getString("id"), rs.getString("code"), rs.getString("name"),
                rs.getString("account_type"), rs.getString("balance_direction"),
                FinSupport.money(rs.getBigDecimal("opening_debit")),
                FinSupport.money(rs.getBigDecimal("opening_credit")),
                FinSupport.money(rs.getBigDecimal("period_debit")),
                FinSupport.money(rs.getBigDecimal("period_credit")),
                FinSupport.money(rs.getBigDecimal("year_debit")),
                FinSupport.money(rs.getBigDecimal("year_credit")));
    }

    private static boolean nonZero(BigDecimal value) {
        return value != null && value.abs().compareTo(TOLERANCE) > 0;
    }

    private static boolean isCash(String code) {
        return CASH_PREFIXES.stream().anyMatch(code::startsWith);
    }

    private static final class CashMovement {
        private BigDecimal inflow = FinSupport.ZERO;
        private BigDecimal outflow = FinSupport.ZERO;
        private boolean hasCash;
        private boolean investing;
        private boolean financing;
    }

    /** 余额聚合缓存条目：数据版本 + 过期时间 + 不可变结果。 */
    private record CachedBalances(long version, long expiresAt, List<AccountBalance> rows) {
    }
}

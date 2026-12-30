package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;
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
import com.fenglin.cloud.fin.dto.FinDtos.Period;
import com.fenglin.cloud.fin.dto.FinDtos.PeriodCloseRequest;
import com.fenglin.cloud.fin.dto.FinDtos.PeriodCloseResult;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.event.FinTopics;
import com.fenglin.cloud.fin.service.FinVoucherService.LineRow;

/**
 * 会计期间与期末处理：期间列表、试算平衡校验、结转损益、月结关账。
 *
 * <p>关账前置条件：本期间不存在未记账凭证，且全账套借贷平衡；
 * 关账时自动结转本期损益至本年利润（4103），关账后禁止再记账。</p>
 */
@Service
public class FinPeriodService {

    private static final String PROFIT_ACCOUNT_CODE = "4103";

    private final JdbcTemplate jdbc;
    private final FinCalendar calendar;
    private final FinVoucherService voucherService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public FinPeriodService(JdbcTemplate jdbc, FinCalendar calendar,
                            FinVoucherService voucherService,
                            DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.calendar = calendar;
        this.voucherService = voucherService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 查询列表相关数据，入参依次为年度。
     *
     * @param year 年度
     *
     * @return 相关数据
     */
    public List<Period> list(Integer year) {
        String tenantId = FinSupport.requireTenant();
        Map<String, PeriodStats> stats = periodStats(tenantId);
        return calendar.list(tenantId, year).stream()
                .map(row -> toPeriod(row, stats.getOrDefault(row.id(), PeriodStats.EMPTY)))
                .toList();
    }

    /**
     * 查询列表相关数据，入参依次为租户标识、年度。
     *
     * @param tenantId 租户标识
     *
     * @param year 年度
     *
     * @return 相关数据
     */
    public List<Period> list(String tenantId, Integer year) {
        return calendar.list(tenantId, year).stream().map(this::toPeriod).toList();
    }

    /**
     * 处理相关数据，入参依次为periodId 入参。
     *
     * @param periodId periodId 入参
     *
     * @return 相关数据
     */
    public Period period(String periodId) {
        String tenantId = FinSupport.requireTenant();
        return toPeriod(calendar.requireById(tenantId, periodId));
    }

    /**
     * 关闭相关数据，入参依次为periodId 入参、请求体。
     *
     * @param periodId periodId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PeriodCloseResult close(String periodId, PeriodCloseRequest request) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.requireById(tenantId, periodId);
        if ("CLOSED".equals(period.status())) {
            throw ApiException.conflict("会计期间 " + period.periodNo() + " 已关账");
        }

        Integer unposted = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher
                WHERE tenant_id = ? AND period_id = ?
                  AND status IN ('DRAFT', 'SUBMITTED', 'REVIEWED')
                """, Integer.class, tenantId, periodId);
        if (unposted != null && unposted > 0) {
            throw ApiException.conflict("本期存在 " + unposted + " 张未记账凭证，请先完成审核记账");
        }

        BigDecimal[] totals = trialBalanceTotals(tenantId, period.periodNo());
        if (totals[0].compareTo(totals[1]) != 0) {
            throw ApiException.conflict("试算不平衡：借方合计=" + totals[0]
                    + "，贷方合计=" + totals[1] + "，禁止关账");
        }

        List<LineRow> closingLines = closingLines(tenantId, period);
        BigDecimal periodProfit = periodProfit(tenantId, period.periodNo());
        Voucher closingVoucher = null;
        if (!closingLines.isEmpty()) {
            closingVoucher = voucherService.createClosingVoucher(tenantId, period,
                    "期末结转损益 " + period.periodNo(), closingLines);
        }

        Timestamp now = Timestamp.from(Instant.now());
        String operator = FinSupport.operatorId();
        calendar.markClosed(tenantId, periodId, operator, now);
        FinCalendar.PeriodRow closed = calendar.requireById(tenantId, periodId);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("periodId", closed.id());
        payload.put("periodNo", closed.periodNo());
        payload.put("year", closed.year());
        payload.put("month", closed.month());
        payload.put("tenantId", tenantId);
        payload.put("closedBy", operator);
        payload.put("closedAt", FinSupport.iso(now));
        payload.put("closingVoucherId", closingVoucher == null ? null : closingVoucher.id());
        payload.put("closingVoucherNo", closingVoucher == null ? null : closingVoucher.voucherNo());
        payload.put("periodProfit", periodProfit);
        eventPublisher.publish(FinTopics.PERIOD_CLOSED, FinTopics.PERIOD_CLOSED, payload);

        String comment = request == null || request.comment() == null
                ? "" : request.comment().trim();
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "FIN_PERIOD_CLOSE",
                "fin_period", periodId, "SUCCESS",
                "关账期间 " + closed.periodNo() + "，本期损益=" + periodProfit
                        + (closingVoucher == null ? "，无需结转" : "，结转凭证=" + closingVoucher.voucherNo())
                        + (comment.isEmpty() ? "" : "，备注：" + comment),
                null, null, Instant.now()));
        return new PeriodCloseResult(toPeriod(closed), closingVoucher,
                closingVoucher != null, periodProfit, totals[0], totals[1]);
    }

    /**
     * 本期损益类科目发生额生成的结转分录。
     */
    List<LineRow> closingLines(String tenantId, FinCalendar.PeriodRow period) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT a.id, a.code, a.name, a.account_type,
                       COALESCE(SUM(l.debit_amount), 0) AS period_debit,
                       COALESCE(SUM(l.credit_amount), 0) AS period_credit
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                JOIN fin_account a ON a.tenant_id = l.tenant_id AND a.id = l.account_id
                WHERE v.tenant_id = ? AND v.period_no = ? AND v.status = 'POSTED'
                  AND a.account_type IN ('REVENUE', 'EXPENSE')
                GROUP BY a.id, a.code, a.name, a.account_type
                ORDER BY a.code
                """, tenantId, period.periodNo());

        List<LineRow> lines = new ArrayList<>();
        BigDecimal debitTotal = FinSupport.ZERO;
        BigDecimal creditTotal = FinSupport.ZERO;
        for (Map<String, Object> row : rows) {
            String type = String.valueOf(row.get("account_type"));
            BigDecimal debit = FinSupport.money((BigDecimal) row.get("period_debit"));
            BigDecimal credit = FinSupport.money((BigDecimal) row.get("period_credit"));
            String summary = "结转" + period.periodNo() + "损益";
            String accountId = String.valueOf(row.get("id"));
            String code = String.valueOf(row.get("code"));
            String name = String.valueOf(row.get("name"));
            if ("REVENUE".equals(type)) {
                BigDecimal net = credit.subtract(debit);
                if (net.signum() == 0) {
                    continue;
                }
                BigDecimal lineDebit = net.signum() > 0 ? net : net.negate();
                BigDecimal lineCredit = net.signum() > 0 ? FinSupport.ZERO : net.negate();
                lines.add(new LineRow(FinSupport.id("vln"), accountId, code, name, summary,
                        lineDebit, lineCredit, null, null, null, null));
                debitTotal = FinSupport.sum(debitTotal, lineDebit);
                creditTotal = FinSupport.sum(creditTotal, lineCredit);
            } else {
                BigDecimal net = debit.subtract(credit);
                if (net.signum() == 0) {
                    continue;
                }
                BigDecimal lineCredit = net.signum() > 0 ? net : net.negate();
                BigDecimal lineDebit = net.signum() > 0 ? FinSupport.ZERO : net.negate();
                lines.add(new LineRow(FinSupport.id("vln"), accountId, code, name, summary,
                        lineDebit, lineCredit, null, null, null, null));
                debitTotal = FinSupport.sum(debitTotal, lineDebit);
                creditTotal = FinSupport.sum(creditTotal, lineCredit);
            }
        }
        if (lines.isEmpty()) {
            return lines;
        }
        BigDecimal difference = debitTotal.subtract(creditTotal);
        if (difference.signum() != 0) {
            FinAccountService.AccountRow profit = profitAccount(tenantId);
            lines.add(new LineRow(FinSupport.id("vln"), profit.id(), profit.code(), profit.name(),
                    "结转本期损益", difference.signum() < 0 ? difference.negate() : FinSupport.ZERO,
                    difference.signum() > 0 ? difference : FinSupport.ZERO,
                    null, null, null, null));
        }
        return lines;
    }

    private FinAccountService.AccountRow profitAccount(String tenantId) {
        return jdbc.query("""
                        SELECT id, tenant_id, code, name, parent_id, level_no, account_type,
                               balance_direction, auxiliary_dims, status, sort_order, created_at
                        FROM fin_account WHERE tenant_id = ? AND code = ?
                        """, (rs, index) -> new FinAccountService.AccountRow(rs.getString("id"),
                        rs.getString("tenant_id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("parent_id"), rs.getInt("level_no"),
                        rs.getString("account_type"), rs.getString("balance_direction"),
                        rs.getString("auxiliary_dims"), rs.getString("status"),
                        rs.getInt("sort_order"), rs.getTimestamp("created_at")),
                tenantId, PROFIT_ACCOUNT_CODE).stream().findFirst()
                .orElseThrow(() -> ApiException.unprocessable("缺少本年利润科目 "
                        + PROFIT_ACCOUNT_CODE + "，无法结转损益"));
    }

    BigDecimal periodProfit(String tenantId, String periodNo) {
        return jdbc.queryForObject("""
                SELECT COALESCE(SUM(l.credit_amount - l.debit_amount), 0)
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                JOIN fin_account a ON a.tenant_id = l.tenant_id AND a.id = l.account_id
                WHERE v.tenant_id = ? AND v.period_no = ? AND v.status = 'POSTED'
                  AND a.account_type IN ('REVENUE', 'EXPENSE')
                """, BigDecimal.class, tenantId, periodNo);
    }

    BigDecimal[] trialBalanceTotals(String tenantId, String periodNo) {
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT COALESCE(SUM(l.debit_amount), 0) AS total_debit,
                       COALESCE(SUM(l.credit_amount), 0) AS total_credit
                FROM fin_voucher_line l
                JOIN fin_voucher v ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                WHERE v.tenant_id = ? AND v.period_no = ? AND v.status = 'POSTED'
                """, tenantId, periodNo);
        return new BigDecimal[]{
                FinSupport.money((BigDecimal) totals.get("total_debit")),
                FinSupport.money((BigDecimal) totals.get("total_credit"))};
    }

    /**
     * 反关账：撤销关账时生成的结转凭证（置为 REVERSED，报表仅取 POSTED 故自动剔除），
     * 期间恢复为 OPEN。需 fin:period:close 权限并写入审计。
     */
    @Transactional
    public Period reopen(String periodId, PeriodCloseRequest request) {
        String tenantId = FinSupport.requireTenant();
        FinCalendar.PeriodRow period = calendar.requireById(tenantId, periodId);
        if (!"CLOSED".equals(period.status())) {
            throw ApiException.conflict("会计期间 " + period.periodNo() + " 未关账，无需反关账");
        }
        Timestamp now = Timestamp.from(Instant.now());
        List<String> closingVouchers = jdbc.query("""
                SELECT id FROM fin_voucher
                WHERE tenant_id = ? AND period_id = ? AND source = 'PERIOD_CLOSE' AND status = 'POSTED'
                """, (rs, index) -> rs.getString("id"), tenantId, periodId);
        for (String voucherId : closingVouchers) {
            jdbc.update("""
                    UPDATE fin_voucher SET status = 'REVERSED', reversed_by = ?, reversed_by_name = ?,
                        reversed_at = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'POSTED'
                    """, FinSupport.operatorId(), FinSupport.operatorName(), now, now,
                    tenantId, voucherId);
        }
        calendar.markOpen(tenantId, periodId, now);
        FinCalendar.PeriodRow reopened = calendar.requireById(tenantId, periodId);
        String comment = request == null || request.comment() == null
                ? "" : request.comment().trim();
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "FIN_PERIOD_REOPEN",
                "fin_period", periodId, "SUCCESS",
                "反关账期间 " + reopened.periodNo()
                        + (closingVouchers.isEmpty() ? "，无结转凭证需要撤销"
                        : "，撤销结转凭证 " + closingVouchers.size() + " 张")
                        + (comment.isEmpty() ? "" : "，备注：" + comment),
                null, null, Instant.now()));
        return toPeriod(reopened);
    }

    /**
     * 期间列表统计口径：凭证数、待审核/草稿数、已记账借贷合计，用于期间管理页与关账前检查。
     */
    private Map<String, PeriodStats> periodStats(String tenantId) {
        Map<String, PeriodStats> stats = new LinkedHashMap<>();
        jdbc.query("""
                SELECT period_id,
                       COUNT(*) AS voucher_count,
                       SUM(CASE WHEN status = 'SUBMITTED' THEN 1 ELSE 0 END) AS pending_count,
                       SUM(CASE WHEN status = 'DRAFT' THEN 1 ELSE 0 END) AS draft_count,
                       SUM(CASE WHEN status = 'POSTED' THEN total_debit ELSE 0 END) AS debit_total,
                       SUM(CASE WHEN status = 'POSTED' THEN total_credit ELSE 0 END) AS credit_total
                FROM fin_voucher WHERE tenant_id = ?
                GROUP BY period_id
                """, rs -> {
            stats.put(rs.getString("period_id"), new PeriodStats(rs.getInt("voucher_count"),
                    rs.getInt("pending_count"), rs.getInt("draft_count"),
                    FinSupport.money(rs.getBigDecimal("debit_total")),
                    FinSupport.money(rs.getBigDecimal("credit_total"))));
        }, tenantId);
        return stats;
    }

    private Period toPeriod(FinCalendar.PeriodRow row) {
        return toPeriod(row, PeriodStats.EMPTY);
    }

    private Period toPeriod(FinCalendar.PeriodRow row, PeriodStats stats) {
        boolean balanced = stats.debitTotal().compareTo(stats.creditTotal()) == 0;
        return new Period(row.id(), row.year(), row.month(), row.periodNo(),
                row.startDate().toString(), row.endDate().toString(), row.status(),
                FinSupport.iso(row.closedAt()), row.closedBy(), stats.voucherCount(),
                stats.pendingCount(), stats.draftCount(), stats.debitTotal(),
                stats.creditTotal(), balanced);
    }

    record PeriodStats(int voucherCount, int pendingCount, int draftCount,
                       BigDecimal debitTotal, BigDecimal creditTotal) {

        static final PeriodStats EMPTY = new PeriodStats(0, 0, 0, FinSupport.ZERO, FinSupport.ZERO);
    }

}

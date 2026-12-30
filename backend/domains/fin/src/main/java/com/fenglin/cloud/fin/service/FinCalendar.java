package com.fenglin.cloud.fin.service;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 会计期间日历：期间查询与凭证归属期间解析。
 *
 * <p>关账后不允许在已关账期间新增或记账；跨期业务（如报销审批）按期间规则
 * 自动落入之后最早的开放期间，并在凭证上标记 cross_period。</p>
 */
@Component
class FinCalendar {

    private final JdbcTemplate jdbc;

    FinCalendar(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    record PeriodRow(String id, String tenantId, int year, int month, String periodNo,
                     LocalDate startDate, LocalDate endDate, String status, Timestamp closedAt,
                     String closedBy) {
    }

    record PostingPeriod(PeriodRow period, PeriodRow original, boolean adjusted) {
    }

    List<PeriodRow> list(String tenantId, Integer year) {
        if (year == null) {
            return jdbc.query("""
                    SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                           status, closed_at, closed_by
                    FROM fin_period WHERE tenant_id = ?
                    ORDER BY year_no, month_no
                    """, this::map, tenantId);
        }
        return jdbc.query("""
                SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                       status, closed_at, closed_by
                FROM fin_period WHERE tenant_id = ? AND year_no = ?
                ORDER BY month_no
                """, this::map, tenantId, year);
    }

    Optional<PeriodRow> findById(String tenantId, String periodId) {
        return jdbc.query("""
                SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                       status, closed_at, closed_by
                FROM fin_period WHERE tenant_id = ? AND id = ?
                """, this::map, tenantId, periodId).stream().findFirst();
    }

    Optional<PeriodRow> findByPeriodNo(String tenantId, String periodNo) {
        return jdbc.query("""
                SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                       status, closed_at, closed_by
                FROM fin_period WHERE tenant_id = ? AND period_no = ?
                """, this::map, tenantId, periodNo).stream().findFirst();
    }

    Optional<PeriodRow> findByDate(String tenantId, LocalDate date) {
        return jdbc.query("""
                SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                       status, closed_at, closed_by
                FROM fin_period WHERE tenant_id = ? AND start_date <= ? AND end_date >= ?
                """, this::map, tenantId, date, date).stream().findFirst();
    }

    PeriodRow requireById(String tenantId, String periodId) {
        return findById(tenantId, periodId)
                .orElseThrow(() -> ApiException.notFound("会计期间不存在：" + periodId));
    }

    /**
     * 手工凭证必须显式落在开放期间，不做跨期调整。
     */
    PeriodRow requireOpenPeriod(String tenantId, String periodId, String periodNo,
                                LocalDate voucherDate) {
        PeriodRow period;
        if (periodId != null && !periodId.isBlank()) {
            period = requireById(tenantId, periodId);
        } else if (periodNo != null && !periodNo.isBlank()) {
            period = findByPeriodNo(tenantId, periodNo)
                    .orElseThrow(() -> ApiException.notFound("会计期间不存在：" + periodNo));
        } else {
            period = findByDate(tenantId, voucherDate)
                    .orElseThrow(() -> ApiException.unprocessable(
                            "未找到 " + voucherDate + " 对应的会计期间，请先维护会计期间"));
        }
        if ("CLOSED".equals(period.status())) {
            throw ApiException.unprocessable("会计期间 " + period.periodNo() + " 已关账，禁止录入或记账");
        }
        return period;
    }

    /**
     * 业务事件驱动的凭证：目标期间已关账时，按期间规则落到之后最早的开放期间。
     */
    PostingPeriod resolveForEvent(String tenantId, LocalDate businessDate) {
        PeriodRow target = findByDate(tenantId, businessDate)
                .orElseThrow(() -> ApiException.unprocessable(
                        "未找到 " + businessDate + " 对应的会计期间，无法生成凭证"));
        if ("OPEN".equals(target.status())) {
            return new PostingPeriod(target, target, false);
        }
        PeriodRow next = jdbc.query("""
                        SELECT id, tenant_id, year_no, month_no, period_no, start_date, end_date,
                               status, closed_at, closed_by
                        FROM fin_period
                        WHERE tenant_id = ? AND start_date > ? AND status = 'OPEN'
                        ORDER BY start_date
                        LIMIT 1
                        """, this::map, tenantId, target.endDate()).stream().findFirst()
                .orElseThrow(() -> ApiException.unprocessable(
                        "会计期间 " + target.periodNo() + " 已关账，且无后续开放期间可承接跨期业务"));
        return new PostingPeriod(next, target, true);
    }

    PeriodRow defaultPeriod(String tenantId) {
        List<PeriodRow> periods = list(tenantId, null);
        if (periods.isEmpty()) {
            throw ApiException.unprocessable("尚未配置会计期间");
        }
        List<PeriodRow> open = periods.stream()
                .filter(period -> "OPEN".equals(period.status()))
                .toList();
        return open.isEmpty() ? periods.get(periods.size() - 1) : open.get(open.size() - 1);
    }

    PeriodRow periodOf(String tenantId, String periodId, String periodNo) {
        if (periodId != null && !periodId.isBlank()) {
            return requireById(tenantId, periodId);
        }
        if (periodNo != null && !periodNo.isBlank()) {
            return findByPeriodNo(tenantId, periodNo)
                    .orElseThrow(() -> ApiException.notFound("会计期间不存在：" + periodNo));
        }
        return defaultPeriod(tenantId);
    }

    void markClosed(String tenantId, String periodId, String closedBy, Timestamp closedAt) {
        int updated = jdbc.update("""
                UPDATE fin_period SET status = 'CLOSED', closed_at = ?, closed_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'OPEN'
                """, closedAt, closedBy, closedAt, tenantId, periodId);
        if (updated == 0) {
            throw ApiException.conflict("该会计期间已关账，请刷新后重试");
        }
    }

    void markOpen(String tenantId, String periodId, Timestamp updatedAt) {
        int updated = jdbc.update("""
                UPDATE fin_period SET status = 'OPEN', closed_at = NULL, closed_by = NULL,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'CLOSED'
                """, updatedAt, tenantId, periodId);
        if (updated == 0) {
            throw ApiException.conflict("该会计期间未关账，请刷新后重试");
        }
    }

    private PeriodRow map(ResultSet rs, int index) throws SQLException {
        Date start = rs.getDate("start_date");
        Date end = rs.getDate("end_date");
        return new PeriodRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getInt("year_no"), rs.getInt("month_no"), rs.getString("period_no"),
                start == null ? null : start.toLocalDate(), end == null ? null : end.toLocalDate(),
                rs.getString("status"), rs.getTimestamp("closed_at"), rs.getString("closed_by"));
    }
}

package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.eam.dao.EamRepository;
import com.fenglin.cloud.eam.dto.EamDtos.Overview;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewCategory;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewDepartment;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewDepreciation;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewInventory;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewMovement;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewStatus;
import com.fenglin.cloud.eam.dto.EamDtos.OverviewTotals;

/**
 * 固定资产总览：台账规模、原值净值、当期折旧、分类与部门结构、状态分布与最近变更。
 *
 * <p>本月折旧额直接复用 {@link EamDepreciationService#preview(String)} 的试算结果，
 * 保证总览与「折旧计提」页的金额口径一致。</p>
 */
@Service
public class EamOverviewService {

    private static final List<String> STATUS_ORDER =
            List.of("IDLE", "IN_USE", "BORROWED", "REPAIRING", "LOST", "DISPOSED");

    private final JdbcTemplate jdbc;
    private final EamDepreciationService depreciationService;

    public EamOverviewService(JdbcTemplate jdbc, EamDepreciationService depreciationService) {
        this.jdbc = jdbc;
        this.depreciationService = depreciationService;
    }

    /**
     * 处理相关数据，入参依次为期间。
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public Overview overview(String period) {
        String tenantId = EamSupport.requireTenant();
        YearMonth month = period == null || period.isBlank()
                ? YearMonth.now() : EamSupport.period(period);
        String periodNo = month.toString();
        OverviewTotals totals = totals(tenantId, periodNo);
        List<OverviewCategory> byCategory = byCategory(tenantId, totals.originalValue());
        List<OverviewDepartment> byDepartment = byDepartment(tenantId);
        List<OverviewStatus> byStatus = byStatus(tenantId, totals.count());
        boolean posted = count("SELECT COUNT(*) FROM eam_depreciation_run"
                + " WHERE tenant_id = ? AND period_no = ?", tenantId, periodNo) > 0;
        int activePlans = count("SELECT COUNT(*) FROM eam_inventory_plan"
                + " WHERE tenant_id = ? AND status = 'IN_PROGRESS'", tenantId);
        int pendingTasks = count("""
                SELECT COUNT(*) FROM eam_inventory_task t
                JOIN eam_inventory_plan p ON p.id = t.plan_id AND p.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND p.status = 'IN_PROGRESS' AND t.result = 'PENDING'
                """, tenantId);
        return new Overview(periodNo, totals, byCategory, byDepartment, byStatus,
                movements(tenantId), new OverviewDepreciation(posted),
                new OverviewInventory(activePlans, pendingTasks));
    }

    private OverviewTotals totals(String tenantId, String periodNo) {
        return jdbc.query("""
                SELECT COUNT(*) AS total, COALESCE(SUM(original_cost), 0) AS original_value,
                       COALESCE(SUM(net_value), 0) AS net_value,
                       COALESCE(SUM(accumulated_depreciation), 0) AS accumulated
                FROM eam_asset WHERE tenant_id = ?
                """, rs -> rs.next() ? new OverviewTotals(rs.getInt("total"),
                EamSupport.money(rs.getBigDecimal("original_value")),
                EamSupport.money(rs.getBigDecimal("net_value")),
                EamSupport.money(rs.getBigDecimal("accumulated")),
                monthlyDepreciation(tenantId, periodNo),
                statusCount(tenantId, "IDLE"), statusCount(tenantId, "REPAIRING"),
                statusCount(tenantId, "BORROWED"), statusCount(tenantId, "LOST"),
                statusCount(tenantId, "DISPOSED")) : emptyTotals(), tenantId);
    }

    /** 当期折旧额：已计提取批次金额，未计提取试算金额，保证与折旧页口径一致。 */
    private BigDecimal monthlyDepreciation(String tenantId, String periodNo) {
        List<BigDecimal> posted = jdbc.query("""
                        SELECT total_amount FROM eam_depreciation_run
                        WHERE tenant_id = ? AND period_no = ?
                        """, (rs, index) -> rs.getBigDecimal("total_amount"), tenantId, periodNo);
        if (!posted.isEmpty()) {
            return EamSupport.money(posted.get(0));
        }
        BigDecimal preview = depreciationService.preview(periodNo).totalAmount();
        return preview == null ? EamSupport.ZERO : EamSupport.money(preview);
    }

    private OverviewTotals emptyTotals() {
        return new OverviewTotals(0, EamSupport.ZERO, EamSupport.ZERO, EamSupport.ZERO,
                EamSupport.ZERO, 0, 0, 0, 0, 0);
    }

    private List<OverviewCategory> byCategory(String tenantId, BigDecimal total) {
        return jdbc.query("""
                SELECT category_id, category_name, COUNT(*) AS total,
                       COALESCE(SUM(original_cost), 0) AS original_value,
                       COALESCE(SUM(net_value), 0) AS net_value
                FROM eam_asset WHERE tenant_id = ? AND category_id IS NOT NULL
                GROUP BY category_id, category_name
                ORDER BY SUM(original_cost) DESC
                """, (rs, index) -> new OverviewCategory(rs.getString("category_id"),
                rs.getString("category_name"), rs.getInt("total"),
                EamSupport.money(rs.getBigDecimal("original_value")),
                EamSupport.money(rs.getBigDecimal("net_value")),
                ratio(rs.getBigDecimal("original_value"), total)), tenantId);
    }

    private List<OverviewDepartment> byDepartment(String tenantId) {
        return jdbc.query("""
                SELECT department_id, department_name, COUNT(*) AS total,
                       COALESCE(SUM(original_cost), 0) AS original_value,
                       COALESCE(SUM(net_value), 0) AS net_value
                FROM eam_asset WHERE tenant_id = ? AND department_id IS NOT NULL
                GROUP BY department_id, department_name
                ORDER BY SUM(net_value) DESC
                """, (rs, index) -> new OverviewDepartment(rs.getString("department_id"),
                rs.getString("department_name"), rs.getInt("total"),
                EamSupport.money(rs.getBigDecimal("original_value")),
                EamSupport.money(rs.getBigDecimal("net_value"))), tenantId);
    }

    private List<OverviewStatus> byStatus(String tenantId, int assetCount) {
        List<OverviewStatus> result = new ArrayList<>();
        for (String status : STATUS_ORDER) {
            int count = statusCount(tenantId, status);
            BigDecimal ratio = assetCount == 0 ? EamSupport.ZERO
                    : BigDecimal.valueOf(count).divide(BigDecimal.valueOf(assetCount), 4,
                    RoundingMode.HALF_UP);
            result.add(new OverviewStatus(status, EamSupport.statusLabel(status), count, ratio));
        }
        return result;
    }

    private List<OverviewMovement> movements(String tenantId) {
        return jdbc.query("""
                SELECT e.id, e.asset_id, a.asset_no, a.name AS asset_name, e.event_type,
                       e.event_date, e.operator, e.remark, e.created_at
                FROM eam_asset_event e
                JOIN eam_asset a ON a.id = e.asset_id AND a.tenant_id = e.tenant_id
                WHERE e.tenant_id = ?
                ORDER BY e.created_at DESC, e.event_date DESC
                LIMIT 8
                """, (rs, index) -> new OverviewMovement(rs.getString("id"),
                rs.getString("asset_id"), rs.getString("asset_no"), rs.getString("asset_name"),
                EamRepository.localDateText(rs.getObject("event_date", LocalDate.class)),
                rs.getString("event_type"),
                EamSupport.eventLabel(rs.getString("event_type")), rs.getString("operator"),
                rs.getString("remark")), tenantId);
    }

    private int statusCount(String tenantId, String status) {
        return count("SELECT COUNT(*) FROM eam_asset WHERE tenant_id = ? AND status = ?",
                tenantId, status);
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private BigDecimal ratio(BigDecimal value, BigDecimal total) {
        if (value == null || total == null || total.signum() <= 0) {
            return EamSupport.ZERO;
        }
        return value.divide(total, 4, RoundingMode.HALF_UP);
    }
}

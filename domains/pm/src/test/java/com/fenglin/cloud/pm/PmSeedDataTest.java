package com.fenglin.cloud.pm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 种子数据：双租户覆盖立项（草稿/待审批/已审批）、章程、WBS、任务、里程碑与依赖、
 * 基线、资源计划、预算、工时（已审批/待审批/已驳回）、人工/费用/采购成本、
 * 里程碑与完工百分比收入、开票计划、问题/风险与变更请求。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:pm_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class PmSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversAllPmUnitsForBothTenants() {
        assertEquals(6, count("SELECT COUNT(*) FROM pm_project"));
        assertEquals(4, count("SELECT COUNT(*) FROM pm_project_charter"));
        assertEquals(8, count("SELECT COUNT(*) FROM pm_wbs_node"));
        assertEquals(8, count("SELECT COUNT(*) FROM pm_task"));
        assertEquals(6, count("SELECT COUNT(*) FROM pm_milestone"));
        assertEquals(2, count("SELECT COUNT(*) FROM pm_dependency"));
        assertEquals(1, count("SELECT COUNT(*) FROM pm_baseline"));
        assertEquals(5, count("SELECT COUNT(*) FROM pm_baseline_item"));
        assertEquals(3, count("SELECT COUNT(*) FROM pm_resource_plan"));
        assertEquals(6, count("SELECT COUNT(*) FROM pm_project_budget"));
        assertEquals(4, count("SELECT COUNT(*) FROM pm_timesheet"));
        assertEquals(12, count("SELECT COUNT(*) FROM pm_timesheet_entry"));
        assertEquals(5, count("SELECT COUNT(*) FROM pm_cost_entry"));
        assertEquals(3, count("SELECT COUNT(*) FROM pm_revenue"));
        assertEquals(5, count("SELECT COUNT(*) FROM pm_invoice_plan"));
        assertEquals(3, count("SELECT COUNT(*) FROM pm_issue"));
        assertEquals(3, count("SELECT COUNT(*) FROM pm_change_request"));

        assertEquals(1, count("SELECT COUNT(*) FROM pm_project WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'DRAFT'"));
        assertEquals(1, count("SELECT COUNT(*) FROM pm_project WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'PENDING'"));
        assertEquals(2, count("SELECT COUNT(*) FROM pm_project WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'APPROVED'"));

        assertEquals(1, count("SELECT COUNT(*) FROM pm_task WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'DONE'"));
        assertEquals(2, count("SELECT COUNT(*) FROM pm_task WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'IN_PROGRESS'"));
        assertEquals(1, count("SELECT COUNT(*) FROM pm_task WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'BLOCKED'"));

        assertEquals(1, count("SELECT COUNT(*) FROM pm_timesheet WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'APPROVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM pm_timesheet WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'SUBMITTED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM pm_timesheet WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'REJECTED'"));

        assertEquals(2, count("SELECT COUNT(*) FROM pm_milestone WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'REACHED'"));

        BigDecimal costTotal = jdbc.queryForObject("""
                SELECT SUM(amount) FROM pm_cost_entry
                WHERE tenant_id = 'tnt_demo' AND project_id = 'pm_demo_001'
                """, BigDecimal.class);
        assertEquals(0, new BigDecimal("30000.00").compareTo(costTotal));

        BigDecimal revenueTotal = jdbc.queryForObject("""
                SELECT SUM(amount) FROM pm_revenue
                WHERE tenant_id = 'tnt_demo' AND project_id = 'pm_demo_001'
                """, BigDecimal.class);
        assertEquals(0, new BigDecimal("180000.00").compareTo(revenueTotal));

        BigDecimal timesheetLabor = jdbc.queryForObject("""
                SELECT SUM(labor_cost) FROM pm_timesheet
                WHERE tenant_id = 'tnt_demo' AND status = 'APPROVED'
                """, BigDecimal.class);
        assertEquals(0, new BigDecimal("10000.00").compareTo(timesheetLabor));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

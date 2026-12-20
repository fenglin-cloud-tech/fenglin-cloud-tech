package com.fenglin.cloud.oac;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 行政服务种子数据：双租户覆盖用车、访客门禁、用品领用、订餐餐补、宿舍分配、
 * 行政费用与报销归集、服务目录与工单全状态。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:oac_admin_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class OacAdminSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversVehicleVisitorAndSupplyUnits() {
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_vehicle"));
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_driver"));
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_vehicle_request"));
        assertEquals(3, count("SELECT COUNT(*) FROM oac_admin_vehicle_request"
                + " WHERE tenant_id = 'tnt_demo'"));
        for (String status : new String[]{"PENDING", "DISPATCHED", "RETURNED"}) {
            assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_vehicle_request"
                    + " WHERE tenant_id = 'tnt_demo' AND status = '" + status + "'"), status);
        }
        assertEquals(0, new BigDecimal("160.5").compareTo(jdbc.queryForObject(
                "SELECT distance FROM oac_admin_vehicle_request WHERE id = 'vr_demo_003'",
                BigDecimal.class)));

        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_visitor"));
        assertEquals(2, count("SELECT COUNT(*) FROM oac_admin_visitor"
                + " WHERE eam_visit_id IS NOT NULL"));
        assertEquals(3, count("SELECT COUNT(*) FROM oac_admin_access_pass"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_access_pass"
                + " WHERE status = 'REVOKED'"));

        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_supply_item"));
        assertEquals(3, count("SELECT COUNT(*) FROM oac_admin_supply_request"));
        assertEquals(5, count("SELECT COUNT(*) FROM oac_admin_supply_request_line"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_supply_issue"));
        assertEquals(2, count("SELECT COUNT(*) FROM oac_admin_supply_request_line"
                + " WHERE issued_quantity > 0"));
        assertEquals(5, count("SELECT COUNT(*) FROM oac_admin_supply_request_line"
                + " WHERE scm_stock_ref IS NOT NULL"));
        assertEquals(0, new BigDecimal("210.00").compareTo(jdbc.queryForObject(
                "SELECT total_amount FROM oac_admin_supply_request WHERE id = 'sreq_demo_002'",
                BigDecimal.class)));
    }

    @Test
    void seedCoversMealDormExpenseAndTicketUnits() {
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_meal_menu"));
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_meal_order"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_meal_order"
                + " WHERE status = 'CONSUMED'"));
        assertEquals(3, count("SELECT COUNT(*) FROM oac_admin_meal_subsidy"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_meal_subsidy"
                + " WHERE status = 'PENDING'"));

        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_dorm_room"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_dorm_room"
                + " WHERE status = 'FULL'"));
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_dorm_assignment"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_dorm_assignment"
                + " WHERE status = 'CHECKED_OUT'"));

        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_expense"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_expense"
                + " WHERE status = 'APPROVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_expense"
                + " WHERE status = 'DRAFT'"));
        assertEquals(2, count("SELECT COUNT(*) FROM oac_admin_expense_claim"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_expense_claim"
                + " WHERE expense_report_id IS NOT NULL"));

        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_service_catalog"));
        assertEquals(4, count("SELECT COUNT(*) FROM oac_admin_ticket"));
        assertEquals(3, count("SELECT COUNT(*) FROM oac_admin_ticket"
                + " WHERE tenant_id = 'tnt_demo'"));
        assertEquals(1, count("SELECT COUNT(*) FROM oac_admin_ticket"
                + " WHERE status = 'COMPLETED'"));
        assertEquals(7, count("SELECT COUNT(*) FROM oac_admin_ticket_log"));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

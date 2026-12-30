package com.fenglin.cloud.crm;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 售后服务与渠道经销种子数据：双租户覆盖工单全状态、SLA 超时与升级、备件领用、
 * 服务合同与保养计划、经销商准入状态、渠道政策与价格、返利规则与结算、
 * 渠道订单与渠道库存上报。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_service_channel_seed;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class CrmServiceChannelSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversServiceUnitForBothTenants() {
        assertEquals(5, count("SELECT COUNT(*) FROM crm_service_engineer"));
        assertEquals(4, count("SELECT COUNT(*) FROM crm_service_contract"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_service_maintenance_plan"));
        assertEquals(9, count("SELECT COUNT(*) FROM crm_service_request"));
        assertEquals(8, count("SELECT COUNT(*) FROM crm_service_request_log"));
        assertEquals(4, count("SELECT COUNT(*) FROM crm_service_part_usage"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_service_follow_up"));

        assertEquals(7, count("SELECT COUNT(*) FROM crm_service_request"
                + " WHERE tenant_id = 'tnt_demo'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_service_request"
                + " WHERE tenant_id = 'tnt_second'"));
        for (String status : new String[]{"NEW", "ASSIGNED", "IN_PROGRESS", "COMPLETED",
                "FOLLOW_UP", "CLOSED", "CANCELLED"}) {
            assertEquals(1, count("SELECT COUNT(*) FROM crm_service_request"
                    + " WHERE tenant_id = 'tnt_demo' AND status = '" + status + "'"), status);
        }
        assertEquals(1, count("SELECT COUNT(*) FROM crm_service_request"
                + " WHERE response_breached = TRUE"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_service_request"
                + " WHERE escalation_level > 0"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_service_part_usage"
                + " WHERE stock_ref IS NOT NULL"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_service_part_usage"
                + " WHERE status = 'ISSUED'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_service_request"
                + " WHERE tenant_id = 'tnt_demo' AND satisfaction_score IS NOT NULL"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_service_follow_up"
                + " WHERE satisfaction_score >= 4"));
    }

    @Test
    void seedCoversChannelUnitForBothTenants() {
        assertEquals(6, count("SELECT COUNT(*) FROM crm_channel_dealer"));
        assertEquals(4, count("SELECT COUNT(*) FROM crm_channel_policy"));
        assertEquals(7, count("SELECT COUNT(*) FROM crm_channel_policy_price"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_channel_rebate_rule"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_channel_rebate_settlement"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_channel_order"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_channel_inventory_report"));

        assertEquals(4, count("SELECT COUNT(*) FROM crm_channel_dealer"
                + " WHERE tenant_id = 'tnt_demo'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_channel_dealer"
                + " WHERE tenant_id = 'tnt_second'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_channel_dealer"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'ACTIVE'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_dealer"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'PENDING'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_dealer"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'SUSPENDED'"));

        assertEquals(2, count("SELECT COUNT(*) FROM crm_channel_policy_price"
                + " WHERE policy_id = 'pol_demo_001'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_channel_rebate_settlement"
                + " WHERE status = 'SETTLED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_rebate_settlement"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'DRAFT'"));

        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'SUBMITTED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'CONFIRMED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'CLOSED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_channel_order"
                + " WHERE tenant_id = 'tnt_demo' AND status = 'CANCELLED'"));

        assertEquals(0, new BigDecimal("8000.00").compareTo(
                jdbc.queryForObject("SELECT rebate_amount FROM crm_channel_rebate_settlement"
                        + " WHERE id = 'rs_second_001'", BigDecimal.class)));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

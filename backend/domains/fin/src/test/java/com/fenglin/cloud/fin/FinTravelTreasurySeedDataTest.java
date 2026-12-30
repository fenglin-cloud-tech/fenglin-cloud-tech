package com.fenglin.cloud.fin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 商旅、资金与合并演示种子：差旅单、协议价与预订、银行账户与资金计划、票据、
 * 集团主体与内部交易、已完成合并批次（含抵消分录与合并报表行）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_travel_treasury_seed;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class FinTravelTreasurySeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void travelTreasuryAndConsolidationSeedsAreLoaded() {
        assertEquals(5, count("fin_travel_standard"));
        assertEquals(2, count("fin_travel_request"));
        assertEquals(5, count("fin_travel_agreement"));
        assertEquals(3, count("fin_travel_booking"));
        assertEquals(1, countRows("SELECT COUNT(*) FROM fin_travel_request"
                + " WHERE status = 'APPROVED'"));

        assertEquals(3, count("fin_bank_account"));
        assertEquals(2, count("fin_fund_plan"));
        assertEquals(6, count("fin_fund_plan_item"));
        assertEquals(1, count("fin_payment_instruction"));
        assertEquals(1, count("fin_cash_pool"));
        assertEquals(2, count("fin_cash_pool_member"));
        assertEquals(2, count("fin_bill"));

        assertEquals(3, count("fin_group_entity"));
        assertTrue(countRows("SELECT COUNT(*) FROM fin_entity_figure") >= 36);
        assertEquals(3, count("fin_internal_transaction"));
        assertEquals(1, count("fin_consolidation_run"));
        assertEquals(2, count("fin_elimination_entry"));
        assertEquals(22, count("fin_consolidation_statement"));
    }

    @Test
    void seedDataIsScopedToDemoTenantOnly() {
        for (String table : new String[]{"fin_travel_standard", "fin_travel_request",
                "fin_travel_booking", "fin_bank_account", "fin_fund_plan",
                "fin_payment_instruction", "fin_cash_pool", "fin_bill", "fin_group_entity",
                "fin_entity_figure", "fin_internal_transaction", "fin_consolidation_run",
                "fin_elimination_entry", "fin_consolidation_statement"}) {
            assertEquals(0, jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                    + " WHERE tenant_id = 'tnt_second'", Integer.class), table);
        }
    }

    private int count(String table) {
        return countRows("SELECT COUNT(*) FROM " + table);
    }

    private int countRows(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

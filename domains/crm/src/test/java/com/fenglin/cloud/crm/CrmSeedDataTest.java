package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 种子数据：双租户覆盖客户、联系人、活动、线索、商机、报价多版本、销售合同与只读快照。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_seed;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class CrmSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversAllCrmUnitsForBothTenants() {
        assertEquals(6, count("SELECT COUNT(*) FROM crm_account"));
        assertEquals(7, count("SELECT COUNT(*) FROM crm_contact"));
        assertEquals(5, count("SELECT COUNT(*) FROM crm_activity"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_lead"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_opportunity"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_quote"));
        assertEquals(9, count("SELECT COUNT(*) FROM crm_quote_line"));
        assertEquals(5, count("SELECT COUNT(*) FROM crm_sales_contract"));
        assertEquals(10, count("SELECT COUNT(*) FROM crm_contract_term"));
        assertEquals(10, count("SELECT COUNT(*) FROM crm_contract_installment"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_account_invoice_snapshot"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_account_order_snapshot"));

        assertEquals(1, count("SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'NEW'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'QUALIFIED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'CONVERTED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_lead WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'INVALID'"));

        assertEquals(1, count("SELECT COUNT(*) FROM crm_opportunity WHERE tenant_id = 'tnt_demo'"
                + " AND stage = 'WON'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_opportunity WHERE tenant_id = 'tnt_demo'"
                + " AND stage = 'LOST'"));

        assertEquals(2, count("SELECT COUNT(*) FROM crm_quote WHERE tenant_id = 'tnt_demo'"
                + " AND quote_no = 'QT-2026-0001'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_quote WHERE tenant_id = 'tnt_demo'"
                + " AND quote_no = 'QT-2026-0001' AND latest = TRUE"));

        BigDecimal contractAmount = jdbc.queryForObject(
                "SELECT amount FROM crm_sales_contract WHERE id = 'ctr_demo_001'", BigDecimal.class);
        assertEquals(0, new BigDecimal("368000.00").compareTo(contractAmount));
        BigDecimal installmentTotal = jdbc.queryForObject("SELECT SUM(amount)"
                + " FROM crm_contract_installment WHERE contract_id = 'ctr_demo_001'",
                BigDecimal.class);
        assertEquals(0, new BigDecimal("368000.00").compareTo(installmentTotal));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

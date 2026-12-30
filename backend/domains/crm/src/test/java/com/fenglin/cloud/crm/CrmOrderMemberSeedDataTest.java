package com.fenglin.cloud.crm;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 订单与会员营销种子数据：双租户覆盖订单全状态、发货签收、退货、回款、发票关联，
 * 以及会员等级、积分台账、优惠券、客群、活动、活动成员、ROI 指标与营销事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_member_seed;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
class CrmOrderMemberSeedDataTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void seedCoversOrderAndMarketingUnitsForBothTenants() {
        assertEquals(10, count("SELECT COUNT(*) FROM crm_sales_order"));
        assertEquals(11, count("SELECT COUNT(*) FROM crm_sales_order_line"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_order_shipment"));
        assertEquals(4, count("SELECT COUNT(*) FROM crm_order_shipment_line"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_order_return"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_order_return_line"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_order_payment"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_order_invoice"));

        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'DRAFT'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'CONFIRMED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'ALLOCATED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'SHIPPED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'RECEIVED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'CLOSED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'CANCELLED'"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_sales_order WHERE tenant_id = 'tnt_second'"));

        assertEquals(8, count("SELECT COUNT(*) FROM crm_member_level"));
        assertEquals(7, count("SELECT COUNT(*) FROM crm_member"));
        assertEquals(10, count("SELECT COUNT(*) FROM crm_member_points_ledger"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_coupon"));
        assertEquals(3, count("SELECT COUNT(*) FROM crm_member_segment"));
        assertEquals(5, count("SELECT COUNT(*) FROM crm_campaign"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_campaign_member"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_campaign_metric"));
        assertEquals(6, count("SELECT COUNT(*) FROM crm_marketing_event"));

        assertEquals(1, count("SELECT COUNT(*) FROM crm_campaign WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'LAUNCHED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_campaign WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'COMPLETED'"));
        assertEquals(1, count("SELECT COUNT(*) FROM crm_member WHERE tenant_id = 'tnt_demo'"
                + " AND level_code = 'GOLD'"));
        assertEquals(2, count("SELECT COUNT(*) FROM crm_coupon WHERE tenant_id = 'tnt_demo'"
                + " AND status = 'UNUSED'"));

        assertEquals(0, new BigDecimal("15000.00").compareTo(
                jdbc.queryForObject("SELECT SUM(cost) FROM crm_campaign_metric"
                        + " WHERE campaign_id = 'camp_demo_002'", BigDecimal.class)));
        assertEquals(0, new BigDecimal("60000.00").compareTo(
                jdbc.queryForObject("SELECT SUM(revenue) FROM crm_campaign_metric"
                        + " WHERE campaign_id = 'camp_demo_002'", BigDecimal.class)));
    }

    private int count(String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}

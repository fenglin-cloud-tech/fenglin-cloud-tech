package com.fenglin.cloud.scm;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.scm.ScmTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.scm.ScmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C3 库存跨域内部接口：预留、按预留出库、退货入库与释放的幂等与防重复出库。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmCrossDomainTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_cross";
    private static final String[] PERMS = ALL_PERMISSIONS.split(",");
    private static final String KEY = "crm-order:so_scm_001:1:sol_scm_001:reserve";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void reservationIssueAndReleaseAreIdempotent() throws Exception {
        String reserveBody = """
                {"sourceType":"CRM_ORDER","sourceRef":"crm-order:so_scm_001:1",
                 "orderId":"so_scm_001","warehouseId":"wh_demo_001",
                 "lines":[{"reservationKey":"%s","materialCode":"SKU-RAW-001","quantity":5}]}
                """.formatted(KEY);
        mockMvc.perform(as(post("/api/internal/scm/stock-reservations"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(reserveBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reservations.length()").value(1));
        mockMvc.perform(as(post("/api/internal/scm/stock-reservations"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(reserveBody))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_stock_reservation WHERE tenant_id = ? AND source_ref = ?
                """, Integer.class, TENANT, KEY));

        String issueBody = """
                {"sourceType":"CRM_ORDER","sourceRef":"crm-order:so_scm_001:1",
                 "warehouseId":"wh_demo_001",
                 "lines":[{"reservationKey":"%s","materialCode":"SKU-RAW-001","quantity":5}]}
                """.formatted(KEY);
        mockMvc.perform(as(post("/api/internal/scm/stock-issues"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(issueBody))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/internal/scm/stock-issues"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(issueBody))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_stock_movement
                WHERE tenant_id = ? AND movement_type = 'ISSUE' AND source_ref = ?
                """, Integer.class, TENANT, KEY));
        assertEquals("CONSUMED", jdbc.queryForObject("""
                SELECT status FROM scm_stock_reservation WHERE tenant_id = ? AND source_ref = ?
                """, String.class, TENANT, KEY));

        String overKey = "crm-order:so_scm_009:1:sol_scm_009:reserve";
        mockMvc.perform(as(post("/api/internal/scm/stock-reservations"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CRM_ORDER","sourceRef":"crm-order:so_scm_009:1",
                                 "warehouseId":"wh_demo_001",
                                 "lines":[{"reservationKey":"%s","materialCode":"SKU-RAW-001",
                                           "quantity":1}]}
                                """.formatted(overKey)))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/internal/scm/stock-issues"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CRM_ORDER","sourceRef":"crm-order:so_scm_009:1",
                                 "lines":[{"reservationKey":"%s","materialCode":"SKU-RAW-001",
                                           "quantity":2}]}
                                """.formatted(overKey)))
                .andExpect(status().isConflict());

        String secondKey = "crm-order:so_scm_002:1:sol_scm_002:reserve";
        mockMvc.perform(as(post("/api/internal/scm/stock-reservations"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceType":"CRM_ORDER","sourceRef":"crm-order:so_scm_002:1",
                                 "warehouseId":"wh_demo_001",
                                 "lines":[{"reservationKey":"%s","materialCode":"SKU-RAW-001",
                                           "quantity":3}]}
                                """.formatted(secondKey)))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/internal/scm/stock-reservations/release"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceRef":"crm-order:so_scm_002:1","reason":"订单取消"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.released").value(1));
        assertEquals("RELEASED", jdbc.queryForObject("""
                SELECT status FROM scm_stock_reservation WHERE tenant_id = ? AND source_ref = ?
                """, String.class, TENANT, secondKey));
    }

    @Test
    void salesReturnIncreasesStockOnlyOnce() throws Exception {
        Integer before = jdbc.queryForObject("""
                SELECT SUM(quantity) FROM scm_stock WHERE tenant_id = ? AND material_code = 'SKU-RAW-001'
                """, Integer.class, TENANT);
        String body = """
                {"sourceType":"CRM_ORDER_RETURN","sourceRef":"crm-order:so_scm_003:return:ret_001",
                 "warehouseId":"wh_demo_001",
                 "lines":[{"materialCode":"SKU-RAW-001","quantity":2,"unitPrice":12.5}]}
                """;
        mockMvc.perform(as(post("/api/internal/scm/stock-returns"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/internal/scm/stock-returns"), TENANT, USER,
                        "WAREHOUSE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_stock_movement
                WHERE tenant_id = ? AND movement_type = 'RETURN_IN'
                  AND source_ref = 'crm-order:so_scm_003:return:ret_001:SKU-RAW-001'
                """, Integer.class, TENANT));
        Integer after = jdbc.queryForObject("""
                SELECT SUM(quantity) FROM scm_stock WHERE tenant_id = ? AND material_code = 'SKU-RAW-001'
                """, Integer.class, TENANT);
        assertTrue(after != null && before != null && after == before + 2);
    }

    @Test
    void apInvoiceRegisteredWritesBackToGoodsReceipt() throws Exception {
        jdbc.update("""
                INSERT INTO scm_goods_receipt (id, tenant_id, receipt_no, type, status, order_id,
                    order_no, supplier_id, supplier_name, warehouse_id, receipt_date, total_amount,
                    operator, created_at)
                VALUES ('gr_cross_001', ?, 'GR-CROSS-001', 'RECEIPT', 'CONFIRMED', 'po_demo_001',
                    'PO-DEMO-001', 'sup_demo_001', '测试供应商', 'wh_demo_001', CURRENT_DATE,
                    11300, 'tester', CURRENT_TIMESTAMP)
                """, TENANT);
        String event = """
                {"eventId":"evt_ap_registered_001","eventType":"fl.fin.ap.invoice.registered.v1",
                 "schemaVersion":1,"source":"integration-test","tenantId":"tnt_demo",
                 "occurredAt":"2026-12-20T10:00:00Z",
                 "payload":{"invoiceId":"api_cross_001","invoiceNo":"AP-CROSS-001",
                            "source":"SCM_RECEIPT","sourceRef":"gr_cross_001"}}
                """;
        mockMvc.perform(as(post("/internal/events"), TENANT, USER, "WAREHOUSE_MANAGER", PERMS)
                        .header("X-FL-Event-Topic", "fl.fin.ap.invoice.registered.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        assertEquals("AP-CROSS-001", jdbc.queryForObject("""
                SELECT ap_invoice_no FROM scm_goods_receipt WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, "gr_cross_001"));
        assertEquals("REGISTERED", jdbc.queryForObject("""
                SELECT ap_sync_status FROM scm_goods_receipt WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, "gr_cross_001"));
    }
}

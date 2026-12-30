package com.fenglin.cloud.crm;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.hamcrest.Matchers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.crm.service.CrmIntegrationClient;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C3/C4/C5 集成测试（下游以 Stub 替代）：
 * 库存预留 Saga 与失败回滚、订单开票/回款驱动 FIN、合同 GRC 模式创建/签署/终止。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "spring.main.allow-bean-definition-overriding=true",
        "fl.crm.order-inventory-sync=true",
        "fl.crm.order-finance-sync=true",
        "fl.crm.contract-mode=GRC"
})
@AutoConfigureMockMvc
class CrmCrossDomainSagaTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_crm_saga";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private StubIntegrationClient stub;

    @BeforeEach
    void resetStub() {
        stub.reset();
    }

    @Test
    void allocationReservesAndReleaseRollsBackOnShortage() throws Exception {
        OrderFixture order = createConfirmedOrder("SAGA-001");
        mockMvc.perform(as(post("/api/crm/orders/" + order.orderId() + "/allocate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(allocateBody(order.lineId(), 2)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ALLOCATED"));
        assertEquals(1, stub.reserveCalls.size());
        assertTrue(String.valueOf(stub.reserveCalls.get(0).get("sourceRef"))
                .startsWith("crm-order:" + order.orderId()));

        mockMvc.perform(as(post("/api/crm/orders/" + order.orderId() + "/ship")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CrmTestSupport.shipBody("wh_saga_01", "顺丰速运")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SHIPPED"));
        assertEquals(1, stub.issueCalls.size());

        OrderFixture shortage = createConfirmedOrder("SAGA-002");
        stub.failReserve = true;
        mockMvc.perform(as(post("/api/crm/orders/" + shortage.orderId() + "/allocate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(allocateBody(shortage.lineId(), 2)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value(
                        Matchers.containsString("FL110603")));
        assertEquals("CONFIRMED", jdbc.queryForObject("""
                SELECT status FROM crm_sales_order WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, shortage.orderId()));
        assertEquals(1, stub.releaseCalls.size());
    }

    @Test
    void invoiceAndPaymentDriveFinanceAndPublishOrderEvents() throws Exception {
        OrderFixture order = createConfirmedOrder("SAGA-003");
        mockMvc.perform(as(post("/api/crm/orders/" + order.orderId() + "/allocate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(allocateBody(order.lineId(), 2)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());

        mockMvc.perform(as(post("/api/crm/orders/" + order.orderId() + "/invoices")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CrmTestSupport.invoiceBody("INV-SAGA-001", 2260)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoices[0].invoiceNo").value("INV-SAGA-001"));
        assertEquals(1, stub.invoiceCalls.size());
        assertEquals("fin_inv_001", jdbc.queryForObject("""
                SELECT fin_invoice_id FROM crm_order_invoice
                WHERE tenant_id = ? AND invoice_no = ?
                """, String.class, TENANT, "INV-SAGA-001"));

        mockMvc.perform(as(post("/api/crm/orders/" + order.orderId() + "/payments")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CrmTestSupport.paymentBody(2000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        assertEquals(1, stub.receiptCalls.size());
        assertTrue(jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_order_payment WHERE tenant_id = ? AND fin_receipt_id = ?
                """, Integer.class, TENANT, "fin_rct_001") >= 1);
        assertTrue(countEvents("fl.crm.order.invoiced.v1") >= 1);
        assertTrue(countEvents("fl.crm.order.paid.v1") >= 1);
    }

    @Test
    void contractUsesGrcAsSourceOfRecord() throws Exception {
        MvcResult account = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-GRC-001", "GRC 测试客户",
                                        "KA", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String accountId = CrmTestSupport.readId(account);

        MvcResult contract = mockMvc.perform(as(post("/api/crm/contracts")
                                .contentType("application/json")
                                .content(CrmTestSupport.contractBody("GRC 模式合同", accountId, "100000",
                                        50000, 50000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andReturn();
        String contractId = CrmTestSupport.readId(contract);
        assertEquals(1, stub.grcCreateCalls.size());
        assertEquals("grc_ctr_001", jdbc.queryForObject("""
                SELECT grc_contract_id FROM crm_sales_contract WHERE tenant_id = ? AND id = ?
                """, String.class, TENANT, contractId));

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/submit"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/sign"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SIGNED"));
        assertEquals(1, stub.grcSignCalls.size());

        mockMvc.perform(as(post("/api/crm/contracts/" + contractId + "/terminate")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(CrmTestSupport.actionBody("客户终止")),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("TERMINATED"));
        assertEquals(1, stub.grcTerminateCalls.size());
    }

    // ---------------------------------------------------------------- 辅助

    private OrderFixture createConfirmedOrder(String name) throws Exception {
        MvcResult account = mockMvc.perform(as(post("/api/crm/accounts")
                                .contentType("application/json")
                                .content(CrmTestSupport.accountBody("CUST-" + name,
                                        "Saga 客户 " + name, "KA", null)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String accountId = CrmTestSupport.readId(account);
        MvcResult order = mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody(name, accountId, 2, 1000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn();
        String orderId = CrmTestSupport.readId(order);
        String lineId = CrmTestSupport.readPath(order, "lines", 0, "id");
        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/confirm"), TENANT, USER,
                        "SALES_MANAGER", PERMS))
                .andExpect(status().isOk());
        return new OrderFixture(orderId, lineId);
    }

    private static String allocateBody(String lineId, int quantity) {
        return """
                {"warehouseId":"wh_saga_01","warehouseName":"Saga 测试仓",
                 "lines":[{"orderLineId":"%s","quantity":%s}]}
                """.formatted(lineId, quantity);
    }

    private int countEvents(String topic) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE tenant_id = ? AND topic = ?
                """, Integer.class, TENANT, topic);
        return count == null ? 0 : count;
    }

    private record OrderFixture(String orderId, String lineId) {
    }

    @TestConfiguration
    static class StubConfig {
        @Bean
        @Primary
        StubIntegrationClient stubIntegrationClient() {
            return new StubIntegrationClient();
        }
    }

    static class StubIntegrationClient extends CrmIntegrationClient {

        final List<Map<String, Object>> reserveCalls = new ArrayList<>();
        final List<Map<String, Object>> issueCalls = new ArrayList<>();
        final List<Map<String, Object>> releaseCalls = new ArrayList<>();
        final List<Map<String, Object>> invoiceCalls = new ArrayList<>();
        final List<Map<String, Object>> receiptCalls = new ArrayList<>();
        final List<Map<String, Object>> grcCreateCalls = new ArrayList<>();
        final List<String> grcSignCalls = new ArrayList<>();
        final List<String> grcTerminateCalls = new ArrayList<>();
        boolean failReserve;

        StubIntegrationClient() {
            super("", "", "", 500, null);
        }

        void reset() {
            reserveCalls.clear();
            issueCalls.clear();
            releaseCalls.clear();
            invoiceCalls.clear();
            receiptCalls.clear();
            grcCreateCalls.clear();
            grcSignCalls.clear();
            grcTerminateCalls.clear();
            failReserve = false;
        }

        @Override
        public boolean scmConfigured() {
            return true;
        }

        @Override
        public boolean finConfigured() {
            return true;
        }

        @Override
        public boolean grcConfigured() {
            return true;
        }

        @Override
        public JsonNode reserve(String tenantId, Map<String, Object> body) {
            reserveCalls.add(body);
            if (failReserve) {
                throw ApiException.conflict("可用库存不足");
            }
            return MAPPER.valueToTree(Map.of("reservations", List.of()));
        }

        @Override
        public JsonNode issue(String tenantId, Map<String, Object> body) {
            issueCalls.add(body);
            return MAPPER.valueToTree(Map.of("issues", List.of()));
        }

        @Override
        public JsonNode releaseReservations(String tenantId, Map<String, Object> body) {
            releaseCalls.add(body);
            return MAPPER.valueToTree(Map.of("released", 1));
        }

        @Override
        public JsonNode financeInvoice(String tenantId, Map<String, Object> body) {
            invoiceCalls.add(body);
            return MAPPER.valueToTree(Map.of("id", "fin_inv_001", "invoiceNo", body.get("invoiceNo"),
                    "totalAmount", new BigDecimal("2260")));
        }

        @Override
        public JsonNode financeReceipt(String tenantId, Map<String, Object> body) {
            receiptCalls.add(body);
            return MAPPER.valueToTree(Map.of("id", "fin_rct_001", "receiptNo", "RC-TEST-001"));
        }

        @Override
        public JsonNode grcCreateContract(String tenantId, Map<String, Object> body) {
            grcCreateCalls.add(body);
            return MAPPER.valueToTree(Map.of("id", "grc_ctr_001",
                    "contractNo", body.get("contractNo"), "amount", body.get("amount")));
        }

        @Override
        public JsonNode grcSubmitContract(String tenantId, String contractId) {
            return MAPPER.valueToTree(Map.of("id", contractId, "status", "PENDING"));
        }

        @Override
        public JsonNode grcSignContract(String tenantId, String contractId) {
            grcSignCalls.add(contractId);
            return MAPPER.valueToTree(Map.of("id", contractId, "status", "SIGNED"));
        }

        @Override
        public JsonNode grcTerminateContract(String tenantId, String contractId, String reason) {
            grcTerminateCalls.add(contractId);
            return MAPPER.valueToTree(Map.of("id", contractId, "status", "TERMINATED"));
        }
    }
}

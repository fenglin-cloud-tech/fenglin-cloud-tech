package com.fenglin.cloud.fin;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultHandlers.print;

/**
 * 跨域闭环（FIN）集成测试：
 * C4 订单开票/收款幂等、预算占用与释放、C6 合同生效应收计划、
 * C7 项目成本凭证、SCM 采购入库转应付、主数据同步。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_cross_domain;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinCrossDomainTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void orderInvoiceAndReceiptAreIdempotent() throws Exception {
        jdbc.update("""
                INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name, tax_no,
                    credit_limit, credit_days, status, source_system, external_ref, remark,
                    created_at, updated_at)
                VALUES ('bp_crm_001', ?, 'CUSTOMER', 'CUST-CRM-001', '跨域测试客户', '91310000X',
                    1000000, 30, 'ACTIVE', 'CRM', '{"crmAccountId":"acc_crm_001"}', '集成测试',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, TENANT);

        String invoiceBody = """
                {"orderId":"so_cross_001","orderNo":"SO-CROSS-001",
                 "customerId":"acc_crm_001","customerCode":"CUST-CRM-001",
                 "invoiceNo":"INV-CROSS-001","invoiceDate":"2026-12-20","taxRate":0.13,
                 "lines":[{"materialCode":"PRD-1","description":"测试产品","quantity":10,
                           "unitPrice":100}]}
                """;
        String first = mockMvc.perform(as(post("/api/internal/fin/ar/invoices/from-order"),
                        TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(invoiceBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ISSUED"))
                .andExpect(jsonPath("$.data.totalAmount").value(1130.0))
                .andReturn().getResponse().getContentAsString();
        String invoiceId = MAPPER.readTree(first).path("data").path("id").asText();

        String second = mockMvc.perform(as(post("/api/internal/fin/ar/invoices/from-order"),
                        TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON).content(invoiceBody))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertEquals(invoiceId, MAPPER.readTree(second).path("data").path("id").asText(),
                "重复投递必须返回同一发票");
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ar_invoice WHERE tenant_id = ? AND source = 'CRM_ORDER'
                  AND source_ref = 'crm-order:so_cross_001:invoice:INV-CROSS-001'
                """, Integer.class, TENANT));

        String receiptBody = """
                {"orderId":"so_cross_001","orderNo":"SO-CROSS-001",
                 "customerId":"acc_crm_001","customerCode":"CUST-CRM-001",
                 "paymentNo":"PAY-CROSS-001","amount":1130,"method":"BANK_TRANSFER",
                 "paidAt":"2026-12-21T10:00:00Z","invoiceIds":["%s"]}
                """.formatted(invoiceId);
        mockMvc.perform(as(post("/api/internal/fin/ar/receipts/from-order"), TENANT, ACCOUNTANT,
                        ALL_PERMISSIONS).contentType(MediaType.APPLICATION_JSON).content(receiptBody))

                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ALLOCATED"));
        mockMvc.perform(as(post("/api/internal/fin/ar/receipts/from-order"), TENANT, ACCOUNTANT,
                        ALL_PERMISSIONS).contentType(MediaType.APPLICATION_JSON).content(receiptBody))

                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ar_receipt WHERE tenant_id = ? AND reference_no = ?
                """, Integer.class, TENANT, "PAY-CROSS-001"));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ar_invoice WHERE tenant_id = ? AND id = ?
                  AND status <> 'SETTLED'
                """, Integer.class, TENANT, invoiceId));
    }

    @Test
    void budgetCommitAndReleaseAreIdempotent() throws Exception {
        jdbc.update("""
                INSERT INTO fin_budget_item (id, tenant_id, budget_id, line_no, account_id,
                    account_code, account_name, legal_entity, department, cost_center, project,
                    period_no, amount, created_at, updated_at)
                VALUES ('bit_cross_001', ?, 'bud_demo_2026', 9001, 'tnt_demo_a_660204', '660204',
                    '办公费', 'le_demo', '研发中心', 'cc_rd', NULL, '2026-12', 10000,
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, TENANT);
        String body = """
                {"businessType":"EXPENSE_REPORT","businessId":"exp_cross_001",
                 "businessNo":"EXP-CROSS-001","accountCode":"660204","periodNo":"2026-12",
                 "legalEntity":"le_demo","department":"研发中心","costCenter":"cc_rd",
                 "amount":3000,"description":"集成测试预算占用"}
                """;
        mockMvc.perform(as(post("/api/internal/fin/budget/commit"), TENANT, ACCOUNTANT,
                        ALL_PERMISSIONS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.budgetId").value("bud_demo_2026"))
                .andExpect(jsonPath("$.data.amount").value(3000.0));
        mockMvc.perform(as(post("/api/internal/fin/budget/commit"), TENANT, ACCOUNTANT,
                        ALL_PERMISSIONS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_budget_execution WHERE tenant_id = ?
                  AND business_type = 'EXPENSE_REPORT' AND business_id = 'exp_cross_001'
                  AND execution_type = 'COMMITTED'
                """, Integer.class, TENANT));

        mockMvc.perform(as(post("/api/internal/fin/budget/release"), TENANT, ACCOUNTANT,
                        ALL_PERMISSIONS).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"businessType":"EXPENSE_REPORT","businessId":"exp_cross_001",
                                 "reason":"集成测试释放"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.released").value(1));
        assertEquals(0, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_budget_execution WHERE tenant_id = ?
                  AND business_type = 'EXPENSE_REPORT' AND business_id = 'exp_cross_001'
                """, Integer.class, TENANT));
    }

    @Test
    void contractEffectiveCreatesArPlanIdempotently() throws Exception {
        String event = envelope("evt_grc_effective_001", "fl.grc.contract.effective.v1", """
                {"contractId":"grc_ctr_001","contractNo":"GRC-2026-0001",
                 "contractName":"跨域销售合同","amount":226000,"currency":"CNY",
                 "taxRate":0.13,"paymentTerms":"MONTHLY","projectId":"pm_proj_001",
                 "counterpartyName":"跨域测试客户","effectiveAt":"2026-12-20"}
                """);
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.grc.contract.effective.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.grc.contract.effective.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(envelope(
                                "evt_grc_effective_002", "fl.grc.contract.effective.v1", """
                                        {"contractId":"grc_ctr_001","contractNo":"GRC-2026-0001",
                                         "amount":226000,"currency":"CNY","taxRate":0.13}
                                        """)))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ar_plan WHERE tenant_id = ? AND contract_id = ?
                """, Integer.class, TENANT, "grc_ctr_001"));
        mockMvc.perform(as(get("/api/internal/fin/ar/plans?contractId=grc_ctr_001"), TENANT,
                        ACCOUNTANT, ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].status").value("PLANNED"))
                .andExpect(jsonPath("$.data[0].amount").value(226000.0));
    }

    @Test
    void projectCostEventCreatesVoucherWithProjectDimension() throws Exception {
        String event = envelope("evt_pm_cost_001", "fl.pm.cost.posted.v1", """
                {"costEntryId":"cost_cross_001","costNo":"COST-2026-9001",
                 "projectId":"pm_proj_001","projectNo":"PRJ-2026-001","costType":"LABOR",
                 "amount":5000,"currency":"CNY","incurredOn":"2026-12-20",
                 "costCenterId":"cc_rd"}
                """);
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.pm.cost.posted.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.pm.cost.posted.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher WHERE tenant_id = ? AND source = 'PM_COST'
                  AND source_ref = 'cost_cross_001'
                """, Integer.class, TENANT));
        assertEquals(2, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_voucher_line l JOIN fin_voucher v
                  ON v.tenant_id = l.tenant_id AND v.id = l.voucher_id
                WHERE v.tenant_id = ? AND v.source_ref = 'cost_cross_001'
                  AND l.aux_project = 'pm_proj_001'
                """, Integer.class, TENANT));
    }

    @Test
    void purchaseReceiptCreatesPayableInvoiceAndRegisters() throws Exception {
        jdbc.update("""
                INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name, credit_days,
                    status, source_system, external_ref, created_at, updated_at)
                VALUES ('bp_scm_001', ?, 'SUPPLIER', 'SUP-SCM-001', '跨域测试供应商', 30, 'ACTIVE',
                    'SCM', '{"scmSupplierId":"sup_scm_001"}', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, TENANT);
        String event = envelope("evt_scm_receipt_001", "fl.scm.goods.receipt.v1", """
                {"receiptId":"gr_cross_001","receiptNo":"GR-2026-0001","type":"RECEIPT",
                 "supplierId":"sup_scm_001","supplierCode":"SUP-SCM-001",
                 "supplierName":"跨域测试供应商","receiptDate":"2026-12-20",
                 "totalAmount":11300,"amountNet":10000,"taxRate":0.13,"taxAmount":1300,
                 "lines":[{"materialCode":"MAT-1","quantity":10,"unitPrice":1000}]}
                """);
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.scm.goods.receipt.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.scm.goods.receipt.v1")
                        .contentType(MediaType.APPLICATION_JSON).content(event))
                .andExpect(status().isOk());
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ap_invoice WHERE tenant_id = ? AND source = 'SCM_RECEIPT'
                  AND source_ref = 'gr_cross_001'
                """, Integer.class, TENANT));
        assertEquals("REGISTERED", jdbc.queryForObject("""
                SELECT status FROM fin_ap_invoice WHERE tenant_id = ? AND source_ref = 'gr_cross_001'
                """, String.class, TENANT));
    }

    @Test
    void masterDataEventsUpsertPartnersByCodeAndExternalRef() throws Exception {
        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.crm.account.changed.v1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(envelope("evt_crm_account_001", "fl.crm.account.changed.v1", """
                                {"accountId":"acc_sync_001","accountCode":"CUST-SYNC-001",
                                 "accountName":"同步客户","taxNo":"91310000SYNC","status":"ACTIVE"}
                                """)))
                .andExpect(status().isOk());
        String externalRef = jdbc.queryForObject("""
                SELECT external_ref FROM fin_business_partner WHERE tenant_id = ? AND code = ?
                """, String.class, TENANT, "CUST-SYNC-001");
        assertNotNull(externalRef);
        assertEquals(true, externalRef.contains("acc_sync_001"));

        mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                        .header("X-FL-Event-Topic", "fl.scm.supplier.changed.v1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(envelope("evt_scm_supplier_001", "fl.scm.supplier.changed.v1", """
                                {"supplierId":"sup_sync_001","supplierCode":"SUP-SYNC-001",
                                 "supplierName":"同步供应商","status":"APPROVED"}
                                """)))
                .andExpect(status().isOk());
        assertEquals("SUPPLIER", jdbc.queryForObject("""
                SELECT partner_type FROM fin_business_partner WHERE tenant_id = ? AND code = ?
                """, String.class, TENANT, "SUP-SYNC-001"));
    }

    @Test
    void pmSubcontractSettlementCreatesPayableInvoice() throws Exception {
        jdbc.update("""
                INSERT INTO fin_business_partner (id, tenant_id, partner_type, code, name,
                    credit_days, status, source_system, external_ref, created_at, updated_at)
                VALUES ('bp_pm_sub_001', ?, 'SUPPLIER', 'SUP-PM-SUB-001', 'PM 分包测试供应商', 30,
                    'ACTIVE', 'PM', '{"subcontractSupplierId":"sup_pm_sub_001"}',
                    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, TENANT);
        String event = envelope("evt_pm_settlement_001", "fl.pm.settlement.confirmed.v1", """
                {"projectId":"pm_proj_001","subcontractId":"sub_cross_001",
                 "subcontractNo":"SUB-2026-0001","settlementId":"sst_cross_001",
                 "settlementNo":"ST-2026-0001","tenantId":"tnt_demo","period":"2026-12",
                 "amount":200000,"deductionAmount":0,"retentionRate":0.05,
                 "retentionAmount":10000,"payableAmount":190000,"amountNet":168141.59,
                 "taxRate":0.13,"taxAmount":21858.41,"currency":"CNY",
                 "supplierId":"sup_pm_sub_001","supplierName":"PM 分包测试供应商",
                 "confirmedAt":"2026-12-20T10:00:00Z","payableOn":"2026-12-20"}
                """);
        for (int i = 0; i < 2; i++) {
            mockMvc.perform(as(post("/internal/events"), TENANT, ACCOUNTANT, ALL_PERMISSIONS)
                            .header("X-FL-Event-Topic", "fl.pm.settlement.confirmed.v1")
                            .contentType(MediaType.APPLICATION_JSON).content(event))
                    .andExpect(status().isOk());
        }
        assertEquals(1, jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_ap_invoice WHERE tenant_id = ?
                  AND source = 'PM_SUBCONTRACT' AND source_ref = 'sst_cross_001'
                """, Integer.class, TENANT));
        assertEquals("REGISTERED", jdbc.queryForObject("""
                SELECT status FROM fin_ap_invoice WHERE tenant_id = ?
                  AND source_ref = 'sst_cross_001'
                """, String.class, TENANT));
        assertEquals(0, new java.math.BigDecimal("190000.00").compareTo(
                jdbc.queryForObject("""
                        SELECT total_amount FROM fin_ap_invoice WHERE tenant_id = ?
                          AND source_ref = 'sst_cross_001'
                        """, java.math.BigDecimal.class, TENANT)));
    }

    private static String envelope(String eventId, String eventType, String payload) {
        return """
                {"eventId":"%s","eventType":"%s","schemaVersion":1,"source":"integration-test",
                 "tenantId":"tnt_demo","occurredAt":"2026-12-20T10:00:00Z","payload":%s}
                """.formatted(eventId, eventType, payload.trim());
    }
}

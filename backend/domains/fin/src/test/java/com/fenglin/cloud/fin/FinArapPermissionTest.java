package com.fenglin.cloud.fin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinArapTestSupport.arInvoiceBody;
import static com.fenglin.cloud.fin.FinArapTestSupport.partnerBody;
import static com.fenglin.cloud.fin.FinTestSupport.ACCOUNTANT;
import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 应收应付最小权限：查询、开票、收款、登记、付款分别由独立权限点控制。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_arap_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinArapPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readPermissionsAreSeparatedBetweenArAndAp() throws Exception {
        mockMvc.perform(as(get("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT, "fin:ap:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT, "fin:ar:read"))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT, "fin:ar:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(get("/api/fin/ap/invoices"), "tnt_demo", ACCOUNTANT, "fin:ap:read"))
                .andExpect(status().isOk());
    }

    @Test
    void issuingAndReceiptRequireDedicatedPermissions() throws Exception {
        mockMvc.perform(as(post("/api/fin/ar/invoices"), "tnt_demo", ACCOUNTANT, "fin:ar:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(arInvoiceBody("tnt_demo_bp_CUST-001", "2026-12-10",
                                "2027-01-09", 100, 0)))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(get("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT, "fin:ar:read"))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/ar/receipts"), "tnt_demo", ACCOUNTANT, "fin:ar:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"receiptDate":"2026-12-15","customerId":"tnt_demo_bp_CUST-001",
                                 "amount":100,"method":"BANK","currency":"CNY"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void partnerWriteIsScopedByPartnerType() throws Exception {
        mockMvc.perform(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT, "fin:ap:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partnerBody("CUSTOMER", "CUST-PERM-001", "权限测试客户",
                                "1000.0000", 30)))
                .andExpect(status().isForbidden());
        mockMvc.perform(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT, "fin:ar:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partnerBody("CUSTOMER", "CUST-PERM-002", "权限测试客户",
                                "1000.0000", 30)))
                .andExpect(status().isOk());
        mockMvc.perform(as(post("/api/fin/partners"), "tnt_demo", ACCOUNTANT, "fin:ar:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(partnerBody("SUPPLIER", "SUP-PERM-001", "权限测试供应商",
                                "1000.0000", 30)))
                .andExpect(status().isForbidden());
    }
}

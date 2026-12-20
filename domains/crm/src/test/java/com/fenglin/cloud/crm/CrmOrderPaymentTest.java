package com.fenglin.cloud.crm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.crm.CrmTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 回款与发票关联：回款累计更新未回款/部分回款/已回款并拒绝超额，
 * 发票号租户内唯一并累计更新开票状态；草稿订单不允许回款与开票。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:crm_order_payment;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class CrmOrderPaymentTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_order_payment";
    private static final String[] PERMS = CrmTestSupport.ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @Test
    void paymentsUpdatePaymentStatusAndRejectOverpayment() throws Exception {
        mockMvc.perform(as(post("/api/crm/orders/so_demo_002/payments")
                                .contentType("application/json")
                                .content(CrmTestSupport.paymentBody(50000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("PARTIALLY_PAID"))
                .andExpect(jsonPath("$.data.paymentStatusLabel").value("部分回款"))
                .andExpect(jsonPath("$.data.paidAmount").value(50000.0))
                .andExpect(jsonPath("$.data.payments.length()").value(1));

        mockMvc.perform(as(post("/api/crm/orders/so_demo_002/payments")
                                .contentType("application/json")
                                .content(CrmTestSupport.paymentBody(70000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(120000.0))
                .andExpect(jsonPath("$.data.payments.length()").value(2));

        mockMvc.perform(as(post("/api/crm/orders/so_demo_002/payments")
                                .contentType("application/json")
                                .content(CrmTestSupport.paymentBody(1)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isBadRequest());
    }

    @Test
    void invoicesAreLinkedAndInvoiceStatusAccumulates() throws Exception {
        mockMvc.perform(as(post("/api/crm/orders/so_demo_005/invoices")
                                .contentType("application/json")
                                .content(CrmTestSupport.invoiceBody("INV-PAY-0001", 30000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoiceStatus").value("PARTIALLY_INVOICED"))
                .andExpect(jsonPath("$.data.invoicedAmount").value(30000.0))
                .andExpect(jsonPath("$.data.invoices[0].sourceSystem").value("FIN"));

        mockMvc.perform(as(post("/api/crm/orders/so_demo_005/invoices")
                                .contentType("application/json")
                                .content(CrmTestSupport.invoiceBody("INV-PAY-0001", 10000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/orders/so_demo_005/invoices")
                                .contentType("application/json")
                                .content(CrmTestSupport.invoiceBody("INV-PAY-0002", 30000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.invoiceStatus").value("INVOICED"))
                .andExpect(jsonPath("$.data.invoicedAmount").value(60000.0))
                .andExpect(jsonPath("$.data.invoices.length()").value(2));
    }

    @Test
    void draftOrderRejectsPaymentAndInvoice() throws Exception {
        String orderId = CrmTestSupport.readId(mockMvc.perform(as(post("/api/crm/orders")
                                .contentType("application/json")
                                .content(CrmTestSupport.orderBody("草稿回款校验", "acc_demo_003", 1,
                                        1000)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isOk()).andReturn());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/payments")
                                .contentType("application/json")
                                .content(CrmTestSupport.paymentBody(100)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());

        mockMvc.perform(as(post("/api/crm/orders/" + orderId + "/invoices")
                                .contentType("application/json")
                                .content(CrmTestSupport.invoiceBody("INV-DRAFT-0001", 100)),
                        TENANT, USER, "SALES_MANAGER", PERMS))
                .andExpect(status().isConflict());
    }
}

package com.fenglin.cloud.scm;

import java.util.Map;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.scm.service.ScmIntegrationClient;

import static com.fenglin.cloud.scm.ScmTestSupport.ALL_PERMISSIONS;
import static com.fenglin.cloud.scm.ScmTestSupport.as;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 采购预算强控：订单提交占用 FIN 预算，取消释放；未配置预算时由 FIN 放行。 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_budget;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.scm.budget-check-enabled=true",
        "fl.scm.budget-account-code=1401"
})
@AutoConfigureMockMvc
class ScmPurchaseBudgetTest {

    private static final String TENANT = "tnt_demo";
    private static final String USER = "u_scm_budget";
    private static final String[] PERMS = ALL_PERMISSIONS.split(",");

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private ScmIntegrationClient integrationClient;

    @Test
    void submitCommitsBudgetAndCancelReleases() throws Exception {
        when(integrationClient.configured()).thenReturn(true);
        when(integrationClient.commitBudget(eq(TENANT), any()))
                .thenReturn(new ObjectMapper().valueToTree(Map.of("budgetId", "bud_demo_2026")));
        String created = mockMvc.perform(as(post("/api/scm/orders"), TENANT, USER,
                        "PURCHASE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"supplierId":"sup_demo_001","orderDate":"2026-12-20",
                                 "expectedDate":"2026-12-31","currency":"CNY",
                                 "lines":[{"materialId":"mat_demo_001","materialCode":"SKU-RAW-001",
                                           "materialName":"冷轧钢板","unit":"KG","quantity":2,
                                           "unitPrice":100}]}
                                """))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String orderId = new ObjectMapper().readTree(created).path("data").path("id").asText();
        mockMvc.perform(as(post("/api/scm/orders/" + orderId + "/submit"), TENANT, USER,
                        "PURCHASE_MANAGER", PERMS))
                .andExpect(status().isOk());
        verify(integrationClient).commitBudget(eq(TENANT), any());

        mockMvc.perform(as(post("/api/scm/orders/" + orderId + "/cancel"), TENANT, USER,
                        "PURCHASE_MANAGER", PERMS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"预算测试取消\"}"))
                .andExpect(status().isOk());
        verify(integrationClient).releaseBudget(eq(TENANT), eq(orderId), anyString());
    }
}

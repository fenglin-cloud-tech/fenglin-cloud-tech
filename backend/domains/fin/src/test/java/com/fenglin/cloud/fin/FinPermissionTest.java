package com.fenglin.cloud.fin;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.fin.FinTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：fin:read / fin:voucher:write / fin:voucher:review / fin:voucher:post /
 * fin:period:close / fin:report:read 各司其职。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:fin_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class FinPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresFinReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/fin/accounts/tree"), "tnt_demo", "u_x", "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/fin/accounts/tree"), "tnt_demo", "u_x", "fin:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_demo"));
    }

    @Test
    void voucherWriteRequiresVoucherWritePermission() throws Exception {
        mockMvc.perform(as(post("/api/fin/vouchers"), "tnt_demo", "u_x", "fin:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"voucherDate":"2026-12-17","summary":"无权限",
                                 "lines":[{"accountCode":"660201","debitAmount":10,"creditAmount":0},
                                          {"accountCode":"224101","debitAmount":0,"creditAmount":10}]}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void accountWriteRequiresAccountWritePermission() throws Exception {
        String body = """
                {"code":"660901","name":"培训费2","accountType":"EXPENSE","balanceDirection":"DEBIT"}
                """;
        mockMvc.perform(as(post("/api/fin/accounts"), "tnt_demo", "u_x", "fin:read",
                        "fin:voucher:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/fin/accounts"), "tnt_demo", "u_x", "fin:read",
                        "fin:account:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("660901"));
    }

    @Test
    void reviewPostAndCloseUseDedicatedPermissions() throws Exception {
        mockMvc.perform(as(post("/api/fin/vouchers/vch_missing/review"), "tnt_demo", "u_x",
                        "fin:read", "fin:voucher:write"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/fin/vouchers/vch_missing/post"), "tnt_demo", "u_x",
                        "fin:read", "fin:voucher:review"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/fin/periods/tnt_demo_p_2026-12/close"), "tnt_demo", "u_x",
                        "fin:read", "fin:voucher:post"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/fin/reports/balance-sheet?period=2026-12"), "tnt_demo",
                        "u_x", "fin:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/fin/reports/balance-sheet?period=2026-12"), "tnt_demo",
                        "u_x", "fin:report:read"))
                .andExpect(status().isOk());
    }
}

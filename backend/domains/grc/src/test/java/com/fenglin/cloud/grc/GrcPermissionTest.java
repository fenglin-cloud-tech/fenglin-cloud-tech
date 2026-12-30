package com.fenglin.cloud.grc;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.grc.GrcTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：grc:read / grc:contract:write / grc:contract:approve / grc:contract:sign /
 * grc:contract:archive 缺一不可，平台管理员由公共拦截器放行。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:grc_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class GrcPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresGrcRead() throws Exception {
        mockMvc.perform(as(get("/api/grc/contracts"), "tnt_demo", "u_none", "EMPLOYEE"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/grc/contracts"), "tnt_demo", "u_reader", "EMPLOYEE",
                        "grc:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total")
                        .value(Matchers.greaterThanOrEqualTo(10)));
    }

    @Test
    void contractWriteRequiresPermission() throws Exception {
        String body = """
                {"name":"无权限合同","typeId":"typ_sales","counterpartyId":"cp_demo_customer_a",
                 "amount":10000,"startDate":"2027-01-01","endDate":"2027-12-31"}
                """;
        mockMvc.perform(as(post("/api/grc/contracts"), "tnt_demo", "u_reader", "EMPLOYEE",
                        "grc:read")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/contracts"), "tnt_demo", "u_writer", "EMPLOYEE",
                        "grc:read", "grc:contract:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    void approveRequiresDedicatedPermission() throws Exception {
        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_002/approve"), "tnt_demo",
                        "u_writer", "EMPLOYEE", "grc:read", "grc:contract:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_002/approve"), "tnt_demo",
                        "u_approver", "TENANT_ADMIN", "grc:read", "grc:contract:approve")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"decision\":\"APPROVE\",\"comment\":\"同意\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
    }

    @Test
    void signRequiresDedicatedPermission() throws Exception {
        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_004/sign"), "tnt_demo", "u_writer",
                        "EMPLOYEE", "grc:read", "grc:contract:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signType\":\"INTERNAL\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_004/sign"), "tnt_demo",
                        "u_signer", "TENANT_ADMIN", "grc:read", "grc:contract:sign")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"signType\":\"INTERNAL\",\"signerName\":\"签署人\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SIGNED"));
    }

    @Test
    void archiveRequiresDedicatedPermission() throws Exception {
        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_005/archive"), "tnt_demo", "u_writer",
                        "EMPLOYEE", "grc:read", "grc:contract:write")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/grc/contracts/ctr_demo_008/archive"), "tnt_demo",
                        "u_archivist", "TENANT_ADMIN", "grc:read", "grc:contract:archive")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"remark\":\"终止后归档\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("ARCHIVED"));
    }
}

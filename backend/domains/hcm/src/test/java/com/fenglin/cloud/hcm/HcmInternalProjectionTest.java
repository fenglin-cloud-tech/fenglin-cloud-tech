package com.fenglin.cloud.hcm;

import java.nio.charset.StandardCharsets;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 服务间员工组织投影：部门成本中心、直属上级与在职状态可供费用域同步。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_internal_projection;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class HcmInternalProjectionTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void exposesTenantEmployeeOrganizationProjection() throws Exception {
        String body = mockMvc.perform(get("/internal/hcm/employees?tenantId=tnt_demo")
                        .header("X-FL-User", "fl-biz-expense")
                        .header("X-FL-User-Name", "费用服务")
                        .header("X-FL-Tenant", "tnt_demo")
                        .header("X-FL-Client", "fl-biz-expense"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(10))
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode data = MAPPER.readTree(body).path("data");
        JsonNode zhangsan = null;
        for (JsonNode node : data) {
            if ("emp_demo_001".equals(node.path("employeeId").asText())) {
                zhangsan = node;
                break;
            }
        }
        Assertions.assertNotNull(zhangsan);
        assertEquals("研发中心", zhangsan.path("departmentName").asText());
        assertEquals("CC-RD-001", zhangsan.path("costCenter").asText());
        assertEquals("李雷", zhangsan.path("managerName").asText());
        assertEquals("ACTIVE", zhangsan.path("status").asText());
        assertEquals("u_zhangsan", zhangsan.path("iamUserId").asText());
    }
}

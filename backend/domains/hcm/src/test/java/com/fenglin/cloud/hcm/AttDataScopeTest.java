package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 三级数据范围：员工本人、经理本团队（部门子树）、HR 管理员全租户；
 * 同时验证按部门排班与模板排班可落地。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_scope;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttDataScopeTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Test
    void employeeManagerAndHrSeeDifferentScopes() throws Exception {
        mockMvc.perform(as(get("/api/hcm/attendance/records?employeeId=emp_demo_006"), "tnt_demo",
                        "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/hcm/attendance/records?employeeId=emp_demo_006"
                        + "&from=2026-12-01&to=2026-12-31"), "tnt_demo", "u_hrmanager",
                        "HR_MANAGER", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(as(get("/api/hcm/attendance/records?employeeId=emp_demo_009"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/hcm/attendance/records?employeeId=emp_demo_009"
                        + "&from=2026-12-01&to=2026-12-31"), "tnt_demo", "u_hradmin",
                        "HR_ADMIN", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        mockMvc.perform(as(get("/api/hcm/attendance/team?date=2026-12-16"), "tnt_demo",
                        "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].employeeId").value("emp_demo_001"));

        mockMvc.perform(as(get("/api/hcm/attendance/team?date=2026-12-16"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(4));

        mockMvc.perform(as(get("/api/hcm/attendance/team?date=2026-12-16"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(10));

        mockMvc.perform(as(get("/api/hcm/attendance/summary?month=2026-12"), "tnt_demo",
                        "u_zhangsan", "EMPLOYEE", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employees.length()").value(1))
                .andExpect(jsonPath("$.data.employees[0].employeeId").value("emp_demo_001"));

        mockMvc.perform(as(get("/api/hcm/attendance/summary?month=2026-12"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employees.length()").value(10));
    }

    @Test
    void scheduleByDepartmentAndTemplate() throws Exception {
        JsonNode byDepartment = postJson("""
                {"departmentId":"dept_demo_rd","shiftId":"shift_std",
                 "startDate":"2027-01-04","endDate":"2027-01-05"}
                """);
        assertEquals(8, byDepartment.path("data").size());
        assertEquals("DEPARTMENT", byDepartment.path("data").get(0).path("source").asText());

        mockMvc.perform(as(get("/api/hcm/attendance/schedules?departmentId=dept_demo_rd"
                        + "&from=2027-01-04&to=2027-01-05"), "tnt_demo", "u_hradmin",
                        "HR_ADMIN", "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(8));

        JsonNode byTemplate = postJson("""
                {"employeeId":"emp_demo_001","templateId":"sched_tpl_flex",
                 "startDate":"2027-01-06","endDate":"2027-01-08"}
                """);
        assertEquals(3, byTemplate.path("data").size());
        assertEquals("弹性班", byTemplate.path("data").get(0).path("shiftName").asText());
        assertEquals("TEMPLATE", byTemplate.path("data").get(0).path("source").asText());
    }

    private JsonNode postJson(String body) throws Exception {
        String response = mockMvc.perform(as(post("/api/hcm/attendance/schedules"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:schedule:write")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response);
    }
}

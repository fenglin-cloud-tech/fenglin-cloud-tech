package com.fenglin.cloud.hcm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 请假额度与审批路由：额度扣减、超额拦截、直属上级审批与 HR 队列、本人不可自审。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_leave;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttLeaveTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void leaveQuotaIsDeductedOnApproval() throws Exception {
        mockMvc.perform(as(get("/api/hcm/attendance/meta"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.data.leaveTypes.length()").value(5))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.data.shifts.length()").value(3))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.data.templates.length()").value(2));

        JsonNode applied = postJson("/api/hcm/attendance/leaves", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", """
                        {"leaveTypeId":"lt_demo_annual","startDate":"2026-12-21",
                         "endDate":"2026-12-22","reason":"家中有事"}
                        """, "att:read", "att:clock");
        String leaveId = applied.path("data").path("id").asText();
        assertEquals("PENDING", applied.path("data").path("status").asText());
        assertEquals(2.0, applied.path("data").path("days").asDouble(), 0.001);
        assertEquals("李雷", applied.path("data").path("approverName").asText());
        assertEquals("MANAGER", applied.path("data").path("approverSource").asText());

        postJson("/api/hcm/attendance/leaves/" + leaveId + "/approve", "tnt_demo", "u_hradmin",
                "HR_ADMIN", "{\"comment\":\"同意\"}", "att:read", "att:leave:approve");

        JsonNode meta = getJson("/api/hcm/attendance/meta?year=2026", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", "att:read");
        JsonNode annual = findBalance(meta, "年假");
        assertEquals(10.0, annual.path("grantedDays").asDouble(), 0.001);
        assertEquals(4.0, annual.path("usedDays").asDouble(), 0.001);
        assertEquals(6.0, annual.path("remainingDays").asDouble(), 0.001);
        assertEquals(1, outboxCount(AttTopics.LEAVE_APPROVED, "leaveRequestId", leaveId));
    }

    @Test
    void approvalRoutesToManagerAndBlocksSelfApproval() throws Exception {
        JsonNode reportLeave = postJson("/api/hcm/attendance/leaves", "tnt_demo", "u_hradmin",
                "HR_ADMIN", """
                        {"employeeId":"emp_demo_010","leaveTypeId":"lt_demo_annual",
                         "startDate":"2026-12-23","endDate":"2026-12-23","reason":"个人事务"}
                        """, "att:read", "att:clock");
        String leaveId = reportLeave.path("data").path("id").asText();
        assertEquals("王强", reportLeave.path("data").path("approverName").asText());

        mockMvc.perform(as(post("/api/hcm/attendance/leaves/" + leaveId + "/approve"), "tnt_demo",
                        "u_zhangsan", "EMPLOYEE", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("FL100403"));

        postJson("/api/hcm/attendance/leaves/" + leaveId + "/approve", "tnt_demo", "u_hrmanager",
                "HR_MANAGER", "{}", "att:read", "att:leave:approve");

        JsonNode ownLeave = postJson("/api/hcm/attendance/leaves", "tnt_demo", "u_hrmanager",
                "HR_MANAGER", """
                        {"leaveTypeId":"lt_demo_annual","startDate":"2026-12-24",
                         "endDate":"2026-12-24","reason":"本人请假"}
                        """, "att:read", "att:clock");
        String ownId = ownLeave.path("data").path("id").asText();
        assertEquals("韩梅梅", ownLeave.path("data").path("approverName").asText());
        mockMvc.perform(as(post("/api/hcm/attendance/leaves/" + ownId + "/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void insufficientQuotaIsRejectedOnApproval() throws Exception {
        JsonNode tenDays = postJson("/api/hcm/attendance/leaves", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", """
                        {"leaveTypeId":"lt_demo_annual","startDate":"2027-01-04",
                         "endDate":"2027-01-15","reason":"春节前休假"}
                        """, "att:read", "att:clock");
        String first = tenDays.path("data").path("id").asText();
        assertEquals(10.0, tenDays.path("data").path("days").asDouble(), 0.001);
        postJson("/api/hcm/attendance/leaves/" + first + "/approve", "tnt_demo", "u_hradmin",
                "HR_ADMIN", "{}", "att:read", "att:leave:approve");

        JsonNode extra = postJson("/api/hcm/attendance/leaves", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", """
                        {"leaveTypeId":"lt_demo_annual","startDate":"2027-01-18",
                         "endDate":"2027-01-19","reason":"追加休假"}
                        """, "att:read", "att:clock");
        mockMvc.perform(as(post("/api/hcm/attendance/leaves/"
                                + extra.path("data").path("id").asText() + "/approve"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .jsonPath("$.code").value("FL100422"));
    }

    @Test
    void overtimeApprovalCreditsCompTime() throws Exception {
        JsonNode applied = postJson("/api/hcm/attendance/overtimes", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", """
                        {"overtimeDate":"2026-12-20","startTime":"09:00","endTime":"12:00",
                         "type":"WEEKEND","reason":"版本发布","compTime":true}
                        """, "att:read", "att:clock");
        assertEquals(3.0, applied.path("data").path("hours").asDouble(), 0.001);
        assertEquals(0.38, applied.path("data").path("compTimeDays").asDouble(), 0.001);
        String overtimeId = applied.path("data").path("id").asText();

        postJson("/api/hcm/attendance/overtimes/" + overtimeId + "/approve", "tnt_demo",
                "u_hradmin", "HR_ADMIN", "{\"comment\":\"同意调休\"}", "att:read", "att:leave:approve");

        JsonNode meta = getJson("/api/hcm/attendance/meta?year=2026", "tnt_demo", "u_zhangsan",
                "EMPLOYEE", "att:read");
        JsonNode comp = findBalance(meta, "调休");
        assertEquals(0.88, comp.path("grantedDays").asDouble(), 0.001);
        assertEquals(0.88, comp.path("remainingDays").asDouble(), 0.001);
        assertEquals(1, outboxCount(AttTopics.OVERTIME_APPROVED, "overtimeId", overtimeId));
    }

    private JsonNode postJson(String path, String tenantId, String userId, String role, String body,
                              String... permissions) throws Exception {
        String response = mockMvc.perform(as(post(path), tenantId, userId, role, permissions)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response);
    }

    private JsonNode getJson(String path, String tenantId, String userId, String role,
                             String... permissions) throws Exception {
        String response = mockMvc.perform(as(get(path), tenantId, userId, role, permissions))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return MAPPER.readTree(response);
    }

    private static JsonNode findBalance(JsonNode meta, String name) {
        for (JsonNode item : meta.path("data").path("leaveBalances")) {
            if (name.equals(item.path("leaveTypeName").asText())) {
                return item;
            }
        }
        throw new AssertionError("未找到假期额度：" + name);
    }

    private int outboxCount(String topic, String idField, String id) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ? AND payload LIKE ?
                """, Integer.class, topic, "%\"" + idField + "\":\"" + id + "\"%");
        return count == null ? 0 : count;
    }
}

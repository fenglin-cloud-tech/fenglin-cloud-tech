package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import com.fenglin.cloud.hcm.event.HcmTopics;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号联动失败闭环：IAM 不可用时入职整体回滚，不产生员工档案与入职事件。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_account_failure;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class HcmAccountFailureTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void onboardingRollsBackWhenIamUnavailable() throws Exception {
        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"EMP-T-301","name":"回滚验证","departmentId":"dept_demo_hr",
                                 "positionId":"pos_demo_hrbp","hireDate":"2026-12-22"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("FL100503"));

        mockMvc.perform(as(get("/api/hcm/employees"), "tnt_demo", "HR_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10));

        Integer events = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = ?
                """, Integer.class, HcmTopics.EMPLOYEE_ONBOARDED);
        assertEquals(0, events);
    }
}

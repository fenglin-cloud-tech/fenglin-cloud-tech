package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.AttTestSupport.as;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：att:read / att:clock / att:schedule:write / att:leave:approve / att:summary:close
 * 各自独立生效，员工本人不具备排班与审批权限。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:att_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class AttPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readAndClockRequireTheirOwnPermissions() throws Exception {
        mockMvc.perform(as(get("/api/hcm/attendance/today"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/hcm/attendance/clock"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"clockType\":\"IN\",\"clockTime\":\"2026-12-18T09:00:00\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/hcm/attendance/today"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read"))
                .andExpect(status().isOk());
    }

    @Test
    void scheduleWriteRequiresPermissionAndTeamScope() throws Exception {
        mockMvc.perform(as(post("/api/hcm/attendance/shifts"), "tnt_demo", "u_hradmin",
                        "HR_ADMIN", "att:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"NIGHT","name":"夜班","startTime":"22:00","endTime":"06:00",
                                 "breakMinutes":60,"flexMinutes":0,"lateGraceMinutes":10,
                                 "earlyGraceMinutes":5}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/hcm/attendance/shifts"), "tnt_demo", "u_hradmin",
                        "HR_ADMIN", "att:read", "att:schedule:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"NIGHT","name":"夜班","startTime":"22:00","endTime":"06:00",
                                 "breakMinutes":60,"flexMinutes":0,"lateGraceMinutes":10,
                                 "earlyGraceMinutes":5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("NIGHT"))
                .andExpect(jsonPath("$.data.workHours").value(7.0));

        mockMvc.perform(as(put("/api/hcm/attendance/shifts/shift_std"), "tnt_demo", "u_hradmin",
                        "HR_ADMIN", "att:read", "att:schedule:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"标准班（调整）","startTime":"09:00",
                                 "endTime":"18:30","breakMinutes":60,"flexMinutes":0,
                                 "lateGraceMinutes":10,"earlyGraceMinutes":5,"status":"ACTIVE"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("标准班（调整）"));

        mockMvc.perform(as(post("/api/hcm/attendance/schedules"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "att:read", "att:schedule:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeId":"emp_demo_001","shiftId":"shift_std",
                                 "startDate":"2026-12-21","endDate":"2026-12-21"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvalsAndMonthCloseRequireDedicatedPermissions() throws Exception {
        mockMvc.perform(as(post("/api/hcm/attendance/leaves/lv_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(post("/api/hcm/attendance/leaves/lv_demo_002/approve"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "att:read", "att:leave:approve")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));

        mockMvc.perform(as(post("/api/hcm/attendance/summary/2026-12/close"), "tnt_demo",
                        "u_hradmin", "HR_ADMIN", "att:read")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(get("/api/hcm/attendance/meta"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "att:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.clockSources.length()").value(2));
    }
}

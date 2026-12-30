package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static com.fenglin.cloud.hcm.HcmTestSupport.asUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 权限点校验：hcm:read / hcm:employee:write / hcm:org:write / hcm:employee:offboard
 * 缺一不可，且组织维护需全部数据范围（HR 经理仅能维护本子树）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_permission;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class HcmPermissionTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresHcmReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/hcm/employees"), "tnt_demo", "EMPLOYEE", "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/hcm/employees"), "tnt_demo", "EMPLOYEE", "hcm:read"))
                .andExpect(status().isOk());
    }

    @Test
    void onboardRequiresEmployeeWritePermission() throws Exception {
        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_MANAGER", "hcm:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"EMP-T-001","name":"测试","departmentId":"dept_demo_hr",
                                 "positionId":"pos_demo_hrbp"}
                                """))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/hcm/employees"), "tnt_demo", "HR_ADMIN", "hcm:read",
                        "hcm:employee:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"employeeNo":"EMP-T-001","name":"测试","departmentId":"dept_demo_hr",
                                 "positionId":"pos_demo_hrbp"}
                                """))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("FL100503"));
    }

    @Test
    void offboardRequiresDedicatedPermission() throws Exception {
        mockMvc.perform(as(post("/api/hcm/employees/emp_demo_005/offboard"), "tnt_demo", "HR_MANAGER",
                        "hcm:read", "hcm:employee:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"个人原因\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    @Test
    void orgWriteRequiresPermissionAndFullScope() throws Exception {
        mockMvc.perform(as(post("/api/hcm/departments"), "tnt_demo", "HR_ADMIN", "hcm:read")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"QA\",\"name\":\"质量部\",\"parentId\":\"dept_demo_hq\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(asUser(post("/api/hcm/departments"), "tnt_demo", "u_hrmanager",
                        "HR_MANAGER", "hcm:read", "hcm:org:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"QA\",\"name\":\"质量部\",\"parentId\":\"dept_demo_hq\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/hcm/departments"), "tnt_demo", "TENANT_ADMIN",
                        "hcm:read", "hcm:org:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"QA\",\"name\":\"质量部\",\"parentId\":\"dept_demo_hq\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.code").value("QA"))
                .andExpect(jsonPath("$.data.level").value(2));
    }

    @Test
    void hrManagerCannotTransferBeyondSubtree() throws Exception {
        mockMvc.perform(asUser(post("/api/hcm/employees/emp_demo_006/transfer"), "tnt_demo",
                        "u_hrmanager", "HR_MANAGER", "hcm:read", "hcm:employee:write")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"departmentId":"dept_demo_rd","positionId":"pos_demo_engineer",
                                 "managerId":"emp_demo_004"}
                                """))
                .andExpect(status().isForbidden());
    }
}

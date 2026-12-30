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
 * 培训与学习权限点：hcm:training:read / write / publish 三层读写分离，
 * 员工自助可查询本人档案与报名，但不能创建课程、计划与审批。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:training_permission;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class TrainingPermissionTest {

    private static final String[] READ = {"hcm:training:read"};
    private static final String[] READ_WRITE = {"hcm:training:read", "hcm:training:write"};

    @Autowired
    private MockMvc mockMvc;

    @Test
    void readRequiresTrainingReadPermission() throws Exception {
        mockMvc.perform(as(get("/api/hcm/training/courses"), "tnt_demo", "EMPLOYEE",
                        "workbench:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(as(get("/api/hcm/training/courses"), "tnt_demo", "EMPLOYEE", READ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").isNumber())
                .andExpect(jsonPath("$.data.items[0].status").value("PUBLISHED"));
    }

    @Test
    void createCourseRequiresWriteAndManageScope() throws Exception {
        String body = """
                {"courseNo":"TRN-PERM-001","title":"权限验证课程","category":"GENERAL",
                 "deliveryMode":"ONLINE","provider":"INTERNAL","creditHours":2}
                """;
        mockMvc.perform(as(post("/api/hcm/training/courses"), "tnt_demo", "HR_ADMIN", READ)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());

        mockMvc.perform(asUser(post("/api/hcm/training/courses"), "tnt_demo", "u_hrmanager",
                        "HR_MANAGER", READ_WRITE)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DRAFT"));

        mockMvc.perform(asUser(post("/api/hcm/training/courses"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", READ_WRITE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"courseNo":"TRN-PERM-002","title":"员工越权课程",
                                 "category":"GENERAL","creditHours":1}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    @Test
    void publishRequiresPublishPermission() throws Exception {
        mockMvc.perform(as(post("/api/hcm/training/courses/crs_demo_004/publish"), "tnt_demo",
                        "HR_MANAGER", READ_WRITE))
                .andExpect(status().isForbidden());

        mockMvc.perform(as(post("/api/hcm/training/courses/crs_demo_004/publish"), "tnt_demo",
                        "HR_ADMIN", "hcm:training:read", "hcm:training:write",
                        "hcm:training:publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"));

        mockMvc.perform(as(post("/api/hcm/training/enrollments/enr_demo_007/approve"), "tnt_demo",
                        "HR_MANAGER", READ_WRITE)
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void employeeSelfCannotReadPlansOrCompliance() throws Exception {
        mockMvc.perform(asUser(get("/api/hcm/training/plans"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", READ))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));

        mockMvc.perform(asUser(get("/api/hcm/training/compliance"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", READ))
                .andExpect(status().isForbidden());

        mockMvc.perform(asUser(get("/api/hcm/training/records"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", READ))
                .andExpect(status().isOk());
    }

    @Test
    void missingTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/hcm/training/courses")
                        .header("X-FL-User", "u_test")
                        .header("X-FL-Perms", "hcm:training:read"))
                .andExpect(status().isUnauthorized());
    }
}

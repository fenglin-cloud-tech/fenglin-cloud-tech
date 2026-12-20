package com.fenglin.cloud.hcm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.hcm.HcmTestSupport.as;
import static com.fenglin.cloud.hcm.HcmTestSupport.asUser;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 跨租户隔离与数据范围：租户内按组织树收敛，跨租户一律 404。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:hcm_isolation;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.hcm.iam-base-url="
})
@AutoConfigureMockMvc
class HcmTenantIsolationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void orgTreeReturnsDepartmentHierarchy() throws Exception {
        mockMvc.perform(as(get("/api/hcm/org/tree"), "tnt_demo", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tenantId").value("tnt_demo"))
                .andExpect(jsonPath("$.data.legalEntities.length()").value(1))
                .andExpect(jsonPath("$.data.legalEntities[0].departments[0].name").value("集团总部"))
                .andExpect(jsonPath("$.data.legalEntities[0].departments[0].children.length()").value(3))
                .andExpect(jsonPath("$.data.departmentCount").value(4))
                .andExpect(jsonPath("$.data.employeeCount").value(10));
    }

    @Test
    void employeeListIsScopedByTenantAndFilters() throws Exception {
        mockMvc.perform(as(get("/api/hcm/employees"), "tnt_demo", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items.length()").value(10));

        mockMvc.perform(as(get("/api/hcm/employees?departmentId=dept_demo_hr"), "tnt_demo",
                        "TENANT_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4));

        mockMvc.perform(as(get("/api/hcm/employees?status=PROBATION"), "tnt_demo",
                        "TENANT_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(3));

        mockMvc.perform(as(get("/api/hcm/employees?keyword=张三"), "tnt_demo",
                        "TENANT_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("emp_demo_001"));

        mockMvc.perform(as(get("/api/hcm/employees"), "tnt_second", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void employeeDetailCannotBeReadAcrossTenants() throws Exception {
        mockMvc.perform(as(get("/api/hcm/employees/emp_demo_001"), "tnt_demo", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.employee.department.name").value("研发中心"))
                .andExpect(jsonPath("$.data.employee.manager.name").value("李雷"))
                .andExpect(jsonPath("$.data.contracts.length()").value(1));

        mockMvc.perform(as(get("/api/hcm/employees/emp_demo_001"), "tnt_second",
                        "TENANT_ADMIN", HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FL100404"));
    }

    @Test
    void employeeSelfOnlySeesOwnRecord() throws Exception {
        mockMvc.perform(asUser(get("/api/hcm/employees"), "tnt_demo", "u_zhangsan", "EMPLOYEE",
                        "hcm:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("emp_demo_001"));

        mockMvc.perform(asUser(get("/api/hcm/employees/emp_demo_002"), "tnt_demo", "u_zhangsan",
                        "EMPLOYEE", "hcm:read"))
                .andExpect(status().isForbidden());

        mockMvc.perform(asUser(get("/api/hcm/employees"), "tnt_second", "u_lisi", "EMPLOYEE",
                        "hcm:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].id").value("emp_second_001"));
    }

    @Test
    void hrManagerSeesOwnDepartmentSubtree() throws Exception {
        mockMvc.perform(asUser(get("/api/hcm/employees"), "tnt_demo", "u_hrmanager", "HR_MANAGER",
                        "hcm:read", "hcm:employee:write"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.items[0].department.name").value("人力资源部"));
    }

    @Test
    void directoryIsScopedByTenant() throws Exception {
        mockMvc.perform(as(get("/api/hcm/directory"), "tnt_demo", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(10))
                .andExpect(jsonPath("$.data.items[0].departmentName").isNotEmpty());

        mockMvc.perform(as(get("/api/hcm/directory"), "tnt_second", "TENANT_ADMIN",
                        HcmTestSupport.ALL_PERMISSIONS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void missingTenantIsRejected() throws Exception {
        mockMvc.perform(get("/api/hcm/employees")
                        .header("X-FL-User", "u_test")
                        .header("X-FL-Perms", "hcm:read"))
                .andExpect(status().isUnauthorized());
    }
}

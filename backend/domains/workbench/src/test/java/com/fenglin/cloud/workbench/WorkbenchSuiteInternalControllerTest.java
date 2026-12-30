package com.fenglin.cloud.workbench;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.workbench.WorkbenchTestSupport.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 套件应用物化内部接口：创建 wb_app/订阅、重复调用幂等、卸载停用。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:wb_suite_materialize;"
                + "MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.workbench.tenant-base-url="
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class WorkbenchSuiteInternalControllerTest {

    private static final String BODY = """
            {"tenantId":"tnt_demo","suiteCode":"manufacturing","version":"1.0.0","apps":[
              {"appId":"fl-suite-mom-bom","name":"工艺与 BOM","brand":"丰麟云枢",
               "domain":"MOM","description":"套件物化测试","entryPath":"/apps/mom?tab=bom",
               "unitCode":"P2-01","required":true,"sortOrder":1},
              {"appId":"fl-suite-mom-quality","name":"质量管理","brand":"丰麟云枢",
               "domain":"MOM","description":"套件物化测试","entryPath":"/apps/mom?tab=quality",
               "unitCode":"P2-04","required":false,"sortOrder":2}
            ]}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    @Order(1)
    void materializesAppsAndSubscriptions() throws Exception {
        mockMvc.perform(as(post("/api/internal/workbench/apps/materialize"), "tnt_demo",
                        "admin.suite.install")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(2))
                .andExpect(jsonPath("$.data.updated").value(0))
                .andExpect(jsonPath("$.data.skipped").value(0));

        assertThat(jdbc.queryForObject("""
                SELECT unit_code FROM wb_app
                 WHERE tenant_id = 'tnt_demo' AND app_id = 'fl-suite-mom-bom'
                """, String.class)).isEqualTo("P2-01");
        assertThat(jdbc.queryForObject("""
                SELECT source FROM wb_app
                 WHERE tenant_id = 'tnt_demo' AND app_id = 'fl-suite-mom-bom'
                """, String.class)).isEqualTo("SUITE");
        assertThat(jdbc.queryForObject("""
                SELECT status FROM wb_app_subscription
                 WHERE tenant_id = 'tnt_demo' AND app_id = 'fl-suite-mom-quality'
                """, String.class)).isEqualTo("SUBSCRIBED");
    }

    @Test
    @Order(2)
    void repeatedMaterializeIsIdempotent() throws Exception {
        mockMvc.perform(as(post("/api/internal/workbench/apps/materialize"), "tnt_demo",
                        "admin.suite.install")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.created").value(0))
                .andExpect(jsonPath("$.data.skipped").value(2));
    }

    @Test
    @Order(3)
    void disableMarksSubscriptionsDisabled() throws Exception {
        String body = """
                {"tenantId":"tnt_demo","suiteCode":"manufacturing",
                 "appIds":["fl-suite-mom-bom","fl-suite-mom-quality"],"reason":"测试卸载"}
                """;
        mockMvc.perform(as(post("/api/internal/workbench/apps/disable"), "tnt_demo",
                        "admin.suite.uninstall")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.disabled").value(2));
        assertThat(jdbc.queryForObject("""
                SELECT COUNT(*) FROM wb_app_subscription
                 WHERE tenant_id = 'tnt_demo' AND suite_code = 'manufacturing'
                   AND status = 'DISABLED'
                """, Integer.class)).isEqualTo(2);
    }
}

package com.fenglin.cloud.search;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import static com.fenglin.cloud.search.SearchTestSupport.as;
import static com.fenglin.cloud.search.SearchTestSupport.doc;
import static com.fenglin.cloud.search.SearchTestSupport.upsert;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 搜索 API 与四层权限过滤：租户 / 单元 / 数据范围 / 权限码，任一层缺失即 0 命中（fail-closed）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:search_api;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class SearchApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeAll
    void seed() throws Exception {
        seed("tnt_a", "crm.customer", "crm.customer:C001", "华东客户 张三",
                "重点客户", "客户合作资料", "FL-CRM-01", "crm.account.read", "u_a",
                "/root/sales/", "fl-crm", "OPEN", 1);
        seed("tnt_a", "crm.customer", "crm.customer:C002", "华南客户 李四",
                "普通客户", "客户拜访记录", "FL-CRM-01", "crm.account.read", "u_b",
                "/root/finance/", "fl-crm", "OPEN", 1);
        seed("tnt_a", "hcm.employee", "hcm.employee:E001", "员工 张三",
                "组织人事档案", "员工任职信息", "FL-HCM-01", "hcm.employee.read", "u_a",
                "/root/sales/", "fl-hcm", "ACTIVE", 1);
        seed("tnt_b", "crm.customer", "crm.customer:B001", "客户 王五",
                "其它租户客户", "不应被租户 A 检索到", "FL-CRM-01", "crm.account.read", "u_a",
                "/root/sales/", "fl-crm", "OPEN", 1);
    }

    @Test
    void registryCoversThreeFamiliesAndVerticalUnits() {
        Integer families = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT index_family) FROM search_index_def", Integer.class);
        Integer units = jdbc.queryForObject(
                "SELECT COUNT(DISTINCT unit_code) FROM search_index_def", Integer.class);
        Integer objects = jdbc.queryForObject(
                "SELECT COUNT(*) FROM search_index_def", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(3, families);
        // 47 个运营单元 + 6 个垂直单元（CLN-V01/CLN-V02a/EDU-STU/EDU-ACA/SCM-TMS-01/CRM-V01）
        org.junit.jupiter.api.Assertions.assertEquals(53, units);
        // 59 个运营对象 + 6 个垂直对象（患者/挂号/学生/班级/运单/POS 订单）
        org.junit.jupiter.api.Assertions.assertTrue(objects != null && objects >= 65);
        System.out.println("search registry objects=" + objects + ", units=" + units);
    }

    @Test
    void tenantUnitAndPermissionFilterAreEnforced() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-CRM-01", "ALL", "/root/sales/", "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items.length()").value(2))
                .andExpect(jsonPath("$.data.partial").value(false));
    }

    @Test
    void unsubscribedUnitHidesDocuments() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-HCM-01", "ALL", "/root/sales/", "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void missingPermissionHidesDocuments() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "员工"), "tnt_a", "u_a",
                        "FL-HCM-01", "ALL", "/root/sales/", "search:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void selfDataScopeOnlySeesOwnRecords() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-CRM-01", "SELF", "/root/sales/", "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].ownerId").value("u_a"));
    }

    @Test
    void orgSubScopeSeesSubtree() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-CRM-01", "ORG_SUB", "/root/sales/", "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.items[0].docId").value("crm.customer:C001"));
    }

    @Test
    void missingAclLayersFailClosed() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        null, null, null, "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));

        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-CRM-01", null, null, "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void tenantCannotBeOverriddenByQueryParameter() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户").param("tenantId", "tnt_b"),
                        "tnt_a", "u_a", "FL-CRM-01", "ALL", "/root/sales/",
                        "search:read", "crm.account.read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL150101"));
    }

    @Test
    void suggestReturnsTitlePrefix() throws Exception {
        mockMvc.perform(as(get("/api/search/suggest").param("q", "华东").param("limit", "5"),
                        "tnt_a", "u_a", "FL-CRM-01", "ALL", "/root/sales/",
                        "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].text").value("华东客户 张三"))
                .andExpect(jsonPath("$.data.items[0].type").value("crm.customer"));
    }

    @Test
    void facetsCountWithinAcl() throws Exception {
        mockMvc.perform(as(get("/api/search/facets").param("q", "客户")
                                .param("facetFields", "type,status"),
                        "tnt_a", "u_a", "FL-CRM-01", "ALL", "/root/sales/",
                        "search:read", "crm.account.read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.facets.type[0].value").value("crm.customer"))
                .andExpect(jsonPath("$.data.facets.type[0].count").value(2))
                .andExpect(jsonPath("$.data.facets.status[0].value").value("OPEN"));
    }

    @Test
    void deepPagingIsRejected() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户").param("page", "51")
                                .param("size", "20"),
                        "tnt_a", "u_a", "FL-CRM-01", "ALL", "/root/sales/",
                        "search:read", "crm.account.read"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL150103"));
    }

    @Test
    void invalidFilterFieldIsRejected() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户")
                                .param("filters", "{\"secret\":\"x\"}"),
                        "tnt_a", "u_a", "FL-CRM-01", "ALL", "/root/sales/",
                        "search:read", "crm.account.read"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL150101"));
    }

    @Test
    void queryWithoutSearchPermissionIsRejected() throws Exception {
        mockMvc.perform(as(get("/api/search").param("q", "客户"), "tnt_a", "u_a",
                        "FL-CRM-01", "ALL", "/root/sales/"))
                .andExpect(status().isForbidden());
    }

    private void seed(String tenant, String type, String docId, String title, String summary,
                      String body, String unit, String permission, String owner, String orgPath,
                      String appId, String status, int version) throws Exception {
        mockMvc.perform(upsert(tenant, type, docId, "idem-" + tenant + "-" + docId,
                        doc(tenant, type, docId, title, summary, body, unit, permission, owner,
                                orgPath, appId, status, version)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.indexed").value(true));
    }
}

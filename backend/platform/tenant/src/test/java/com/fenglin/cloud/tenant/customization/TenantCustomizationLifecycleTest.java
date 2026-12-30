package com.fenglin.cloud.tenant.customization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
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
import org.springframework.test.web.servlet.MvcResult;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 六类租户自定义：无代码边界、草稿/发布/回滚、配置分层与生效配置（AC-01-06/07）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:tenant_custom;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.catalog-dir=src/test/resources/industry-suites",
        "fl.suite.install.mode=SYNC"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class TenantCustomizationLifecycleTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String TENANT = "tnt_demo";
    private static final String SUITE = "mfg-demo";
    private static final String VERSION = "1.1.0";
    private static String fieldCustomizationId;
    private static String fieldV2Id;
    private static String configHash;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    @BeforeEach
    void seedProjection() throws Exception {
        jdbc.update("""
                MERGE INTO tenant (tenant_id, tenant_code, tenant_name, isolation_level,
                    plan_code, status, seat_quota, created_at)
                KEY (tenant_id) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, TENANT, "demo", "演示租户", 2, "ENTERPRISE", "ACTIVE", 100,
                Timestamp.from(Instant.now()));
        jdbc.update("""
                MERGE INTO suite_catalog_projection (suite_code, version, manifest_json,
                    config_schema_json, checksum, signature_key_id, status, replacement, synced_at)
                KEY (suite_code, version) VALUES (?, ?, ?, ?, ?, NULL, 'PUBLISHED', NULL, ?)
                """, SUITE, VERSION, MAPPER.writeValueAsString(manifest()),
                MAPPER.writeValueAsString(manifest().path("contents").path("configSchema")),
                "a".repeat(64), Timestamp.from(Instant.now()));
        jdbc.update("""
                MERGE INTO tenant_feature_flag (tenant_id, flag_key, enabled, source,
                    suite_code, updated_by, updated_at)
                KEY (tenant_id, flag_key) VALUES (?, ?, FALSE, 'MANUAL', ?, 'u_platform', ?)
                """, TENANT, "suite.expense.auto_audit", SUITE,
                Timestamp.from(Instant.now()));
    }

    @Test
    @Order(1)
    void outOfBoundsConfigurationsAreRejected() throws Exception {
        assertRejected(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                "payload", Map.of("fieldCode", "amount", "dataType", "TEXT")));
        assertRejected(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                "payload", Map.of("fieldCode", "amount", "ddl", "CREATE TABLE t (id INT)")));
        assertRejected(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                "payload", Map.of("fieldCode", "amount", "newPermission", "expense.foo.write")));
        assertRejected(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                "payload", Map.of("fieldCode", "amount", "typeChange", true)));
        assertRejected(Map.of("objectType", "MENU", "suiteCode", SUITE,
                "payload", Map.of("menuId", "m-exp", "route", "https://evil.example/x")));
        assertRejected(Map.of("objectType", "FLOW", "suiteCode", SUITE,
                "payload", Map.of("flowKey", "exp-flow", "bpmnXml", "<xml/>")));
        assertRejected(Map.of("objectType", "DICTIONARY", "suiteCode", SUITE,
                "payload", Map.of("dictionaryCode", "exp_cat", "items", List.of(),
                        "delete", List.of("EXP-001"))));
        assertRejected(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                "payload", Map.of("fieldCode", "amount", "visible", false, "unknownLeaf", 1)));
    }

    @Test
    @Order(2)
    void draftPublishAndLayeringAreDeterministic() throws Exception {
        MvcResult created = mockMvc.perform(admin(post(customizationPath()))
                        .header("Idempotency-Key", "cst-create-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                                "payload", Map.of("fieldCode", "amount", "visible", false),
                                "description", "隐藏金额字段"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.version").value(1))
                .andReturn();
        fieldCustomizationId = data(created).path("customizationId").asText();

        // 同一对象只允许一份草稿
        mockMvc.perform(admin(post(customizationPath()))
                        .header("Idempotency-Key", "cst-create-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                                "payload", Map.of("fieldCode", "amount", "required", true)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL130103"));

        // 未发布前生效配置不含覆盖
        JsonNode before = effectiveConfig();
        assertThat(before.path("appliedOverrides")).isEmpty();
        assertThat(before.path("config").path("suite").path("notice").asText())
                .isEqualTo("默认通知");
        assertThat(before.path("config").path("platform").path("only").asText())
                .isEqualTo("平台值");

        MvcResult published = mockMvc.perform(admin(post(customizationPath() + "/"
                        + fieldCustomizationId + "/publish"))
                        .header("Idempotency-Key", "cst-publish-0001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andReturn();
        assertThat(data(published).path("version").asInt()).isEqualTo(1);

        JsonNode after = effectiveConfig();
        configHash = after.path("configHash").asText();
        assertThat(configHash).matches("^[a-f0-9]{64}$");
        assertThat(after.path("config").path("fields").path("amount").path("visible").asBoolean())
                .isFalse();
        assertThat(after.path("config").path("flags").path("suite.expense.auto_audit").asBoolean())
                .isFalse(); // 灰度开关覆盖套件默认 true
        assertThat(after.path("config").path("menus").path("m-exp").path("route").asText())
                .isEqualTo("/apps/expense");
        assertThat(after.path("appliedOverrides").get(0).path("objectType").asText())
                .isEqualTo("FIELD");
        assertThat(effectiveConfig().path("configHash").asText()).isEqualTo(configHash);

        // 已发布版本只读
        mockMvc.perform(admin(put(customizationPath() + "/" + fieldCustomizationId))
                        .header("Idempotency-Key", "cst-update-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                                "payload", Map.of("fieldCode", "amount", "visible", true)))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL130103"));

        // 重复发布已发布对象同样冲突
        mockMvc.perform(admin(post(customizationPath() + "/" + fieldCustomizationId
                        + "/publish"))
                        .header("Idempotency-Key", "cst-publish-0002"))
                .andExpect(status().isConflict());
    }

    @Test
    @Order(3)
    void rollbackCreatesNewPublishedVersionAndKeepsHistory() throws Exception {
        MvcResult second = mockMvc.perform(admin(post(customizationPath()))
                        .header("Idempotency-Key", "cst-create-0101")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("objectType", "FIELD", "suiteCode", SUITE,
                                "payload", Map.of("fieldCode", "amount", "visible", true),
                                "description", "再次显示金额"))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.version").value(2))
                .andReturn();
        fieldV2Id = data(second).path("customizationId").asText();
        mockMvc.perform(admin(post(customizationPath() + "/" + fieldV2Id + "/publish"))
                        .header("Idempotency-Key", "cst-publish-0101"))
                .andExpect(status().isOk());
        assertThat(effectiveConfig().path("config").path("fields").path("amount")
                .path("visible").asBoolean()).isTrue();

        MvcResult rolledBack = mockMvc.perform(admin(post(customizationPath() + "/" + fieldV2Id
                        + "/rollback"))
                        .header("Idempotency-Key", "cst-rollback-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetVersion\":1,\"reason\":\"回滚到隐藏金额\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.version").value(3))
                .andReturn();
        String rollbackId = data(rolledBack).path("customizationId").asText();
        assertThat(rollbackId).isNotEqualTo(fieldV2Id);

        JsonNode effective = effectiveConfig();
        assertThat(effective.path("config").path("fields").path("amount").path("visible")
                .asBoolean()).isFalse();
        assertThat(effective.path("appliedOverrides").get(0).path("version").asInt())
                .isEqualTo(3);

        Integer history = jdbc.queryForObject("""
                SELECT COUNT(*) FROM tenant_suite_customization_history
                 WHERE tenant_id = ? AND suite_code = ? AND object_type = 'FIELD'
                """, Integer.class, TENANT, SUITE);
        assertThat(history).isGreaterThanOrEqualTo(3);
        Integer rollbackEvents = jdbc.queryForObject("""
                SELECT COUNT(*) FROM outbox_event WHERE topic = 'fl.tenant.config.rollback.v1'
                """, Integer.class);
        assertThat(rollbackEvents).isGreaterThanOrEqualTo(1);

        // 回滚目标版本不存在 → 冲突
        mockMvc.perform(admin(post(customizationPath() + "/" + rollbackId + "/rollback"))
                        .header("Idempotency-Key", "cst-rollback-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetVersion\":99}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL130103"));
    }

    @Test
    @Order(4)
    void otherFiveObjectTypesCanBePublished() throws Exception {
        Map<String, Map<String, Object>> payloads = Map.of(
                "MENU", Map.of("menuId", "m-exp", "visible", false),
                "FLOW", Map.of("flowKey", "exp-flow", "timeoutHours", 8),
                "REPORT", Map.of("reportCode", "exp-report", "chartType", "BAR"),
                "DICTIONARY", Map.of("dictionaryCode", "exp_cat",
                        "items", List.of(Map.of("code", "exp-900", "name", "租户自定义"))),
                "FLAG", Map.of("flagKey", "suite.expense.notice", "value", true));
        int index = 0;
        for (Map.Entry<String, Map<String, Object>> entry : payloads.entrySet()) {
            MvcResult created = mockMvc.perform(admin(post(customizationPath()))
                            .header("Idempotency-Key", "cst-type-" + index++)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json(Map.of("objectType", entry.getKey(), "suiteCode", SUITE,
                                    "payload", entry.getValue()))))
                    .andExpect(status().isCreated())
                    .andReturn();
            String id = data(created).path("customizationId").asText();
            mockMvc.perform(admin(post(customizationPath() + "/" + id + "/publish"))
                            .header("Idempotency-Key", "cst-type-pub-" + index))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.status").value("PUBLISHED"));
        }
        JsonNode config = effectiveConfig().path("config");
        assertThat(config.path("menus").path("m-exp").path("visible").asBoolean()).isFalse();
        assertThat(config.path("flows").path("exp-flow").path("timeoutHours").asInt()).isEqualTo(8);
        assertThat(config.path("reports").path("exp-report").path("chartType").asText())
                .isEqualTo("BAR");
        assertThat(config.path("dictionaries").path("exp_cat").path("items").get(0)
                .path("code").asText()).isEqualTo("exp-900");
        assertThat(config.path("flags").path("suite.expense.notice").asBoolean()).isTrue();
        // 灰度开关优先级最高：tenant_feature_flag 关闭时覆盖租户开关
        assertThat(config.path("flags").path("suite.expense.auto_audit").asBoolean()).isFalse();

        MvcResult list = mockMvc.perform(admin(get(customizationPath())))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(data(list).path("items")).hasSizeGreaterThanOrEqualTo(7);
    }

    // ---------------------------------------------------------------- 工具

    private JsonNode effectiveConfig() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/internal/suites/" + SUITE + "/versions/"
                        + VERSION + "/effective-config")
                        .header("X-FL-Tenant", TENANT)
                        .header("X-FL-User", "u_tenant")
                        .header("X-FL-Roles", "TENANT_ADMIN"))
                .andExpect(status().isOk())
                .andReturn();
        return data(result);
    }

    private void assertRejected(Map<String, Object> body) throws Exception {
        mockMvc.perform(admin(post(customizationPath()))
                        .header("Idempotency-Key", "cst-invalid-" + Math.abs(body.hashCode()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(body)))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL130101"));
    }

    private static String customizationPath() {
        return "/api/admin/tenants/" + TENANT + "/suite-customizations";
    }

    private static String json(Object value) throws Exception {
        return MAPPER.writeValueAsString(value);
    }

    private JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_platform")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN")
                .header("X-FL-Tenant", TENANT);
    }

    private static ObjectNode manifest() {
        ObjectNode manifest = MAPPER.createObjectNode();
        ObjectNode contents = manifest.putObject("contents");
        ObjectNode menu = contents.putArray("menus").addObject();
        menu.put("menuId", "m-exp");
        menu.put("name", "费用报销");
        menu.put("appId", "fl-exp");
        menu.put("route", "/apps/expense");
        menu.put("sortOrder", 0);
        ObjectNode flag = contents.putArray("featureFlags").addObject();
        flag.put("flagKey", "suite.expense.auto_audit");
        flag.put("valueType", "BOOLEAN");
        flag.put("defaultValue", "true");
        ObjectNode noticeFlag = ((ArrayNode) contents.path("featureFlags")).addObject();
        noticeFlag.put("flagKey", "suite.expense.notice");
        noticeFlag.put("valueType", "BOOLEAN");
        noticeFlag.put("defaultValue", "false");
        ObjectNode schema = contents.putObject("configSchema");
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ObjectNode field = properties.putObject("field");
        field.put("type", "object");
        field.put("x-fl-scope", "tenant");
        field.put("x-fl-overridable", true);
        ObjectNode fieldProps = field.putObject("properties");
        fieldProps.putObject("visible").put("type", "boolean")
                .put("x-fl-scope", "tenant").put("x-fl-overridable", true);
        fieldProps.putObject("required").put("type", "boolean")
                .put("x-fl-scope", "tenant").put("x-fl-overridable", true);
        for (String type : List.of("menu", "flow", "report", "dictionary", "flag")) {
            ObjectNode node = properties.putObject(type);
            node.put("type", "object");
            node.put("x-fl-scope", "tenant");
            node.put("x-fl-overridable", true);
            if ("menu".equals(type)) {
                ObjectNode menuProps = node.putObject("properties");
                menuProps.putObject("visible").put("type", "boolean")
                        .put("x-fl-scope", "tenant").put("x-fl-overridable", true);
            }
        }
        properties.putObject("suite.notice").put("type", "string").put("default", "默认通知");
        ObjectNode platformOnly = properties.putObject("platform.only");
        platformOnly.put("type", "string");
        platformOnly.put("x-fl-scope", "platform");
        platformOnly.put("default", "平台值");
        ArrayNode units = contents.putArray("units");
        units.addObject().put("unitCode", "P0-1");
        return manifest;
    }
}

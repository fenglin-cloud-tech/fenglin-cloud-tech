package com.fenglin.cloud.suite;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.suite.bundle.FlSuiteArchive;
import com.fenglin.cloud.suite.bundle.TrustedKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 套件工厂主链路：上传 → 六步导入 → 重新校验/试装 → 三阶段评审 → 发布 → 召回恢复 → 导出。
 * 覆盖签名失败、版本冲突、清单非法（AC-01-02/03/08）。
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:suite_factory;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url=",
        "fl.suite.import.mode=SYNC",
        "fl.suite.storage-dir=target/suite-factory-storage"
})
@AutoConfigureMockMvc
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class SuiteFactoryFlowTest {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final String SUITE = "mfg-demo";
    private static final String EXPORT_KEY_ID = "fl-export-key";

    @DynamicPropertySource
    static void exportSigning(DynamicPropertyRegistry registry) {
        registry.add("fl.suite.export-signing.key-id", () -> EXPORT_KEY_ID);
        registry.add("fl.suite.export-signing.algorithm", () -> "Ed25519");
        registry.add("fl.suite.export-signing.private-key",
                SuiteArtifactFixtures::privateKeyBase64);
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private TrustedKeyRepository trustedKeys;

    private static String entryId;
    private static String businessReviewId;
    private static String checksum;

    @BeforeEach
    void registerTrustedKeys() {
        trustedKeys.register(SuiteArtifactFixtures.KEY_ID, "Ed25519",
                SuiteArtifactFixtures.publicKeyBase64(), "fenglin-platform", "ACTIVE");
        trustedKeys.register(SuiteArtifactFixtures.SM2_KEY_ID, "SM2-SM3",
                SuiteArtifactFixtures.sm2PublicKeyBase64(), "fenglin-platform", "ACTIVE");
        trustedKeys.register(EXPORT_KEY_ID, "Ed25519",
                SuiteArtifactFixtures.publicKeyBase64(), "fenglin-platform", "ACTIVE");
    }

    @Test
    @Order(1)
    void importValidatesSixStagesAndDryRun() throws Exception {
        JsonNode task = importArtifact(SuiteArtifactFixtures.artifact(SUITE, "1.4.0"),
                "import-key-0001");
        assertThat(task.path("status").asText()).withFailMessage(task.toString())
                .isEqualTo("SUCCEEDED");
        assertThat(task.path("suiteCode").asText()).isEqualTo(SUITE);
        assertThat(task.path("version").asText()).isEqualTo("1.4.0");
        task.path("stages").forEach(stage ->
                assertThat(stage.path("status").asText()).isEqualTo("PASSED"));
        assertThat(task.path("report").path("passed").asBoolean()).isTrue();
        assertThat(task.path("report").path("unitDiff").path("added").isArray()).isTrue();

        // 幂等：同 Idempotency-Key + 同请求返回同一导入任务
        String uploadId = upload(SuiteArtifactFixtures.artifact(SUITE, "1.4.0"));
        JsonNode first = importWith(uploadId, "import-idem-0001");
        JsonNode replay = importWith(uploadId, "import-idem-0001");
        assertThat(replay.path("importId").asText()).isEqualTo(first.path("importId").asText());

        mockMvc.perform(admin(get("/api/admin/suite-bundles")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items[0].suiteCode").value(SUITE))
                .andExpect(jsonPath("$.data.items[0].status").value("VALIDATED"));

        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/validate")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.passed").value(true));

        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/dry-run"))
                        .header("Idempotency-Key", "dry-run-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sampleData\":true}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andExpect(jsonPath("$.data.sandboxTenantId").value("__sandbox__"))
                .andExpect(jsonPath("$.data.menuPreview[0].route").value("/apps/expense"))
                .andExpect(jsonPath("$.data.steps[0].stepCode").value("MENU_RENDER"));

        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/dry-run"))
                        .header("Idempotency-Key", "dry-run-key-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedUnitCodes\":[\"P9-9\"]}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.code").value("FL130105"));

    }

    @Test
    @Order(2)
    void threeStageReviewAndPublish() throws Exception {
        entryId = marketEntries().get(0).path("entryId").asText();
        assertThat(entryId).startsWith("ent_");

        // 阶段越权：技术评审未通过前不得提交安全评审
        mockMvc.perform(review(entryId, "SECURITY_REVIEW", "APPROVE", Map.of()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL130107"));

        // 清单未通过项：不能强行通过
        mockMvc.perform(review(entryId, "TECH_REVIEW", "APPROVE",
                        Map.of("manifestSchema", true)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL130103"));

        mockMvc.perform(review(entryId, "TECH_REVIEW", "APPROVE", techChecklist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"));
        mockMvc.perform(review(entryId, "SECURITY_REVIEW", "APPROVE", securityChecklist()))
                .andExpect(status().isOk());
        MvcResult business = mockMvc.perform(review(entryId, "BUSINESS_REVIEW", "APPROVE",
                        businessChecklist()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("APPROVED"))
                .andReturn();
        businessReviewId = data(business).path("reviewId").asText();

        MvcResult published = mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/publish"))
                        .header("Idempotency-Key", "publish-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewId\":\"" + businessReviewId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andReturn();
        checksum = data(published).path("checksum").asText();
        assertThat(checksum).matches("^[a-f0-9]{64}$");
        assertThat(marketEntries().get(0).path("reviewStatus").asText()).isEqualTo("PUBLISHED");

        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/publish"))
                        .header("Idempotency-Key", "publish-key-0001b")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewId\":\"" + businessReviewId + "\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FL130103"));
    }

    @Test
    @Order(3)
    void signatureFailuresAreRejected() throws Exception {
        JsonNode tampered = importArtifact(SuiteArtifactFixtures.tamperedArtifact(SUITE, "1.4.1"),
                "import-key-0101");
        assertThat(tampered.path("status").asText()).isEqualTo("FAILED");
        assertThat(tampered.path("report").path("errors").get(0).path("code").asText())
                .isEqualTo("FL130102");

        JsonNode unknownKey = importArtifact(SuiteArtifactFixtures.unknownKeyArtifact(SUITE, "1.4.2"),
                "import-key-0102");
        assertThat(unknownKey.path("status").asText()).isEqualTo("FAILED");
        assertThat(unknownKey.path("report").path("errors").get(0).path("code").asText())
                .isEqualTo("FL130102");

        JsonNode sm2 = importArtifact(SuiteArtifactFixtures.sm2Artifact(SUITE, "1.4.3"),
                "import-key-0103");
        assertThat(sm2.path("status").asText()).isEqualTo("SUCCEEDED");
    }

    @Test
    @Order(4)
    void invalidManifestBrandIsRejected() throws Exception {
        JsonNode task = importArtifact(SuiteArtifactFixtures.artifactWithBrand(SUITE, "1.4.4",
                "别的品牌"), "import-key-0201");
        assertThat(task.path("status").asText()).isEqualTo("FAILED");
        assertThat(task.path("report").path("errors").get(0).path("code").asText())
                .isEqualTo("FL130101");
    }

    @Test
    @Order(5)
    void versionConflictIsRejected() throws Exception {
        JsonNode same = importArtifact(SuiteArtifactFixtures.artifact(SUITE, "1.4.0"),
                "import-key-0301");
        assertThat(same.path("status").asText()).withFailMessage(same.toString())
                .isEqualTo("SUCCEEDED");

        JsonNode changed = importArtifact(
                SuiteArtifactFixtures.artifactWithMarker(SUITE, "1.4.0", "内容漂移"),
                "import-key-0302");
        assertThat(changed.path("status").asText()).isEqualTo("FAILED");
        assertThat(changed.path("report").path("errors").get(0).path("code").asText())
                .isEqualTo("FL130103");

        JsonNode lower = importArtifact(SuiteArtifactFixtures.artifact(SUITE, "1.3.0"),
                "import-key-0303");
        assertThat(lower.path("status").asText()).isEqualTo("FAILED");
        assertThat(lower.path("report").path("errors").get(0).path("code").asText())
                .isEqualTo("FL130103");
    }

    @Test
    @Order(6)
    void recallBlocksUpgradeAndRequiresSecurityReReview() throws Exception {
        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/deprecate"))
                        .header("Idempotency-Key", "deprecate-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"发现严重缺陷\",\"revoke\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("REVOKED"));

        JsonNode entry = findEntry("1.4.0");
        assertThat(entry.path("reviewStatus").asText()).isEqualTo("REVOKED");

        mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/publish"))
                        .header("Idempotency-Key", "publish-key-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewId\":\"" + businessReviewId + "\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL130107"));

        MvcResult reReview = mockMvc.perform(review(entryId, "SECURITY_REVIEW", "APPROVE",
                        securityChecklist()))
                .andExpect(status().isOk())
                .andReturn();
        String reReviewId = data(reReview).path("reviewId").asText();
        MvcResult republished = mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/publish"))
                        .header("Idempotency-Key", "publish-key-0003")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewId\":\"" + reReviewId + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PUBLISHED"))
                .andReturn();
        assertThat(data(republished).path("checksum").asText()).isEqualTo(checksum);
    }

    @Test
    @Order(7)
    void exportRoundTripPreservesChecksum() throws Exception {
        MvcResult exported = mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.0/export"))
                        .header("Idempotency-Key", "export-key-0001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"includeMasterData\":true,\"includeSamples\":true,"
                                + "\"sign\":true}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andReturn();
        JsonNode export = data(exported);
        String exportId = export.path("exportId").asText();
        String sha256 = export.path("sha256").asText();
        assertThat(sha256).matches("^[a-f0-9]{64}$");

        MvcResult download = mockMvc.perform(admin(get("/api/admin/suite-bundles/exports/"
                        + exportId + "/download")))
                .andExpect(status().isOk())
                .andReturn();
        byte[] bytes = download.getResponse().getContentAsByteArray();
        assertThat(SuiteArtifactFixtures.sha256(bytes)).isEqualTo(sha256);
        FlSuiteArchive.Archive archive = FlSuiteArchive.open(bytes, 209_715_200L,
                1_073_741_824L, 52_428_800L);
        assertThat(archive.manifest().path("checksum").path("value").asText())
                .isEqualTo(checksum);
        assertThat(archive.files()).containsKey("contents/master-data/expense.csv");

        MvcResult privateExport = mockMvc.perform(admin(post("/api/admin/suite-bundles/" + SUITE
                        + "/versions/1.4.3/export"))
                        .header("Idempotency-Key", "export-key-0002")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tenantId\":\"tnt_demo\",\"includeMasterData\":true,"
                                + "\"sign\":true}"))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.data.status").value("SUCCEEDED"))
                .andReturn();
        String privateId = data(privateExport).path("exportId").asText();
        byte[] privateBytes = mockMvc.perform(admin(get(
                        "/api/admin/suite-bundles/exports/" + privateId + "/download")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(new String(privateBytes, StandardCharsets.ISO_8859_1))
                .contains("tenant-overrides.json");
    }

    // ---------------------------------------------------------------- 工具

    private JsonNode importArtifact(byte[] artifact, String idempotencyKey) throws Exception {
        return importWith(upload(artifact), idempotencyKey);
    }

    private JsonNode importWith(String uploadId, String idempotencyKey) throws Exception {
        MvcResult result = mockMvc.perform(admin(post("/api/admin/suite-bundles/imports"))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"uploadId\":\"" + uploadId + "\",\"channel\":\"GA\"}"))
                .andExpect(status().isAccepted())
                .andReturn();
        return data(result);
    }

    private String upload(byte[] artifact) throws Exception {
        String sha256 = SuiteArtifactFixtures.sha256(artifact);
        MvcResult created = mockMvc.perform(admin(post("/api/admin/suite-bundles/uploads"))
                        .header("Idempotency-Key", "upload-key-" + sha256.substring(0, 12))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fileName\":\"mfg-demo.flsuite\",\"sizeBytes\":"
                                + artifact.length + ",\"sha256\":\"" + sha256 + "\"}"))
                .andExpect(status().isCreated())
                .andReturn();
        String uploadId = data(created).path("uploadId").asText();
        mockMvc.perform(admin(put("/api/admin/suite-bundles/uploads/" + uploadId + "/content"))
                        .contentType(MediaType.APPLICATION_OCTET_STREAM)
                        .content(artifact))
                .andExpect(status().isOk());
        return uploadId;
    }

    private JsonNode findEntry(String version) throws Exception {
        for (JsonNode item : marketEntries()) {
            if (version.equals(item.path("version").asText())) {
                return item;
            }
        }
        throw new AssertionError("市场条目不存在：" + version);
    }

    private JsonNode marketEntries() throws Exception {
        MvcResult result = mockMvc.perform(admin(get("/api/admin/suite-market/entries")))
                .andExpect(status().isOk())
                .andReturn();
        return data(result).path("items");
    }

    private static final java.util.concurrent.atomic.AtomicInteger REVIEW_SEQ =
            new java.util.concurrent.atomic.AtomicInteger();

    private org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder review(
            String entryId, String stage, String decision, Map<String, Boolean> checklist)
            throws Exception {
        String body = MAPPER.writeValueAsString(Map.of("stage", stage, "decision", decision,
                "comment", "评审", "checklist", checklist));
        return admin(post("/api/admin/suite-market/entries/" + entryId + "/reviews"))
                .header("Idempotency-Key", "review-" + stage.toLowerCase() + "-"
                        + REVIEW_SEQ.incrementAndGet())
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private static Map<String, Boolean> techChecklist() {
        return Map.of("manifestSchema", true, "dependenciesClosed", true,
                "permissionsRegistered", true, "menuRoutesRegistered", true,
                "upgradePath", true, "sandboxPassed", true, "gapsDeclared", true);
    }

    private static Map<String, Boolean> securityChecklist() {
        return Map.of("signatureValid", true, "noExecutable", true,
                "noPrivilegeEscalation", true, "noPiiInPackage", true,
                "egressWhitelist", true, "sbom", true);
    }

    private static Map<String, Boolean> businessChecklist() {
        return Map.of("industryPricingAligned", true, "noDuplicateSelling", true,
                "demoReproducible", true, "slaDefined", true);
    }

    private JsonNode data(MvcResult result) throws Exception {
        return MAPPER.readTree(result.getResponse().getContentAsByteArray()).path("data");
    }

    private static org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder admin(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder) {
        return builder.header("X-FL-User", "u_platform")
                .header("X-FL-User-Name", "平台管理员")
                .header("X-FL-Roles", "PLATFORM_ADMIN")
                .header("X-FL-Tenant", "tnt_platform");
    }
}

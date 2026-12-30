package com.fenglin.cloud.suite;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.suite.bundle.FlSuiteArchive;
import com.fenglin.cloud.suite.bundle.Jcs;
import com.fenglin.cloud.suite.bundle.ManifestValidator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 制品包安全边界：脚本/可执行文件、路径穿越、绝对路径、非法 UTF-8 一律 FL130101。
 */
class FlSuiteArchiveTest {

    private static final long MAX_ARCHIVE = 209_715_200L;
    private static final long MAX_UNCOMPRESSED = 1_073_741_824L;
    private static final long MAX_FILE = 52_428_800L;

    @Test
    void rejectsSqlAndExecutableEntries() {
        assertRejected(Map.of("contents/schema.sql", "CREATE TABLE x (id INT);"));
        assertRejected(Map.of("contents/install.sh", "rm -rf /"));
        assertRejected(Map.of("contents/lib/payload.jar", "PK"));
    }

    @Test
    void rejectsPathTraversalAndAbsolutePaths() {
        assertRejected(Map.of("../outside.json", "{}"));
        assertRejected(Map.of("/etc/passwd", "root"));
        assertRejected(Map.of("contents/../../escape.json", "{}"));
    }

    @Test
    void rejectsEntryOutsideWhitelist() {
        assertRejected(Map.of("bin/tool.txt", "x"));
    }

    @Test
    void manifestValidationRejectsBrandDriftAndForbiddenSchemaKeywords() {
        ManifestValidator validator = new ManifestValidator();
        byte[] valid = SuiteArtifactFixtures.artifact("mfg-demo", "1.5.0");
        FlSuiteArchive.Archive archive = FlSuiteArchive.open(valid, MAX_ARCHIVE,
                MAX_UNCOMPRESSED, MAX_FILE);
        var validReport = validator.validate(archive.manifest());
        assertThat(validReport.passed()).withFailMessage(validReport.errors().toString()).isTrue();

        byte[] drifted = SuiteArtifactFixtures.artifactWithBrand("mfg-demo", "1.5.1", "某某云枢");
        assertThat(validator.validate(FlSuiteArchive.open(drifted, MAX_ARCHIVE, MAX_UNCOMPRESSED,
                MAX_FILE).manifest()).passed()).isFalse();

        var schema = Jcs.parse("""
                {"type":"object","properties":{
                  "a":{"$ref":"#/x"},
                  "platform.secret":{"type":"string"}
                }}
                """);
        assertThat(validator.validateConfigSchema(schema)).hasSizeGreaterThanOrEqualTo(2);
    }

    private static void assertRejected(Map<String, String> extra) {
        Map<String, String> entries = new LinkedHashMap<>();
        entries.put("manifest.json", "{}");
        entries.putAll(extra);
        byte[] zip = zip(entries);
        assertThatThrownBy(() -> FlSuiteArchive.open(zip, MAX_ARCHIVE, MAX_UNCOMPRESSED, MAX_FILE))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getCode())
                        .isEqualTo("FL130101"));
    }

    private static byte[] zip(Map<String, String> entries) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> entry : entries.entrySet()) {
                zip.putNextEntry(new ZipEntry(entry.getKey()));
                zip.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }
}

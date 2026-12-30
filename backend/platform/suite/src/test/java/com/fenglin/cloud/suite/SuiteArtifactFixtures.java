package com.fenglin.cloud.suite;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.Signature;
import java.security.SignatureException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

import com.fenglin.cloud.common.crypto.SmCrypto;

/**
 * 测试用 .flsuite 制品构造器：与 FlSuiteWriter 同口径（JCS 摘要 + 分离签名），
 * 并支持篡改内容、未登记密钥、SM2 等反例。
 */
public final class SuiteArtifactFixtures {

    public static final String KEY_ID = "fl-test-suite-key";
    public static final String SM2_KEY_ID = "fl-sm2-key";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final KeyPair ED25519 = generate();
    private static final SmCrypto.Sm2KeyPair SM2 = SmCrypto.generateKeyPair();

    private SuiteArtifactFixtures() {
    }

    public static String publicKeyBase64() {
        return Base64.getEncoder().encodeToString(ED25519.getPublic().getEncoded());
    }

    public static String sm2PublicKeyBase64() {
        return SM2.publicKeyBase64();
    }

    public static String privateKeyBase64() {
        return Base64.getEncoder().encodeToString(ED25519.getPrivate().getEncoded());
    }

    public static byte[] artifact(String suiteCode, String version) {
        return artifact(suiteCode, version, false, KEY_ID, "Ed25519", null, null);
    }

    public static byte[] artifactWithMarker(String suiteCode, String version, String marker) {
        return artifact(suiteCode, version, false, KEY_ID, "Ed25519", marker, null);
    }

    public static byte[] artifactWithBrand(String suiteCode, String version, String brand) {
        return artifact(suiteCode, version, false, KEY_ID, "Ed25519", null, brand);
    }

    public static byte[] tamperedArtifact(String suiteCode, String version) {
        return artifact(suiteCode, version, true, KEY_ID, "Ed25519", null, null);
    }

    public static byte[] unknownKeyArtifact(String suiteCode, String version) {
        return artifact(suiteCode, version, false, "rogue-key", "Ed25519", null, null);
    }

    public static byte[] sm2Artifact(String suiteCode, String version) {
        return artifact(suiteCode, version, false, SM2_KEY_ID, "SM2-SM3", null, null);
    }

    private static byte[] artifact(String suiteCode, String version, boolean tamper,
                                   String keyId, String algorithm, String marker, String brand) {
        Map<String, byte[]> payload = new LinkedHashMap<>();
        payload.put("contents/menus.json", bytes("""
                [{"menuId":"m-exp","name":"费用报销","appId":"fl-exp","route":"/apps/expense"}]
                """));
        payload.put("contents/roles.json", bytes("""
                [{"roleCode":"TENANT_ADMIN","permissions":["expense.report.read"]}]
                """));
        payload.put("contents/master-data/expense.csv",
                bytes("code,name\nEXP-001,差旅报销\nEXP-002,办公用品\n"));
        payload.put("contents/samples/expense.json",
                bytes("{\"docType\":\"EXPENSE\",\"amount\":100}"));
        payload.put("docs/gaps.md", bytes("# 覆盖缺口\n- 无\n"));
        payload.put("README.md", bytes("# " + suiteCode + " " + version + "\n"
                + (marker == null ? "" : marker + "\n")));

        ObjectNode manifest = manifest(suiteCode, version);
        if (brand != null) {
            ((ObjectNode) manifest.path("suite")).put("brand", brand);
        }
        ObjectNode checksum = manifest.putObject("checksum");
        checksum.put("algorithm", "sha256");
        checksum.put("canonicalization", "RFC8785");
        ObjectNode fileChecksums = checksum.putObject("fileChecksums");
        new TreeMap<>(payload).forEach((path, content) -> {
            if (path.startsWith("contents/")) {
                fileChecksums.put(path, sha256(content));
            }
        });
        String digest = digestWithoutSignature(manifest);
        checksum.put("value", digest);
        ObjectNode signature = manifest.putObject("signature");
        signature.put("algorithm", algorithm);
        signature.put("keyId", keyId);
        signature.put("value", sign(algorithm, digest));
        signature.put("signedAt", "2026-01-01T00:00:00Z");

        Map<String, byte[]> files = new LinkedHashMap<>();
        files.put("manifest.json", bytes(manifest.toPrettyString()));
        files.put("manifest.sig", bytes(signature.path("value").asText()));
        StringBuilder checksumLines = new StringBuilder();
        new TreeMap<>(payload).forEach((path, content) ->
                checksumLines.append(sha256(content)).append("  ").append(path).append('\n'));
        files.put("checksums.sha256", bytes(checksumLines.toString()));
        new TreeMap<>(payload).forEach((path, content) -> files.put(path,
                tamper && path.endsWith(".json") ? dirty(content) : content));
        return zip(files);
    }

    public static ObjectNode manifest(String suiteCode, String version) {
        ObjectNode manifest = MAPPER.createObjectNode();
        manifest.put("manifestVersion", "1.0");
        ObjectNode suite = manifest.putObject("suite");
        suite.put("code", suiteCode);
        suite.put("name", "离散制造行业套件");
        suite.put("version", version);
        suite.put("channel", "GA");
        suite.put("releaseStatus", "DRAFT");
        suite.put("industryCode", "DISCRETE_MFG");
        suite.put("owner", "丰麟云创");
        suite.put("brand", "丰麟云枢");
        suite.put("positioning", "面向离散制造的默认套件");
        manifest.putObject("platform").put("minVersion", "5.0.0");
        ObjectNode publisher = manifest.putObject("publisher");
        publisher.put("publisherId", "fenglin-platform");
        publisher.put("name", "丰麟云创");
        publisher.put("certified", true);
        ObjectNode contents = manifest.putObject("contents");
        ArrayNode units = contents.putArray("units");
        ObjectNode unit = units.addObject();
        unit.put("unitCode", "P0-1");
        unit.put("unitName", "费用报销");
        unit.put("required", true);
        unit.put("defaultEnabled", true);
        unit.putArray("appIds").add("fl-exp");
        ObjectNode menu = contents.putArray("menus").addObject();
        menu.put("menuId", "m-exp");
        menu.put("name", "费用报销");
        menu.put("appId", "fl-exp");
        menu.put("route", "/apps/expense");
        menu.put("permission", "expense.report.read");
        menu.put("sortOrder", 0);
        ObjectNode role = contents.putArray("roles").addObject();
        role.put("roleCode", "TENANT_ADMIN");
        role.put("roleName", "租户管理员");
        role.put("roleType", "BUILTIN");
        role.putArray("permissions").add("expense.report.read");
        ObjectNode row = contents.putArray("masterData").addObject();
        row.put("dataSet", "EXP_CATEGORY");
        row.put("ownerDomain", "FIN");
        row.put("applyOrder", 1);
        row.put("naturalKey", "code");
        row.put("file", "contents/master-data/expense.csv");
        ObjectNode flag = contents.putArray("featureFlags").addObject();
        flag.put("flagKey", "suite.expense.auto_audit");
        flag.put("valueType", "BOOLEAN");
        flag.put("defaultValue", "true");
        ObjectNode schema = contents.putObject("configSchema");
        schema.put("type", "object");
        ObjectNode properties = schema.putObject("properties");
        ObjectNode amountVisible = properties.putObject("field.amount.visible");
        amountVisible.put("type", "boolean");
        amountVisible.put("default", true);
        amountVisible.put("x-fl-scope", "tenant");
        amountVisible.put("x-fl-overridable", true);
        ObjectNode notice = properties.putObject("suite.notice");
        notice.put("type", "string");
        notice.put("default", "默认通知");
        return manifest;
    }

    public static String digestWithoutSignature(JsonNode manifest) {
        ObjectNode copy = manifest.deepCopy();
        copy.remove("signature");
        copy.remove("checksum");
        try {
            return sha256(MAPPER.writeValueAsBytes(canonical(copy)));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    /** 与 JCS 一致：对象键递归字典序、数组保序。 */
    private static Object canonical(JsonNode node) {
        if (node.isObject()) {
            Map<String, Object> sorted = new TreeMap<>();
            node.fields().forEachRemaining(entry ->
                    sorted.put(entry.getKey(), canonical(entry.getValue())));
            return sorted;
        }
        if (node.isArray()) {
            List<Object> items = new ArrayList<>();
            node.forEach(item -> items.add(canonical(item)));
            return items;
        }
        return MAPPER.convertValue(node, Object.class);
    }

    public static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static String sign(String algorithm, String digest) {
        try {
            byte[] data = digest.getBytes(StandardCharsets.UTF_8);
            if ("SM2-SM3".equals(algorithm)) {
                return SmCrypto.sm2Sign(data, SM2.privateKeyBase64());
            }
            Signature signature = Signature.getInstance("Ed25519");
            signature.initSign(ED25519.getPrivate());
            signature.update(data);
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (InvalidKeyException | NoSuchAlgorithmException | SignatureException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] dirty(byte[] content) {
        byte[] copy = new byte[content.length + 1];
        System.arraycopy(content, 0, copy, 0, content.length);
        copy[content.length] = ' ';
        return copy;
    }

    private static byte[] zip(Map<String, byte[]> files) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            for (Map.Entry<String, byte[]> entry : files.entrySet()) {
                ZipEntry zipEntry = new ZipEntry(entry.getKey());
                zipEntry.setTime(0L);
                zip.putNextEntry(zipEntry);
                zip.write(entry.getValue());
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static KeyPair generate() {
        try {
            return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}

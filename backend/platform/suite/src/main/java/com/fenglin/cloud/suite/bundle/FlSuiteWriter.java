package com.fenglin.cloud.suite.bundle;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * {@code .flsuite} 制品写出：重算逐文件校验和与 canonical 摘要，按需重签名。
 *
 * <p>导出分三种（设计 01 §4.4）：标准导出复用原签名；私有导出合并租户覆盖后由平台重签名；
 * 脱敏导出由演示密钥签名（本实现只保留 sign 开关，演示密钥由部署侧配置）。</p>
 */
public final class FlSuiteWriter {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private FlSuiteWriter() {
    }

    /**
     * 签名器记录，作为套件域内部传递的数据载体。
     */
    public record Signer(String algorithm, String keyId, String privateKeyBase64) {
    }

    /**
     * 写出套件制品：重算清单哈希并写回签名块。
     *
     * @param manifest 原清单（不会被修改）
     * @param payload  原制品内非元数据文件（contents/**、docs/**、README.md）
     */
    public static byte[] write(JsonNode manifest, Map<String, byte[]> payload,
                               boolean includeMasterData, boolean includeSamples,
                               Map<String, Object> tenantOverrides, boolean sign,
                               Signer signer, ArtifactCrypto crypto) {
        ObjectNode output = manifest.deepCopy();
        output.remove("signature");
        Map<String, byte[]> files = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : payload.entrySet()) {
            String path = entry.getKey();
            if (!includeMasterData && path.startsWith("contents/master-data/")) {
                continue;
            }
            if (!includeSamples && path.startsWith("contents/samples/")) {
                continue;
            }
            files.put(path, entry.getValue());
        }
        JsonNode contents = output.path("contents");
        if (contents instanceof ObjectNode contentsObject) {
            if (!includeMasterData) {
                contentsObject.remove("masterData");
            }
            if (!includeSamples) {
                contentsObject.remove("samples");
            }
        }
        if (tenantOverrides != null) {
            try {
                files.put("tenant-overrides.json",
                        MAPPER.writerWithDefaultPrettyPrinter()
                                .writeValueAsBytes(tenantOverrides));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("租户覆盖序列化失败", ex);
            }
        }

        // 逐文件校验和：manifest.fileChecksums 覆盖 contents/**，checksums.sha256 覆盖全部载荷。
        Map<String, String> fileChecksums = new TreeMap<>();
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            if (entry.getKey().startsWith("contents/")) {
                fileChecksums.put(entry.getKey(), Jcs.sha256Hex(entry.getValue()));
            }
        }
        ObjectNode checksum = output.path("checksum") instanceof ObjectNode node
                ? node : output.putObject("checksum");
        checksum.put("algorithm", "sha256");
        checksum.put("canonicalization", "RFC8785");
        ObjectNode checksumFiles = checksum.putObject("fileChecksums");
        fileChecksums.forEach(checksumFiles::put);

        String digest = Jcs.checksum(output);
        checksum.put("value", digest);

        String signatureValue = null;
        if (sign) {
            if (signer == null) {
                throw new IllegalStateException("签名导出未配置签名密钥");
            }
            signatureValue = crypto.sign(digest, signer.algorithm(), signer.keyId(),
                    signer.privateKeyBase64());
            ObjectNode signature = output.putObject("signature");
            signature.put("algorithm", signer.algorithm());
            signature.put("keyId", signer.keyId());
            signature.put("value", signatureValue);
            signature.put("signedAt", Instant.now().toString());
        }

        byte[] manifestBytes;
        try {
            manifestBytes = MAPPER.writerWithDefaultPrettyPrinter().writeValueAsBytes(output);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("清单序列化失败", ex);
        }
        Map<String, byte[]> entries = new LinkedHashMap<>();
        entries.put(FlSuiteArchive.MANIFEST, manifestBytes);
        if (signatureValue != null) {
            entries.put(FlSuiteArchive.SIGNATURE,
                    signatureValue.getBytes(StandardCharsets.UTF_8));
        }
        StringBuilder checksumLines = new StringBuilder();
        for (Map.Entry<String, byte[]> entry : files.entrySet()) {
            checksumLines.append(Jcs.sha256Hex(entry.getValue()))
                    .append("  ").append(entry.getKey()).append('\n');
        }
        entries.put(FlSuiteArchive.CHECKSUMS, checksumLines.toString().getBytes(StandardCharsets.UTF_8));
        entries.putAll(files);
        return zip(entries);
    }

    private static byte[] zip(Map<String, byte[]> entries) {
        List<String> names = new ArrayList<>(entries.keySet());
        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(out, StandardCharsets.UTF_8)) {
            // 固定顺序：manifest 元数据在前，其余按路径字典序，保证同样的输入产出同样的字节。
            for (String name : names) {
                zip.putNextEntry(entry(name));
                zip.write(entries.get(name));
                zip.closeEntry();
            }
            zip.finish();
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("套件包写出失败", ex);
        }
    }

    private static ZipEntry entry(String name) {
        ZipEntry entry = new ZipEntry(name);
        entry.setTime(0L);
        return entry;
    }
}

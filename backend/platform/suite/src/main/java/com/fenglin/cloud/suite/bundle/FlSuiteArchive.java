package com.fenglin.cloud.suite.bundle;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import com.fasterxml.jackson.databind.JsonNode;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;

/**
 * {@code .flsuite} 制品包解包与安全校验（设计 01 §3.1）。
 *
 * <p>硬性约束：禁止脚本/可执行文件/迁移脚本；路径不得越界或为符号链接；
 * manifest ≤ 2MB、单文件 ≤ 50MB、解包后 ≤ 1GB；文本一律 UTF-8。</p>
 */
public final class FlSuiteArchive {

    public static final String MANIFEST = "manifest.json";
    public static final String SIGNATURE = "manifest.sig";
    public static final String CHECKSUMS = "checksums.sha256";
    public static final String README = "README.md";
    public static final String TENANT_OVERRIDES = "tenant-overrides.json";

    private static final Set<String> EXACT_ALLOWED = Set.of(MANIFEST, SIGNATURE, CHECKSUMS, README,
            TENANT_OVERRIDES);
    private static final Set<String> METADATA = Set.of(MANIFEST, SIGNATURE, CHECKSUMS);
    private static final Set<String> PREFIX_ALLOWED = Set.of("contents/", "docs/");
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("json", "csv", "md", "sig",
            "sha256");
    private static final Set<String> FORBIDDEN_EXTENSIONS = Set.of("sql", "sh", "bash", "bat",
            "cmd", "ps1", "psm1", "jar", "class", "exe", "dll", "so", "dylib", "bin", "com",
            "msi", "js", "mjs", "cjs", "groovy", "py", "rb", "php", "jsp", "war", "ear", "vbs",
            "scr", "apk", "deb", "rpm", "tar", "gz", "7z", "rar", "bpmn", "drl");
    private static final long MAX_MANIFEST_BYTES = 2L * 1024 * 1024;
    private static final int CENTRAL_DIRECTORY_SIGNATURE = 0x02014b50;
    private static final int END_OF_CENTRAL_DIRECTORY_SIGNATURE = 0x06054b50;

    private FlSuiteArchive() {
    }

    /**
     * 解包结果：key 为 zip 内相对路径，value 为原始字节。
     */
    public record Archive(Map<String, byte[]> files, JsonNode manifest, String manifestText,
                          String signatureText, Map<String, String> declaredChecksums) {

        /**
         * 处理文件，入参依次为path 入参。
         *
         * @param path path 入参
         *
         * @return 文件
         */
        public byte[] file(String path) {
            return files.get(path);
        }

        /**
         * 处理相关数据。
         *
         * @return 相关数据
         */
        public List<String> payloadPaths() {
            return files.keySet().stream()
                    .filter(path -> !METADATA.contains(path))
                    .sorted()
                    .toList();
        }

        public List<String> contentPaths() {
            return payloadPaths().stream().filter(path -> path.startsWith("contents/")).toList();
        }
    }

    public static Archive open(byte[] bytes, long maxArchiveBytes, long maxUncompressedBytes,
                               long maxContentFileBytes) {
        if (bytes == null || bytes.length == 0) {
            throw SuiteFactoryErrors.manifestInvalid("套件包为空");
        }
        if (bytes.length > maxArchiveBytes) {
            throw SuiteFactoryErrors.manifestInvalid(
                    "套件包超过上限 " + maxArchiveBytes + " 字节：" + bytes.length);
        }
        rejectSymlinks(bytes);
        Map<String, byte[]> files = new LinkedHashMap<>();
        long total = 0;
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(bytes),
                StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = normalizePath(entry.getName());
                if (entry.isDirectory()) {
                    continue;
                }
                if (!isDeclaredAllowed(name)) {
                    throw SuiteFactoryErrors.manifestInvalid("套件包含未允许的文件：" + name);
                }
                byte[] content = readEntry(zip, maxContentFileBytes, name);
                if (files.putIfAbsent(name, content) != null) {
                    throw SuiteFactoryErrors.manifestInvalid("套件包存在重复条目：" + name);
                }
                total += content.length;
                if (total > maxUncompressedBytes) {
                    throw SuiteFactoryErrors.manifestInvalid("套件包解包后超过上限 " + maxUncompressedBytes + " 字节");
                }
            }
        } catch (IOException ex) {
            throw SuiteFactoryErrors.manifestInvalid("套件包解压失败（需为 zip 格式）：" + ex.getMessage());
        }
        byte[] manifestBytes = files.get(MANIFEST);
        if (manifestBytes == null) {
            throw SuiteFactoryErrors.manifestInvalid("套件包缺少 manifest.json");
        }
        if (manifestBytes.length > MAX_MANIFEST_BYTES) {
            throw SuiteFactoryErrors.manifestInvalid("manifest.json 超过 2MB");
        }
        String manifestText = decodeUtf8(manifestBytes, MANIFEST);
        JsonNode manifest;
        try {
            manifest = Jcs.parse(manifestText);
        } catch (IllegalArgumentException ex) {
            throw SuiteFactoryErrors.manifestInvalid("manifest.json 不是合法 JSON");
        }
        String signatureText = files.containsKey(SIGNATURE)
                ? decodeUtf8(files.get(SIGNATURE), SIGNATURE).trim()
                : null;
        Map<String, String> checksums = parseChecksums(files.get(CHECKSUMS));
        return new Archive(files, manifest, manifestText, signatureText, checksums);
    }

    private static boolean isDeclaredAllowed(String name) {
        if (EXACT_ALLOWED.contains(name)) {
            return true;
        }
        boolean underAllowedDir = PREFIX_ALLOWED.stream().anyMatch(name::startsWith);
        if (!underAllowedDir) {
            return false;
        }
        int dot = name.lastIndexOf('.');
        if (dot < 0) {
            return false;
        }
        String extension = name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (FORBIDDEN_EXTENSIONS.contains(extension)) {
            return false;
        }
        return ALLOWED_EXTENSIONS.contains(extension);
    }

    private static String normalizePath(String rawName) {
        if (rawName == null || rawName.isBlank()) {
            throw SuiteFactoryErrors.manifestInvalid("套件包存在空文件名");
        }
        String name = rawName.replace('\\', '/');
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) {
            throw SuiteFactoryErrors.manifestInvalid("套件包存在绝对路径：" + rawName);
        }
        if (name.indexOf('\0') >= 0 || name.contains("../") || name.startsWith("..")
                || name.endsWith("/..")) {
            throw SuiteFactoryErrors.manifestInvalid("套件包存在路径穿越：" + rawName);
        }
        for (String segment : name.split("/")) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw SuiteFactoryErrors.manifestInvalid("套件包存在非法路径段：" + rawName);
            }
        }
        return name;
    }

    /**
     * 中央目录 external attributes 的 Unix 模式位：0xA000 表示符号链接。
     * JDK 的 ZipFile 不暴露该字段，这里直接扫描中央目录记录。
     */
    static void rejectSymlinks(byte[] bytes) {
        ByteBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        int position = centralDirectoryStart(buffer);
        if (position < 0) {
            position = 0;
        }
        int inspected = 0;
        while ((position = findSignature(buffer, position)) >= 0) {
            if (position + 46 > bytes.length) {
                break;
            }
            int versionMadeBy = Short.toUnsignedInt(buffer.getShort(position + 4));
            long externalAttributes = Integer.toUnsignedLong(buffer.getInt(position + 38));
            int nameLength = Short.toUnsignedInt(buffer.getShort(position + 28));
            int extraLength = Short.toUnsignedInt(buffer.getShort(position + 30));
            int commentLength = Short.toUnsignedInt(buffer.getShort(position + 32));
            int nameOffset = position + 46;
            String name = nameOffset + nameLength <= bytes.length
                    ? new String(bytes, nameOffset, nameLength, StandardCharsets.UTF_8)
                    : "?";
            boolean unixHost = (versionMadeBy >>> 8) == 3;
            long mode = (externalAttributes >>> 16) & 0xFFFF;
            if (unixHost && (mode & 0xF000) == 0xA000) {
                throw SuiteFactoryErrors.manifestInvalid("套件包禁止包含符号链接：" + name);
            }
            position = nameOffset + nameLength + extraLength + commentLength;
            inspected++;
            if (inspected > 100_000) {
                break;
            }
        }
    }

    /**
     * 从 EOCD 记录读取中央目录起点；zip64/异常包返回 -1 时退化为全量签名扫描。
     */
    private static int centralDirectoryStart(ByteBuffer buffer) {
        int min = Math.max(0, buffer.limit() - 65_557);
        for (int i = buffer.limit() - 22; i >= min; i--) {
            if (buffer.getInt(i) == END_OF_CENTRAL_DIRECTORY_SIGNATURE) {
                long offset = Integer.toUnsignedLong(buffer.getInt(i + 16));
                return offset < buffer.limit() ? (int) offset : -1;
            }
        }
        return -1;
    }

    private static int findSignature(ByteBuffer buffer, int from) {
        for (int i = from; i + 4 <= buffer.limit(); i++) {
            if (buffer.getInt(i) == CENTRAL_DIRECTORY_SIGNATURE) {
                return i;
            }
        }
        return -1;
    }

    private static byte[] readEntry(ZipInputStream zip, long maxBytes, String name)
            throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[8192];
        int read;
        long total = 0;
        while ((read = zip.read(chunk)) > 0) {
            total += read;
            if (total > maxBytes) {
                throw SuiteFactoryErrors.manifestInvalid("套件内单文件超过上限：" + name);
            }
            out.write(chunk, 0, read);
        }
        byte[] content = out.toByteArray();
        String extension = name.contains(".")
                ? name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT)
                : "";
        if (Set.of("json", "csv", "md", "sig", "sha256").contains(extension)) {
            decodeUtf8(content, name);
        }
        return content;
    }

    private static String decodeUtf8(byte[] bytes, String name) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes))
                    .toString();
        } catch (CharacterCodingException ex) {
            throw SuiteFactoryErrors.manifestInvalid("文件不是合法 UTF-8：" + name);
        }
    }

    static Map<String, String> parseChecksums(byte[] bytes) {
        Map<String, String> checksums = new HashMap<>();
        if (bytes == null) {
            return checksums;
        }
        String text = decodeUtf8(bytes, CHECKSUMS);
        for (String line : text.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            String[] parts = trimmed.split("\\s+", 2);
            if (parts.length != 2) {
                throw SuiteFactoryErrors.manifestInvalid("checksums.sha256 行格式非法：" + line);
            }
            String hash = parts[0].toLowerCase(Locale.ROOT);
            String path = parts[1].trim();
            if (path.startsWith("*")) {
                path = path.substring(1);
            }
            if (!hash.matches("^[a-f0-9]{64}$")) {
                throw SuiteFactoryErrors.manifestInvalid("checksums.sha256 校验和非法：" + line);
            }
            checksums.put(path, hash);
        }
        return checksums;
    }

    public static Set<String> forbiddenExtensions() {
        return FORBIDDEN_EXTENSIONS;
    }

    /**
     * 拆分相关数据，入参依次为text 入参。
     *
     * @param text text 入参
     *
     * @return 相关数据
     */
    public static List<String> splitLines(String text) {
        List<String> lines = new ArrayList<>();
        for (String line : text.split("\\R")) {
            if (!line.isBlank()) {
                lines.add(line);
            }
        }
        return lines;
    }

    /**
     * 处理相关数据，入参依次为名称。
     *
     * @param name 名称
     *
     * @return 相关数据
     */
    public static String extensionOf(String name) {
        int dot = name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}

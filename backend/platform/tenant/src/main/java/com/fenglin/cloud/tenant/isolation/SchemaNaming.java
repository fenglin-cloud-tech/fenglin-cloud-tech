package com.fenglin.cloud.tenant.isolation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

/**
 * L1 schema 命名（设计 04 §3.1）：
 * <ul>
 *   <li>{@code t_{tenant_code}}，全小写、仅 {@code [a-z0-9_]}；</li>
 *   <li>tenant_code 超过 24 字符时用 {@code t_{sha256(tenant_id)[0:12]}}；</li>
 *   <li>PostgreSQL 标识符上限 63，统一截断。</li>
 * </ul>
 */
public final class SchemaNaming {

    private static final int MAX_CODE_LENGTH = 24;
    private static final int MAX_IDENTIFIER = 63;

    private SchemaNaming() {
    }

    /**
     * 处理相关数据，入参依次为租户编码、租户标识。
     *
     * @param tenantCode 租户编码
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public static String schemaFor(String tenantCode, String tenantId) {
        String normalized = tenantCode == null ? "" : tenantCode.toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9_]", "_");
        while (normalized.startsWith("_")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isBlank()) {
            return "t_" + shortHash(tenantId);
        }
        if (normalized.length() > MAX_CODE_LENGTH) {
            return "t_" + shortHash(tenantId);
        }
        String schema = "t_" + normalized;
        return schema.length() > MAX_IDENTIFIER ? schema.substring(0, MAX_IDENTIFIER) : schema;
    }

    /**
     * 处理相关数据，入参依次为租户编码、租户标识、suffix 入参。
     *
     * @param tenantCode 租户编码
     *
     * @param tenantId 租户标识
     *
     * @param suffix suffix 入参
     *
     * @return 相关数据
     */
    public static String backupSchemaFor(String tenantCode, String tenantId, String suffix) {
        String base = schemaFor(tenantCode, tenantId);
        String schema = "bk_" + base.substring(2) + "_" + suffix;
        return schema.length() > MAX_IDENTIFIER ? schema.substring(0, MAX_IDENTIFIER) : schema;
    }

    /**
     * 恢复相关数据，入参依次为租户编码、租户标识、suffix 入参。
     *
     * @param tenantCode 租户编码
     *
     * @param tenantId 租户标识
     *
     * @param suffix suffix 入参
     *
     * @return 相关数据
     */
    public static String restoreSchemaFor(String tenantCode, String tenantId, String suffix) {
        String base = schemaFor(tenantCode, tenantId);
        String schema = "rs_" + base.substring(2) + "_" + suffix;
        return schema.length() > MAX_IDENTIFIER ? schema.substring(0, MAX_IDENTIFIER) : schema;
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String shortHash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((value == null ? "" : value).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest).substring(0, 12);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("JDK 缺少 SHA-256", ex);
        }
    }

    /** 分片键：hash(tenant_id) % 1024，与设计 05 §4.1 一致。 */
    public static int shardKey(String tenantId) {
        return Math.floorMod(tenantId == null ? 0 : tenantId.hashCode(), 1024);
    }
}

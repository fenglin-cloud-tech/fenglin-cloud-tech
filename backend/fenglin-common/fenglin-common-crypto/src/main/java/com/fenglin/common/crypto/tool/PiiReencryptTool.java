package com.fenglin.common.crypto.tool;

import com.fenglin.common.crypto.AesGcmCipher;
import com.fenglin.common.crypto.CryptoException;
import com.fenglin.common.crypto.TenantDekResolver;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * 字段级重加密工具：用旧密钥解密、用新密钥重新加密，密文格式不变。
 *
 * <p>两种模式：</p>
 * <ol>
 *   <li>KEK 轮换：{@code --old-key} → {@code --new-key}，适合平台数据密钥轮换。</li>
 *   <li>租户 DEK 迁移：{@code --to-tenant-dek}，把历史平台密钥密文改为租户 DEK 密文。
 *       KEK 取 {@code --new-key}（缺省用 {@code --old-key}），租户 DEK 从配置的
 *       {@code keytable.<schema>} 表读取并用 AAD 解包。缺少租户 DEK 时该行失败，不静默跳过。</li>
 * </ol>
 *
 * <p>仅处理配置文件中显式列出的列；未列出的列不会被触碰。配置格式：
 * {@code schema.table|id_column|tenant_column|value_column|aad_template}，
 * AAD 模板支持 {@code {tenant}} 与 {@code {id}}。表不存在时跳过，方便一个配置跨库执行。</p>
 *
 * <p>示例：
 * {@code java -cp ... com.fenglin.common.crypto.tool.PiiReencryptTool
 * --url jdbc:postgresql://localhost:5432/fenglin_hub --user fenglin --password fenglin_dev
 * --old-key <base64> --new-key <base64> --config pii-reencrypt.properties --apply}
 * <br>
 * {@code ... --old-key <base64> --to-tenant-dek --apply}</p>
 */
public final class PiiReencryptTool {

    private static final String DEFAULT_CONFIG = "pii-reencrypt.properties";

    private PiiReencryptTool() {
    }

    public static void main(String[] args) throws Exception {
        Options options = Options.parse(args);
        Config config = loadConfig(options.config);
        AesGcmCipher oldCipher = cipher(options.oldKey);
        AesGcmCipher newCipher = cipher(options.newKey == null ? options.oldKey : options.newKey);
        TenantDekResolver dekResolver = new TenantDekResolver(newCipher);

        try (Connection connection = DriverManager.getConnection(options.url, options.user, options.password)) {
            connection.setAutoCommit(false);
            int scanned = 0;
            int updated = 0;
            int failed = 0;
            int alreadyTenant = 0;
            int skippedTables = 0;
            int skippedNoKeyTable = 0;
            int skippedKeyTable = 0;
            for (Mapping mapping : config.mappings()) {
                KeyTable keyTable = options.toTenantDek ? config.keyTables().get(mapping.schema()) : null;
                if (options.toTenantDek && keyTable == null) {
                    skippedNoKeyTable++;
                    System.err.printf(Locale.ROOT, "skip table=%s reason=未配置 keytable.%s%n",
                            mapping.table(), mapping.schema());
                    continue;
                }
                if (options.toTenantDek && keyTable != null && mapping.table().equals(keyTable.table())) {
                    skippedKeyTable++;
                    System.err.printf(Locale.ROOT, "skip table=%s reason=租户 DEK 包装表不参与 DEK 迁移%n",
                            mapping.table());
                    continue;
                }
                Savepoint savepoint = connection.setSavepoint();
                try {
                    int[] result = reencryptTable(connection, mapping, keyTable, oldCipher, newCipher,
                            dekResolver, options);
                    scanned += result[0];
                    updated += result[1];
                    failed += result[2];
                    alreadyTenant += result[3];
                    if (!options.apply) {
                        connection.releaseSavepoint(savepoint);
                    }
                } catch (SQLException ex) {
                    if ("42P01".equals(ex.getSQLState())) {
                        connection.rollback(savepoint);
                        skippedTables++;
                        continue;
                    }
                    throw ex;
                }
            }
            if (options.apply) {
                connection.commit();
            } else {
                connection.rollback();
            }
            System.out.printf(Locale.ROOT,
                    "reencrypt done apply=%s mode=%s scanned=%d updated=%d alreadyTenant=%d failed=%d "
                            + "skippedTables=%d skippedNoKeyTable=%d skippedKeyTable=%d%n",
                    options.apply, options.toTenantDek ? "tenant-dek" : "kek-rotate",
                    scanned, updated, alreadyTenant, failed, skippedTables, skippedNoKeyTable, skippedKeyTable);
            if (failed > 0) {
                System.exit(2);
            }
        }
    }

    private static int[] reencryptTable(Connection connection, Mapping mapping, KeyTable keyTable,
                                        AesGcmCipher oldCipher, AesGcmCipher newCipher,
                                        TenantDekResolver dekResolver, Options options) throws SQLException {
        String sql = "SELECT " + quote(mapping.idColumn()) + ", " + quote(mapping.tenantColumn())
                + ", " + quote(mapping.valueColumn())
                + (mapping.aadIdColumn() == null || mapping.aadIdColumn().equals(mapping.idColumn())
                        ? "" : ", " + quote(mapping.aadIdColumn()))
                + " FROM " + mapping.table()
                + " WHERE " + quote(mapping.valueColumn()) + " IS NOT NULL"
                + (options.limit > 0 ? " LIMIT " + options.limit : "");
        int scanned = 0;
        int updated = 0;
        int failed = 0;
        int alreadyTenant = 0;
        Map<Long, DekRow> dekCache = new HashMap<>();
        try (PreparedStatement select = connection.prepareStatement(sql);
             ResultSet rows = select.executeQuery();
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE " + mapping.table() + " SET " + quote(mapping.valueColumn())
                             + " = ? WHERE " + quote(mapping.idColumn()) + " = ?");
             PreparedStatement dekSelect = keyTable == null ? null : connection.prepareStatement(
                     "SELECT " + quote(keyTable.dekColumn()) + ", " + quote(keyTable.keyIdColumn())
                             + " FROM " + keyTable.table()
                             + " WHERE tenant_id = ? AND key_status = 'ACTIVE' AND deleted = 0"
                             + " ORDER BY key_version DESC LIMIT 1")) {
            while (rows.next()) {
                scanned++;
                Object id = rows.getObject(1);
                Object tenant = rows.getObject(2);
                String ciphertext = rows.getString(3);
                Object aadId = mapping.aadIdColumn() == null || mapping.aadIdColumn().equals(mapping.idColumn())
                        ? id : rows.getObject(4);
                String aad = mapping.aad(tenant, aadId);
                try {
                    if (keyTable == null) {
                        String plain = oldCipher.decrypt(ciphertext, aad);
                        write(update, newCipher.encrypt(plain, aad), id, options);
                        updated++;
                        continue;
                    }
                    long tenantId = tenantId(tenant);
                    DekRow dek = dekCache.computeIfAbsent(tenantId, key -> {
                        DekRow loaded = loadDek(dekSelect, keyTable, key);
                        if (loaded == null && options.apply() && options.createMissingTenantDek()) {
                            loaded = createDek(connection, keyTable, key, newCipher, options.kekId());
                        }
                        return loaded;
                    });
                    if (dek == null) {
                        throw new CryptoException("租户 " + tenantId + " 缺少 ACTIVE DEK，拒绝回退到平台全局密钥");
                    }
                    AesGcmCipher tenantCipher = dekResolver.resolve(tenantId, dek.wrapped(),
                            dek.keyId(), keyTable.aad(tenantId));
                    if (isTenantCiphertext(tenantCipher, ciphertext, aad)) {
                        alreadyTenant++;
                        continue;
                    }
                    String plain = oldCipher.decrypt(ciphertext, aad);
                    write(update, tenantCipher.encrypt(plain, aad), id, options);
                    updated++;
                } catch (RuntimeException ex) {
                    failed++;
                    System.err.printf(Locale.ROOT, "failed table=%s id=%s column=%s reason=%s%n",
                            mapping.table(), id, mapping.valueColumn(), ex.getMessage());
                }
            }
        }
        if (options.apply) {
            connection.commit();
        }
        System.out.printf(Locale.ROOT, "table=%s scanned=%d updated=%d alreadyTenant=%d failed=%d%n",
                mapping.table(), scanned, updated, alreadyTenant, failed);
        return new int[]{scanned, updated, failed, alreadyTenant};
    }

    private static boolean isTenantCiphertext(AesGcmCipher tenantCipher, String ciphertext, String aad) {
        try {
            tenantCipher.decrypt(ciphertext, aad);
            return true;
        } catch (CryptoException ex) {
            return false;
        }
    }

    private static void write(PreparedStatement update, String value, Object id, Options options)
            throws SQLException {
        if (options.apply) {
            update.setString(1, value);
            update.setObject(2, id);
            update.executeUpdate();
        }
    }

    private static DekRow loadDek(PreparedStatement dekSelect, KeyTable keyTable, long tenantId) {
        try {
            dekSelect.setLong(1, tenantId);
            try (ResultSet result = dekSelect.executeQuery()) {
                if (!result.next()) {
                    return null;
                }
                String wrapped = result.getString(1);
                if (wrapped == null || wrapped.isBlank()) {
                    return null;
                }
                return new DekRow(wrapped, result.getString(2));
            }
        } catch (SQLException ex) {
            throw new CryptoException("读取 " + keyTable.table() + " 租户 " + tenantId + " 的 DEK 失败", ex);
        }
    }

    private static DekRow createDek(Connection connection, KeyTable keyTable, long tenantId,
                                    AesGcmCipher kekCipher, String kekId) {
        byte[] dek = new byte[32];
        byte[] salt = new byte[32];
        new SecureRandom().nextBytes(dek);
        new SecureRandom().nextBytes(salt);
        String keyId = "dek-" + tenantId + "-v1";
        String wrapped = kekCipher.encrypt(Base64.getEncoder().encodeToString(dek), keyTable.aad(tenantId));
        // 存量租户盐行：原地补齐 DEK，避免与 (tenant_id) 唯一索引冲突
        String updateSql = "UPDATE " + keyTable.table()
                + " SET dek_cipher = ?, key_version = GREATEST(key_version, 1), key_status = 'ACTIVE',"
                + " key_id = ?, wrapped_by = ?, updated_by = 0"
                + " WHERE tenant_id = ? AND deleted = 0"
                + " AND (dek_cipher IS NULL OR dek_cipher = '')";
        try (PreparedStatement update = connection.prepareStatement(updateSql)) {
            update.setString(1, wrapped);
            update.setString(2, keyId);
            update.setString(3, kekId);
            update.setLong(4, tenantId);
            if (update.executeUpdate() > 0) {
                System.err.printf(Locale.ROOT, "backfilled tenant dek table=%s tenant=%d keyId=%s%n",
                        keyTable.table(), tenantId, keyId);
                return new DekRow(wrapped, keyId);
            }
        } catch (SQLException ex) {
            throw new CryptoException("为租户 " + tenantId + " 回填 DEK 失败", ex);
        }
        String sql = "INSERT INTO " + keyTable.table()
                + " (id, tenant_id, key_version, dek_cipher, " + quote(keyTable.saltColumn()) + ", key_status,"
                + " key_id, wrapped_by, created_by) VALUES (?, ?, 1, ?, ?, 'ACTIVE', ?, ?, 0)";
        long id = java.util.concurrent.ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);
        try (PreparedStatement insert = connection.prepareStatement(sql)) {
            insert.setLong(1, id);
            insert.setLong(2, tenantId);
            insert.setString(3, wrapped);
            insert.setString(4, Base64.getEncoder().encodeToString(salt));
            insert.setString(5, keyId);
            insert.setString(6, kekId);
            insert.executeUpdate();
        } catch (SQLException ex) {
            DekRow existing = loadDekByTenant(connection, keyTable, tenantId);
            if (existing != null) {
                return existing;
            }
            throw new CryptoException("为租户 " + tenantId + " 创建 DEK 失败", ex);
        }
        System.err.printf(Locale.ROOT, "created tenant dek table=%s tenant=%d keyId=%s%n",
                keyTable.table(), tenantId, keyId);
        return new DekRow(wrapped, keyId);
    }

    private static DekRow loadDekByTenant(Connection connection, KeyTable keyTable, long tenantId) {
        String sql = "SELECT " + quote(keyTable.dekColumn()) + ", " + quote(keyTable.keyIdColumn())
                + " FROM " + keyTable.table()
                + " WHERE tenant_id = ? AND key_status = 'ACTIVE' AND deleted = 0"
                + " ORDER BY key_version DESC LIMIT 1";
        try (PreparedStatement select = connection.prepareStatement(sql)) {
            select.setLong(1, tenantId);
            try (ResultSet result = select.executeQuery()) {
                return result.next() ? new DekRow(result.getString(1), result.getString(2)) : null;
            }
        } catch (SQLException ex) {
            throw new CryptoException("读取 " + keyTable.table() + " 租户 " + tenantId + " 的 DEK 失败", ex);
        }
    }

    private static long tenantId(Object tenant) {
        if (tenant instanceof Number number) {
            return number.longValue();
        }
        if (tenant != null) {
            try {
                return Long.parseLong(tenant.toString());
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        throw new CryptoException("租户列为空或不是数字，无法定位租户 DEK");
    }

    private static AesGcmCipher cipher(String base64) {
        byte[] key = Base64.getDecoder().decode(base64);
        if (key.length != 32) {
            throw new IllegalArgumentException("密钥必须是 32 字节 Base64");
        }
        return new AesGcmCipher(key);
    }

    private static Config loadConfig(Path config) throws IOException {
        List<Mapping> mappings = new ArrayList<>();
        Map<String, KeyTable> keyTables = new HashMap<>();
        Properties properties = new Properties();
        try (InputStream input = config == null
                ? PiiReencryptTool.class.getClassLoader().getResourceAsStream(DEFAULT_CONFIG)
                : Files.newInputStream(config)) {
            if (input == null) {
                throw new IOException("找不到重加密配置：" + DEFAULT_CONFIG);
            }
            properties.load(input);
        }
        for (String name : properties.stringPropertyNames()) {
            if (name.startsWith("column.")) {
                String[] parts = properties.getProperty(name).trim().split("\\|", -1);
                if (parts.length != 5 && parts.length != 6) {
                    throw new IllegalArgumentException("配置项 " + name
                            + " 必须是 5 或 6 段：table|id|tenant|column|aad[|aad_id_column]");
                }
                String aadIdColumn = parts.length == 6 ? parts[5].trim() : null;
                mappings.add(new Mapping(parts[0].trim(), parts[1].trim(), parts[2].trim(),
                        parts[3].trim(), parts[4].trim(), aadIdColumn));
            } else if (name.startsWith("keytable.")) {
                String schema = name.substring("keytable.".length()).trim();
                String[] parts = properties.getProperty(name).trim().split("\\|", -1);
                if (parts.length != 4 && parts.length != 5) {
                    throw new IllegalArgumentException("配置项 " + name
                            + " 必须是 4 或 5 段：table|dek_column|key_id_column|aad_template[|salt_column]");
                }
                String saltColumn = parts.length == 5 ? parts[4].trim() : "tenant_salt";
                keyTables.put(schema, new KeyTable(parts[0].trim(), parts[1].trim(),
                        parts[2].trim(), parts[3].trim(), saltColumn));
            }
        }
        mappings.sort((a, b) -> a.table().compareTo(b.table()));
        return new Config(mappings, keyTables);
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private record Config(List<Mapping> mappings, Map<String, KeyTable> keyTables) {
    }

    private record KeyTable(String table, String dekColumn, String keyIdColumn, String aadTemplate,
                            String saltColumn) {
        String aad(long tenantId) {
            return aadTemplate.replace("{tenant}", Long.toString(tenantId));
        }
    }

    private record DekRow(String wrapped, String keyId) {
    }

    private record Mapping(String table, String idColumn, String tenantColumn,
                           String valueColumn, String aadTemplate, String aadIdColumn) {
        String schema() {
            int dot = table.indexOf('.');
            return dot < 0 ? table : table.substring(0, dot);
        }

        String aad(Object tenant, Object aadId) {
            return aadTemplate.replace("{tenant}", tenant == null ? "" : tenant.toString())
                    .replace("{id}", aadId == null ? "" : aadId.toString());
        }
    }

    private record Options(String url, String user, String password, String oldKey, String newKey,
                           Path config, boolean apply, boolean toTenantDek,
                           boolean createMissingTenantDek, String kekId, int limit) {
        static Options parse(String[] args) {
            String url = null;
            String user = null;
            String password = null;
            String oldKey = null;
            String newKey = null;
            Path config = null;
            boolean apply = false;
            boolean toTenantDek = false;
            boolean createMissingTenantDek = false;
            String kekId = "migration-tool";
            int limit = 0;
            for (int i = 0; i < args.length; i++) {
                switch (args[i]) {
                    case "--url" -> url = args[++i];
                    case "--user" -> user = args[++i];
                    case "--password" -> password = args[++i];
                    case "--old-key" -> oldKey = args[++i];
                    case "--new-key" -> newKey = args[++i];
                    case "--config" -> config = Path.of(args[++i]);
                    case "--apply" -> apply = true;
                    case "--to-tenant-dek" -> toTenantDek = true;
                    case "--create-missing-tenant-dek" -> createMissingTenantDek = true;
                    case "--kek-id" -> kekId = args[++i];
                    case "--limit" -> limit = Integer.parseInt(args[++i]);
                    default -> throw new IllegalArgumentException("未知参数：" + args[i]);
                }
            }
            if (url == null || user == null || oldKey == null || (!toTenantDek && newKey == null)) {
                throw new IllegalArgumentException("必须提供 --url --user --old-key"
                        + "（KEK 轮换模式还需 --new-key；--password 可空 --config 可空）");
            }
            return new Options(url, user, password == null ? "" : password, oldKey, newKey,
                    config, apply, toTenantDek, createMissingTenantDek, kekId, limit);
        }
    }
}

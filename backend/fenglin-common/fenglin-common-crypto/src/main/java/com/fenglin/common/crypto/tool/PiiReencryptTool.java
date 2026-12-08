package com.fenglin.common.crypto.tool;

import com.fenglin.common.crypto.AesGcmCipher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

/**
 * 字段级重加密工具：用旧密钥解密、用新密钥重新加密，密文格式不变。
 *
 * <p>仅处理配置文件中显式列出的列；未列出的列不会被触碰。配置格式：
 * {@code schema.table|id_column|tenant_column|value_column|aad_template}，
 * AAD 模板支持 {@code {tenant}} 与 {@code {id}}。表不存在时跳过，方便一个配置跨库执行。</p>
 *
 * <p>示例：
 * {@code java -cp ... com.fenglin.common.crypto.tool.PiiReencryptTool
 * --url jdbc:postgresql://localhost:5432/fenglin_hub --user fenglin --password fenglin_dev
 * --old-key <base64> --new-key <base64> --config pii-reencrypt.properties --apply}</p>
 */
public final class PiiReencryptTool {

    private static final String DEFAULT_CONFIG = "pii-reencrypt.properties";

    private PiiReencryptTool() {
    }

    public static void main(String[] args) throws Exception {
        Options options = Options.parse(args);
        List<Mapping> mappings = loadMappings(options.config);
        AesGcmCipher oldCipher = cipher(options.oldKey);
        AesGcmCipher newCipher = cipher(options.newKey);

        try (Connection connection = DriverManager.getConnection(options.url, options.user, options.password)) {
            connection.setAutoCommit(false);
            int scanned = 0;
            int updated = 0;
            int failed = 0;
            int skippedTables = 0;
            for (Mapping mapping : mappings) {
                Savepoint savepoint = connection.setSavepoint();
                try {
                    int[] result = reencryptTable(connection, mapping, oldCipher, newCipher, options);
                    scanned += result[0];
                    updated += result[1];
                    failed += result[2];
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
                    "reencrypt done apply=%s scanned=%d updated=%d failed=%d skippedTables=%d%n",
                    options.apply, scanned, updated, failed, skippedTables);
            if (failed > 0) {
                System.exit(2);
            }
        }
    }

    private static int[] reencryptTable(Connection connection, Mapping mapping,
                                        AesGcmCipher oldCipher, AesGcmCipher newCipher,
                                        Options options) throws SQLException {
        String sql = "SELECT " + quote(mapping.idColumn) + ", " + quote(mapping.tenantColumn)
                + ", " + quote(mapping.valueColumn) + " FROM " + mapping.table
                + " WHERE " + quote(mapping.valueColumn) + " IS NOT NULL"
                + (options.limit > 0 ? " LIMIT " + options.limit : "");
        int scanned = 0;
        int updated = 0;
        int failed = 0;
        try (PreparedStatement select = connection.prepareStatement(sql);
             ResultSet rows = select.executeQuery();
             PreparedStatement update = connection.prepareStatement(
                     "UPDATE " + mapping.table + " SET " + quote(mapping.valueColumn)
                             + " = ? WHERE " + quote(mapping.idColumn) + " = ?")) {
            while (rows.next()) {
                scanned++;
                Object id = rows.getObject(1);
                Object tenant = rows.getObject(2);
                String ciphertext = rows.getString(3);
                String aad = mapping.aad(tenant, id);
                try {
                    String plain = oldCipher.decrypt(ciphertext, aad);
                    String reencrypted = newCipher.encrypt(plain, aad);
                    if (options.apply) {
                        update.setString(1, reencrypted);
                        update.setObject(2, id);
                        update.executeUpdate();
                    }
                    updated++;
                } catch (RuntimeException ex) {
                    failed++;
                    System.err.printf(Locale.ROOT, "failed table=%s id=%s column=%s reason=%s%n",
                            mapping.table, id, mapping.valueColumn, ex.getMessage());
                }
            }
        }
        if (options.apply) {
            connection.commit();
        }
        System.out.printf(Locale.ROOT, "table=%s scanned=%d updated=%d failed=%d%n",
                mapping.table, scanned, updated, failed);
        return new int[]{scanned, updated, failed};
    }

    private static AesGcmCipher cipher(String base64) {
        byte[] key = Base64.getDecoder().decode(base64);
        if (key.length != 32) {
            throw new IllegalArgumentException("密钥必须是 32 字节 Base64");
        }
        return new AesGcmCipher(key);
    }

    private static List<Mapping> loadMappings(Path config) throws IOException {
        List<Mapping> mappings = new ArrayList<>();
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
            if (!name.startsWith("column.")) {
                continue;
            }
            String value = properties.getProperty(name).trim();
            String[] parts = value.split("\\|", -1);
            if (parts.length != 5) {
                throw new IllegalArgumentException("配置项 " + name + " 必须是 5 段：table|id|tenant|column|aad");
            }
            mappings.add(new Mapping(parts[0].trim(), parts[1].trim(), parts[2].trim(),
                    parts[3].trim(), parts[4].trim()));
        }
        mappings.sort((a, b) -> a.table.compareTo(b.table));
        return mappings;
    }

    private static String quote(String identifier) {
        return "\"" + identifier.replace("\"", "\"\"") + "\"";
    }

    private record Mapping(String table, String idColumn, String tenantColumn,
                           String valueColumn, String aadTemplate) {
        String aad(Object tenant, Object id) {
            return aadTemplate.replace("{tenant}", tenant == null ? "" : tenant.toString())
                    .replace("{id}", id == null ? "" : id.toString());
        }
    }

    private record Options(String url, String user, String password, String oldKey, String newKey,
                           Path config, boolean apply, int limit) {
        static Options parse(String[] args) {
            String url = null;
            String user = null;
            String password = null;
            String oldKey = null;
            String newKey = null;
            Path config = null;
            boolean apply = false;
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
                    case "--limit" -> limit = Integer.parseInt(args[++i]);
                    default -> throw new IllegalArgumentException("未知参数：" + args[i]);
                }
            }
            if (url == null || user == null || oldKey == null || newKey == null) {
                throw new IllegalArgumentException(
                        "必须提供 --url --user --old-key --new-key（--password 可空 --config 可空）");
            }
            return new Options(url, user, password == null ? "" : password, oldKey, newKey, config, apply, limit);
        }
    }
}

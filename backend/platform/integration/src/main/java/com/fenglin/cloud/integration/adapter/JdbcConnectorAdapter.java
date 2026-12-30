package com.fenglin.cloud.integration.adapter;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.integration.adapter.AdapterException.FailureType;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchPage;
import com.fenglin.cloud.integration.adapter.AdapterModels.FetchRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeRequest;
import com.fenglin.cloud.integration.adapter.AdapterModels.ProbeResult;
import com.fenglin.cloud.integration.adapter.AdapterModels.RemoteRecord;
import com.fenglin.cloud.integration.adapter.AdapterModels.SendRequest;
import com.fenglin.cloud.integration.instance.AuthType;

/**
 * JDBC 适配器（只读出站，设计 02 §3.3 erp-jdbc）：按声明对象读取只读视图/时间戳表，
 * 禁止拼接任意 SQL；表名白名单正则，水位参数化。
 */
@Component
public class JdbcConnectorAdapter implements ConnectorAdapter {

    private static final Pattern TABLE =
            Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]{0,63}$");

    @Override
    public boolean supports(String protocol) {
        return "JDBC".equalsIgnoreCase(protocol);
    }

    @Override
    public FetchPage fetch(FetchRequest request) {
        requireTable(request.objectCode());
        if (!AuthType.DB_ACCOUNT.name().equalsIgnoreCase(request.authType())) {
            throw new AdapterException(FailureType.AUTH, "JDBC 适配器要求 DB_ACCOUNT 认证");
        }
        String sql = "SELECT * FROM " + request.objectCode()
                + (request.watermark() == null || request.watermark().isBlank()
                ? "" : " WHERE updated_at >= ?")
                + " ORDER BY updated_at, 1 LIMIT ? OFFSET ?";
        try (Connection connection = connect(request.endpoint(), request.credential());
             PreparedStatement statement = connection.prepareStatement(sql)) {
            int index = 1;
            if (request.watermark() != null && !request.watermark().isBlank()) {
                statement.setTimestamp(index++, Timestamp.from(parseWatermark(request.watermark())));
            }
            statement.setInt(index++, request.pageSize());
            statement.setInt(index, request.offset());
            statement.setFetchSize(request.pageSize());
            List<RemoteRecord> records = new ArrayList<>();
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) {
                    records.add(toRecord(rs));
                }
            }
            return new FetchPage(records, request.offset() + records.size(),
                    records.size() >= request.pageSize());
        } catch (AdapterException ex) {
            throw ex;
        } catch (SQLException ex) {
            throw new AdapterException(FailureType.TRANSIENT,
                    "JDBC 查询失败：" + ex.getSQLState());
        }
    }

    @Override
    public ProbeResult probe(ProbeRequest request) {
        long started = System.nanoTime();
        try (Connection connection = connect(request.endpoint(), request.credential());
             PreparedStatement statement = connection.prepareStatement("SELECT 1")) {
            statement.setQueryTimeout(5);
            statement.executeQuery();
            int latency = (int) ((System.nanoTime() - started) / 1_000_000);
            return new ProbeResult(true, latency, "JDBC 连接正常", 1);
        } catch (SQLException ex) {
            throw new AdapterException(FailureType.AUTH,
                    "JDBC 连接失败：" + ex.getSQLState());
        }
    }

    @Override
    public void send(SendRequest request) {
        throw new AdapterException(FailureType.PERMANENT, "JDBC 连接器为只读出站，不支持写入对端");
    }

    private Connection connect(String endpoint, Map<String, Object> credential) throws SQLException {
        if (endpoint == null || !endpoint.toLowerCase(Locale.ROOT).startsWith("jdbc:postgresql:")) {
            throw new AdapterException(FailureType.PERMANENT,
                    "JDBC endpoint 仅允许 jdbc:postgresql");
        }
        String username = String.valueOf(credential.get("username"));
        String password = String.valueOf(credential.get("password"));
        Connection connection = DriverManager.getConnection(endpoint, username, password);
        connection.setReadOnly(true);
        return connection;
    }

    private RemoteRecord toRecord(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        Map<String, Object> data = new LinkedHashMap<>();
        for (int i = 1; i <= meta.getColumnCount(); i++) {
            String name = meta.getColumnLabel(i).toLowerCase(Locale.ROOT);
            data.put(name, rs.getObject(i));
        }
        String externalId = firstText(data, "external_id", "id", "code", "no");
        if (externalId == null) {
            throw new AdapterException(FailureType.PERMANENT, "JDBC 记录缺少 external_id/id");
        }
        Object updated = data.get("updated_at");
        Instant updatedAt = updated instanceof Timestamp timestamp ? timestamp.toInstant()
                : updated == null ? Instant.now() : parseWatermark(String.valueOf(updated));
        Object versionValue = data.get("version");
        int version = versionValue instanceof Number number ? number.intValue() : 1;
        return new RemoteRecord(externalId, updatedAt, Math.max(1, version), "EXTERNAL", null, data);
    }

    private static String firstText(Map<String, Object> data, String... names) {
        for (String name : names) {
            Object value = data.get(name);
            if (value != null && !String.valueOf(value).isBlank()) {
                return String.valueOf(value);
            }
        }
        return null;
    }

    private static Instant parseWatermark(String value) {
        try {
            return Instant.parse(value);
        } catch (RuntimeException ignored) {
            try {
                return LocalDateTime.parse(value.replace(' ', 'T'))
                        .atZone(ZoneId.of("Asia/Shanghai")).toInstant();
            } catch (RuntimeException ex) {
                return Instant.EPOCH;
            }
        }
    }

    private static void requireTable(String objectCode) {
        if (objectCode == null || !TABLE.matcher(objectCode).matches()) {
            throw new AdapterException(FailureType.PERMANENT, "JDBC 对象名非法：" + objectCode);
        }
    }
}

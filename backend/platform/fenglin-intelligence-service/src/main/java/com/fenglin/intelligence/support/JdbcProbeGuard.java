package com.fenglin.intelligence.support;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * BI 数据源 JDBC 连通性测试白名单。
 *
 * <p>仅允许配置中的 scheme 与 host，连接串必须显式包含 host，且不得内嵌用户名/密码。
 * 默认只允许 postgresql，host 白名单默认为空（即默认拒绝所有探测，需部署时显式配置）。
 * 任何不合法输入都抛出带错误码的 {@link RejectedException}，不发起网络连接。</p>
 */
@Component
public class JdbcProbeGuard {

    private final Set<String> allowedSchemes;
    private final List<String> allowedHosts;

    public JdbcProbeGuard(
            @Value("${fenglin.intelligence.datasource-probe.allowed-jdbc-schemes:postgresql}")
            String allowedSchemes,
            @Value("${fenglin.intelligence.datasource-probe.allowed-jdbc-hosts:}")
            String allowedHosts) {
        this.allowedSchemes = split(allowedSchemes).stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .collect(Collectors.toCollection(LinkedHashSet::new));
        this.allowedHosts = split(allowedHosts).stream()
                .map(value -> value.toLowerCase(Locale.ROOT))
                .toList();
    }

    /**
     * 校验 JDBC 连接串，合法时原样返回，不合法时抛出 {@link RejectedException}。
     */
    public String validate(String jdbcUrl) {
        if (jdbcUrl == null || !jdbcUrl.regionMatches(true, 0, "jdbc:", 0, 5)) {
            throw reject("JDBC_URL_INVALID", "未配置合法的 jdbc: 连接串");
        }
        String rest = jdbcUrl.substring(5);
        int colon = rest.indexOf(':');
        if (colon <= 0) {
            throw reject("JDBC_URL_INVALID", "JDBC 连接串缺少数据库类型，例如 jdbc:postgresql://host:5432/db");
        }
        String scheme = rest.substring(0, colon).toLowerCase(Locale.ROOT);
        if (!allowedSchemes.contains(scheme)) {
            throw reject("JDBC_SCHEME_NOT_ALLOWED",
                    "JDBC scheme 不在允许列表（当前允许：" + allowedSchemes + "）：" + scheme);
        }

        String remainder = rest.substring(colon + 1);
        if (!remainder.startsWith("//")) {
            throw reject("JDBC_HOST_REQUIRED",
                    "JDBC 连接串必须显式指定 host，不允许省略 host 的本地 socket 简写");
        }
        String authorityAndPath = remainder.substring(2);
        int authorityEnd = indexOfAny(authorityAndPath, '/', '?', ';');
        String authority = authorityEnd < 0 ? authorityAndPath : authorityAndPath.substring(0, authorityEnd);
        if (authority.isBlank()) {
            throw reject("JDBC_HOST_REQUIRED", "JDBC 连接串缺少 host");
        }
        if (authority.contains("@")) {
            throw reject("JDBC_CREDENTIALS_FORBIDDEN", "JDBC 连接串不得内嵌用户名或密码");
        }

        String host = extractHost(authority);
        if (host.isBlank()) {
            throw reject("JDBC_HOST_REQUIRED", "JDBC 连接串缺少 host");
        }
        if (!hostAllowed(host)) {
            if (allowedHosts.isEmpty()) {
                throw reject("JDBC_HOST_NOT_ALLOWED",
                        "未配置允许的 JDBC host 白名单"
                                + "（fenglin.intelligence.datasource-probe.allowed-jdbc-hosts），已拒绝连接");
            }
            throw reject("JDBC_HOST_NOT_ALLOWED",
                    "JDBC host 不在允许列表（当前允许：" + allowedHosts + "）：" + host);
        }

        int queryStart = jdbcUrl.indexOf('?');
        if (queryStart >= 0 && containsCredentialParam(jdbcUrl.substring(queryStart + 1))) {
            throw reject("JDBC_CREDENTIALS_FORBIDDEN",
                    "JDBC 连接串不得通过参数携带用户名或密码，请使用独立凭据配置");
        }
        return jdbcUrl;
    }

    private boolean hostAllowed(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        for (String allowed : allowedHosts) {
            if (allowed.startsWith("*.")) {
                String suffix = allowed.substring(1);
                if (normalized.endsWith(suffix) && normalized.length() > suffix.length()) {
                    return true;
                }
            } else if (allowed.equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private static String extractHost(String authority) {
        if (authority.startsWith("[")) {
            int close = authority.indexOf(']');
            if (close < 0) {
                throw reject("JDBC_URL_INVALID", "JDBC IPv6 host 格式不合法");
            }
            return authority.substring(0, close + 1);
        }
        int portSeparator = authority.lastIndexOf(':');
        if (portSeparator < 0) {
            return authority;
        }
        String port = authority.substring(portSeparator + 1);
        if (!port.isEmpty() && !port.chars().allMatch(Character::isDigit)) {
            throw reject("JDBC_URL_INVALID", "JDBC 端口必须是数字：" + port);
        }
        return authority.substring(0, portSeparator);
    }

    private static boolean containsCredentialParam(String query) {
        for (String pair : query.split("&")) {
            int equals = pair.indexOf('=');
            String key = (equals < 0 ? pair : pair.substring(0, equals)).trim().toLowerCase(Locale.ROOT);
            if ("user".equals(key) || "username".equals(key) || "password".equals(key)
                    || "passwd".equals(key)) {
                return true;
            }
        }
        return false;
    }

    private static int indexOfAny(String value, char... chars) {
        int result = -1;
        for (char candidate : chars) {
            int index = value.indexOf(candidate);
            if (index >= 0 && (result < 0 || index < result)) {
                result = index;
            }
        }
        return result;
    }

    private static List<String> split(String value) {
        if (value == null) {
            return List.of();
        }
        return Arrays.stream(value.split(","))
                .map(String::trim)
                .filter(item -> !item.isEmpty())
                .toList();
    }

    private static RejectedException reject(String code, String message) {
        return new RejectedException(code, message);
    }

    /** 白名单拒绝；错误码可直接返回给管理员，消息不含敏感数据。 */
    public static final class RejectedException extends IllegalArgumentException {

        private final String code;

        RejectedException(String code, String message) {
            super(message);
            this.code = code;
        }

        public String code() {
            return code;
        }
    }
}

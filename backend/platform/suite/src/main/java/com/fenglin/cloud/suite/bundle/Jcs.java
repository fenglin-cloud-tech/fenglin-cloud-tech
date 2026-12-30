package com.fenglin.cloud.suite.bundle;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * RFC 8785 JSON Canonicalization Scheme（JCS）实现。
 *
 * <p>套件清单的 canonical 校验和与签名对象都依赖本类，必须满足：
 * 对象键按 UTF-16 码元排序、数组保序、数字按 ECMAScript 规则序列化、字符串按最小转义。
 * 不依赖 Jackson 的默认输出（其 {@code 1.0} 与转义策略与 JCS 不一致）。</p>
 */
public final class Jcs {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private Jcs() {
    }

    /**
     * 解析相关数据，入参依次为JSON。
     *
     * @param json JSON
     *
     * @return 相关数据
     */
    public static JsonNode parse(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("JSON 解析失败：" + ex.getMessage(), ex);
        }
    }

    /**
     * 处理相关数据，入参依次为node 入参。
     *
     * @param node node 入参
     *
     * @return 相关数据
     */
    public static String canonicalize(JsonNode node) {
        StringBuilder out = new StringBuilder(256);
        write(node, out);
        return out.toString();
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String canonicalize(Object value) {
        return canonicalize(MAPPER.valueToTree(value));
    }

    /**
     * 摘要对象：去除 {@code signature} 与 {@code checksum} 自身后的 canonical 文本。
     * 自引用说明：checksum.value 不可能参与自身摘要，否则任何合法的包都无法复算，
     * 因此契约中的「去除 signature」在实现上同时剔除 checksum 字段。
     */
    public static String canonicalizeWithoutSignature(JsonNode manifest) {
        if (manifest instanceof ObjectNode object) {
            ObjectNode copy = object.deepCopy();
            copy.remove("signature");
            copy.remove("checksum");
            return canonicalize(copy);
        }
        return canonicalize(manifest);
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String sha256Hex(String value) {
        return sha256Hex(value.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static String sha256Hex(byte[] value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 计算失败", ex);
        }
    }

    /**
     * 处理相关数据，入参依次为manifest 入参。
     *
     * @param manifest manifest 入参
     *
     * @return 相关数据
     */
    public static String checksum(JsonNode manifest) {
        return sha256Hex(canonicalizeWithoutSignature(manifest));
    }

    // ---------------------------------------------------------------- 序列化

    private static void write(JsonNode node, StringBuilder out) {
        if (node == null || node.isNull()) {
            out.append("null");
            return;
        }
        if (node.isObject()) {
            writeObject(node, out);
            return;
        }
        if (node.isArray()) {
            out.append('[');
            for (int i = 0; i < node.size(); i++) {
                if (i > 0) {
                    out.append(',');
                }
                write(node.get(i), out);
            }
            out.append(']');
            return;
        }
        if (node.isTextual()) {
            writeString(node.textValue(), out);
            return;
        }
        if (node.isBoolean()) {
            out.append(node.booleanValue());
            return;
        }
        if (node.isNumber()) {
            out.append(formatNumber(node));
            return;
        }
        writeString(node.asText(), out);
    }

    private static void writeObject(JsonNode node, StringBuilder out) {
        Map<String, JsonNode> sorted = new TreeMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            sorted.put(entry.getKey(), entry.getValue());
        }
        out.append('{');
        boolean first = true;
        for (Map.Entry<String, JsonNode> entry : sorted.entrySet()) {
            if (!first) {
                out.append(',');
            }
            first = false;
            writeString(entry.getKey(), out);
            out.append(':');
            write(entry.getValue(), out);
        }
        out.append('}');
    }

    private static void writeString(String value, StringBuilder out) {
        out.append('"');
        for (int i = 0; i < value.length(); i++) {
            char ch = value.charAt(i);
            switch (ch) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (ch < 0x20) {
                        out.append(String.format("\\u%04x", (int) ch));
                    } else {
                        out.append(ch);
                    }
                }
            }
        }
        out.append('"');
    }

    /**
     * ECMAScript {@code JSON.stringify} 数字规则：
     * 整数值不带小数点；{@code 1e-6 <= |x| < 1e21} 用普通小数；其余用 {@code d.ddde±n}。
     */
    static String formatNumber(JsonNode node) {
        if (node.isIntegralNumber()) {
            return node.bigIntegerValue().toString();
        }
        double value = node.doubleValue();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException("JCS 不支持非有限数字：" + value);
        }
        if (value == 0d) {
            return "0";
        }
        BigDecimal decimal = BigDecimal.valueOf(value).stripTrailingZeros();
        int exponent = decimal.precision() - decimal.scale() - 1;
        if (decimal.scale() <= 0 && exponent < 21) {
            return decimal.toBigInteger().toString();
        }
        if (exponent >= -6 && exponent < 21) {
            return decimal.toPlainString();
        }
        String digits = decimal.unscaledValue().abs().toString();
        String mantissa = digits.length() == 1
                ? digits
                : digits.charAt(0) + "." + digits.substring(1);
        StringBuilder out = new StringBuilder();
        if (value < 0) {
            out.append('-');
        }
        out.append(mantissa).append('e');
        out.append(exponent >= 0 ? "+" : "-");
        out.append(Math.abs(exponent));
        return out.toString();
    }

    /** 键排序稳定性自检工具（测试与排障使用）。 */
    public static List<String> sortedKeys(JsonNode node) {
        List<String> keys = new ArrayList<>();
        if (node != null && node.isObject()) {
            node.fieldNames().forEachRemaining(keys::add);
        }
        keys.sort(String::compareTo);
        return keys;
    }
}

package com.fenglin.cloud.integration.mapping;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.crypto.KmsProvider;
import com.fenglin.cloud.integration.mapping.MappingModels.Transform;

/**
 * 白名单转换函数（设计 02 §5.2，共 15 个）。
 *
 * <p>约束：参数只能是字面量或字段引用，不提供任何脚本/表达式求值入口；
 * 未知函数在保存映射时即被拒绝（FL140102），运行时不会走到这里。</p>
 */
@Component
public class TransformFunctions {

    /** 函数白名单：契约 MappingRule.transforms[].fn 的枚举。 */
    public static final List<String> WHITELIST = List.of(
            "trim", "upper", "lower", "dateFormat", "decimal", "divide", "multiply",
            "concat", "split", "substring", "codeMap", "lookup", "defaultIfNull",
            "mask", "encrypt");

    private static final ZoneId DEFAULT_ZONE = ZoneId.of("Asia/Shanghai");

    private final LookupRepository lookupRepository;
    private final KmsProvider kmsProvider;

    public TransformFunctions(LookupRepository lookupRepository, KmsProvider kmsProvider) {
        this.lookupRepository = lookupRepository;
        this.kmsProvider = kmsProvider;
    }

    public Object apply(Transform transform, Object value, Map<String, Object> source,
                        String tenantId) {
        String fn = transform.fn() == null ? "" : transform.fn().trim();
        Map<String, Object> args = transform.args();
        return switch (fn) {
            case "trim" -> value == null ? null : String.valueOf(value).trim();
            case "upper" -> value == null ? null : String.valueOf(value).toUpperCase();
            case "lower" -> value == null ? null : String.valueOf(value).toLowerCase();
            case "dateFormat" -> dateFormat(value, args);
            case "decimal" -> decimal(value, args);
            case "divide" -> toDecimal(value).divide(toDecimal(required(args, "factor")),
                    6, RoundingMode.HALF_UP);
            case "multiply" -> multiply(value, args);
            case "concat" -> concat(value, args, source);
            case "split" -> split(value, args);
            case "substring" -> substring(value, args);
            case "codeMap" -> codeMap(value, args);
            case "lookup" -> lookup(value, args, source, tenantId);
            case "defaultIfNull" -> value == null || String.valueOf(value).isBlank()
                    ? args.get("value") : value;
            case "mask" -> mask(value, args);
            case "encrypt" -> encrypt(value);
            default -> throw new MappingException("未知转换函数：" + fn);
        };
    }

    private Object dateFormat(Object value, Map<String, Object> args) {
        String patternIn = text(args.get("in"));
        String patternOut = text(args.get("out"));
        ZoneId zone = text(args.get("zone")) == null ? DEFAULT_ZONE
                : ZoneId.of(text(args.get("zone")));
        ZonedDateTime dateTime = parseDateTime(value, patternIn, zone);
        if (patternOut == null) {
            return dateTime.toInstant().toString();
        }
        return dateTime.format(DateTimeFormatter.ofPattern(patternOut));
    }

    private ZonedDateTime parseDateTime(Object value, String pattern, ZoneId zone) {
        if (value instanceof Number number) {
            return Instant.ofEpochMilli(number.longValue()).atZone(zone);
        }
        String text = String.valueOf(value).trim();
        if (pattern == null) {
            try {
                return Instant.parse(text).atZone(zone);
            } catch (DateTimeParseException ignored) {
                // 继续按本地时间/日期解析
            }
            try {
                return LocalDateTime.parse(text).atZone(zone);
            } catch (DateTimeParseException ignored) {
                try {
                    return LocalDate.parse(text).atStartOfDay(zone);
                } catch (DateTimeParseException ex) {
                    throw new MappingException("日期格式无法解析：" + text);
                }
            }
        }
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern(pattern);
        try {
            return LocalDateTime.parse(text, formatter).atZone(zone);
        } catch (DateTimeParseException ignored) {
            // 带时区/偏移的输入
        }
        try {
            return ZonedDateTime.parse(text, formatter);
        } catch (DateTimeParseException ignored) {
            // 纯日期输入
        }
        try {
            return LocalDate.parse(text, formatter).atStartOfDay(zone);
        } catch (DateTimeParseException ex) {
            throw new MappingException("日期格式不匹配（in=" + pattern + "）：" + text);
        }
    }

    private Object decimal(Object value, Map<String, Object> args) {
        int scale = intArg(args.get("scale"), 4);
        RoundingMode rounding = args.get("rounding") == null ? RoundingMode.HALF_UP
                : RoundingMode.valueOf(text(args.get("rounding")).toUpperCase());
        return toDecimal(value).setScale(scale, rounding);
    }

    private Object multiply(Object value, Map<String, Object> args) {
        BigDecimal result = toDecimal(value).multiply(toDecimal(required(args, "factor")));
        return result.scale() > 6 ? result.setScale(6, RoundingMode.HALF_UP) : result;
    }

    private Object concat(Object value, Map<String, Object> args, Map<String, Object> source) {
        String separator = args.get("separator") == null ? "" : String.valueOf(args.get("separator"));
        Object fields = args.get("fields");
        if (fields instanceof List<?> list && !list.isEmpty()) {
            StringBuilder builder = new StringBuilder();
            for (Object field : list) {
                Object resolved = PathReader.read(source, String.valueOf(field));
                if (resolved == null) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append(separator);
                }
                builder.append(resolved);
            }
            return builder.toString();
        }
        return value == null ? null : String.valueOf(value);
    }

    private Object split(Object value, Map<String, Object> args) {
        if (value == null) {
            return null;
        }
        String separator = args.get("separator") == null ? "," : String.valueOf(args.get("separator"));
        int index = intArg(args.get("index"), 0);
        String[] parts = String.valueOf(value).split(Pattern.quote(separator), -1);
        if (index < 0 || index >= parts.length) {
            throw new MappingException("split 索引越界：" + index + "，段数 " + parts.length);
        }
        return parts[index];
    }

    private Object substring(Object value, Map<String, Object> args) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        int start = Math.max(0, intArg(args.get("start"), 0));
        if (start >= text.length()) {
            return "";
        }
        int length = intArg(args.get("length"), text.length() - start);
        int end = Math.min(text.length(), start + Math.max(0, length));
        return text.substring(start, end);
    }

    private Object codeMap(Object value, Map<String, Object> args) {
        if (value == null || String.valueOf(value).isBlank()) {
            if (args.containsKey("default")) {
                return args.get("default");
            }
            throw new MappingException("codeMap 输入为空且未配置默认值");
        }
        Object mapping = args.get("map");
        if (!(mapping instanceof Map<?, ?> map)) {
            throw new MappingException("codeMap 缺少 map 参数");
        }
        Object mapped = map.get(String.valueOf(value));
        if (mapped != null) {
            return mapped;
        }
        if (args.containsKey("default")) {
            return args.get("default");
        }
        throw new MappingException("枚举未命中 codeMap：" + value);
    }

    private Object lookup(Object value, Map<String, Object> args, Map<String, Object> source,
                          String tenantId) {
        String dataset = text(required(args, "dataset"));
        String column = text(args.get("value"));
        if (column == null) {
            throw new MappingException("lookup 缺少 value 参数");
        }
        Object keyExpression = args.get("key");
        Object keyValue;
        if (keyExpression == null) {
            keyValue = value;
        } else {
            String expression = String.valueOf(keyExpression);
            keyValue = expression.startsWith("const:")
                    ? expression.substring("const:".length())
                    : expression.startsWith("$.") ? PathReader.read(source, expression) : expression;
        }
        if (keyValue == null) {
            throw new MappingException("lookup 键值为空（dataset=" + dataset + "）");
        }
        Map<String, Object> row = lookupRepository.row(tenantId, dataset, String.valueOf(keyValue));
        Object result = row.get(column);
        if (result == null) {
            throw new MappingException("lookup 未命中：dataset=" + dataset
                    + "，key=" + keyValue + "，column=" + column);
        }
        return result;
    }

    private Object mask(Object value, Map<String, Object> args) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        int keepPrefix = Math.max(0, intArg(args.get("keepPrefix"), 0));
        String maskChar = args.get("maskChar") == null ? "*" : String.valueOf(args.get("maskChar"));
        if (text.length() <= keepPrefix) {
            return text;
        }
        return text.substring(0, keepPrefix)
                + maskChar.repeat(text.length() - keepPrefix);
    }

    private Object encrypt(Object value) {
        if (value == null) {
            return null;
        }
        return kmsProvider.encrypt(String.valueOf(value), "connector-field-encrypt");
    }

    private static Object required(Map<String, Object> args, String name) {
        Object value = args.get(name);
        if (value == null) {
            throw new MappingException("缺少参数：" + name);
        }
        return value;
    }

    private static BigDecimal toDecimal(Object value) {
        if (value == null) {
            throw new MappingException("数值为空");
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        try {
            return new BigDecimal(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new MappingException("不是合法数值：" + value);
        }
    }

    private static int intArg(Object value, int fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Integer.parseInt(String.valueOf(value).trim());
        } catch (NumberFormatException ex) {
            throw new MappingException("参数不是整数：" + value);
        }
    }

    private static String text(Object value) {
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value).trim();
    }
}

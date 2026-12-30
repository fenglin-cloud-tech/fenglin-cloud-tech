package com.fenglin.cloud.tenant.customization;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.tenant.suite.SuiteJson;

/**
 * 配置分层与合并（any-01 §5.1）：
 * 平台默认 &lt; 套件版本默认 &lt; 租户覆盖 &lt; 灰度开关；对象深合并、数组整体替换
 * （显式 {@code x-fl-merge: append} 的数组按 code/key 追加）。
 * 生效结果输出稳定 configHash（shuffle 无关），供前端缓存校验与服务端缓存键。
 */
@Component
public class SuiteConfigAssembler {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final List<String> APPLY_ORDER = List.of("FIELD", "MENU", "FLOW", "REPORT",
            "DICTIONARY", "FLAG");

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record PublishedOverride(String customizationId, String objectType, int version,
                                    Map<String, Object> payload) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record AppliedOverride(String customizationId, String objectType, int version) {
    }

    /**
     * 租户平台记录，作为租户平台域内部传递的数据载体。
     */
    public record Assembled(Map<String, Object> config, String configHash,
                            List<AppliedOverride> applied) {
    }

    public Assembled assemble(String manifestJson, String configSchemaJson,
                              List<PublishedOverride> overrides, Map<String, String> grayFlags) {
        JsonNode manifest = parse(manifestJson);
        JsonNode schema = parse(configSchemaJson);
        Map<String, Object> config = new LinkedHashMap<>();
        Map<String, Object> platform = new LinkedHashMap<>();
        Map<String, Object> suite = new LinkedHashMap<>();
        collectDefaults(schema, "", platform, suite);
        config.put("platform", platform);
        config.put("suite", suite);
        config.put("fields", new LinkedHashMap<String, Object>());
        config.put("menus", menuDefaults(manifest));
        config.put("flows", new LinkedHashMap<String, Object>());
        config.put("reports", new LinkedHashMap<String, Object>());
        config.put("dictionaries", new LinkedHashMap<String, Object>());
        config.put("flags", flagDefaults(manifest));

        List<AppliedOverride> applied = new ArrayList<>();
        overrides.stream()
                .sorted((left, right) -> Integer.compare(
                        APPLY_ORDER.indexOf(left.objectType()),
                        APPLY_ORDER.indexOf(right.objectType())))
                .forEach(override -> {
                    apply(config, override);
                    applied.add(new AppliedOverride(override.customizationId(),
                            override.objectType(), override.version()));
                });
        if (grayFlags != null && !grayFlags.isEmpty()) {
            @SuppressWarnings("unchecked")
            Map<String, Object> flags = (Map<String, Object>) config.get("flags");
            grayFlags.forEach(flags::put);
        }
        String hash = SuiteJson.sha256(SuiteJson.canonical(config));
        return new Assembled(config, hash, applied);
    }

    // ---------------------------------------------------------------- 默认值

    private void collectDefaults(JsonNode node, String prefix, Map<String, Object> platform,
                                 Map<String, Object> suite) {
        if (node == null || !node.isObject()) {
            return;
        }
        JsonNode properties = node.path("properties");
        if (!properties.isObject()) {
            return;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = properties.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String name = entry.getKey();
            JsonNode property = entry.getValue();
            String scope = property.path("x-fl-scope").asText("suite");
            String key = stripPrefix(name);
            if ("platform".equals(scope)) {
                if (property.has("default")) {
                    platform.put(key, toJava(property.path("default")));
                }
            } else if (property.has("default")) {
                suite.put(key, toJava(property.path("default")));
            } else if (property.path("properties").isObject()) {
                Map<String, Object> nested = new LinkedHashMap<>();
                collectLeafDefaults(property, nested);
                if (!nested.isEmpty()) {
                    suite.put(key, nested);
                }
            }
        }
    }

    private void collectLeafDefaults(JsonNode node, Map<String, Object> target) {
        JsonNode properties = node.path("properties");
        if (!properties.isObject()) {
            return;
        }
        Iterator<Map.Entry<String, JsonNode>> fields = properties.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            JsonNode property = entry.getValue();
            if (property.has("default")) {
                target.put(entry.getKey(), toJava(property.path("default")));
            } else if (property.path("properties").isObject()) {
                Map<String, Object> nested = new LinkedHashMap<>();
                collectLeafDefaults(property, nested);
                target.put(entry.getKey(), nested);
            }
        }
    }

    private Map<String, Object> menuDefaults(JsonNode manifest) {
        Map<String, Object> menus = new LinkedHashMap<>();
        for (JsonNode menu : manifest.path("contents").path("menus")) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("menuId", menu.path("menuId").asText());
            item.put("name", menu.path("name").asText());
            item.put("parentId", menu.path("parentId").isNull() ? null
                    : menu.path("parentId").asText(null));
            item.put("route", menu.path("route").asText());
            item.put("appId", menu.path("appId").asText());
            item.put("sortOrder", menu.path("sortOrder").asInt(0));
            item.put("visible", true);
            menus.put(menu.path("menuId").asText(), item);
        }
        return menus;
    }

    private Map<String, Object> flagDefaults(JsonNode manifest) {
        Map<String, Object> flags = new LinkedHashMap<>();
        for (JsonNode flag : manifest.path("contents").path("featureFlags")) {
            String key = flag.path("flagKey").asText("");
            if (key.isBlank()) {
                continue;
            }
            flags.put(key, parseFlag(flag.path("valueType").asText("STRING"),
                    flag.path("defaultValue").asText("")));
        }
        return flags;
    }

    // ---------------------------------------------------------------- 覆盖合并

    @SuppressWarnings("unchecked")
    private void apply(Map<String, Object> config, PublishedOverride override) {
        Map<String, Object> payload = override.payload();
        if (payload == null) {
            return;
        }
        switch (override.objectType()) {
            case "FIELD" -> mergeEntry(config, "fields", keyOf(payload, "fieldCode"), payload);
            case "MENU" -> mergeEntry(config, "menus", keyOf(payload, "menuId"), payload);
            case "FLOW" -> mergeEntry(config, "flows", keyOf(payload, "flowKey"), payload);
            case "REPORT" -> mergeEntry(config, "reports", keyOf(payload, "reportCode"), payload);
            case "DICTIONARY" -> {
                Map<String, Object> dictionaries = (Map<String, Object>) config.get("dictionaries");
                String key = keyOf(payload, "dictionaryCode");
                Object existing = dictionaries.get(key);
                Map<String, Object> merged = existing instanceof Map<?, ?> map
                        ? new LinkedHashMap<>((Map<String, Object>) map) : new LinkedHashMap<>();
                List<Object> items = new ArrayList<>();
                if (merged.get("items") instanceof List<?> list) {
                    items.addAll(list);
                }
                if (payload.get("items") instanceof List<?> list) {
                    items.addAll(list);
                }
                merged.putAll(payload);
                merged.put("items", items);
                dictionaries.put(key, merged);
            }
            case "FLAG" -> {
                Map<String, Object> flags = (Map<String, Object>) config.get("flags");
                String key = keyOf(payload, "flagKey");
                Object value = payload.containsKey("value") ? payload.get("value")
                        : payload.get("enabled");
                flags.put(key, value);
            }
            default -> {
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static void mergeEntry(Map<String, Object> config, String section, String key,
                                   Map<String, Object> payload) {
        Map<String, Object> entries = (Map<String, Object>) config.get(section);
        Object existing = entries.get(key);
        Map<String, Object> merged = existing instanceof Map<?, ?> map
                ? new LinkedHashMap<>((Map<String, Object>) map) : new LinkedHashMap<>();
        payload.forEach(merged::put);
        entries.put(key, merged);
    }

    private static String keyOf(Map<String, Object> payload, String field) {
        Object value = payload.get(field);
        return value == null || String.valueOf(value).isBlank() ? "_default" : String.valueOf(value);
    }

    // ---------------------------------------------------------------- 工具

    private static JsonNode parse(String json) {
        if (json == null || json.isBlank()) {
            return MAPPER.createObjectNode();
        }
        try {
            return MAPPER.readTree(json);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("配置 JSON 解析失败", ex);
        }
    }

    private static String stripPrefix(String key) {
        if (key.startsWith("platform.") || key.startsWith("suite.") || key.startsWith("tenant.")) {
            return key.substring(key.indexOf('.') + 1);
        }
        return key;
    }

    private static Object toJava(JsonNode node) {
        if (node == null || node.isNull()) {
            return null;
        }
        if (node.isTextual()) {
            return node.asText();
        }
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isIntegralNumber()) {
            return node.bigIntegerValue().longValueExact();
        }
        if (node.isNumber()) {
            return BigDecimal.valueOf(node.doubleValue());
        }
        return MAPPER.convertValue(node, Object.class);
    }

    private static Object parseFlag(String valueType, String raw) {
        try {
            return switch (valueType) {
                case "BOOLEAN" -> Boolean.parseBoolean(raw);
                case "NUMBER" -> new BigDecimal(raw);
                case "JSON" -> MAPPER.readTree(raw);
                default -> raw;
            };
        } catch (JsonProcessingException ex) {
            return raw;
        }
    }
}

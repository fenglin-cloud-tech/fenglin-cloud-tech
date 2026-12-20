package com.fenglin.cloud.tenant.customization;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 无代码配置边界校验（any-01 §5.5）——导入/发布/运行三重护栏中的「发布期语义校验」。
 *
 * <p>拒绝：物理表/DDL、脚本钩子、新增权限点、改字段类型、HTML/JS 注入、跨租户取数；
 * 只有套件 configSchema 声明 {@code x-fl-overridable=true}（或 x-fl-scope=tenant）的叶子允许覆盖。</p>
 */
@Component
public class SuiteCustomizationValidator {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Pattern IDENTIFIER = Pattern.compile("^[a-z][a-z0-9_.-]{1,63}$");
    private static final Pattern ROUTE = Pattern.compile("^/(?![/\\\\])[A-Za-z0-9_\\-./{}?=&%:]*$");
    private static final Pattern DDL = Pattern.compile(
            "(?i)\\b(create|alter|drop|truncate)\\s+(table|index|view|schema|database)\\b");
    private static final Set<String> CHART_TYPES = Set.of("TABLE", "BAR", "LINE", "PIE", "AREA",
            "SCATTER", "KPI", "FUNNEL");
    private static final Set<String> APPROVER_RULES = Set.of("ROLE", "POSITION", "SUPERIOR",
            "AMOUNT_RANGE");
    private static final Set<String> FLAG_TYPES = Set.of("BOOLEAN", "NUMBER", "STRING", "JSON");
    private static final Set<String> OBJECT_TYPES = Set.of("FIELD", "MENU", "FLOW", "REPORT",
            "DICTIONARY", "FLAG");

    /** 结构性禁止键（规范化后比较：去掉 _ 与 -）。 */
    private static final Set<String> FORBIDDEN_KEYS = Set.of("ddl", "sql", "script", "scripts",
            "groovy", "javascript", "js", "shell", "exec", "execute", "createtable", "altertable",
            "droptable", "tablename", "physicaltable", "bpmnxml", "rawbpmn", "hook", "hookcode",
            "customapi", "newpermission", "newpermissions", "datatype", "columntype", "typechange",
            "foreignkey", "references", "createindex", "addindex", "dropcolumn", "addcolumn",
            "bypassauth", "anonymous", "html", "inlinehtml");

    private static final Map<String, Set<String>> ALLOWED_KEYS = Map.of(
            "FIELD", Set.of("fieldCode", "label", "visible", "required", "defaultValue",
                    "enumOptions", "placeholder", "group", "sortOrder", "readOnly", "widget",
                    "format", "helpText", "fieldType"),
            "MENU", Set.of("menuId", "name", "visible", "sortOrder", "icon", "parentId", "route"),
            "FLOW", Set.of("flowKey", "nodes", "timeoutHours", "reminderHours", "countersign",
                    "orSign", "description"),
            "REPORT", Set.of("reportCode", "columns", "filters", "groupBy", "sortBy", "chartType",
                    "subscribe", "exportPermission", "title"),
            "DICTIONARY", Set.of("dictionaryCode", "items"),
            "FLAG", Set.of("flagKey", "enabled", "value"));

    private static final Map<String, List<String>> SCHEMA_NODE_NAMES = Map.of(
            "FIELD", List.of("field", "fields"),
            "MENU", List.of("menu", "menus"),
            "FLOW", List.of("flow", "flows"),
            "REPORT", List.of("report", "reports"),
            "DICTIONARY", List.of("dictionary", "dictionaries"),
            "FLAG", List.of("flag", "flags"));

    public List<String> validate(String objectType, Map<String, Object> payload, JsonNode manifest,
                                 JsonNode schema) {
        List<String> errors = new ArrayList<>();
        if (objectType == null || !OBJECT_TYPES.contains(objectType)) {
            errors.add("objectType 必须是 " + OBJECT_TYPES);
            return errors;
        }
        if (payload == null || payload.isEmpty()) {
            errors.add("payload 不能为空");
            return errors;
        }
        JsonNode node = MAPPER.valueToTree(payload);
        scanForbidden(node, "payload", errors);
        Set<String> allowed = ALLOWED_KEYS.get(objectType);
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowed.contains(name)) {
                errors.add("payload." + name + " 不是 " + objectType + " 允许的配置项");
            }
        }
        switch (objectType) {
            case "FIELD" -> validateField(node, errors);
            case "MENU" -> validateMenu(node, manifest, errors);
            case "FLOW" -> validateFlow(node, errors);
            case "REPORT" -> validateReport(node, errors);
            case "DICTIONARY" -> validateDictionary(node, errors);
            case "FLAG" -> validateFlag(node, manifest, errors);
            default -> {
            }
        }
        validateAgainstSchema(objectType, node, schema, errors);
        return errors;
    }

    // ---------------------------------------------------------------- 各对象结构

    private void validateField(JsonNode node, List<String> errors) {
        String code = text(node, "fieldCode");
        if (code == null || !IDENTIFIER.matcher(code).matches()) {
            errors.add("fieldCode 缺失或格式非法");
        }
        String widget = text(node, "widget");
        if (widget != null && !Set.of("switch", "select", "input", "number", "tags")
                .contains(widget)) {
            errors.add("widget 只允许 switch/select/input/number/tags");
        }
        JsonNode enumOptions = node.path("enumOptions");
        if (!enumOptions.isMissingNode()) {
            if (!enumOptions.isArray()) {
                errors.add("enumOptions 必须是数组（枚举只增不改）");
            } else {
                for (JsonNode option : enumOptions) {
                    if (!option.isObject() || option.path("code").asText("").isBlank()) {
                        errors.add("enumOptions 每项必须包含 code");
                    }
                }
            }
        }
        if (node.has("required") && !node.path("required").isBoolean()) {
            errors.add("required 必须是布尔值");
        }
    }

    private void validateMenu(JsonNode node, JsonNode manifest, List<String> errors) {
        String menuId = text(node, "menuId");
        if (menuId == null || menuId.isBlank()) {
            errors.add("menuId 缺失");
        }
        String route = text(node, "route");
        if (route != null) {
            if (!ROUTE.matcher(route).matches()) {
                errors.add("route 必须是站内已注册路由（禁止外链/脚本）");
            }
            Set<String> registered = new LinkedHashSet<>();
            manifest.path("contents").path("menus")
                    .forEach(menu -> registered.add(menu.path("route").asText("")));
            if (!registered.isEmpty() && !registered.contains(route)) {
                errors.add("route 未在套件已注册路由中：" + route);
            }
        }
        if (node.has("parentId") && !node.path("parentId").isNull()
                && !node.path("parentId").isTextual()) {
            errors.add("parentId 必须是字符串或 null");
        }
        String parentId = text(node, "parentId");
        if (manifest != null && menuId != null && parentId != null) {
            for (JsonNode menu : manifest.path("contents").path("menus")) {
                if (menuId.equals(menu.path("menuId").asText())) {
                    String original = menu.path("parentId").isNull() ? null
                            : menu.path("parentId").asText(null);
                    if (!parentId.equals(original)) {
                        errors.add("菜单父子调整只允许同层，禁止变更父节点：" + menuId);
                    }
                }
            }
        }
    }

    private void validateFlow(JsonNode node, List<String> errors) {
        String flowKey = text(node, "flowKey");
        if (flowKey == null || !IDENTIFIER.matcher(flowKey).matches()) {
            errors.add("flowKey 缺失或格式非法");
        }
        JsonNode nodes = node.path("nodes");
        if (!nodes.isMissingNode()) {
            if (!nodes.isArray()) {
                errors.add("nodes 必须是数组（只允许模板允许的节点池）");
            } else {
                if (nodes.size() > 50) {
                    errors.add("流程节点不得超过 50 个");
                }
                for (JsonNode item : nodes) {
                    if (!IDENTIFIER.matcher(item.path("nodeId").asText("")).matches()) {
                        errors.add("流程节点缺少合法 nodeId");
                    }
                    String rule = item.path("approverRule").asText(null);
                    if (rule != null && !APPROVER_RULES.contains(rule)) {
                        errors.add("审批人规则只允许 " + APPROVER_RULES);
                    }
                }
            }
        }
        if (node.has("timeoutHours") && !node.path("timeoutHours").isNumber()) {
            errors.add("timeoutHours 必须是数字");
        }
    }

    private void validateReport(JsonNode node, List<String> errors) {
        String reportCode = text(node, "reportCode");
        if (reportCode == null || !IDENTIFIER.matcher(reportCode).matches()) {
            errors.add("reportCode 缺失或格式非法");
        }
        String chartType = text(node, "chartType");
        if (chartType != null && !CHART_TYPES.contains(chartType.toUpperCase(Locale.ROOT))) {
            errors.add("chartType 只允许 " + CHART_TYPES);
        }
        JsonNode columns = node.path("columns");
        if (!columns.isMissingNode()) {
            if (!columns.isArray()) {
                errors.add("columns 必须是数组");
            } else {
                for (JsonNode column : columns) {
                    if (!column.isObject() || column.path("field").asText("").isBlank()) {
                        errors.add("columns 每项必须包含 field");
                    }
                    Iterator<String> names = column.fieldNames();
                    while (names.hasNext()) {
                        String name = names.next();
                        if (!Set.of("field", "alias", "order", "visible", "width")
                                .contains(name)) {
                            errors.add("columns 含未允许字段：" + name);
                        }
                    }
                }
            }
        }
    }

    private void validateDictionary(JsonNode node, List<String> errors) {
        String code = text(node, "dictionaryCode");
        if (code == null || !IDENTIFIER.matcher(code).matches()) {
            errors.add("dictionaryCode 缺失或格式非法");
        }
        JsonNode items = node.path("items");
        if (!items.isArray() || items.isEmpty()) {
            errors.add("items 必须是非空数组（字典只允许追加租户私有枚举项）");
            return;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode item : items) {
            String itemCode = item.path("code").asText("");
            if (!IDENTIFIER.matcher(itemCode).matches()) {
                errors.add("字典项 code 缺失或格式非法");
            }
            if (!seen.add(itemCode)) {
                errors.add("字典项 code 重复：" + itemCode);
            }
            Iterator<String> names = item.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (!Set.of("code", "name", "sortOrder", "enabled").contains(name)) {
                    errors.add("字典项含未允许字段：" + name);
                }
            }
        }
    }

    private void validateFlag(JsonNode node, JsonNode manifest, List<String> errors) {
        String flagKey = text(node, "flagKey");
        if (flagKey == null || !IDENTIFIER.matcher(flagKey).matches()) {
            errors.add("flagKey 缺失或格式非法");
            return;
        }
        JsonNode flag = null;
        for (JsonNode item : manifest.path("contents").path("featureFlags")) {
            if (flagKey.equals(item.path("flagKey").asText())) {
                flag = item;
                break;
            }
        }
        if (flag == null) {
            errors.add("flagKey 未在套件功能开关中声明：" + flagKey);
            return;
        }
        String valueType = flag.path("valueType").asText("BOOLEAN");
        JsonNode value = node.has("value") ? node.path("value") : node.path("enabled");
        if (value.isMissingNode()) {
            errors.add("开关必须提供 value 或 enabled");
            return;
        }
        boolean typeOk = switch (valueType) {
            case "BOOLEAN" -> value.isBoolean();
            case "NUMBER" -> value.isNumber();
            case "STRING" -> value.isTextual();
            default -> FLAG_TYPES.contains(valueType);
        };
        if (!typeOk) {
            errors.add("开关值类型与套件声明不一致：" + valueType);
        }
    }

    // ---------------------------------------------------------------- configSchema 覆盖边界

    private void validateAgainstSchema(String objectType, JsonNode payload, JsonNode schema,
                                       List<String> errors) {
        if (schema == null || schema.isMissingNode() || schema.isNull()
                || !schema.path("properties").isObject()
                || schema.path("properties").isEmpty()) {
            return;
        }
        JsonNode node = resolveSchemaNode(objectType, payload, schema);
        if (node == null) {
            errors.add("套件未在 configSchema 声明 " + objectType + " 的可配置项，禁止租户覆盖");
            return;
        }
        if (!overridable(node)) {
            errors.add(objectType + " 对应配置项未声明 x-fl-overridable=true 或 x-fl-scope=tenant");
            return;
        }
        JsonNode properties = node.path("properties");
        if (properties.isObject()) {
            Iterator<String> names = payload.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (Set.of("fieldCode", "menuId", "flowKey", "reportCode", "dictionaryCode",
                        "flagKey").contains(name)) {
                    continue;
                }
                JsonNode leaf = properties.path(name);
                if (leaf.isMissingNode()) {
                    errors.add("配置项 " + name + " 未在 configSchema 声明（additionalProperties=false）");
                    continue;
                }
                if (!overridable(leaf)) {
                    errors.add("配置项 " + name + " 未声明可被租户覆盖");
                }
            }
        }
    }

    private JsonNode resolveSchemaNode(String objectType, JsonNode payload, JsonNode schema) {
        JsonNode properties = schema.path("properties");
        for (String name : SCHEMA_NODE_NAMES.get(objectType)) {
            if (properties.has(name)) {
                JsonNode node = properties.path(name);
                // FIELD 支持 field.<code> / fields.<code> 两级声明
                if ("FIELD".equals(objectType) && payload.hasNonNull("fieldCode")
                        && node.path("properties").has(payload.path("fieldCode").asText())) {
                    return node.path("properties").path(payload.path("fieldCode").asText());
                }
                return node;
            }
        }
        for (String name : SCHEMA_NODE_NAMES.get(objectType)) {
            String prefix = name + ".";
            Iterator<String> names = properties.fieldNames();
            while (names.hasNext()) {
                String key = names.next();
                if (key.startsWith(prefix)) {
                    return properties.path(key);
                }
            }
        }
        return null;
    }

    private boolean overridable(JsonNode node) {
        String scope = node.path("x-fl-scope").asText(null);
        if ("platform".equals(scope)) {
            return false;
        }
        return node.path("x-fl-overridable").asBoolean(false) || "tenant".equals(scope);
    }

    // ---------------------------------------------------------------- 通用扫描

    private void scanForbidden(JsonNode node, String path, List<String> errors) {
        if (node.isObject()) {
            Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String normalized = entry.getKey().toLowerCase(Locale.ROOT)
                        .replace("_", "").replace("-", "");
                if (FORBIDDEN_KEYS.contains(normalized)) {
                    errors.add(path + "." + entry.getKey()
                            + " 属于无代码边界禁止项（DDL/脚本/权限点/字段类型变更等）");
                }
                scanForbidden(entry.getValue(), path + "." + entry.getKey(), errors);
            }
            return;
        }
        if (node.isArray()) {
            for (int i = 0; i < node.size(); i++) {
                scanForbidden(node.get(i), path + "[" + i + "]", errors);
            }
            return;
        }
        if (node.isTextual()) {
            String value = node.asText();
            if (DDL.matcher(value).find()) {
                errors.add(path + " 含物理表 DDL 语句（禁止新建/修改物理表）");
            }
            if (value.toLowerCase(Locale.ROOT).contains("<script")
                    || value.toLowerCase(Locale.ROOT).startsWith("javascript:")) {
                errors.add(path + " 含脚本注入内容（禁止注入 HTML/JS）");
            }
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() ? value.asText() : null;
    }

    public static Set<String> objectTypes() {
        return OBJECT_TYPES;
    }
}

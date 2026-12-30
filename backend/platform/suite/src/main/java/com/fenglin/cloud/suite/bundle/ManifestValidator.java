package com.fenglin.cloud.suite.bundle;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.UnitDiff;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationError;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.ValidationReport;

/**
 * 套件清单结构校验（contracts/suite-manifest.schema.json，子集实现）。
 *
 * <p>之所以不用通用 JSON Schema 库：契约只允许受控子集（无 $ref / 无 if-then-else），
 * 显式校验能把错误定位到 {@code details.path}，并与导入期边界规则（权限码、开关命名空间、
 * 配置键保留前缀）放在同一处。</p>
 */
@Component
public class ManifestValidator {

    public static final String BRAND = "丰麟云枢";
    public static final String MANIFEST_VERSION = "1.0";

    private static final Pattern SUITE_CODE = Pattern.compile("^[a-z][a-z0-9-]{2,31}$");
    private static final Pattern SEMVER = Pattern.compile("^\\d+\\.\\d+\\.\\d+(-[0-9A-Za-z.]+)?$");
    private static final Pattern PLATFORM_VERSION = Pattern.compile("^\\d+\\.\\d+\\.\\d+$");
    private static final Pattern INDUSTRY = Pattern.compile("^[A-Z][A-Z0-9_]{1,31}$");
    private static final Pattern PUBLISHER = Pattern.compile("^[a-z0-9-]{4,40}$");
    private static final Pattern FLAG_KEY = Pattern.compile("^[a-z][a-z0-9_.]{2,63}$");
    private static final Pattern CHECKSUM = Pattern.compile("^[a-f0-9]{64}$");
    private static final Pattern MASTER_FILE = Pattern.compile(
            "^contents/master-data/[A-Za-z0-9._-]+\\.csv$");
    private static final Pattern PERMISSION = Pattern.compile("^[a-z][a-z0-9_.:-]{2,63}$");
    private static final Pattern NESTED_QUANTIFIER = Pattern.compile("\\([^)]*[+*][^)]*\\)[+*]");

    private static final Set<String> CHANNELS = Set.of("GA", "BETA", "INTERNAL");
    private static final Set<String> RELEASE_STATUS = Set.of("DRAFT", "SUBMITTED", "TECH_REVIEW",
            "SECURITY_REVIEW", "BUSINESS_REVIEW", "APPROVED", "PUBLISHED", "DEPRECATED", "REVOKED");
    private static final Set<String> OWNER_DOMAINS = Set.of("HCM", "FIN", "SCM", "CRM", "MOM",
            "EAM", "PM", "GRC", "OAC", "BI", "PAY", "EXP", "AI");
    private static final Set<String> ROLE_TYPES = Set.of("BUILTIN", "INDUSTRY", "CUSTOM");
    private static final Set<String> KPI_STATUS = Set.of("CATALOG", "PAGE", "CONFIGURABLE", "GAP");
    private static final Set<String> FLAG_TYPES = Set.of("BOOLEAN", "NUMBER", "STRING", "JSON");
    private static final Set<String> SIGNATURE_ALGORITHMS = Set.of("SM2-SM3", "Ed25519", "RS256");

    private static final Set<String> ROOT_KEYS = Set.of("manifestVersion", "suite", "platform",
            "publisher", "dependencies", "contents", "checksum", "signature");
    private static final Set<String> SUITE_KEYS = Set.of("code", "name", "nameEn", "version",
            "channel", "releaseStatus", "positioning", "industryCode", "owner", "brand",
            "publishedAt", "deprecatedAt", "replacement");
    private static final Set<String> PLATFORM_KEYS = Set.of("minVersion", "maxVersion",
            "requiredModules");
    private static final Set<String> PUBLISHER_KEYS = Set.of("publisherId", "name", "contact",
            "certified");
    private static final Set<String> DEPENDENCY_KEYS = Set.of("suites", "units", "connectors");
    private static final Set<String> CONTENT_KEYS = Set.of("units", "menus", "roles", "kpis",
            "masterData", "samples", "featureFlags", "configSchema");
    private static final Set<String> UNIT_KEYS = Set.of("unitCode", "unitName", "required",
            "defaultEnabled", "appIds", "config");
    private static final Set<String> MENU_KEYS = Set.of("menuId", "parentId", "name", "appId",
            "route", "permission", "viewKey", "featureFlag", "sortOrder");
    private static final Set<String> ROLE_KEYS = Set.of("roleCode", "roleName", "roleType",
            "permissions", "dataScope");
    private static final Set<String> KPI_KEYS = Set.of("kpiCode", "name", "formula", "datasetCode",
            "dimensions", "permission", "status");
    private static final Set<String> MASTER_DATA_KEYS = Set.of("dataSet", "ownerDomain",
            "applyOrder", "naturalKey", "file");
    private static final Set<String> SAMPLE_KEYS = Set.of("docType", "sampleCode", "unitCode",
            "scenario");
    private static final Set<String> FLAG_KEYS = Set.of("flagKey", "valueType", "defaultValue",
            "unitCode", "description");
    private static final Set<String> CHECKSUM_KEYS = Set.of("algorithm", "canonicalization",
            "value", "fileChecksums");
    private static final Set<String> SIGNATURE_KEYS = Set.of("algorithm", "keyId", "value",
            "signedAt", "certChain");

    /** 设计 01 §5.2 允许的 JSON Schema 关键字。 */
    private static final Set<String> ALLOWED_SCHEMA_KEYWORDS = Set.of("type", "properties",
            "required", "additionalProperties", "enum", "pattern", "minimum", "maximum",
            "minLength", "maxLength", "items", "default", "description", "title", "format",
            "oneOf", "anyOf", "allOf", "x-fl-scope", "x-fl-label", "x-fl-group", "x-fl-widget",
            "x-fl-overridable", "x-fl-merge", "deprecated");
    private static final Set<String> FORBIDDEN_SCHEMA_KEYWORDS = Set.of("$ref", "$defs",
            "definitions", "if", "then", "else", "patternProperties", "additionalItems",
            "dependencies", "unevaluatedProperties", "contentEncoding", "contentMediaType");
    private static final Set<String> SCOPES = Set.of("platform", "suite", "tenant");
    private static final Set<String> WIDGETS = Set.of("switch", "select", "input", "number", "tags");

    /**
     * 校验相关数据，入参依次为manifest 入参。
     *
     * @param manifest manifest 入参
     *
     * @return 相关数据
     */
    public ValidationReport validate(JsonNode manifest) {
        List<ValidationError> errors = new ArrayList<>();
        if (manifest == null || !manifest.isObject()) {
            errors.add(error("manifest", "manifest.json 必须是 JSON 对象"));
            return ValidationReport.failed(errors);
        }
        rejectUnknown(manifest, "manifest", ROOT_KEYS, errors);
        if (!MANIFEST_VERSION.equals(text(manifest, "manifestVersion"))) {
            errors.add(error("manifestVersion", "manifestVersion 必须为 1.0"));
        }
        validateSuite(manifest.path("suite"), errors);
        validatePlatform(manifest.path("platform"), errors);
        validatePublisher(manifest.path("publisher"), errors);
        validateDependencies(manifest.path("dependencies"), errors);
        validateContents(manifest.path("contents"), errors);
        validateChecksum(manifest.path("checksum"), errors);
        validateSignature(manifest.path("signature"), errors);
        JsonNode schema = manifest.path("contents").path("configSchema");
        if (!schema.isMissingNode() && !schema.isNull()) {
            errors.addAll(validateConfigSchema(schema));
        }
        return errors.isEmpty()
                ? ValidationReport.ok(null)
                : new ValidationReport(false, List.copyOf(errors), List.of(), (UnitDiff) null);
    }

    // ---------------------------------------------------------------- 清单各段

    private void validateSuite(JsonNode suite, List<ValidationError> errors) {
        if (!suite.isObject()) {
            errors.add(error("suite", "suite 为必填对象"));
            return;
        }
        rejectUnknown(suite, "suite", SUITE_KEYS, errors);
        requiredPattern(suite, "suite.code", "code", SUITE_CODE, errors);
        requiredText(suite, "suite.name", "name", 2, 64, errors);
        requiredPattern(suite, "suite.version", "version", SEMVER, errors);
        requiredEnum(suite, "suite.channel", "channel", CHANNELS, errors);
        requiredEnum(suite, "suite.releaseStatus", "releaseStatus", RELEASE_STATUS, errors);
        requiredText(suite, "suite.owner", "owner", 1, 128, errors);
        if (!BRAND.equals(text(suite, "brand"))) {
            errors.add(error("suite.brand", "品牌标识必须为「" + BRAND + "」，不得自行变更"));
        }
        String industry = text(suite, "industryCode");
        if (industry != null && !INDUSTRY.matcher(industry).matches()) {
            errors.add(error("suite.industryCode", "industryCode 必须匹配 " + INDUSTRY.pattern()));
        }
        String positioning = text(suite, "positioning");
        if (positioning != null && positioning.length() > 1000) {
            errors.add(error("suite.positioning", "positioning 超过 1000 字"));
        }
    }

    private void validatePlatform(JsonNode platform, List<ValidationError> errors) {
        if (!platform.isObject()) {
            errors.add(error("platform", "platform 为必填对象"));
            return;
        }
        rejectUnknown(platform, "platform", PLATFORM_KEYS, errors);
        requiredPattern(platform, "platform.minVersion", "minVersion", PLATFORM_VERSION, errors);
        String max = text(platform, "maxVersion");
        if (max != null && !PLATFORM_VERSION.matcher(max).matches()) {
            errors.add(error("platform.maxVersion", "maxVersion 必须是 x.y.z"));
        }
        if (platform.path("requiredModules").isArray()) {
            for (JsonNode module : platform.path("requiredModules")) {
                if (!module.isTextual() || module.asText().isBlank()) {
                    errors.add(error("platform.requiredModules", "requiredModules 只能是非空字符串"));
                }
            }
        }
    }

    private void validatePublisher(JsonNode publisher, List<ValidationError> errors) {
        if (publisher.isMissingNode() || publisher.isNull()) {
            return;
        }
        if (!publisher.isObject()) {
            errors.add(error("publisher", "publisher 必须是对象"));
            return;
        }
        rejectUnknown(publisher, "publisher", PUBLISHER_KEYS, errors);
        requiredPattern(publisher, "publisher.publisherId", "publisherId", PUBLISHER, errors);
        requiredText(publisher, "publisher.name", "name", 1, 128, errors);
        if (publisher.has("certified") && !publisher.path("certified").isBoolean()) {
            errors.add(error("publisher.certified", "certified 必须是布尔值"));
        }
    }

    private void validateDependencies(JsonNode dependencies, List<ValidationError> errors) {
        if (dependencies.isMissingNode() || dependencies.isNull()) {
            return;
        }
        if (!dependencies.isObject()) {
            errors.add(error("dependencies", "dependencies 必须是对象"));
            return;
        }
        rejectUnknown(dependencies, "dependencies", DEPENDENCY_KEYS, errors);
        int index = 0;
        for (JsonNode item : iterable(dependencies.path("suites"))) {
            String path = "dependencies.suites[" + index++ + "]";
            if (!item.isObject()) {
                errors.add(error(path, "依赖套件项必须是对象"));
                continue;
            }
            requiredPattern(item, path + ".suiteCode", "suiteCode", SUITE_CODE, errors);
            requiredText(item, path + ".versionRange", "versionRange", 1, 64, errors);
        }
        index = 0;
        for (JsonNode item : iterable(dependencies.path("units"))) {
            String path = "dependencies.units[" + index++ + "]";
            if (!item.isObject()) {
                errors.add(error(path, "依赖单元项必须是对象"));
                continue;
            }
            requiredText(item, path + ".unitCode", "unitCode", 2, 32, errors);
            requiredPattern(item, path + ".minVersion", "minVersion", PLATFORM_VERSION, errors);
        }
        index = 0;
        for (JsonNode item : iterable(dependencies.path("connectors"))) {
            String path = "dependencies.connectors[" + index++ + "]";
            requiredPattern(item, path + ".connectorCode", "connectorCode", SUITE_CODE, errors);
            if (!item.path("optional").isBoolean()) {
                errors.add(error(path + ".optional", "optional 为必填布尔值"));
            }
        }
    }

    private void validateContents(JsonNode contents, List<ValidationError> errors) {
        if (!contents.isObject()) {
            errors.add(error("contents", "contents 为必填对象"));
            return;
        }
        rejectUnknown(contents, "contents", CONTENT_KEYS, errors);
        if (!contents.path("units").isArray() || contents.path("units").isEmpty()) {
            errors.add(error("contents.units", "units 至少包含 1 个单元"));
        }
        if (!contents.path("menus").isArray()) {
            errors.add(error("contents.menus", "menus 为必填数组"));
        }
        Set<String> unitCodes = new LinkedHashSet<>();
        int index = 0;
        for (JsonNode unit : iterable(contents.path("units"))) {
            String path = "contents.units[" + index++ + "]";
            if (!unit.isObject()) {
                errors.add(error(path, "单元必须是对象"));
                continue;
            }
            rejectUnknown(unit, path, UNIT_KEYS, errors);
            String code = requiredText(unit, path + ".unitCode", "unitCode", 2, 32, errors);
            if (code != null && !unitCodes.add(code)) {
                errors.add(error(path + ".unitCode", "单元编码重复：" + code));
            }
            requiredText(unit, path + ".unitName", "unitName", 1, 128, errors);
            requiredBoolean(unit, path + ".required", "required", errors);
            optionalBoolean(unit, path + ".defaultEnabled", "defaultEnabled", errors);
            arrayOfText(unit, path + ".appIds", "appIds", errors);
        }
        Set<String> menuIds = new LinkedHashSet<>();
        index = 0;
        for (JsonNode menu : iterable(contents.path("menus"))) {
            String path = "contents.menus[" + index++ + "]";
            if (!menu.isObject()) {
                errors.add(error(path, "菜单必须是对象"));
                continue;
            }
            rejectUnknown(menu, path, MENU_KEYS, errors);
            String menuId = requiredText(menu, path + ".menuId", "menuId", 1, 64, errors);
            if (menuId != null && !menuIds.add(menuId)) {
                errors.add(error(path + ".menuId", "菜单 ID 重复：" + menuId));
            }
            requiredText(menu, path + ".name", "name", 1, 128, errors);
            requiredText(menu, path + ".appId", "appId", 1, 32, errors);
            String route = requiredText(menu, path + ".route", "route", 1, 200, errors);
            if (route != null && (!route.startsWith("/") || route.startsWith("//"))) {
                errors.add(error(path + ".route", "菜单路由必须是站内已注册路由（以单个 / 开头）"));
            }
            String permission = text(menu, "permission");
            if (permission != null && !PERMISSION.matcher(permission).matches()) {
                errors.add(error(path + ".permission", "权限码格式非法：" + permission));
            }
        }
        index = 0;
        for (JsonNode role : iterable(contents.path("roles"))) {
            String path = "contents.roles[" + index++ + "]";
            if (!role.isObject()) {
                errors.add(error(path, "角色模板必须是对象"));
                continue;
            }
            rejectUnknown(role, path, ROLE_KEYS, errors);
            requiredText(role, path + ".roleCode", "roleCode", 2, 32, errors);
            requiredText(role, path + ".roleName", "roleName", 1, 128, errors);
            if (!role.path("permissions").isArray()) {
                errors.add(error(path + ".permissions", "permissions 为必填数组"));
            } else {
                arrayOfText(role, path + ".permissions", "permissions", errors);
            }
            String roleType = text(role, "roleType");
            if (roleType != null && !ROLE_TYPES.contains(roleType)) {
                errors.add(error(path + ".roleType", "roleType 必须是 " + ROLE_TYPES));
            }
        }
        index = 0;
        for (JsonNode kpi : iterable(contents.path("kpis"))) {
            String path = "contents.kpis[" + index++ + "]";
            if (!kpi.isObject()) {
                errors.add(error(path, "KPI 必须是对象"));
                continue;
            }
            rejectUnknown(kpi, path, KPI_KEYS, errors);
            requiredText(kpi, path + ".kpiCode", "kpiCode", 1, 64, errors);
            requiredText(kpi, path + ".name", "name", 1, 128, errors);
            requiredText(kpi, path + ".formula", "formula", 1, 1000, errors);
            String status = text(kpi, "status");
            if (status != null && !KPI_STATUS.contains(status)) {
                errors.add(error(path + ".status", "status 必须是 " + KPI_STATUS));
            }
        }
        index = 0;
        for (JsonNode row : iterable(contents.path("masterData"))) {
            String path = "contents.masterData[" + index++ + "]";
            if (!row.isObject()) {
                errors.add(error(path, "主数据项必须是对象"));
                continue;
            }
            rejectUnknown(row, path, MASTER_DATA_KEYS, errors);
            requiredText(row, path + ".dataSet", "dataSet", 1, 64, errors);
            String domain = requiredText(row, path + ".ownerDomain", "ownerDomain", 1, 16, errors);
            if (domain != null && !OWNER_DOMAINS.contains(domain)) {
                errors.add(error(path + ".ownerDomain", "ownerDomain 必须是 " + OWNER_DOMAINS));
            }
            if (!row.path("applyOrder").isInt() || row.path("applyOrder").asInt() < 1) {
                errors.add(error(path + ".applyOrder", "applyOrder 必须是 >=1 的整数"));
            }
            String file = requiredText(row, path + ".file", "file", 1, 200, errors);
            if (file != null && !MASTER_FILE.matcher(file).matches()) {
                errors.add(error(path + ".file", "主数据文件必须位于 contents/master-data/*.csv"));
            }
        }
        index = 0;
        for (JsonNode sample : iterable(contents.path("samples"))) {
            String path = "contents.samples[" + index++ + "]";
            if (!sample.isObject()) {
                errors.add(error(path, "样例必须是对象"));
                continue;
            }
            rejectUnknown(sample, path, SAMPLE_KEYS, errors);
            requiredText(sample, path + ".docType", "docType", 1, 64, errors);
            requiredText(sample, path + ".sampleCode", "sampleCode", 1, 64, errors);
        }
        index = 0;
        for (JsonNode flag : iterable(contents.path("featureFlags"))) {
            String path = "contents.featureFlags[" + index++ + "]";
            if (!flag.isObject()) {
                errors.add(error(path, "功能开关必须是对象"));
                continue;
            }
            rejectUnknown(flag, path, FLAG_KEYS, errors);
            String key = requiredPattern(flag, path + ".flagKey", "flagKey", FLAG_KEY, errors);
            if (key != null && !key.contains(".")) {
                errors.add(error(path + ".flagKey", "开关键必须带命名空间（如 suite.xxx）"));
            }
            requiredEnum(flag, path + ".valueType", "valueType", FLAG_TYPES, errors);
            if (!flag.has("defaultValue")) {
                errors.add(error(path + ".defaultValue", "defaultValue 为必填"));
            }
        }
    }

    private void validateChecksum(JsonNode checksum, List<ValidationError> errors) {
        if (!checksum.isObject()) {
            errors.add(error("checksum", "checksum 为必填对象"));
            return;
        }
        rejectUnknown(checksum, "checksum", CHECKSUM_KEYS, errors);
        if (!"sha256".equals(text(checksum, "algorithm"))) {
            errors.add(error("checksum.algorithm", "checksum.algorithm 必须为 sha256"));
        }
        if (!"RFC8785".equals(text(checksum, "canonicalization"))) {
            errors.add(error("checksum.canonicalization", "checksum.canonicalization 必须为 RFC8785"));
        }
        requiredPattern(checksum, "checksum.value", "value", CHECKSUM, errors);
        if (checksum.path("fileChecksums").isObject()) {
            Iterator<String> names = checksum.path("fileChecksums").fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                String value = checksum.path("fileChecksums").path(name).asText();
                if (!CHECKSUM.matcher(value).matches()) {
                    errors.add(error("checksum.fileChecksums." + name, "文件校验和必须是 64 位小写十六进制"));
                }
                if (name.contains("..") || name.startsWith("/")) {
                    errors.add(error("checksum.fileChecksums." + name, "校验和路径不得越界"));
                }
            }
        }
    }

    private void validateSignature(JsonNode signature, List<ValidationError> errors) {
        if (signature.isMissingNode() || signature.isNull()) {
            errors.add(error("signature", "签名强制：manifest.signature 缺失"));
            return;
        }
        if (!signature.isObject()) {
            errors.add(error("signature", "signature 必须是对象"));
            return;
        }
        rejectUnknown(signature, "signature", SIGNATURE_KEYS, errors);
        String algorithm = text(signature, "algorithm");
        if (algorithm == null || !SIGNATURE_ALGORITHMS.contains(algorithm)) {
            errors.add(error("signature.algorithm", "签名算法必须是 " + SIGNATURE_ALGORITHMS));
        }
        requiredText(signature, "signature.keyId", "keyId", 1, 64, errors);
        requiredText(signature, "signature.value", "value", 1, 2000, errors);
        requiredText(signature, "signature.signedAt", "signedAt", 1, 40, errors);
    }

    // ---------------------------------------------------------------- 配置 schema 边界

    /**
     * 校验配置，入参依次为schema 入参。
     *
     * @param schema schema 入参
     *
     * @return 配置
     */
    public List<ValidationError> validateConfigSchema(JsonNode schema) {
        List<ValidationError> errors = new ArrayList<>();
        if (!schema.isObject()) {
            errors.add(error("contents.configSchema", "configSchema 必须是对象"));
            return errors;
        }
        String type = text(schema, "type");
        if (type != null && !"object".equals(type)) {
            errors.add(error("contents.configSchema.type", "configSchema 根类型必须为 object"));
        }
        if (!schema.has("properties")) {
            errors.add(error("contents.configSchema.properties", "configSchema 必须声明 properties"));
        }
        walkSchema(schema, "contents.configSchema", 0, errors);

        JsonNode properties = schema.path("properties");
        if (properties.isObject()) {
            Iterator<String> names = properties.fieldNames();
            while (names.hasNext()) {
                String name = names.next();
                if (name.startsWith("platform.") || name.startsWith("tenant.")) {
                    errors.add(error("contents.configSchema.properties." + name,
                            "配置键不得占用平台保留前缀 platform.* / tenant.*"));
                }
            }
        }
        return errors;
    }

    private void walkSchema(JsonNode node, String path, int depth, List<ValidationError> errors) {
        if (!node.isObject()) {
            return;
        }
        if (depth > 12) {
            errors.add(error(path, "configSchema 嵌套过深"));
            return;
        }
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (FORBIDDEN_SCHEMA_KEYWORDS.contains(name)) {
                errors.add(error(path + "." + name, "configSchema 禁止使用 " + name + "（只允许受控子集）"));
            } else if (!ALLOWED_SCHEMA_KEYWORDS.contains(name)) {
                errors.add(error(path + "." + name, "configSchema 含未允许关键字：" + name));
            }
        }
        String type = text(node, "type");
        if (type != null && !Set.of("object", "array", "string", "number", "integer", "boolean")
                .contains(type)) {
            errors.add(error(path + ".type", "type 只允许 object/array/string/number/integer/boolean"));
        }
        String scope = text(node, "x-fl-scope");
        if (scope != null && !SCOPES.contains(scope)) {
            errors.add(error(path + ".x-fl-scope", "x-fl-scope 只允许 platform/suite/tenant"));
        }
        String widget = text(node, "x-fl-widget");
        if (widget != null && !WIDGETS.contains(widget)) {
            errors.add(error(path + ".x-fl-widget", "x-fl-widget 只允许 " + WIDGETS));
        }
        if (node.has("x-fl-overridable") && !node.path("x-fl-overridable").isBoolean()) {
            errors.add(error(path + ".x-fl-overridable", "x-fl-overridable 必须是布尔值"));
        }
        String merge = text(node, "x-fl-merge");
        if (merge != null) {
            if (!"append".equals(merge)) {
                errors.add(error(path + ".x-fl-merge", "x-fl-merge 只允许 append"));
            }
            if (!"array".equals(type)) {
                errors.add(error(path + ".x-fl-merge", "x-fl-merge 只能用于数组"));
            }
        }
        String pattern = text(node, "pattern");
        if (pattern != null && NESTED_QUANTIFIER.matcher(pattern).find()) {
            errors.add(error(path + ".pattern", "pattern 不允许嵌套量词（回溯风险）"));
        }
        if (node.has("oneOf")) {
            checkCompositionDepth(node.path("oneOf"), path + ".oneOf", depth, errors);
        }
        if (node.has("anyOf")) {
            checkCompositionDepth(node.path("anyOf"), path + ".anyOf", depth, errors);
        }
        if (node.has("allOf")) {
            checkCompositionDepth(node.path("allOf"), path + ".allOf", depth, errors);
        }
        JsonNode properties = node.path("properties");
        if (properties.isObject()) {
            Iterator<String> propertyNames = properties.fieldNames();
            while (propertyNames.hasNext()) {
                String property = propertyNames.next();
                walkSchema(properties.path(property), path + ".properties." + property,
                        depth + 1, errors);
            }
        }
        JsonNode items = node.path("items");
        if (items.isObject()) {
            walkSchema(items, path + ".items", depth + 1, errors);
        }
    }

    private void checkCompositionDepth(JsonNode composition, String path, int depth,
                                       List<ValidationError> errors) {
        if (depth >= 2) {
            errors.add(error(path, "oneOf/anyOf/allOf 组合不得超过 2 层"));
            return;
        }
        for (JsonNode item : composition) {
            walkSchema(item, path, depth + 1, errors);
        }
    }

    // ---------------------------------------------------------------- 工具

    private static Iterable<JsonNode> iterable(JsonNode node) {
        return node != null && node.isArray() ? node : List.of();
    }

    private static void rejectUnknown(JsonNode node, String path, Set<String> allowed,
                                      List<ValidationError> errors) {
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            String name = names.next();
            if (!allowed.contains(name)) {
                errors.add(error(path + "." + name, "不允许的字段：" + name));
            }
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isTextual() ? value.asText() : null;
    }

    private static String requiredText(JsonNode node, String path, String field, int min, int max,
                                       List<ValidationError> errors) {
        String value = text(node, field);
        if (value == null || value.length() < min || value.length() > max) {
            errors.add(error(path, field + " 缺失或长度不在 " + min + "~" + max + " 之间"));
            return null;
        }
        return value;
    }

    private static String requiredPattern(JsonNode node, String path, String field, Pattern pattern,
                                          List<ValidationError> errors) {
        String value = text(node, field);
        if (value == null || !pattern.matcher(value).matches()) {
            errors.add(error(path, field + " 缺失或格式非法"));
            return null;
        }
        return value;
    }

    private static void requiredEnum(JsonNode node, String path, String field, Set<String> values,
                                     List<ValidationError> errors) {
        String value = text(node, field);
        if (value == null || !values.contains(value)) {
            errors.add(error(path, field + " 必须是 " + values));
        }
    }

    private static void requiredBoolean(JsonNode node, String path, String field,
                                        List<ValidationError> errors) {
        if (!node.path(field).isBoolean()) {
            errors.add(error(path, field + " 为必填布尔值"));
        }
    }

    private static void optionalBoolean(JsonNode node, String path, String field,
                                        List<ValidationError> errors) {
        if (node.has(field) && !node.path(field).isBoolean()) {
            errors.add(error(path, field + " 必须是布尔值"));
        }
    }

    private static void arrayOfText(JsonNode node, String path, String field,
                                    List<ValidationError> errors) {
        JsonNode value = node.path(field);
        if (!value.isArray()) {
            errors.add(error(path, field + " 必须是数组"));
            return;
        }
        for (JsonNode item : value) {
            if (!item.isTextual()) {
                errors.add(error(path, field + " 只能包含字符串"));
                return;
            }
        }
    }

    private static ValidationError error(String path, String message) {
        return new ValidationError("FL130101", path, message, "ERROR");
    }

    /**
     * 处理相关数据，入参依次为套件编码。
     *
     * @param suiteCode 套件编码
     *
     * @return 相关数据
     */
    public static String normalizedFlagNamespace(String suiteCode) {
        return suiteCode == null ? "" : suiteCode.toLowerCase(Locale.ROOT) + ".";
    }
}

package com.fenglin.cloud.tenant.suite;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * 行业套件目录加载器：启动时扫描 {@code industry-suites/*}{@code /suite.yaml} 及配套 YAML/CSV，
 * 归一化为 {@link SuiteDefinition}，并镜像到套件定义表。
 *
 * <p>支持两种目录形态，便于内容包后续替换：
 * <ul>
 *   <li>扁平：{@code industry-suites/manufacturing/suite.yaml}；</li>
 *   <li>多版本：{@code industry-suites/<suite>/versions/<version>/suite.yaml}（配套文件可放在版本目录，
 *       缺省回退到套件根目录）。</li>
 * </ul>
 * 加载失败只记录日志，不阻断服务启动；套件目录为空时 API 返回空列表。</p>
 */
@Component
public class SuiteCatalogLoader {

    private static final Logger log = LoggerFactory.getLogger(SuiteCatalogLoader.class);

    private static final Pattern SUITE_CODE = Pattern.compile("^[A-Za-z][A-Za-z0-9_-]{1,31}$");
    private static final Pattern SEMVER = Pattern.compile("^\\d+\\.\\d+\\.\\d+([-.+].*)?$");

    /**
     * 套件编码（内容包小写中划线）→ 行业编码（设计 01 §3.3 口径）。
     * 内容包 suite.yaml 未声明 industry_code，若直接回退为 suiteCode，
     * 管理端行业筛选与开通向导的 industryCode 会和前端目录/设计口径不一致。
     */
    private static final Map<String, String> INDUSTRY_CODES = Map.of(
            "manufacturing", "MANUFACTURING_DISCRETE",
            "process-manufacturing", "MANUFACTURING_PROCESS",
            "distribution", "TRADE_DISTRIBUTION",
            "retail-chain", "RETAIL_CHAIN",
            "construction", "CONSTRUCTION",
            "professional-services", "PROFESSIONAL_SERVICE",
            "holding-group", "GROUP_HOLDING");

    /** IAM 既有全局角色（platform/iam db/migration 种子）；其余角色模板按 TENANT 角色创建。 */
    private static final Set<String> GLOBAL_ROLES = Set.of(
            "PLATFORM_ADMIN", "SYSTEM_ADMIN", "SECURITY_ADMIN", "SECURITY_AUDITOR",
            "AUDIT_MANAGER", "TENANT_ADMIN", "EMPLOYEE", "OPERATOR",
            "FINANCE_MANAGER", "FINANCE_ACCOUNTANT", "FINANCE_VIEWER",
            "HR_ADMIN", "HR_MANAGER", "AUDITOR", "COMPLIANCE_OFFICER", "LEGAL_COUNSEL",
            "OA_ADMIN", "PROCUREMENT_MANAGER", "WAREHOUSE_KEEPER", "PRODUCTION_PLANNER",
            "WORKSHOP_SUPERVISOR", "QUALITY_MANAGER", "QUALITY_INSPECTOR",
            "EQUIPMENT_ENGINEER", "MAINTENANCE_TECHNICIAN", "SALES_MANAGER", "SALES_REP",
            "PROJECT_MANAGER", "PROJECT_MEMBER");

    private final String configuredDir;
    private final SuiteCatalog catalog;
    private final SuiteRegistryRepository registryRepository;

    public SuiteCatalogLoader(@Value("${fl.suite.catalog-dir:industry-suites}") String configuredDir,
                              SuiteCatalog catalog,
                              SuiteRegistryRepository registryRepository) {
        this.configuredDir = configuredDir;
        this.catalog = catalog;
        this.registryRepository = registryRepository;
    }

    /**
     * 载入相关数据。
     */
    @EventListener(ApplicationReadyEvent.class)
    public void loadOnStartup() {
        reload();
    }

    /**
     * 重新加载目录（内容包替换后可由管理端触发）。返回加载到的套件版本数。
     */
    public synchronized int reload() {
        Path dir = resolveCatalogDir(configuredDir);
        if (dir == null) {
            log.warn("行业套件目录不存在：{}（可通过 FL_SUITE_CATALOG_DIR 指定）", configuredDir);
            catalog.replaceAll(List.of());
            return 0;
        }
        List<SuiteDefinition> definitions = new ArrayList<>();
        try (Stream<Path> stream = Files.list(dir)) {
            List<Path> suiteDirs = stream.filter(Files::isDirectory)
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
            for (Path suiteDir : suiteDirs) {
                try {
                    definitions.addAll(loadSuiteDirectory(suiteDir));
                } catch (RuntimeException ex) {
                    log.error("加载行业套件失败：{}，原因={}", suiteDir, ex.getMessage(), ex);
                }
            }
        } catch (IOException ex) {
            log.error("扫描行业套件目录失败：{}", dir, ex);
            catalog.replaceAll(List.of());
            return 0;
        }
        definitions.removeIf(definition -> !valid(definition));
        catalog.replaceAll(definitions);
        for (SuiteDefinition definition : definitions) {
            try {
                registryRepository.save(definition);
            } catch (RuntimeException ex) {
                log.warn("套件定义落库失败（不影响内存目录）：{}-{}，原因={}",
                        definition.suiteCode(), definition.version(), ex.getMessage());
            }
        }
        log.info("行业套件目录加载完成：目录={}，套件版本数={}，套件数={}",
                dir, definitions.size(), catalog.suiteCodes().size());
        return definitions.size();
    }

    /** 当前生效的套件内容目录（便于管理端排查内容包挂载位置）。 */
    public String resolvedCatalogDir() {
        Path dir = resolveCatalogDir(configuredDir);
        return dir == null ? "" : dir.toString();
    }

    /**
     * 解析目录，入参依次为configured 入参。
     *
     * @param configured configured 入参
     *
     * @return 目录
     */
    public static Path resolveCatalogDir(String configured) {
        String value = configured == null || configured.isBlank() ? "industry-suites" : configured;
        Path direct = Path.of(value);
        if (Files.isDirectory(direct)) {
            return direct.toAbsolutePath().normalize();
        }
        Path current = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 5 && current != null; depth++) {
            Path candidate = current.resolve(value);
            if (Files.isDirectory(candidate)) {
                return candidate.normalize();
            }
            current = current.getParent();
        }
        return null;
    }

    private List<SuiteDefinition> loadSuiteDirectory(Path suiteDir) throws IOException {
        List<SuiteDefinition> result = new ArrayList<>();
        Path main = suiteDir.resolve("suite.yaml");
        if (Files.isRegularFile(main)) {
            result.add(loadDefinition(suiteDir, main, suiteDir));
        }
        Path versions = suiteDir.resolve("versions");
        if (Files.isDirectory(versions)) {
            try (Stream<Path> stream = Files.list(versions)) {
                List<Path> versionDirs = stream.filter(Files::isDirectory)
                        .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                        .toList();
                for (Path versionDir : versionDirs) {
                    Path manifest = versionDir.resolve("suite.yaml");
                    if (Files.isRegularFile(manifest)) {
                        result.add(loadDefinition(suiteDir, manifest, versionDir));
                    }
                }
            }
        }
        return result;
    }

    private SuiteDefinition loadDefinition(Path suiteDir, Path manifestPath, Path companionDir)
            throws IOException {
        Map<String, Object> root = readYaml(manifestPath);
        Map<String, Object> suite = mapOrEmpty(root.get("suite"));
        if (suite.isEmpty()) {
            suite = root;
        } else {
            // 兼容内容包把可选清单放在顶层（如 feature_flags / sample_documents）。
            for (String key : List.of("feature_flags", "sample_documents", "optional_units")) {
                if (!suite.containsKey(key) && root.containsKey(key)) {
                    suite.put(key, root.get(key));
                }
            }
        }
        String suiteCode = string(suite.get("code"), suiteDir.getFileName().toString());
        String suiteName = string(suite.get("name"), suiteCode);
        String version = string(suite.get("version"), "1.0.0");
        String industryCode = firstNonBlank(string(suite.get("industry_code"), null),
                INDUSTRY_CODES.getOrDefault(suiteCode, suiteCode));
        String minPlatformVersion = string(suite.get("min_platform_version"), "5.0.0");
        String description = firstNonBlank(
                string(mapOrEmpty(suite.get("positioning")).get("one_liner"), null),
                string(suite.get("description"), suiteName + "（行业内容包）"));
        String vendor = string(suite.get("brand"), string(suite.get("owner"), "丰麟云枢"));

        List<SuiteDefinition.Unit> units = parseUnits(suite);
        mergeOptionalUnits(units, suite);
        List<SuiteDefinition.Menu> menus = parseMenus(companionDir, suiteDir, suiteCode);
        List<SuiteDefinition.Role> roles = parseRoles(companionDir, suiteDir);
        List<SuiteDefinition.Kpi> kpis = parseKpis(companionDir, suiteDir);
        List<SuiteDefinition.MasterData> masterData = parseMasterData(companionDir, suiteDir);
        List<SuiteDefinition.SampleDocument> samples = parseSampleDocuments(companionDir, suiteDir, suite);
        List<SuiteDefinition.FeatureFlag> flags = parseFeatureFlags(suite, units);

        SuiteDefinition draft = new SuiteDefinition(suiteCode, suiteName, industryCode, version,
                description, vendor, minPlatformVersion, "PUBLISHED", manifestPath.toString(), "",
                List.copyOf(units), List.copyOf(menus), List.copyOf(roles), List.copyOf(kpis),
                List.copyOf(masterData), List.copyOf(samples), List.copyOf(flags));
        String checksum = SuiteJson.sha256(SuiteJson.canonical(manifestOf(draft)));
        return new SuiteDefinition(draft.suiteCode(), draft.suiteName(), draft.industryCode(),
                draft.version(), draft.description(), draft.vendor(), draft.minPlatformVersion(),
                draft.status(), draft.sourcePath(), checksum, draft.units(), draft.menus(),
                draft.roles(), draft.kpis(), draft.masterData(), draft.sampleDocuments(),
                draft.featureFlags());
    }

    private boolean valid(SuiteDefinition definition) {
        if (!SUITE_CODE.matcher(definition.suiteCode()).matches()) {
            log.warn("套件编码不合法，已忽略：{}（来源 {}）",
                    definition.suiteCode(), definition.sourcePath());
            return false;
        }
        if (!SEMVER.matcher(definition.version()).matches()) {
            log.warn("套件版本不是 SemVer，已忽略：{}-{}", definition.suiteCode(), definition.version());
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- 单元与菜单

    private List<SuiteDefinition.Unit> parseUnits(Map<String, Object> suite) {
        List<SuiteDefinition.Unit> units = new ArrayList<>();
        int order = 0;
        for (Object item : listOrEmpty(suite.get("units"))) {
            Map<String, Object> unit = mapOrEmpty(item);
            String appId = string(unit.get("unit_id"), string(unit.get("app_id"), null));
            String officialCode = string(unit.get("unit_code"), null);
            String deliveryId = string(unit.get("delivery_id"), null);
            String unitCode = SuiteUnits.canonical(deliveryId, officialCode, appId);
            if (unitCode == null) {
                continue;
            }
            if (!SuiteUnits.contains(unitCode)) {
                log.warn("套件 {} 引用了平台单元目录之外的单元 {}（appId={}）",
                        suite.get("code"), unitCode, appId);
            }
            SuiteUnits.Unit known = SuiteUnits.find(unitCode).orElse(null);
            String unitName = string(unit.get("name"),
                    known == null ? unitCode : known.unitName());
            List<String> appIds = appId == null || appId.isBlank()
                    ? (known == null ? List.of() : known.appIds())
                    : List.of(appId);
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("officialCode", officialCode);
            config.put("domain", string(unit.get("domain"),
                    known == null ? null : known.domain()));
            config.put("tier", string(unit.get("tier"), null));
            config.put("entry", string(unit.get("entry"),
                    known == null ? null : known.entryPath()));
            config.put("service", string(unit.get("service"), null));
            config.put("contract", string(unit.get("contract"), null));
            config.put("contentVersion", string(unit.get("version"), null));
            config.put("permissions", stringList(unit.get("permissions")));
            config.put("capabilities", stringList(unit.get("capabilities")));
            config.putIfAbsent("unitConfig", mapOrEmpty(unit.get("config")));
            boolean required = bool(unit.get("required"), false);
            boolean defaultEnabled = bool(unit.get("default_enabled"),
                    required || !"optional".equalsIgnoreCase(string(unit.get("tier"), "")));
            units.add(new SuiteDefinition.Unit(unitCode, unitName, appIds, required,
                    defaultEnabled, config, order++,
                    string(unit.get("domain"), known == null ? null : known.domain()),
                    officialCode, string(unit.get("entry"), null),
                    stringList(unit.get("permissions"))));
        }
        return units;
    }

    /**
     * 内容包的 {@code optional_units} 只列单元与启用理由（不含完整配置），
     * 归一化为 {@code required=false, defaultEnabled=false} 的单元，参与矩阵与加购。
     */
    private void mergeOptionalUnits(List<SuiteDefinition.Unit> units, Map<String, Object> suite) {
        Set<String> existing = new LinkedHashSet<>();
        units.forEach(unit -> existing.add(unit.unitCode()));
        int order = units.size();
        for (Object item : listOrEmpty(suite.get("optional_units"))) {
            Map<String, Object> optional = mapOrEmpty(item);
            String appId = string(optional.get("unit_id"), null);
            String unitCode = SuiteUnits.canonical(string(optional.get("delivery_id"), null),
                    string(optional.get("unit_code"), null), appId);
            if (unitCode == null || !existing.add(unitCode)) {
                continue;
            }
            SuiteUnits.Unit known = SuiteUnits.find(unitCode).orElse(null);
            Map<String, Object> config = new LinkedHashMap<>();
            config.put("domain", known == null ? null : known.domain());
            config.put("entry", known == null ? null : known.entryPath());
            config.put("optionalReason", string(optional.get("reason"), null));
            config.put("tier", "optional");
            units.add(new SuiteDefinition.Unit(unitCode,
                    known == null ? unitCode : known.unitName(),
                    appId == null || appId.isBlank()
                            ? (known == null ? List.of() : known.appIds())
                            : List.of(appId),
                    false, false, config, order++,
                    known == null ? null : known.domain(), null,
                    known == null ? null : known.entryPath(), List.of()));
        }
    }

    private List<SuiteDefinition.Menu> parseMenus(Path companionDir, Path suiteDir, String suiteCode) {
        Path file = firstExisting(companionDir.resolve("menus.yaml"), suiteDir.resolve("menus.yaml"));
        if (file == null) {
            return List.of();
        }
        Map<String, Object> root = readYaml(file);
        Object menuNode = root.get("menu");
        if (menuNode == null) {
            menuNode = root.get("menus");
        }
        List<SuiteDefinition.Menu> result = new ArrayList<>();
        int[] order = {0};
        for (Object item : listOrEmpty(menuNode)) {
            flattenMenu(mapOrEmpty(item), null, result, order);
        }
        return result;
    }

    private void flattenMenu(Map<String, Object> node, String parentId,
                             List<SuiteDefinition.Menu> result, int[] order) {
        String menuId = string(node.get("id"), "menu-" + order[0]);
        String name = string(node.get("title"), menuId);
        result.add(new SuiteDefinition.Menu(menuId, parentId, name,
                string(node.get("app_id"), null), string(node.get("route"), null),
                string(node.get("permission"), null), string(node.get("feature_flag"), null),
                order[0]++));
        for (Object child : listOrEmpty(node.get("children"))) {
            flattenMenu(mapOrEmpty(child), menuId, result, order);
        }
    }

    // ---------------------------------------------------------------- 角色、KPI、主数据

    private List<SuiteDefinition.Role> parseRoles(Path companionDir, Path suiteDir) {
        Path file = firstExisting(companionDir.resolve("roles.yaml"), suiteDir.resolve("roles.yaml"));
        if (file == null) {
            return List.of();
        }
        Map<String, Object> root = readYaml(file);
        List<SuiteDefinition.Role> roles = new ArrayList<>();
        for (Object item : listOrEmpty(root.get("roles"))) {
            Map<String, Object> role = mapOrEmpty(item);
            String roleCode = string(role.get("role_code"), string(role.get("roleCode"), null));
            if (roleCode == null) {
                continue;
            }
            List<String> permissions = stringList(role.get("permissions"));
            String explicitType = string(role.get("role_type"), string(role.get("roleType"), null));
            String roleType = explicitType == null
                    ? (GLOBAL_ROLES.contains(roleCode) ? "GLOBAL" : "TENANT")
                    : explicitType.toUpperCase(Locale.ROOT);
            List<String> titles = stringList(role.get("industry_titles"));
            String roleName = string(role.get("role_name"),
                    titles.isEmpty() ? roleCode : titles.get(0));
            Map<String, Object> dataScope = mapOrEmpty(role.get("data_scope"));
            roles.add(new SuiteDefinition.Role(roleCode, roleName, roleType,
                    permissions, dataScope, string(role.get("description"), null)));
        }
        return roles;
    }

    private List<SuiteDefinition.Kpi> parseKpis(Path companionDir, Path suiteDir) {
        Path file = firstExisting(companionDir.resolve("kpis.yaml"), suiteDir.resolve("kpis.yaml"));
        if (file == null) {
            return List.of();
        }
        Map<String, Object> root = readYaml(file);
        List<SuiteDefinition.Kpi> kpis = new ArrayList<>();
        for (Object item : listOrEmpty(root.get("kpis"))) {
            Map<String, Object> kpi = mapOrEmpty(item);
            String code = string(kpi.get("id"), string(kpi.get("kpi_code"), null));
            if (code == null) {
                continue;
            }
            Map<String, Object> target = new LinkedHashMap<>();
            if (kpi.get("target") != null) {
                target.put("target", kpi.get("target"));
            }
            if (kpi.get("status") != null) {
                target.put("status", kpi.get("status"));
            }
            kpis.add(new SuiteDefinition.Kpi(code, string(kpi.get("name"), code),
                    string(kpi.get("formula"), null),
                    string(kpi.get("dataset"), datasetCode(kpi)),
                    stringList(kpi.get("dimensions")), target,
                    string(kpi.get("permission"), null)));
        }
        return kpis;
    }

    private static String datasetCode(Map<String, Object> kpi) {
        String api = string(kpi.get("api"), null);
        if (api == null) {
            return null;
        }
        Matcher matcher = Pattern.compile("(metric_[a-z0-9_]+|ds_[a-z0-9_]+)").matcher(api);
        return matcher.find() ? matcher.group(1) : null;
    }

    private List<SuiteDefinition.MasterData> parseMasterData(Path companionDir, Path suiteDir) {
        Path schema = firstExisting(companionDir.resolve("master-data/schema.yaml"),
                suiteDir.resolve("master-data/schema.yaml"));
        if (schema == null) {
            return List.of();
        }
        Path baseDir = schema.getParent();
        Map<String, Object> root = readYaml(schema);
        Map<String, Object> files = mapOrEmpty(root.get("files"));
        List<SuiteDefinition.MasterData> rows = new ArrayList<>();
        int applyOrder = 0;
        for (Map.Entry<String, Object> entry : files.entrySet()) {
            String fileName = entry.getKey();
            Map<String, Object> spec = mapOrEmpty(entry.getValue());
            Path csv = baseDir.resolve(fileName);
            if (!Files.isRegularFile(csv)) {
                log.debug("套件主数据文件缺失，跳过：{}", csv);
                continue;
            }
            String dataSet = firstNonBlank(string(spec.get("target_table"), null),
                    stripExtension(fileName)).toUpperCase(Locale.ROOT);
            String ownerDomain = firstNonBlank(string(spec.get("owner_domain"), null),
                    domainOf(dataSet));
            List<Map<String, String>> csvRows = readCsv(csv);
            if (csvRows.isEmpty()) {
                continue;
            }
            Set<String> seen = new LinkedHashSet<>();
            int index = 0;
            for (Map<String, String> row : csvRows) {
                String naturalKey = naturalKey(row);
                if (naturalKey.isBlank()) {
                    naturalKey = dataSet + "-" + index;
                }
                if (!seen.add(naturalKey)) {
                    naturalKey = naturalKey + "-" + index;
                    seen.add(naturalKey);
                }
                Map<String, Object> payload = new LinkedHashMap<>(row);
                rows.add(new SuiteDefinition.MasterData(dataSet, naturalKey, ownerDomain,
                        payload, applyOrder));
                index++;
            }
            applyOrder++;
        }
        return rows;
    }

    private List<SuiteDefinition.SampleDocument> parseSampleDocuments(Path companionDir,
                                                                       Path suiteDir,
                                                                       Map<String, Object> suite) {
        List<SuiteDefinition.SampleDocument> documents = new ArrayList<>();
        for (Object item : listOrEmpty(suite.get("sample_documents"))) {
            Map<String, Object> doc = mapOrEmpty(item);
            String docType = string(doc.get("doc_type"), "SAMPLE");
            String sampleCode = string(doc.get("sample_code"), docType + "-001");
            documents.add(new SuiteDefinition.SampleDocument(docType, sampleCode,
                    string(doc.get("unit_code"), null), mapOrEmpty(doc.get("doc")),
                    string(doc.get("scenario"), null)));
        }
        if (!documents.isEmpty()) {
            return documents;
        }
        Path flows = firstExisting(companionDir.resolve("demo-flows.md"),
                suiteDir.resolve("demo-flows.md"));
        if (flows == null) {
            return List.of();
        }
        try {
            List<String> lines = Files.readAllLines(flows, StandardCharsets.UTF_8);
            int index = 1;
            for (String line : lines) {
                if (line.startsWith("## ") && line.contains("流程")) {
                    String title = line.substring(3).trim();
                    Map<String, Object> doc = new LinkedHashMap<>();
                    doc.put("title", title);
                    doc.put("source", flows.getFileName().toString());
                    doc.put("status", "DRAFT");
                    doc.put("sample", true);
                    documents.add(new SuiteDefinition.SampleDocument("DEMO_FLOW",
                            String.format(Locale.ROOT, "FLOW-%02d", index), null, doc, title));
                    index++;
                }
            }
        } catch (IOException ex) {
            log.debug("读取演示流程失败：{}，原因={}", flows, ex.getMessage());
        }
        return documents;
    }

    private List<SuiteDefinition.FeatureFlag> parseFeatureFlags(Map<String, Object> suite,
                                                                 List<SuiteDefinition.Unit> units) {
        List<SuiteDefinition.FeatureFlag> flags = new ArrayList<>();
        for (Object item : listOrEmpty(suite.get("feature_flags"))) {
            Map<String, Object> flag = mapOrEmpty(item);
            String key = string(flag.get("flag_key"), string(flag.get("key"), null));
            if (key == null) {
                continue;
            }
            flags.add(new SuiteDefinition.FeatureFlag(key,
                    String.valueOf(flag.get("default_value")),
                    string(flag.get("value_type"), "BOOLEAN"),
                    string(flag.get("unit_code"), null),
                    string(flag.get("description"), null)));
        }
        if (!flags.isEmpty()) {
            return flags;
        }
        // 内容包未声明字段级开关时，至少按单元生成可执行的订阅开关：
        // unit.<unitCode>.enabled，安装时写入 tenant_feature_flag，供前端/域裁剪入口。
        for (SuiteDefinition.Unit unit : units) {
            flags.add(new SuiteDefinition.FeatureFlag("unit." + unit.unitCode() + ".enabled",
                    Boolean.toString(unit.defaultEnabled()), "BOOLEAN", unit.unitCode(),
                    unit.unitName() + " 单元开关（套件默认值）"));
        }
        return flags;
    }

    // ---------------------------------------------------------------- 输出清单

    /**
     * 处理相关数据，入参依次为definition 入参。
     *
     * @param definition definition 入参
     *
     * @return 相关数据
     */
    public static Map<String, Object> manifestOf(SuiteDefinition definition) {
        Map<String, Object> manifest = new LinkedHashMap<>();
        manifest.put("schemaVersion", 1);
        manifest.put("suiteCode", definition.suiteCode());
        manifest.put("suiteName", definition.suiteName());
        manifest.put("industryCode", definition.industryCode());
        manifest.put("version", definition.version());
        manifest.put("minPlatformVersion", definition.minPlatformVersion());
        manifest.put("units", definition.units().stream().map(unit -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("unitCode", unit.unitCode());
            item.put("unitName", unit.unitName());
            item.put("appIds", unit.appIds());
            item.put("required", unit.required());
            item.put("defaultEnabled", unit.defaultEnabled());
            item.put("config", unit.config());
            return item;
        }).toList());
        manifest.put("menus", definition.menus());
        manifest.put("roles", definition.roles());
        manifest.put("kpis", definition.kpis());
        manifest.put("masterData", definition.masterData());
        manifest.put("sampleDocuments", definition.sampleDocuments());
        manifest.put("featureFlags", definition.featureFlags());
        return manifest;
    }

    // ---------------------------------------------------------------- YAML / CSV 工具

    @SuppressWarnings("unchecked")
    private static Map<String, Object> readYaml(Path path) {
        LoaderOptions options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        Yaml yaml = new Yaml(new SafeConstructor(options));
        try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            Object loaded = yaml.load(reader);
            return loaded instanceof Map<?, ?> map ? (Map<String, Object>) map : Map.of();
        } catch (IOException ex) {
            throw new IllegalStateException("读取 YAML 失败：" + path, ex);
        }
    }

    private static List<Map<String, String>> readCsv(Path path) {
        try {
            List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
            if (lines.isEmpty()) {
                return List.of();
            }
            List<String> header = parseCsvLine(lines.get(0));
            List<Map<String, String>> rows = new ArrayList<>();
            for (int i = 1; i < lines.size(); i++) {
                String line = lines.get(i);
                if (line.isBlank() || line.startsWith("#")) {
                    continue;
                }
                List<String> values = parseCsvLine(line);
                Map<String, String> row = new LinkedHashMap<>();
                for (int c = 0; c < header.size(); c++) {
                    row.put(header.get(c), c < values.size() ? values.get(c) : "");
                }
                rows.add(row);
            }
            return rows;
        } catch (IOException ex) {
            throw new IllegalStateException("读取 CSV 失败：" + path, ex);
        }
    }

    /** 最小 RFC4180 解析：支持双引号包裹、转义双引号与逗号。 */
    static List<String> parseCsvLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    current.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                values.add(current.toString().trim());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        values.add(current.toString().trim());
        return values;
    }

    private static String naturalKey(Map<String, String> row) {
        for (String key : List.of("code", "sku", "unit", "plant_code", "building_code")) {
            String value = row.get(key);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return row.values().stream().filter(value -> value != null && !value.isBlank())
                .findFirst().orElse("");
    }

    private static String domainOf(String table) {
        if (table == null) {
            return "FIN";
        }
        String prefix = table.toLowerCase(Locale.ROOT);
        if (prefix.startsWith("hcm_")) {
            return "HCM";
        }
        if (prefix.startsWith("crm_")) {
            return "CRM";
        }
        if (prefix.startsWith("scm_")) {
            return "SCM";
        }
        if (prefix.startsWith("fin_")) {
            return "FIN";
        }
        if (prefix.startsWith("mom_")) {
            return "MOM";
        }
        if (prefix.startsWith("eam_")) {
            return "EAM";
        }
        if (prefix.startsWith("oac_")) {
            return "OAC";
        }
        if (prefix.startsWith("pay_")) {
            return "PAY";
        }
        if (prefix.startsWith("bi_")) {
            return "BI";
        }
        return "FIN";
    }

    private static Path firstExisting(Path... candidates) {
        for (Path candidate : candidates) {
            if (candidate != null && Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String stripExtension(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot > 0 ? fileName.substring(0, dot) : fileName;
    }

    private static Map<String, Object> mapOrEmpty(Object value) {
        if (value instanceof Map<?, ?> map) {
            Map<String, Object> result = new LinkedHashMap<>();
            map.forEach((key, item) -> result.put(String.valueOf(key), item));
            return result;
        }
        return new LinkedHashMap<>();
    }

    private static List<Object> listOrEmpty(Object value) {
        return value instanceof List<?> list ? new ArrayList<>(list) : List.of();
    }

    private static List<String> stringList(Object value) {
        List<String> result = new ArrayList<>();
        if (value instanceof List<?> list) {
            for (Object item : list) {
                if (item != null) {
                    result.add(String.valueOf(item));
                }
            }
        }
        return result;
    }

    private static String string(Object value, String fallback) {
        return value == null || String.valueOf(value).isBlank() ? fallback : String.valueOf(value);
    }

    private static boolean bool(Object value, boolean fallback) {
        if (value == null) {
            return fallback;
        }
        if (value instanceof Boolean b) {
            return b;
        }
        return Boolean.parseBoolean(String.valueOf(value));
    }

    private static String firstNonBlank(String first, String second) {
        return first == null || first.isBlank() ? second : first;
    }
}

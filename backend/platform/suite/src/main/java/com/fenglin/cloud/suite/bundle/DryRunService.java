package com.fenglin.cloud.suite.bundle;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.common.api.SuiteFactoryErrors;
import com.fenglin.cloud.suite.catalog.PlatformCatalog;
import com.fenglin.cloud.suite.config.SuiteFactoryProperties;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DryRunStep;
import com.fenglin.cloud.suite.dto.SuiteFactoryDtos.DryRunView;

/**
 * 沙箱试装（dry-run）：在 {@code __sandbox__} 租户按 Saga 试装口径做静态可执行性检查，
 * 不写权益、不发通知、不产生正式安装记录（设计 01 §4.3）。
 */
@Service
public class DryRunService {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    /** 计算列白名单函数（设计 01 §5.5），KPI 公式编译只允许这些函数。 */
    private static final Set<String> FORMULA_FUNCTIONS = Set.of("sum", "avg", "min", "max",
            "round", "if", "nullif", "concat", "dateDiff", "dateAdd", "lookup", "codeMap");
    private static final Pattern IDENTIFIER = Pattern.compile("^[A-Za-z_][A-Za-z0-9_.]*$");

    private final SuiteFactoryProperties properties;
    private final PlatformCatalog catalog;
    private final SuiteArtifactRepository repository;

    public DryRunService(SuiteFactoryProperties properties, PlatformCatalog catalog,
                         SuiteArtifactRepository repository) {
        this.properties = properties;
        this.catalog = catalog;
        this.repository = repository;
    }

    public DryRunView run(FlSuiteArchive.Archive archive, String suiteCode, String version,
                          String tenantId, List<String> expectedUnitCodes) {
        String dryRunId = "dry_" + UUID.randomUUID().toString().replace("-", "").substring(0, 20);
        String sandboxTenant = tenantId == null || tenantId.isBlank()
                ? properties.getSandboxTenantId() : tenantId;
        JsonNode contents = archive.manifest().path("contents");
        List<DryRunStep> steps = new ArrayList<>();
        steps.add(menuRender(contents));
        steps.add(roleResolve(contents));
        steps.add(masterData(archive));
        steps.add(kpiCompile(contents));
        steps.add(sampleOpen(archive));

        boolean passed = steps.stream().allMatch(step -> "PASSED".equals(step.status()));
        if (expectedUnitCodes != null && !expectedUnitCodes.isEmpty()) {
            Set<String> actual = new LinkedHashSet<>();
            contents.path("units").forEach(unit -> actual.add(unit.path("unitCode").asText()));
            if (!actual.equals(new LinkedHashSet<>(expectedUnitCodes))) {
                passed = false;
                steps.add(new DryRunStep("UNIT_MATCH", "FAILED", 0L,
                        "单元集合与 expectedUnitCodes 不一致：实际=" + actual
                                + "，期望=" + expectedUnitCodes));
            } else {
                steps.add(new DryRunStep("UNIT_MATCH", "PASSED", 0L, "单元集合一致"));
            }
        }
        String status = passed ? "SUCCEEDED" : "FAILED";
        List<Map<String, Object>> menuPreview = menuPreview(contents);
        repository.insertDryRun(new SuiteArtifactRepository.DryRunRow(dryRunId, suiteCode, version,
                sandboxTenant, status, toJson(steps), toJson(menuPreview), Instant.now(),
                Instant.now()));
        return new DryRunView(dryRunId, status, sandboxTenant, steps, menuPreview);
    }

    private DryRunStep menuRender(JsonNode contents) {
        long start = System.currentTimeMillis();
        Set<String> ids = new LinkedHashSet<>();
        Set<String> routes = new LinkedHashSet<>();
        List<String> problems = new ArrayList<>();
        for (JsonNode menu : contents.path("menus")) {
            String menuId = menu.path("menuId").asText("");
            if (!ids.add(menuId)) {
                problems.add("菜单 ID 重复：" + menuId);
            }
            String route = menu.path("route").asText("");
            if (!routes.add(route)) {
                problems.add("菜单路由重复：" + route);
            }
            if (menu.path("appId").asText("").isBlank()) {
                problems.add("菜单缺少 appId：" + menuId);
            }
        }
        Set<String> allIds = new LinkedHashSet<>();
        contents.path("menus").forEach(menu -> allIds.add(menu.path("menuId").asText("")));
        for (JsonNode menu : contents.path("menus")) {
            String parent = menu.path("parentId").asText(null);
            if (parent != null && !parent.isBlank() && !allIds.contains(parent)) {
                problems.add("菜单父节点不存在：" + parent);
            }
        }
        return step("MENU_RENDER", problems, start);
    }

    private DryRunStep roleResolve(JsonNode contents) {
        long start = System.currentTimeMillis();
        List<String> problems = new ArrayList<>();
        for (JsonNode role : contents.path("roles")) {
            String roleCode = role.path("roleCode").asText("");
            if (!catalog.hasRole(roleCode)) {
                problems.add("角色码未在平台登记：" + roleCode);
            }
            for (JsonNode permission : role.path("permissions")) {
                if (!catalog.hasPermission(permission.asText())) {
                    problems.add("权限码未在平台登记：" + permission.asText());
                }
            }
        }
        for (JsonNode menu : contents.path("menus")) {
            String permission = menu.path("permission").asText(null);
            if (permission != null && !permission.isBlank() && !catalog.hasPermission(permission)) {
                problems.add("菜单权限码未登记：" + permission);
            }
        }
        return step("ROLE_RESOLVE", problems, start);
    }

    private DryRunStep masterData(FlSuiteArchive.Archive archive) {
        long start = System.currentTimeMillis();
        List<String> problems = new ArrayList<>();
        for (JsonNode row : archive.manifest().path("contents").path("masterData")) {
            String file = row.path("file").asText("");
            byte[] bytes = archive.file(file);
            if (bytes == null) {
                problems.add("主数据文件缺失：" + file);
                continue;
            }
            List<String> lines = FlSuiteArchive.splitLines(
                    new String(bytes, StandardCharsets.UTF_8));
            if (lines.isEmpty()) {
                problems.add("主数据文件为空：" + file);
                continue;
            }
            List<String> header = SuiteCsv.parseLine(lines.get(0));
            if (header.isEmpty()) {
                problems.add("主数据文件缺少表头：" + file);
            }
        }
        return step("MASTER_DATA", problems, start);
    }

    private DryRunStep kpiCompile(JsonNode contents) {
        long start = System.currentTimeMillis();
        List<String> problems = new ArrayList<>();
        for (JsonNode kpi : contents.path("kpis")) {
            String formula = kpi.path("formula").asText("");
            String problem = checkFormula(formula);
            if (problem != null) {
                problems.add("KPI " + kpi.path("kpiCode").asText("") + "：" + problem);
            }
        }
        return step("KPI_COMPILE", problems, start);
    }

    private DryRunStep sampleOpen(FlSuiteArchive.Archive archive) {
        long start = System.currentTimeMillis();
        List<String> problems = new ArrayList<>();
        for (String path : archive.contentPaths()) {
            if (!path.startsWith("contents/samples/")) {
                continue;
            }
            try {
                MAPPER.readTree(archive.file(path));
            } catch (IOException ex) {
                problems.add("示例单据不是合法 JSON：" + path);
            }
        }
        return step("SAMPLE_OPEN", problems, start);
    }

    /** 公式只允许白名单函数、字段标识符、数字、运算符与括号。 */
    static String checkFormula(String formula) {
        if (formula == null || formula.isBlank()) {
            return "公式为空";
        }
        int depth = 0;
        int index = 0;
        while (index < formula.length()) {
            char ch = formula.charAt(index);
            if (ch == '(') {
                depth++;
            } else if (ch == ')') {
                depth--;
                if (depth < 0) {
                    return "括号不匹配";
                }
            } else if (Character.isLetter(ch) || ch == '_') {
                int end = index;
                while (end < formula.length()
                        && (Character.isLetterOrDigit(formula.charAt(end))
                        || formula.charAt(end) == '_' || formula.charAt(end) == '.')) {
                    end++;
                }
                String token = formula.substring(index, end);
                boolean function = end < formula.length() && formula.charAt(end) == '(';
                if (function && !FORMULA_FUNCTIONS.contains(token.toLowerCase(Locale.ROOT))) {
                    return "非白名单函数：" + token;
                }
                if (!function && !IDENTIFIER.matcher(token).matches()) {
                    return "非法标识符：" + token;
                }
                index = end;
                continue;
            } else if (!(Character.isDigit(ch) || "+-*/(),. %<>!=&|".indexOf(ch) >= 0)) {
                return "非法字符：" + ch;
            }
            index++;
        }
        return depth == 0 ? null : "括号不匹配";
    }

    private static DryRunStep step(String code, List<String> problems, long start) {
        long duration = System.currentTimeMillis() - start;
        return problems.isEmpty()
                ? new DryRunStep(code, "PASSED", duration, "通过")
                : new DryRunStep(code, "FAILED", duration, String.join("；", problems));
    }

    private static List<Map<String, Object>> menuPreview(JsonNode contents) {
        List<Map<String, Object>> preview = new ArrayList<>();
        for (JsonNode menu : contents.path("menus")) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("menuId", menu.path("menuId").asText());
            item.put("parentId", menu.path("parentId").isNull() ? null
                    : menu.path("parentId").asText(null));
            item.put("name", menu.path("name").asText());
            item.put("appId", menu.path("appId").asText());
            item.put("route", menu.path("route").asText());
            item.put("sortOrder", menu.path("sortOrder").asInt(0));
            preview.add(item);
        }
        return preview;
    }

    private static String toJson(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    /** 最小 CSV 行解析（与内容包解析器口径一致）。 */
    static final class SuiteCsv {
        private SuiteCsv() {
        }

        static List<String> parseLine(String line) {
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
    }

    /**
     * 处理相关数据，入参依次为视图。
     *
     * @param view 视图
     *
     * @return 相关数据
     */
    public DryRunView requireSuccess(DryRunView view) {
        if (!"SUCCEEDED".equals(view.status())) {
            String message = view.steps().stream()
                    .filter(step -> "FAILED".equals(step.status()))
                    .map(step -> step.stepCode() + "：" + step.message())
                    .findFirst().orElse("沙箱试装失败");
            throw SuiteFactoryErrors.sandboxFailed(message);
        }
        return view;
    }
}

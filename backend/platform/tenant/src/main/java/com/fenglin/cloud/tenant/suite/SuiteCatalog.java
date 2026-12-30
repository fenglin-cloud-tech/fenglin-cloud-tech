package com.fenglin.cloud.tenant.suite;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * 进程内套件目录：按 suiteCode 保存全部版本，并给出最新版本与单元矩阵。
 * 目录在启动时由 {@link SuiteCatalogLoader} 填充，读操作无锁（整体替换引用）。
 */
@Component
public class SuiteCatalog {

    private volatile Map<String, List<SuiteDefinition>> versions = Map.of();
    private volatile Map<String, SuiteDefinition> latest = Map.of();

    public synchronized void replaceAll(List<SuiteDefinition> definitions) {
        Map<String, List<SuiteDefinition>> grouped = new LinkedHashMap<>();
        for (SuiteDefinition definition : definitions) {
            grouped.computeIfAbsent(definition.suiteCode(), key -> new ArrayList<>())
                    .add(definition);
        }
        Map<String, SuiteDefinition> resolvedLatest = new LinkedHashMap<>();
        grouped.forEach((code, items) -> {
            items.sort(Comparator.comparing(SuiteDefinition::version, SuiteCatalog::compareVersion));
            resolvedLatest.put(code, items.get(items.size() - 1));
        });
        this.versions = Map.copyOf(grouped);
        this.latest = Map.copyOf(resolvedLatest);
    }

    public List<SuiteDefinition> latestAll() {
        return latest.values().stream()
                .sorted(Comparator.comparing(SuiteDefinition::suiteCode))
                .toList();
    }

    public List<String> suiteCodes() {
        return latest.keySet().stream().sorted().toList();
    }

    public Optional<SuiteDefinition> latest(String suiteCode) {
        return Optional.ofNullable(suiteCode == null ? null : latest.get(suiteCode));
    }

    public Optional<SuiteDefinition> find(String suiteCode, String version) {
        if (suiteCode == null) {
            return Optional.empty();
        }
        if (version == null || version.isBlank()) {
            return latest(suiteCode);
        }
        List<SuiteDefinition> items = versions.getOrDefault(suiteCode, List.of());
        return items.stream().filter(item -> item.version().equals(version)).findFirst();
    }

    public List<SuiteDefinition> versionsOf(String suiteCode) {
        return List.copyOf(versions.getOrDefault(suiteCode, List.of()));
    }

    /** 全部套件涉及的业务单元编码（并集），按平台单元目录顺序排列。 */
    public List<String> unitCodes() {
        Set<String> codes = new LinkedHashSet<>();
        latest.values().forEach(definition -> codes.addAll(definition.unitCodes()));
        List<String> ordered = new ArrayList<>();
        SuiteUnits.all().forEach(unit -> {
            if (codes.contains(unit.unitCode())) {
                ordered.add(unit.unitCode());
            }
        });
        codes.removeAll(ordered);
        ordered.addAll(codes);
        return ordered;
    }

    /** 单元 × 套件矩阵：REQUIRED / OPTIONAL / NONE。 */
    public UnitMatrix matrix(List<String> suiteCodes) {
        List<SuiteDefinition> suites = (suiteCodes == null || suiteCodes.isEmpty()
                ? latestAll()
                : suiteCodes.stream().map(this::latest).flatMap(Optional::stream).toList());
        List<UnitMatrixRow> rows = new ArrayList<>();
        for (String unitCode : unitCodes()) {
            String unitName = SuiteUnits.find(unitCode)
                    .map(SuiteUnits.Unit::unitName)
                    .orElseGet(() -> suites.stream()
                            .map(definition -> definition.unit(unitCode))
                            .filter(Objects::nonNull)
                            .map(SuiteDefinition.Unit::unitName)
                            .findFirst().orElse(unitCode));
            Map<String, String> cells = new LinkedHashMap<>();
            for (SuiteDefinition suite : suites) {
                SuiteDefinition.Unit unit = suite.unit(unitCode);
                cells.put(suite.suiteCode(), unit == null ? "NONE"
                        : (unit.required() ? "REQUIRED" : "OPTIONAL"));
            }
            rows.add(new UnitMatrixRow(unitCode, unitName, cells));
        }
        List<SuiteColumn> columns = suites.stream()
                .map(suite -> new SuiteColumn(suite.suiteCode(), suite.suiteName(), suite.version()))
                .toList();
        return new UnitMatrix(columns, rows);
    }

    public record SuiteColumn(String suiteCode, String suiteName, String version) {
    }

    public record UnitMatrixRow(String unitCode, String unitName, Map<String, String> suites) {
    }

    public record UnitMatrix(List<SuiteColumn> suites, List<UnitMatrixRow> units) {
    }

    /** SemVer 比较（忽略构建元数据；非数字段按字符串比较）。 */
    public static int compareVersion(String left, String right) {
        String[] a = left.split("[.+-]");
        String[] b = right.split("[.+-]");
        int length = Math.max(a.length, b.length);
        for (int i = 0; i < length; i++) {
            String x = i < a.length ? a[i] : "0";
            String y = i < b.length ? b[i] : "0";
            int result;
            try {
                result = Integer.compare(Integer.parseInt(x), Integer.parseInt(y));
            } catch (NumberFormatException ex) {
                result = x.compareTo(y);
            }
            if (result != 0) {
                return result;
            }
        }
        return 0;
    }
}

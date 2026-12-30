package com.fenglin.cloud.bi.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.QueryColumn;
import com.fenglin.cloud.bi.dto.BiDtos.QueryFilter;
import com.fenglin.cloud.bi.dto.BiDtos.QueryMeasure;
import com.fenglin.cloud.bi.dto.BiDtos.QueryResult;
import com.fenglin.cloud.bi.dto.BiDtos.QuerySort;
import com.fenglin.cloud.bi.dto.BiDtos.QuerySpec;
import com.fenglin.cloud.common.api.ApiException;

/**
 * 自助分析查询引擎：在分析快照行（JSON）上完成维度分组、度量聚合、筛选、排序与合计。
 * 只支持白名单内的字段与聚合函数，查询条件全部参数化在内存完成，不拼接 SQL。
 */
@Component
public class BiQueryEngine {

    private static final TypeReference<Map<String, Object>> ROW_TYPE =
            new TypeReference<>() {
            };

    private final ObjectMapper objectMapper;

    public BiQueryEngine(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper.copy()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS);
    }

    public QueryResult execute(Dataset dataset, List<DatasetField> fields, List<String> rowJson,
                               QuerySpec spec) {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String json : rowJson) {
            try {
                rows.add(objectMapper.readValue(json, ROW_TYPE));
            } catch (JsonProcessingException ex) {
                throw new IllegalStateException("分析快照行解析失败", ex);
            }
        }
        return executeRows(dataset, fields, rows, spec);
    }

    /**
     * 在已解析好的快照行上执行查询：供共享快照（避免重复解析/重复载入）的刷新路径复用。
     * 传入行集合只读，不会被修改。
     */
    public QueryResult executeRows(Dataset dataset, List<DatasetField> fields,
                                   List<Map<String, Object>> rows, QuerySpec spec) {
        long started = System.currentTimeMillis();
        QuerySpec resolved = spec == null ? new QuerySpec(List.of(), List.of(), List.of(), List.of(),
                100) : spec;
        Map<String, DatasetField> fieldIndex = new LinkedHashMap<>();
        for (DatasetField field : fields) {
            fieldIndex.put(field.fieldCode(), field);
        }

        List<String> dimensions = resolved.dimensions() == null ? List.of()
                : resolved.dimensions().stream()
                .map(dimension -> BiSupport.requireText(dimension, "维度字段")).toList();
        List<QueryMeasure> measures = normalizeMeasures(resolved.measures(), fieldIndex);
        List<QueryFilter> filters = resolved.filters() == null ? List.of() : resolved.filters();
        List<QuerySort> sorts = resolved.sorts() == null ? List.of() : resolved.sorts();
        int limit = resolved.limit() == null ? 100 : resolved.limit();
        if (limit < 1 || limit > BiSupport.MAX_QUERY_LIMIT) {
            throw ApiException.badRequest("limit 取值范围为 1-" + BiSupport.MAX_QUERY_LIMIT);
        }

        for (String dimension : dimensions) {
            DatasetField field = fieldIndex.get(dimension);
            if (field == null) {
                throw ApiException.badRequest("数据集不存在维度字段：" + dimension);
            }
            if (!"DIMENSION".equals(field.role())) {
                throw ApiException.badRequest("字段不是维度：" + dimension);
            }
        }
        for (QueryFilter filter : filters) {
            if (filter == null || fieldIndex.get(filter.field()) == null) {
                throw ApiException.badRequest("筛选字段不存在：" + (filter == null ? "" : filter.field()));
            }
            String operator = BiSupport.enumValue(filter.operator(), BiSupport.FILTER_OPERATORS,
                    "筛选操作符", "EQ");
            if (("IN".equals(operator) || "NOT_IN".equals(operator))
                    && (filter.values() == null || filter.values().isEmpty())) {
                throw ApiException.badRequest("IN/NOT_IN 筛选必须提供 values");
            }
            if ("BETWEEN".equals(operator)
                    && (filter.values() == null || filter.values().size() != 2)) {
                throw ApiException.badRequest("BETWEEN 筛选必须提供两个边界值");
            }
            if (!"IN".equals(operator) && !"NOT_IN".equals(operator)
                    && (filter.values() == null || filter.values().isEmpty())) {
                throw ApiException.badRequest("筛选条件缺少比较值：" + filter.field());
            }
        }

        List<Map<String, Object>> filtered = rows.stream()
                .filter(row -> matches(row, filters, fieldIndex))
                .toList();

        List<QueryColumn> columns = new ArrayList<>();
        for (String dimension : dimensions) {
            DatasetField field = fieldIndex.get(dimension);
            columns.add(new QueryColumn(dimension, field.name(), "DIMENSION", field.dataType()));
        }
        for (QueryMeasure measure : measures) {
            DatasetField field = fieldIndex.get(measure.field());
            String dataType = measure.aggregation().startsWith("COUNT") ? "NUMBER"
                    : field.dataType();
            columns.add(new QueryColumn(measure.alias(),
                    measure.label() == null || measure.label().isBlank()
                            ? field.name() + "(" + measure.aggregation() + ")" : measure.label(),
                    "MEASURE", dataType));
        }

        Map<String, Object> totals = aggregate(filtered, measures, fieldIndex);

        List<Map<String, Object>> resultRows = new ArrayList<>();
        if (dimensions.isEmpty()) {
            Map<String, Object> single = new LinkedHashMap<>();
            single.putAll(totals);
            resultRows.add(single);
        } else {
            Map<String, List<Map<String, Object>>> grouped = new LinkedHashMap<>();
            for (Map<String, Object> row : filtered) {
                grouped.computeIfAbsent(groupKey(row, dimensions), key -> new ArrayList<>()).add(row);
            }
            for (Map.Entry<String, List<Map<String, Object>>> entry : grouped.entrySet()) {
                Map<String, Object> output = new LinkedHashMap<>();
                Map<String, Object> first = entry.getValue().get(0);
                for (String dimension : dimensions) {
                    output.put(dimension, first.get(dimension));
                }
                output.putAll(aggregate(entry.getValue(), measures, fieldIndex));
                resultRows.add(output);
            }
        }

        sortRows(resultRows, sorts, dimensions, measures);
        if (resultRows.size() > limit) {
            resultRows = new ArrayList<>(resultRows.subList(0, limit));
        }
        return new QueryResult(dataset.id(), dataset.code(), columns, resultRows, totals,
                resultRows.size(), System.currentTimeMillis() - started);
    }

    private List<QueryMeasure> normalizeMeasures(List<QueryMeasure> requested,
                                                 Map<String, DatasetField> fieldIndex) {
        if (requested == null || requested.isEmpty()) {
            throw ApiException.badRequest("至少选择一个度量字段");
        }
        if (requested.size() > 20) {
            throw ApiException.badRequest("度量字段不能超过 20 个");
        }
        List<QueryMeasure> measures = new ArrayList<>();
        Set<String> aliases = new LinkedHashSet<>();
        for (QueryMeasure measure : requested) {
            if (measure == null) {
                throw ApiException.badRequest("度量定义不能为空");
            }
            String fieldCode = BiSupport.requireText(measure.field(), "度量字段");
            DatasetField field = fieldIndex.get(fieldCode);
            if (field == null) {
                throw ApiException.badRequest("数据集不存在度量字段：" + fieldCode);
            }
            String aggregation = BiSupport.enumValue(measure.aggregation(), BiSupport.AGGREGATIONS,
                    "聚合方式", "SUM");
            if (!aggregation.startsWith("COUNT") && !"MEASURE".equals(field.role())) {
                throw ApiException.badRequest("字段不是度量：" + fieldCode);
            }
            String alias = BiSupport.trimToNull(measure.alias());
            if (alias == null) {
                alias = aggregation.toLowerCase() + "_" + fieldCode;
            }
            if (!aliases.add(alias)) {
                throw ApiException.badRequest("度量别名重复：" + alias);
            }
            measures.add(new QueryMeasure(fieldCode, aggregation, alias, measure.label()));
        }
        return measures;
    }

    private boolean matches(Map<String, Object> row, List<QueryFilter> filters,
                            Map<String, DatasetField> fieldIndex) {
        for (QueryFilter filter : filters) {
            DatasetField field = fieldIndex.get(filter.field());
            Object actual = row.get(filter.field());
            String operator = BiSupport.enumValue(filter.operator(), BiSupport.FILTER_OPERATORS,
                    "筛选操作符", "EQ");
            List<String> values = filter.values() == null ? List.of() : filter.values();
            boolean matched = switch (operator) {
                case "EQ" -> compare(actual, values.get(0), field) == 0;
                case "NE" -> compare(actual, values.get(0), field) != 0;
                case "GT" -> compare(actual, values.get(0), field) > 0;
                case "GTE" -> compare(actual, values.get(0), field) >= 0;
                case "LT" -> compare(actual, values.get(0), field) < 0;
                case "LTE" -> compare(actual, values.get(0), field) <= 0;
                case "IN" -> values.stream().anyMatch(value -> compare(actual, value, field) == 0);
                case "NOT_IN" -> values.stream().noneMatch(value -> compare(actual, value, field) == 0);
                case "LIKE" -> actual != null && String.valueOf(actual).toLowerCase()
                        .contains(values.get(0).replace("%", "").toLowerCase());
                case "BETWEEN" -> compare(actual, values.get(0), field) >= 0
                        && compare(actual, values.get(1), field) <= 0;
                default -> false;
            };
            if (!matched) {
                return false;
            }
        }
        return true;
    }

    private int compare(Object actual, String expected, DatasetField field) {
        if (actual == null) {
            return -1;
        }
        if (isNumeric(field.dataType())) {
            return BiSupport.decimal(actual).compareTo(BiSupport.decimal(expected));
        }
        return String.valueOf(actual).compareTo(expected);
    }

    private Map<String, Object> aggregate(List<Map<String, Object>> rows,
                                          List<QueryMeasure> measures,
                                          Map<String, DatasetField> fieldIndex) {
        Map<String, Object> output = new LinkedHashMap<>();
        for (QueryMeasure measure : measures) {
            DatasetField field = fieldIndex.get(measure.field());
            List<Object> values = new ArrayList<>();
            for (Map<String, Object> row : rows) {
                Object value = row.get(measure.field());
                if (value != null) {
                    values.add(value);
                }
            }
            output.put(measure.alias(), aggregateValue(values, measure.aggregation(), field));
        }
        return output;
    }

    private Object aggregateValue(List<Object> values, String aggregation, DatasetField field) {
        switch (aggregation) {
            case "COUNT" -> {
                return (long) values.size();
            }
            case "COUNT_DISTINCT" -> {
                return (long) values.stream().map(String::valueOf).distinct().count();
            }
            case "AVG" -> {
                if (values.isEmpty()) {
                    return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
                }
                BigDecimal sum = values.stream().map(BiSupport::decimal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
                return sum.divide(BigDecimal.valueOf(values.size()), 2, RoundingMode.HALF_UP);
            }
            case "MIN" -> {
                return extreme(values, field, true);
            }
            case "MAX" -> {
                return extreme(values, field, false);
            }
            default -> {
                return BiSupport.scale(values.stream().map(BiSupport::decimal)
                        .reduce(BigDecimal.ZERO, BigDecimal::add));
            }
        }
    }

    private Object extreme(List<Object> values, DatasetField field, boolean min) {
        if (values.isEmpty()) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (isNumeric(field.dataType())) {
            BigDecimal result = values.stream().map(BiSupport::decimal)
                    .reduce((left, right) -> min ? left.min(right) : left.max(right))
                    .orElse(BigDecimal.ZERO);
            return BiSupport.scale(result);
        }
        return values.stream().map(String::valueOf)
                .reduce((left, right) -> min
                        ? (left.compareTo(right) <= 0 ? left : right)
                        : (left.compareTo(right) >= 0 ? left : right))
                .orElse("");
    }

    private void sortRows(List<Map<String, Object>> rows, List<QuerySort> sorts,
                          List<String> dimensions, List<QueryMeasure> measures) {
        if (sorts.isEmpty()) {
            return;
        }
        Set<String> sortable = new LinkedHashSet<>(dimensions);
        measures.forEach(measure -> sortable.add(measure.alias()));
        Comparator<Map<String, Object>> comparator = null;
        for (QuerySort sort : sorts) {
            String field = BiSupport.requireText(sort.field(), "排序字段");
            if (!sortable.contains(field)) {
                throw ApiException.badRequest("排序字段不在查询结果中：" + field);
            }
            String direction = BiSupport.enumValue(sort.direction(), BiSupport.SORT_DIRECTIONS,
                    "排序方向", "ASC");
            Comparator<Map<String, Object>> current = (left, right) -> compareValues(
                    left.get(field), right.get(field));
            if ("DESC".equals(direction)) {
                current = current.reversed();
            }
            comparator = comparator == null ? current : comparator.thenComparing(current);
        }
        rows.sort(comparator);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private int compareValues(Object left, Object right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            return 1;
        }
        if (right == null) {
            return -1;
        }
        if (left instanceof Number && right instanceof Number) {
            return BiSupport.decimal(left).compareTo(BiSupport.decimal(right));
        }
        if (left instanceof Comparable comparable && left.getClass().isInstance(right)) {
            return comparable.compareTo(right);
        }
        return String.valueOf(left).compareTo(String.valueOf(right));
    }

    private String groupKey(Map<String, Object> row, List<String> dimensions) {
        StringBuilder key = new StringBuilder();
        for (String dimension : dimensions) {
            if (key.length() > 0) {
                key.append('\u0001');
            }
            key.append(row.get(dimension) == null ? "" : row.get(dimension));
        }
        return key.toString();
    }

    private boolean isNumeric(String dataType) {
        return "NUMBER".equals(dataType) || "DECIMAL".equals(dataType);
    }
}

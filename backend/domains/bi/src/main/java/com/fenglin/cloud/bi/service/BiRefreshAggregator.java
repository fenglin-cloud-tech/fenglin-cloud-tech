package com.fenglin.cloud.bi.service;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import javax.sql.DataSource;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.bi.dto.BiDtos.Dataset;
import com.fenglin.cloud.bi.dto.BiDtos.DatasetField;
import com.fenglin.cloud.bi.dto.BiDtos.QueryFilter;
import com.fenglin.cloud.bi.dto.BiDtos.QueryMeasure;
import com.fenglin.cloud.bi.dto.BiDtos.QueryResult;
import com.fenglin.cloud.bi.dto.BiDtos.QuerySpec;
import com.fenglin.cloud.common.api.ApiException;

/**
 * 驾驶舱刷新聚合：避免把数据集全量行载入堆内存。
 *
 * <p>PostgreSQL 下把「筛选 + 分组 + 聚合 + 截断」直接下推到 SQL（jsonb 取值 + 聚合函数），
 * 每次刷新只返回聚合结果（最多 50 组），内存占用与数据集行数无关；
 * 其它数据库（H2 本地/测试）退化为共享快照上的单次遍历聚合，语义与
 * {@link BiQueryEngine} 保持一致。</p>
 */
@Component
public class BiRefreshAggregator {

    private static final Pattern FIELD_CODE = Pattern.compile("[A-Za-z0-9_]+");

    /** 与旧实现 findRowJson 的取行上限保持一致，避免刷新口径（参与聚合的行数）发生变化。 */
    private static final int MAX_ROWS = BiSupport.MAX_QUERY_LIMIT * 10;

    private final JdbcTemplate jdbc;
    private final BiQueryEngine queryEngine;
    private final BiSnapshotCache snapshotCache;
    private final boolean postgres;

    public BiRefreshAggregator(JdbcTemplate jdbc, BiQueryEngine queryEngine,
                               BiSnapshotCache snapshotCache, DataSource dataSource) {
        this.jdbc = jdbc;
        this.queryEngine = queryEngine;
        this.snapshotCache = snapshotCache;
        this.postgres = detectPostgres(dataSource);
    }

    /**
     * 经营分析记录，作为经营分析域内部传递的数据载体。
     */
    public record Aggregate(Object total, List<Map<String, Object>> rows) {
    }

    public Aggregate aggregate(String tenantId, Dataset dataset, List<DatasetField> fields,
                               List<QueryFilter> filters, String dimension, String measure,
                               String aggregation, int limit) {
        return postgres
                ? postgresAggregate(tenantId, dataset, fields, filters, dimension, measure,
                aggregation, limit)
                : snapshotAggregate(tenantId, dataset, fields, filters, dimension, measure,
                aggregation, limit);
    }

    private Aggregate snapshotAggregate(String tenantId, Dataset dataset,
                                        List<DatasetField> fields, List<QueryFilter> filters,
                                        String dimension, String measure, String aggregation,
                                        int limit) {
        QuerySpec spec = new QuerySpec(dimension == null ? List.of() : List.of(dimension),
                List.of(new QueryMeasure(measure, aggregation, "value", null)),
                filters, List.of(), limit);
        QueryResult result = queryEngine.executeRows(dataset, fields,
                snapshotCache.rows(tenantId, dataset.id()), spec);
        return new Aggregate(result.totals().get("value"), result.rows());
    }

    private Aggregate postgresAggregate(String tenantId, Dataset dataset,
                                        List<DatasetField> fields, List<QueryFilter> filters,
                                        String dimension, String measure, String aggregation,
                                        int limit) {
        Map<String, DatasetField> fieldIndex = new LinkedHashMap<>();
        fields.forEach(field -> fieldIndex.put(field.fieldCode(), field));
        DatasetField measureField = fieldIndex.get(measure);
        if (measureField == null) {
            throw ApiException.badRequest("数据集不存在度量字段：" + measure);
        }
        String agg = BiSupport.enumValue(aggregation, BiSupport.AGGREGATIONS, "聚合方式", "SUM");
        String measureSql = measureSql(measureField, agg);

        List<Object> args = new ArrayList<>();
        String where = "tenant_id = ? AND dataset_id = ? AND row_no <= " + MAX_ROWS;
        args.add(tenantId);
        args.add(dataset.id());
        where += filterSql(filters, fieldIndex, args);

        if (dimension == null) {
            Object total = jdbc.queryForObject("SELECT " + measureSql
                            + " AS value FROM bi_dataset_row WHERE " + where,
                    (rs, index) -> normalize(rs.getObject(1), agg, measureField), args.toArray());
            return new Aggregate(total, List.of());
        }
        DatasetField dimensionField = fieldIndex.get(dimension);
        if (dimensionField == null) {
            throw ApiException.badRequest("数据集不存在维度字段：" + dimension);
        }
        // 合并「总计」与「按维度分组」：原实现每次刷新对同一数据集跑两条全表聚合
        // （一条算总数、一条算分组），GROUPING SETS 让两者共享一次扫描。
        // 总计行的 GROUPING() = 1，排序后始终在第一行，便于拆分并保持 limit 语义不变。
        String dimExpr = textExpr(dimensionField);
        List<Object> rowArgs = new ArrayList<>(args);
        rowArgs.add(limit + 1);
        Object[] totalHolder = new Object[1];
        final List<Map<String, Object>> rows = new ArrayList<>();
        jdbc.query("SELECT " + dimExpr + " AS dim_value, " + measureSql
                        + " AS value, GROUPING(" + dimExpr + ") AS is_total,"
                        + " MIN(row_no) AS first_row"
                        + " FROM bi_dataset_row WHERE " + where
                        + " GROUP BY GROUPING SETS ((" + dimExpr + "), ())"
                        + " ORDER BY is_total DESC, first_row LIMIT ?",
                rs -> {
                    Object value = normalize(rs.getObject("value"), agg, measureField);
                    if (rs.getInt("is_total") == 1) {
                        totalHolder[0] = value;
                        return;
                    }
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put(dimension, rs.getObject("dim_value"));
                    row.put("value", value);
                    rows.add(row);
                }, rowArgs.toArray());
        List<Map<String, Object>> limited = rows.size() > limit
                ? new ArrayList<>(rows.subList(0, limit)) : rows;
        return new Aggregate(totalHolder[0], limited);
    }

    private String measureSql(DatasetField field, String aggregation) {
        return switch (aggregation) {
            case "COUNT" -> "COUNT(" + textExpr(field) + ")";
            case "COUNT_DISTINCT" -> "COUNT(DISTINCT " + textExpr(field) + ")";
            case "AVG" -> "AVG(" + numericExpr(field) + ")";
            case "MIN" -> "MIN(" + (isNumeric(field) ? numericExpr(field) : textExpr(field)) + ")";
            case "MAX" -> "MAX(" + (isNumeric(field) ? numericExpr(field) : textExpr(field)) + ")";
            default -> "SUM(" + numericExpr(field) + ")";
        };
    }

    private String filterSql(List<QueryFilter> filters, Map<String, DatasetField> fieldIndex,
                             List<Object> args) {
        StringBuilder sql = new StringBuilder();
        for (QueryFilter filter : filters) {
            if (filter == null) {
                continue;
            }
            DatasetField field = fieldIndex.get(filter.field());
            if (field == null) {
                throw ApiException.badRequest("筛选字段不存在：" + filter.field());
            }
            String operator = BiSupport.enumValue(filter.operator(), BiSupport.FILTER_OPERATORS,
                    "筛选操作符", "EQ");
            List<String> values = filter.values() == null ? List.of() : filter.values();
            boolean numeric = isNumeric(field);
            String expr = numeric ? numericExpr(field) : textExpr(field);
            switch (operator) {
                case "IN", "NOT_IN" -> {
                    if (values.isEmpty()) {
                        throw ApiException.badRequest("IN/NOT_IN 筛选必须提供 values");
                    }
                    sql.append(" AND ").append(expr)
                            .append("IN".equals(operator) ? " IN (" : " NOT IN (");
                    appendPlaceholders(sql, values.size());
                    sql.append(')');
                    if (numeric) {
                        values.forEach(value -> args.add(new BigDecimal(value)));
                    } else {
                        args.addAll(values);
                    }
                }
                case "LIKE" -> {
                    requireValue(values, filter.field());
                    sql.append(" AND LOWER(").append(textExpr(field)).append(") LIKE ?");
                    args.add("%" + values.get(0).replace("%", "").toLowerCase() + "%");
                }
                case "BETWEEN" -> {
                    if (values.size() != 2) {
                        throw ApiException.badRequest("BETWEEN 筛选必须提供两个边界值");
                    }
                    sql.append(" AND ").append(expr).append(" BETWEEN ")
                            .append(numeric ? "CAST(? AS NUMERIC)" : "?")
                            .append(" AND ")
                            .append(numeric ? "CAST(? AS NUMERIC)" : "?");
                    if (numeric) {
                        args.add(new BigDecimal(values.get(0)));
                        args.add(new BigDecimal(values.get(1)));
                    } else {
                        args.addAll(values);
                    }
                }
                default -> {
                    requireValue(values, filter.field());
                    String comparison = switch (operator) {
                        case "NE" -> " <> ";
                        case "GT" -> " > ";
                        case "GTE" -> " >= ";
                        case "LT" -> " < ";
                        case "LTE" -> " <= ";
                        default -> " = ";
                    };
                    sql.append(" AND ").append(expr).append(comparison)
                            .append(numeric ? "CAST(? AS NUMERIC)" : "?");
                    args.add(numeric ? new BigDecimal(values.get(0)) : values.get(0));
                }
            }
        }
        return sql.toString();
    }

    private void appendPlaceholders(StringBuilder sql, int count) {
        for (int index = 0; index < count; index++) {
            if (index > 0) {
                sql.append(", ");
            }
            sql.append('?');
        }
    }

    private void requireValue(List<String> values, String field) {
        if (values.isEmpty()) {
            throw ApiException.badRequest("筛选条件缺少比较值：" + field);
        }
    }

    /** 生成列 row_jsonb（见 db/postgresql/V110）已把 text→jsonb 解析固化，读取时不再逐行强转。 */
    private String textExpr(DatasetField field) {
        return "(row_jsonb ->> '" + fieldCode(field) + "')";
    }

    private String numericExpr(DatasetField field) {
        return "CAST(" + textExpr(field) + " AS NUMERIC)";
    }

    private String fieldCode(DatasetField field) {
        if (!FIELD_CODE.matcher(field.fieldCode()).matches()) {
            throw ApiException.badRequest("字段编码非法：" + field.fieldCode());
        }
        return field.fieldCode();
    }

    private Object normalize(Object value, String aggregation, DatasetField field) {
        if ("COUNT".equals(aggregation) || "COUNT_DISTINCT".equals(aggregation)) {
            return value == null ? 0L : ((Number) value).longValue();
        }
        if (value == null) {
            return BiSupport.scale(BigDecimal.ZERO);
        }
        if (isNumeric(field)) {
            return BiSupport.scale(BiSupport.decimal(value));
        }
        return value;
    }

    private boolean isNumeric(DatasetField field) {
        return "NUMBER".equals(field.dataType()) || "DECIMAL".equals(field.dataType());
    }

    private boolean detectPostgres(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase()
                    .contains("postgresql");
        } catch (SQLException ex) {
            return false;
        }
    }
}

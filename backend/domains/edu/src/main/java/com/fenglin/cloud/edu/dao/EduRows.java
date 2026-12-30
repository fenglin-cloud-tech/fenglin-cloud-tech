package com.fenglin.cloud.edu.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSetMetaData;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import com.fenglin.cloud.edu.service.EduSupport;

/**
 * 行访问辅助：统一用小写列名 Map 承载查询结果，避免每张表重复写 Row 记录。
 * 迁移脚本列名全小写，H2（DATABASE_TO_LOWER）与 PostgreSQL 行为一致。
 */
public final class EduRows {

    private EduRows() {
    }

    /**
     * 处理相关数据。
     * @return 处理结果
     */
    public static RowMapper<Map<String, Object>> mapper() {
        return (rs, index) -> {
            ResultSetMetaData meta = rs.getMetaData();
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= meta.getColumnCount(); i++) {
                row.put(meta.getColumnLabel(i).toLowerCase(), rs.getObject(i));
            }
            return row;
        };
    }

    public static String str(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? null : String.valueOf(value);
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param column column 入参
     * @return 处理结果
     */
    public static Integer intOf(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value == null) {
            return null;
        }
        return value instanceof Number number ? number.intValue()
                : Integer.parseInt(String.valueOf(value));
    }

    public static int intOr(Map<String, Object> row, String column, int fallback) {
        Integer value = intOf(row, column);
        return value == null ? fallback : value;
    }

    public static long longOf(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value instanceof Number number ? number.longValue() : 0L;
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param column column 入参
     * @return 处理结果
     */
    public static BigDecimal dec(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return value instanceof BigDecimal decimal ? decimal
                : new BigDecimal(String.valueOf(value));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param column column 入参
     * @return 处理结果
     */
    public static Timestamp ts(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof Timestamp timestamp) {
            return timestamp;
        }
        if (value instanceof LocalDateTime dateTime) {
            return Timestamp.valueOf(dateTime);
        }
        return null;
    }

    public static String iso(Map<String, Object> row, String column) {
        return EduSupport.iso(ts(row, column));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param column column 入参
     * @return 处理结果
     */
    public static LocalDate date(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof LocalDate localDate) {
            return localDate;
        }
        if (value instanceof Date sqlDate) {
            return sqlDate.toLocalDate();
        }
        String text = value == null ? null : String.valueOf(value);
        return text == null || text.isBlank() ? null : LocalDate.parse(text);
    }

    public static String isoDate(Map<String, Object> row, String column) {
        return EduSupport.isoDate(date(row, column));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param column column 入参
     * @return 处理结果
     */
    public static boolean bool(Map<String, Object> row, String column) {
        Object value = row.get(column);
        if (value instanceof Boolean flag) {
            return flag;
        }
        if (value instanceof Number number) {
            return number.intValue() != 0;
        }
        return value != null && Boolean.parseBoolean(String.valueOf(value));
    }

    public static Boolean boolOrNull(Map<String, Object> row, String column) {
        Object value = row.get(column);
        return value == null ? null : bool(row, column);
    }

    public static List<Map<String, Object>> query(JdbcTemplate jdbc,
                                           String sql, Object... args) {
        return jdbc.query(sql, mapper(), args);
    }

    public static Map<String, Object> one(JdbcTemplate jdbc,
                                   String sql, Object... args) {
        List<Map<String, Object>> rows = query(jdbc, sql, args);
        return rows.isEmpty() ? null : rows.get(0);
    }
}

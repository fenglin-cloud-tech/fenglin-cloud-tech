package com.fenglin.cloud.integration.mapping;

import java.util.List;
import java.util.Map;

/**
 * 字段路径读取：支持 {@code $.a.b}、{@code a.b}、数组下标 {@code $.lines[0].amount}。
 * 只做读取，不提供任何表达式求值能力。
 */
public final class PathReader {

    private PathReader() {
    }

    /**
     * 处理相关数据，入参依次为来源、path 入参。
     *
     * @param source 来源
     *
     * @param path path 入参
     *
     * @return 相关数据
     */
    public static Object read(Map<String, Object> source, String path) {
        if (source == null || path == null || path.isBlank()) {
            return null;
        }
        String expression = path.trim();
        if (expression.startsWith("const:")) {
            return expression.substring("const:".length());
        }
        if (expression.startsWith("$.")) {
            expression = expression.substring(2);
        } else if ("$".equals(expression)) {
            return source;
        }
        Object current = source;
        for (String segment : expression.split("\\.")) {
            current = step(current, segment);
            if (current == null) {
                return null;
            }
        }
        return current;
    }

    private static Object step(Object current, String segment) {
        String name = segment;
        int index = -1;
        int bracket = segment.indexOf('[');
        if (bracket >= 0 && segment.endsWith("]")) {
            name = segment.substring(0, bracket);
            try {
                index = Integer.parseInt(segment.substring(bracket + 1, segment.length() - 1));
            } catch (NumberFormatException ex) {
                return null;
            }
        }
        Object value = name.isEmpty() ? current : get(current, name);
        if (index >= 0) {
            if (value instanceof List<?> list) {
                return index < list.size() ? list.get(index) : null;
            }
            return null;
        }
        return value;
    }

    private static Object get(Object current, String name) {
        if (current instanceof Map<?, ?> map) {
            return map.get(name);
        }
        return null;
    }
}

package com.fenglin.cloud.integration.support;

import java.util.List;

/**
 * 分页响应：{@code data.items} + {@code data.page{page,size,total}}（contracts/README §2.1）。
 */
public final class Pages {

    private Pages() {
    }

    /**
     * 分页记录，作为集成平台域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, long total) {
    }

    /**
     * 集成平台记录，作为集成平台域内部传递的数据载体。
     */
    public record Paged<T>(List<T> items, PageInfo page) {
    }

    /**
     * 分页查询相关数据，入参依次为value 入参、fallback 入参。
     *
     * @param value value 入参
     *
     * @param fallback fallback 入参
     *
     * @return 相关数据
     */
    public static int page(String value, int fallback) {
        return Math.max(1, parseInt(value, fallback));
    }

    /**
     * 处理相关数据，入参依次为value 入参、fallback 入参。
     *
     * @param value value 入参
     *
     * @param fallback fallback 入参
     *
     * @return 相关数据
     */
    public static int size(String value, int fallback) {
        return Math.min(100, Math.max(1, parseInt(value, fallback)));
    }

    /**
     * 处理相关数据，入参依次为页码、每页条数。
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public static int offset(int page, int size) {
        return (page - 1) * size;
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }
}

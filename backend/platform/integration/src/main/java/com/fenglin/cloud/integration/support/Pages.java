package com.fenglin.cloud.integration.support;

import java.util.List;

/**
 * 分页响应：{@code data.items} + {@code data.page{page,size,total}}（contracts/README §2.1）。
 */
public final class Pages {

    private Pages() {
    }

    public record PageInfo(int page, int size, long total) {
    }

    public record Paged<T>(List<T> items, PageInfo page) {
    }

    public static int page(String value, int fallback) {
        return Math.max(1, parseInt(value, fallback));
    }

    public static int size(String value, int fallback) {
        return Math.min(100, Math.max(1, parseInt(value, fallback)));
    }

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

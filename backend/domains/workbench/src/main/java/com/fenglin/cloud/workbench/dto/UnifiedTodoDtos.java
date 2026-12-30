package com.fenglin.cloud.workbench.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 统一待办契约出参（docs/design-any/contracts/todo-message.openapi.yaml）。
 * 与历史工作台 DTO 并存：历史接口保持字段兼容，新状态机接口按契约返回。
 */
public final class UnifiedTodoDtos {

    private UnifiedTodoDtos() {
    }

    /**
     * 分页记录，作为统一工作台域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, int total) {
    }

    /**
     * 待办视图对象，仅承载对外展示字段。
     */
    public record TodoView(String todoId, String type, String title, String status,
                           String priority, boolean unread, String sourceAppId,
                           String sourceAppName, String applicant, BigDecimal amount,
                           String currency, String businessId, String businessNo, String category,
                           String submittedAt, String dueAt, String summary, List<String> actions,
                           int version) {
    }

    /**
     * 待办分页记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoPage(List<TodoView> items, PageInfo page) {
    }

    /**
     * 项目记录，作为统一工作台域内部传递的数据载体。
     */
    public record HistoryItem(String action, String operator, String comment, String at) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Sla(String dueAt, long overdueMinutes) {
    }

    /**
     * 待办明细记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoDetail(TodoView todo, String link, Sla sla, List<HistoryItem> history) {
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoStats(int pending, int claimed, int overdue, int unread,
                            List<AppCount> byApp) {
    }

    /**
     * 应用记录，作为统一工作台域内部传递的数据载体。
     */
    public record AppCount(String appId, String appName, int count) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record ReadResult(int updated) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Assignee(String type, String id) {
    }

    /**
     * 数据记录，作为统一工作台域内部传递的数据载体。
     */
    public record DataScope(List<String> orgIds, Boolean selfOnly) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Upsert(String sourceAppId, String sourceKey, String businessId, String businessNo,
                         String type, String title, String status, String priority, String applicant,
                         BigDecimal amount, String currency, String category,
                         String summary, Instant submittedAt, Instant dueAt,
                         String link, Assignee assignee, DataScope dataScope, Integer version,
                         String orgId, String orgPath, String slaDueAt, List<String> actions,
                         String sourceEventId) {
    }

    /**
     * 统一工作台请求体，字段与契约 schema 一一对应。
     */
    public record ActionRequest(String action, String assigneeId, String comment,
                                Map<String, Object> resolution) {
    }

    /**
     * 同步请求体，字段与契约 schema 一一对应。
     */
    public record SyncRequest(String status, Integer version, String resolutionAction,
                              String resolutionComment) {
    }
}

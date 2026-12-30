package com.fenglin.cloud.workbench;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

/**
 * 统一待办契约出参（docs/design-any/contracts/todo-message.openapi.yaml）。
 * 与历史工作台 DTO 并存：历史接口保持字段兼容，新状态机接口按契约返回。
 */
public final class UnifiedTodoDtos {

    private UnifiedTodoDtos() {
    }

    public record PageInfo(int page, int size, int total) {
    }

    public record TodoView(String todoId, String type, String title, String status,
                           String priority, boolean unread, String sourceAppId,
                           String sourceAppName, String applicant, BigDecimal amount,
                           String currency, String businessId, String businessNo, String category,
                           String submittedAt, String dueAt, String summary, List<String> actions,
                           int version) {
    }

    public record TodoPage(List<TodoView> items, PageInfo page) {
    }

    public record HistoryItem(String action, String operator, String comment, String at) {
    }

    public record Sla(String dueAt, long overdueMinutes) {
    }

    public record TodoDetail(TodoView todo, String link, Sla sla, List<HistoryItem> history) {
    }

    public record TodoStats(int pending, int claimed, int overdue, int unread,
                            List<AppCount> byApp) {
    }

    public record AppCount(String appId, String appName, int count) {
    }

    public record ReadResult(int updated) {
    }

    public record Assignee(String type, String id) {
    }

    public record DataScope(java.util.List<String> orgIds, Boolean selfOnly) {
    }

    public record Upsert(String sourceAppId, String sourceKey, String businessId, String businessNo,
                         String type, String title, String status, String priority, String applicant,
                         java.math.BigDecimal amount, String currency, String category,
                         String summary, java.time.Instant submittedAt, java.time.Instant dueAt,
                         String link, Assignee assignee, DataScope dataScope, Integer version,
                         String orgId, String orgPath, String slaDueAt, java.util.List<String> actions,
                         String sourceEventId) {
    }

    public record ActionRequest(String action, String assigneeId, String comment,
                                java.util.Map<String, Object> resolution) {
    }

    public record SyncRequest(String status, Integer version, String resolutionAction,
                              String resolutionComment) {
    }
}

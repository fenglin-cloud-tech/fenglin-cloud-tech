package com.fenglin.cloud.workbench;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 工作台接口出参：与 ecosystem/contracts/openapi/workbench.yaml 的 schema 一一对应。
 */
public final class WorkbenchDtos {

    private WorkbenchDtos() {
    }

    public record Summary(String tenantId, String tenantName, int pendingTodoCount, int unreadTodoCount,
                          int unreadMessageCount, int subscribedAppCount, int availableAppCount,
                          Map<String, Integer> todoByType,
                          Map<String, Integer> messageByCategory) {
    }

    public record SourceApp(String appId, String name) {
    }

    public record DetailField(String label, String value) {
    }

    public record Attachment(String name, String size) {
    }

    public record TimelineNode(String at, String text) {
    }

    public record TodoDetail(List<DetailField> fields, List<Attachment> attachments,
                             List<TimelineNode> timeline) {
    }

    public record Resolution(String action, String operator, String comment, String resolvedAt) {
    }

    public record Approver(String id, String name, String source) {
    }

    public record Todo(String id, String title, String type, String status, String priority,
                       boolean unread, SourceApp sourceApp, String applicant, String department,
                       BigDecimal amount, String currency, String submittedAt, String dueAt,
                       String summary, String resolvedAt, TodoDetail detail, Resolution resolution,
                       Approver approver, String todoId, String sourceAppId, String sourceAppName,
                       List<String> actions, Integer version, String link) {
    }

    public record TodoCounts(int total, int pending, int unread, int approved, int rejected,
                             Map<String, Integer> byType) {
    }

    public record PageInfo(int page, int size, int total) {
    }

    public record TodoPage(List<Todo> items, int total, PageInfo page, int size, TodoCounts counts) {
    }

    public record Message(String id, String category, String title, String body, String level,
                          boolean read, String createdAt, String link, String messageId,
                          String readAt, Boolean archived) {
    }

    public record MessageCounts(int total, int unread, Map<String, Integer> byCategory) {
    }

    public record MessagePage(List<Message> items, int total, PageInfo page, int size,
                              MessageCounts counts, int unreadCount) {
    }

    public record App(String appId, String name, String brand, String domain, String description,
                      String subscription, String availability, String entryPath, String lastUsedAt) {
    }

    public record AppCatalog(List<App> items, List<App> subscribed, List<App> available,
                             List<App> recent, int subscribedCount, int availableCount) {
    }

    public record Activity(String id, String appId, String appName, String actor, String action,
                           String objectId, String occurredAt) {
    }

    public record ActivityFeed(List<Activity> items) {
    }

    public record TodoReadResult(String id, boolean unread, int unreadCount) {
    }

    public record MessageReadResult(String id, String messageId, boolean read, String readAt,
                                    int unreadCount) {
    }

    public record ReadAllResult(int unreadCount) {
    }

    public record LaunchResult(String appId, String entryPath) {
    }
}

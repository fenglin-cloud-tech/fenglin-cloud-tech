package com.fenglin.cloud.workbench.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 工作台接口出参：与 ecosystem/contracts/openapi/workbench.yaml 的 schema 一一对应。
 */
public final class WorkbenchDtos {

    private WorkbenchDtos() {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Summary(String tenantId, String tenantName, int pendingTodoCount, int unreadTodoCount,
                          int unreadMessageCount, int subscribedAppCount, int availableAppCount,
                          Map<String, Integer> todoByType,
                          Map<String, Integer> messageByCategory) {
    }

    /**
     * 来源应用记录，作为统一工作台域内部传递的数据载体。
     */
    public record SourceApp(String appId, String name) {
    }

    /**
     * 明细记录，作为统一工作台域内部传递的数据载体。
     */
    public record DetailField(String label, String value) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Attachment(String name, String size) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record TimelineNode(String at, String text) {
    }

    /**
     * 待办明细记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoDetail(List<DetailField> fields, List<Attachment> attachments,
                             List<TimelineNode> timeline) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Resolution(String action, String operator, String comment, String resolvedAt) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Approver(String id, String name, String source) {
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record Todo(String id, String title, String type, String status, String priority,
                       boolean unread, SourceApp sourceApp, String applicant, String department,
                       BigDecimal amount, String currency, String submittedAt, String dueAt,
                       String summary, String resolvedAt, TodoDetail detail, Resolution resolution,
                       Approver approver, String todoId, String sourceAppId, String sourceAppName,
                       List<String> actions, Integer version, String link) {
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoCounts(int total, int pending, int unread, int approved, int rejected,
                             Map<String, Integer> byType) {
    }

    /**
     * 分页记录，作为统一工作台域内部传递的数据载体。
     */
    public record PageInfo(int page, int size, int total) {
    }

    /**
     * 待办分页记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoPage(List<Todo> items, int total, PageInfo page, int size, TodoCounts counts) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record Message(String id, String category, String title, String body, String level,
                          boolean read, String createdAt, String link, String messageId,
                          String readAt, Boolean archived) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageCounts(int total, int unread, Map<String, Integer> byCategory) {
    }

    /**
     * 消息分页记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessagePage(List<Message> items, int total, PageInfo page, int size,
                              MessageCounts counts, int unreadCount) {
    }

    /**
     * 应用记录，作为统一工作台域内部传递的数据载体。
     */
    public record App(String appId, String name, String brand, String domain, String description,
                      String subscription, String availability, String entryPath, String lastUsedAt) {
    }

    /**
     * 应用目录记录，作为统一工作台域内部传递的数据载体。
     */
    public record AppCatalog(List<App> items, List<App> subscribed, List<App> available,
                             List<App> recent, int subscribedCount, int availableCount) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Activity(String id, String appId, String appName, String actor, String action,
                           String objectId, String occurredAt) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record ActivityFeed(List<Activity> items) {
    }

    /**
     * 待办记录，作为统一工作台域内部传递的数据载体。
     */
    public record TodoReadResult(String id, boolean unread, int unreadCount) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageReadResult(String id, String messageId, boolean read, String readAt,
                                    int unreadCount) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record ReadAllResult(int unreadCount) {
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record LaunchResult(String appId, String entryPath) {
    }
}

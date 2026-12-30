package com.fenglin.cloud.workbench.service;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.ActivityRow;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.AppRow;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.MessageRow;
import com.fenglin.cloud.workbench.dao.WorkbenchRepository.TodoRow;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Activity;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.ActivityFeed;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.App;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.AppCatalog;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Approver;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Attachment;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.DetailField;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.LaunchResult;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Message;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.MessageCounts;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.MessagePage;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.MessageReadResult;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.ReadAllResult;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Resolution;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.SourceApp;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Summary;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TimelineNode;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.Todo;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TodoCounts;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TodoDetail;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TodoPage;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos.TodoReadResult;

/**
 * 工作台聚合服务：统一待办、消息中心、应用中心与首页统计。
 * 待办为费用域事件驱动的本地投影，费用报销单仍是审批状态的唯一事实来源。
 */
@Service
public class WorkbenchService {

    private static final Logger log = LoggerFactory.getLogger(WorkbenchService.class);

    static final String TODO_RESOLVED_TOPIC = "fl.workbench.todo.resolved";

    private static final Set<String> TODO_TYPES =
            Set.of("ALL", "EXPENSE_APPROVAL", "SYSTEM_TASK");
    private static final Set<String> TODO_STATUSES = Set.of("ALL", "PENDING", "CLAIMED", "DONE",
            "CANCELLED", "EXPIRED", "APPROVED", "REJECTED");
    private static final Set<String> TODO_PRIORITIES =
            Set.of("ALL", "URGENT", "HIGH", "MEDIUM", "NORMAL", "LOW");
    private static final Set<String> TODO_SORTS = Set.of("DUE_ASC", "SUBMITTED_DESC",
            "PRIORITY_DESC");
    private static final Set<String> MESSAGE_CATEGORIES =
            Set.of("ALL", "APPROVAL", "SYSTEM", "ANNOUNCEMENT", "SECURITY");
    private static final Set<String> MESSAGE_STATUSES = Set.of("ALL", "UNREAD", "READ");

    private static final Map<String, String> CATEGORY_LABELS = Map.of(
            "TRAVEL", "差旅费",
            "MEAL", "业务招待费",
            "EQUIPMENT", "设备采购",
            "MEETING", "会议费",
            "PROFILE", "员工资料",
            "SECURITY", "信息安全",
            "TRAINING", "培训计划");

    private final WorkbenchRepository repository;
    private final TenantDirectoryClient tenantDirectoryClient;
    private final WorkbenchEntitlementClient entitlementClient;
    private final AuditClient auditClient;
    private final DomainEventPublisher eventPublisher;
    /**
     * 首页统计与列表计数的读缓存 TTL（毫秒，默认 2s，0=关闭）。
     * 缓存以 {@link WorkbenchRepository#dataVersion} 为版本键：任何待办/消息写入或订阅变化
     * 都会让版本变化，下一次读取立即回源，因此只对「持续高频读、低频写」的计数生效。
     */
    private final long readCacheTtlMillis;
    private static final int READ_CACHE_MAX_ENTRIES = 512;
    private final Map<String, Versioned<WorkbenchRepository.SummaryCounts>> summaryCache =
            new ConcurrentHashMap<>();
    private final Map<String, Versioned<TodoCounts>> todoCountsCache =
            new ConcurrentHashMap<>();
    private final Map<String, Versioned<Integer>> todoTotalCache =
            new ConcurrentHashMap<>();
    private final Map<String, Versioned<Integer>> messageTotalCache =
            new ConcurrentHashMap<>();
    private final Map<String, Versioned<MessageCounts>> messageCountsCache =
            new ConcurrentHashMap<>();
    /** 单飞锁：同一 key 在 TTL 到期瞬间只允许一个请求回源，避免缓存击穿。 */
    private final Map<String, Object> readLocks = new ConcurrentHashMap<>();

    public WorkbenchService(WorkbenchRepository repository, TenantDirectoryClient tenantDirectoryClient,
                            WorkbenchEntitlementClient entitlementClient, AuditClient auditClient,
                            DomainEventPublisher eventPublisher) {
        this(repository, tenantDirectoryClient, entitlementClient, auditClient, eventPublisher, 10_000);
    }

    @Autowired
    public WorkbenchService(WorkbenchRepository repository,
                            TenantDirectoryClient tenantDirectoryClient,
                            WorkbenchEntitlementClient entitlementClient,
                            AuditClient auditClient, DomainEventPublisher eventPublisher,
                            @Value(
                                    "${fl.workbench.read-cache-ttl-ms:10000}")
                            long readCacheTtlMillis) {
        this.repository = repository;
        this.tenantDirectoryClient = tenantDirectoryClient;
        this.entitlementClient = entitlementClient;
        this.auditClient = auditClient;
        this.eventPublisher = eventPublisher;
        this.readCacheTtlMillis = Math.max(0, readCacheTtlMillis);
    }

    // ---------------------------------------------------------------- 首页

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public Summary summary() {
        String tenantId = requireTenant();
        WorkbenchRepository.DataVersion version = repository.dataVersion(tenantId);
        WorkbenchRepository.SummaryCounts counts = cached(summaryCache, "summary:" + tenantId,
                version, () -> repository.summaryCounts(tenantId));
        TodoCounts todoCounts = counts.todo();
        MessageCounts messageCounts = counts.message();
        int subscribed = counts.subscribedApps();
        int available = Math.max(0, counts.apps() - subscribed);
        return new Summary(tenantId, tenantDirectoryClient.tenantName(tenantId),
                todoCounts.pending(), todoCounts.unread(), messageCounts.unread(),
                subscribed, available, todoCounts.byType(), messageCounts.byCategory());
    }

    /**
     * 版本化读缓存：命中要求「未过期 + 数据版本一致」，因此写入后不会返回旧计数。
     * TTL 只用于限制无写入场景下的驻留时间，不承担正确性。
     */
    private <T> T cached(Map<String, Versioned<T>> cache, String key,
                         WorkbenchRepository.DataVersion version,
                         Supplier<T> loader) {
        if (readCacheTtlMillis <= 0) {
            return loader.get();
        }
        long now = System.currentTimeMillis();
        Versioned<T> hit = cache.get(key);
        if (hit != null && hit.expiresAt() > now && hit.version().equals(version)) {
            return hit.value();
        }
        if (readLocks.size() >= READ_CACHE_MAX_ENTRIES) {
            readLocks.clear();
        }
        Object lock = readLocks.computeIfAbsent(key, ignored -> new Object());
        synchronized (lock) {
            long lockedAt = System.currentTimeMillis();
            Versioned<T> again = cache.get(key);
            if (again != null && again.expiresAt() > lockedAt && again.version().equals(version)) {
                return again.value();
            }
            T value = loader.get();
            if (cache.size() >= READ_CACHE_MAX_ENTRIES) {
                cache.clear();
            }
            cache.put(key, new Versioned<>(version, lockedAt + readCacheTtlMillis, value));
            return value;
        }
    }

    private record Versioned<T>(WorkbenchRepository.DataVersion version, long expiresAt, T value) {
    }

    /**
     * 处理相关数据，入参依次为limit 入参。
     *
     * @param limit limit 入参
     *
     * @return 相关数据
     */
    public ActivityFeed activities(String limit) {
        String tenantId = requireTenant();
        int size = parseInt(limit, 6);
        if (size < 1 || size > 20) {
            throw ApiException.badRequest("limit 取值范围为 1-20");
        }
        List<Activity> items = repository.findActivities(tenantId, size).stream()
                .map(this::toActivity)
                .toList();
        return new ActivityFeed(items);
    }

    // ---------------------------------------------------------------- 待办

    public TodoPage listTodos(String type, List<String> statuses, String priority,
                              String sourceAppId, String dueBefore, String keyword, String sort,
                              String page, String size) {
        String tenantId = requireTenant();
        String resolvedType = validate(type, TODO_TYPES, "type", "ALL");
        List<String> resolvedStatuses = statuses(statuses);
        String resolvedPriority = validate(priority, TODO_PRIORITIES, "priority", "ALL");
        String resolvedSort = validate(sort, TODO_SORTS, "sort", "SUBMITTED_DESC");
        Instant due = parseInstant(dueBefore, "dueBefore");
        int currentPage = page(page);
        int pageSize = size(size);
        int offset = (currentPage - 1) * pageSize;

        List<Todo> items = repository.findTodos(tenantId, resolvedType, resolvedStatuses,
                        resolvedPriority, sourceAppId, due, keyword, resolvedSort, pageSize, offset)
                .stream()
                .map(this::toTodo)
                .toList();
        WorkbenchRepository.DataVersion version = repository.dataVersion(tenantId);
        String statusKey = String.join(",", resolvedStatuses);
        int total = cached(todoTotalCache,
                "todos:" + tenantId + '|' + resolvedType + '|' + statusKey + '|'
                        + resolvedPriority + '|' + (sourceAppId == null ? "" : sourceAppId)
                        + '|' + (keyword == null ? "" : keyword),
                version, () -> repository.countTodos(tenantId, resolvedType, resolvedStatuses,
                        resolvedPriority, sourceAppId, due, keyword));
        TodoCounts counts = cached(todoCountsCache, "todoCounts:" + tenantId, version,
                () -> repository.todoCounts(tenantId));
        return new TodoPage(items, total,
                new WorkbenchDtos.PageInfo(currentPage, pageSize, total), pageSize, counts);
    }

    /**
     * 处理待办，入参依次为待办。
     *
     * @param todoId 待办
     *
     * @return 待办
     */
    public Todo todo(String todoId) {
        return toTodo(requireTodo(requireTenant(), todoId));
    }

    /**
     * 处理待办，入参依次为待办。
     *
     * @param todoId 待办
     *
     * @return 待办
     */
    public TodoReadResult readTodo(String todoId) {
        String tenantId = requireTenant();
        requireTodo(tenantId, todoId);
        repository.markTodoRead(tenantId, todoId);
        return new TodoReadResult(todoId, false, repository.countUnreadTodos(tenantId));
    }

    /**
     * 审批通过待办，入参依次为待办、说明。
     *
     * @param todoId 待办
     *
     * @param comment 说明
     *
     * @return 待办
     */
    @Transactional
    public Todo approveTodo(String todoId, String comment) {
        return resolveTodo(todoId, "APPROVED", comment == null ? "" : comment.trim(), true);
    }

    /**
     * 驳回待办，入参依次为待办、变更原因。
     *
     * @param todoId 待办
     *
     * @param reason 变更原因
     *
     * @return 待办
     */
    @Transactional
    public Todo rejectTodo(String todoId, String reason) {
        if (reason == null || reason.isBlank()) {
            throw ApiException.badRequest("驳回原因不能为空");
        }
        return resolveTodo(todoId, "REJECTED", reason.trim(), false);
    }

    private Todo resolveTodo(String todoId, String action, String comment, boolean approve) {
        String tenantId = requireTenant();
        TodoRow row = requireTodo(tenantId, todoId);
        if (!"PENDING".equals(row.status())) {
            throw conflict("该待办已处理，请刷新后重试");
        }
        String operator = TenantContext.userName() == null
                ? TenantContext.userId() : TenantContext.userName();
        String currentUserId = TenantContext.userId();
        if (row.approverId() != null && !row.approverId().isBlank()
                && !row.approverId().equals(currentUserId)) {
            throw ApiException.forbidden("该待办当前审批人为 "
                    + (row.approverName() == null ? row.approverId() : row.approverName())
                    + "，无权处理");
        }
        Instant now = Instant.now();
        if (!repository.resolveTodo(tenantId, todoId, action, operator, comment, now)) {
            throw conflict("该待办已处理，请刷新后重试");
        }

        String actionLabel = approve ? "通过" : "驳回";
        repository.insertMessageIfAbsent(new MessageRow(
                clip("msg_todo_" + todoId, 64), tenantId, "APPROVAL",
                "待办「" + row.title() + "」已" + actionLabel,
                operator + " 已" + actionLabel + "待办「" + row.title() + "」"
                        + (comment.isBlank() ? "。" : "，意见：" + comment + "。"),
                approve ? "NORMAL" : "HIGH", false, "/workbench/todos", now));
        repository.insertActivityIfAbsent(new ActivityRow(
                clip("act_todo_" + todoId, 64), tenantId, row.sourceAppId(), row.sourceAppName(),
                operator, actionLabel + "待办 " + row.title(),
                row.businessNo() == null ? todoId : row.businessNo(), now));

        if ("EXPENSE_APPROVAL".equals(row.type()) && row.businessId() != null) {
            publishExpenseResolution(tenantId, row, action, operator, comment, now);
        }

        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(), operator,
                TenantContext.clientId(), approve ? "WORKBENCH_TODO_APPROVE" : "WORKBENCH_TODO_REJECT",
                "wb_todo", todoId, "SUCCESS",
                actionLabel + "待办 " + row.title() + (comment.isBlank() ? "" : "，意见：" + comment),
                null, null, now));

        return toTodo(new TodoRow(row.id(), row.tenantId(), row.type(), row.title(), action,
                row.priority(), false, row.sourceAppId(), row.sourceAppName(), row.applicant(),
                row.department(), row.amount(), row.currency(), row.businessId(), row.businessNo(),
                row.category(), row.submittedAt(), row.dueAt(), row.summary(), now, action,
                operator, comment, row.approverId(), row.approverName(), row.approverSource(),
                row.sourceKey(), row.assigneeType(), row.assigneeId(), row.orgId(), row.orgPath(),
                row.link(), row.actionsJson(), row.version(), row.claimedBy()));
    }

    private void publishExpenseResolution(String tenantId, TodoRow row, String action,
                                          String operator, String comment, Instant now) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("todoId", row.id());
        payload.put("reportId", row.businessId());
        payload.put("reportNo", row.businessNo());
        payload.put("tenantId", tenantId);
        payload.put("action", action);
        payload.put("operator", operator);
        payload.put("comment", comment);
        payload.put("resolvedAt", now.toString());
        eventPublisher.publish(TODO_RESOLVED_TOPIC, TODO_RESOLVED_TOPIC, payload);
    }

    // ---------------------------------------------------------------- 消息

    public MessagePage listMessages(String category, String status, String keyword,
                                    String page, String size) {
        String tenantId = requireTenant();
        String resolvedCategory = validate(category, MESSAGE_CATEGORIES, "category", "ALL");
        String resolvedStatus = validate(status, MESSAGE_STATUSES, "status", "ALL");
        int currentPage = page(page);
        int pageSize = size(size);
        int offset = (currentPage - 1) * pageSize;

        List<Message> items = repository.findMessages(tenantId, resolvedCategory, resolvedStatus,
                        keyword, pageSize, offset).stream()
                .map(this::toMessage)
                .toList();
        // 总数同样按版本缓存；列表本身始终实时（走索引 + 分页）
        WorkbenchRepository.DataVersion version = repository.dataVersion(tenantId);
        int total = cached(messageTotalCache,
                "messages:" + tenantId + '|' + resolvedCategory + '|' + resolvedStatus
                        + '|' + (keyword == null ? "" : keyword),
                version, () -> repository.countMessages(tenantId, resolvedCategory, resolvedStatus,
                        keyword));
        MessageCounts counts = cached(messageCountsCache, "messageCounts:" + tenantId, version,
                () -> repository.messageCounts(tenantId));
        return new MessagePage(items, total, new WorkbenchDtos.PageInfo(currentPage, pageSize, total),
                pageSize, counts, counts.unread());
    }

    /**
     * 处理消息，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 消息
     */
    public MessageReadResult readMessage(String messageId) {
        String tenantId = requireTenant();
        repository.findMessage(tenantId, messageId)
                .orElseThrow(() -> ApiException.notFound("消息不存在：" + messageId));
        repository.markMessageRead(tenantId, messageId);
        return new MessageReadResult(messageId, messageId, true, Instant.now().toString(),
                repository.countUnreadMessages(tenantId));
    }

    /**
     * 处理相关数据，入参依次为分类。
     *
     * @param category 分类
     *
     * @return 相关数据
     */
    public ReadAllResult readAllMessages(String category) {
        String tenantId = requireTenant();
        String resolvedCategory = validate(category, MESSAGE_CATEGORIES, "category", "ALL");
        int updated = repository.markAllMessagesRead(tenantId, resolvedCategory);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "WORKBENCH_MESSAGE_READ_ALL",
                "wb_message", null, "SUCCESS",
                "消息全部已读，分类=" + resolvedCategory + "，影响 " + updated + " 条",
                null, null, Instant.now()));
        return new ReadAllResult(repository.countUnreadMessages(tenantId));
    }

    // ---------------------------------------------------------------- 应用

    /**
     * 处理相关数据，入参依次为检索关键字。
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public AppCatalog apps(String keyword) {
        String tenantId = requireTenant();
        Optional<List<String>> units = entitlementClient.units(tenantId);
        List<App> items = repository.findApps(tenantId, keyword).stream()
                .filter(row -> units.isEmpty() || row.unitCode() == null
                        || units.get().contains(row.unitCode()))
                .map(this::toApp)
                .toList();
        List<App> subscribed = items.stream()
                .filter(app -> "SUBSCRIBED".equals(app.subscription()))
                .toList();
        List<App> available = items.stream()
                .filter(app -> !"SUBSCRIBED".equals(app.subscription()))
                .toList();
        List<App> recent = subscribed.stream()
                .filter(app -> app.lastUsedAt() != null)
                .sorted((a, b) -> b.lastUsedAt().compareTo(a.lastUsedAt()))
                .limit(3)
                .toList();
        return new AppCatalog(items, subscribed, available, recent,
                subscribed.size(), available.size());
    }

    /**
     * 处理相关数据，入参依次为应用。
     *
     * @param appId 应用
     *
     * @return 相关数据
     */
    public App subscribe(String appId) {
        String tenantId = requireTenant();
        AppRow app = requireApp(tenantId, appId);
        entitlementClient.units(tenantId).ifPresent(units -> {
            if (app.unitCode() != null && !units.contains(app.unitCode())) {
                throw new ApiException("FL110602", "订阅未包含应用所需单元：" + app.unitCode(),
                        HttpStatus.FORBIDDEN);
            }
        });
        if (app.subscribed()) {
            throw conflict("该应用已订阅");
        }
        try {
            repository.insertSubscription(tenantId, appId, true);
        } catch (DuplicateKeyException ex) {
            throw conflict("该应用已订阅");
        }
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "WORKBENCH_APP_SUBSCRIBE",
                "wb_app_subscription", appId, "SUCCESS",
                "订阅开通应用「" + app.name() + "」（P1 mock 开通记录）", null, null, Instant.now()));
        return toApp(requireApp(tenantId, appId));
    }

    /**
     * 处理相关数据，入参依次为应用。
     *
     * @param appId 应用
     *
     * @return 相关数据
     */
    public LaunchResult launch(String appId) {
        String tenantId = requireTenant();
        AppRow app = requireApp(tenantId, appId);
        entitlementClient.units(tenantId).ifPresent(units -> {
            if (app.unitCode() != null && !units.contains(app.unitCode())) {
                throw new ApiException("FL110602", "订阅未包含应用所需单元：" + app.unitCode(),
                        HttpStatus.FORBIDDEN);
            }
        });
        if (!app.subscribed()) {
            throw ApiException.forbidden("应用尚未订阅，请先订阅");
        }
        if (!"READY".equals(app.availability())
                || app.entryPath() == null || app.entryPath().isBlank()) {
            throw ApiException.forbidden("应用即将上线，当前版本暂不支持启动");
        }
        repository.touchAppUsage(tenantId, appId);
        return new LaunchResult(appId, app.entryPath());
    }

    // ---------------------------------------------------------------- 内部

    private TodoRow requireTodo(String tenantId, String todoId) {
        return repository.findTodo(tenantId, todoId)
                .orElseThrow(() -> ApiException.notFound("待办不存在或已被撤回：" + todoId));
    }

    private AppRow requireApp(String tenantId, String appId) {
        return repository.findApp(tenantId, appId)
                .orElseThrow(() -> ApiException.notFound("应用不存在：" + appId));
    }

    private static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return tenantId;
    }

    private static String validate(String value, Set<String> allowed, String field, String fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String resolved = value.trim().toUpperCase();
        if (!allowed.contains(resolved)) {
            throw ApiException.badRequest(field + " 取值非法：" + value);
        }
        return resolved;
    }

    /**
     * 状态过滤：ALL/空=不过滤；DONE 同时包含历史 APPROVED/REJECTED，保证新旧数据在契约视图一致。
     */
    private static List<String> statuses(List<String> values) {
        if (values == null || values.isEmpty()) {
            return List.of();
        }
        List<String> resolved = new ArrayList<>();
        for (String value : values) {
            if (value == null || value.isBlank()) {
                continue;
            }
            for (String part : value.split(",")) {
                String item = part.trim().toUpperCase();
                if (item.isEmpty()) {
                    continue;
                }
                if (!TODO_STATUSES.contains(item)) {
                    throw ApiException.badRequest("status 取值非法：" + part);
                }
                if ("ALL".equals(item)) {
                    return List.of();
                }
                if ("DONE".equals(item)) {
                    resolved.add("DONE");
                    resolved.add("APPROVED");
                    resolved.add("REJECTED");
                } else {
                    resolved.add(item);
                }
            }
        }
        return resolved.stream().distinct().toList();
    }

    private static Instant parseInstant(String value, String field) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (RuntimeException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 时间：" + value);
        }
    }

    private static int page(String value) {
        int page = parseInt(value, 1);
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    private static int size(String value) {
        int size = parseInt(value, 20);
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    private static int parseInt(String value, int fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("分页参数必须为整数：" + value);
        }
    }

    private static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    private static String clip(String value, int max) {
        return value.length() <= max ? value : value.substring(0, max);
    }

    private Todo toTodo(TodoRow row) {
        return new Todo(row.id(), row.title(), row.type(), row.status(), row.priority(),
                row.unread(), new SourceApp(row.sourceAppId(), row.sourceAppName()),
                row.applicant(), row.department(), row.amount(), row.currency(),
                iso(row.submittedAt()), iso(row.dueAt()), row.summary(), iso(row.resolvedAt()),
                detail(row),
                row.resolutionAction() == null ? null
                        : new Resolution(row.resolutionAction(), row.resolutionOperator(),
                        row.resolutionComment(), iso(row.resolvedAt())),
                approver(row), row.id(), row.sourceAppId(), row.sourceAppName(),
                actions(row), row.version(), row.link());
    }

    private static Approver approver(TodoRow row) {
        if ((row.approverId() == null || row.approverId().isBlank())
                && (row.approverName() == null || row.approverName().isBlank())) {
            return null;
        }
        return new Approver(row.approverId(), row.approverName(), row.approverSource());
    }

    private TodoDetail detail(TodoRow row) {
        List<DetailField> fields = new ArrayList<>();
        if (row.businessNo() != null) {
            fields.add(new DetailField("报销单号", row.businessNo()));
        }
        if (row.category() != null) {
            fields.add(new DetailField("业务类型",
                    CATEGORY_LABELS.getOrDefault(row.category(), row.category())));
        }
        fields.add(new DetailField("申请人", row.applicant()));
        if (row.department() != null && !row.department().isBlank()) {
            fields.add(new DetailField("部门", row.department()));
        }
        fields.add(new DetailField("来源应用", row.sourceAppName()));
        if (row.approverName() != null && !row.approverName().isBlank()) {
            fields.add(new DetailField("审批人", row.approverName()));
        }
        if (row.dueAt() != null) {
            fields.add(new DetailField("处理时限", iso(row.dueAt())));
        }

        List<TimelineNode> timeline = new ArrayList<>();
        timeline.add(new TimelineNode(iso(row.submittedAt()),
                row.applicant() + " 提交" + (row.businessNo() == null ? "事项" : "报销单")
                        + (row.businessNo() == null ? "" : " " + row.businessNo())));
        if (row.resolvedAt() != null) {
            String action = "APPROVED".equals(row.resolutionAction()) ? "通过" : "驳回";
            timeline.add(new TimelineNode(iso(row.resolvedAt()),
                    (row.resolutionOperator() == null ? "审批人" : row.resolutionOperator())
                            + " " + action + "该事项"));
        }
        return new TodoDetail(fields, List.<Attachment>of(), timeline);
    }

    private Message toMessage(MessageRow row) {
        return new Message(row.id(), row.category(), row.title(), row.body(), row.level(),
                row.read(), iso(row.createdAt()), row.link(), row.id(), null, false);
    }

    /** actions_json 由源域下发；历史数据按状态给出默认动作，前端只做渲染与透传。 */
    private static List<String> actions(TodoRow row) {
        if (row.actionsJson() != null && !row.actionsJson().isBlank()) {
            return List.of(row.actionsJson().split(","));
        }
        return switch (row.status() == null ? "" : row.status()) {
            case "PENDING" -> List.of("CLAIM", "TRANSFER", "COMPLETE", "CANCEL", "URGE");
            case "CLAIMED" -> List.of("RELEASE", "TRANSFER", "COMPLETE", "CANCEL", "URGE");
            default -> List.of();
        };
    }

    private App toApp(AppRow row) {
        boolean subscribed = row.subscribed();
        return new App(row.appId(), row.name(), row.brand(), row.domain(), row.description(),
                subscribed ? "SUBSCRIBED" : "NOT_SUBSCRIBED", row.availability(),
                subscribed ? row.entryPath() : null,
                subscribed ? iso(row.lastUsedAt()) : null);
    }

    private Activity toActivity(ActivityRow row) {
        return new Activity(row.id(), row.appId(), row.appName(), row.actor(), row.action(),
                row.objectId(), iso(row.occurredAt()));
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    /**
     * 首页“待办处理时限”默认按提交后 48 小时计算，供事件驱动生成的待办使用。
     */
    public static Instant defaultDueAt(Instant submittedAt) {
        return submittedAt == null ? null : submittedAt.plus(Duration.ofHours(48));
    }
}

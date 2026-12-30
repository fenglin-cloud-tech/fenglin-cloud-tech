package com.fenglin.cloud.workbench.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.workbench.dao.TodoProjectionRepository;
import com.fenglin.cloud.workbench.dao.TodoProjectionRepository.TodoRow;
import com.fenglin.cloud.workbench.dto.UnifiedTodoDtos;

/**
 * 统一待办状态机（设计 03 §7）：
 * PENDING → CLAIMED → DONE；PENDING/CLAIMED → CANCELLED / EXPIRED；RELEASE/TRANSFER 辅助。
 *
 * <p>完成类动作必须源域回调成功后才落 DONE；状态更新带 version 乐观锁，
 * 同一待办并发点击只有一个成功，其余返回 409 FL160101。</p>
 */
@Service
public class TodoStateMachineService {

    private static final Logger log = LoggerFactory.getLogger(TodoStateMachineService.class);
    private static final Set<String> STATUSES = Set.of("PENDING", "CLAIMED", "DONE", "CANCELLED",
            "EXPIRED", "APPROVED", "REJECTED");
    private static final Set<String> TERMINAL = Set.of("DONE", "CANCELLED", "EXPIRED",
            "APPROVED", "REJECTED");
    private static final Set<String> PRIORITIES = Set.of("URGENT", "HIGH", "MEDIUM", "NORMAL", "LOW");
    private static final Set<String> ACTIONS = Set.of("CLAIM", "RELEASE", "TRANSFER", "URGE",
            "COMPLETE", "CANCEL");
    private static final Set<String> ASSIGNEE_TYPES = Set.of("USER", "ROLE", "ORG");

    private final TodoProjectionRepository repository;
    private final TodoSourceCallbackClient callbackClient;
    private final WorkbenchIdempotencyStore idempotencyStore;
    private final DomainEventPublisher eventPublisher;
    private final ObjectMapper objectMapper;

    public TodoStateMachineService(TodoProjectionRepository repository,
                                   TodoSourceCallbackClient callbackClient,
                                   WorkbenchIdempotencyStore idempotencyStore,
                                   DomainEventPublisher eventPublisher, ObjectMapper objectMapper) {
        this.repository = repository;
        this.callbackClient = callbackClient;
        this.idempotencyStore = idempotencyStore;
        this.eventPublisher = eventPublisher;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- 来源投影

    /**
     * 保存相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public UnifiedTodoDtos.TodoView upsert(UnifiedTodoDtos.Upsert request) {
        String tenantId = requireTenant();
        validate(request);
        String sourceKey = blank(request.sourceKey()) ? request.businessId() : request.sourceKey();
        String todoId = deterministicId(tenantId, request.sourceAppId(), sourceKey);
        TodoRow existing = repository.findBySource(tenantId, request.sourceAppId(), sourceKey)
                .orElse(null);
        int version = request.version() == null ? 1 : request.version();
        if (existing != null) {
            if (version < existing.version()) {
                throw new ApiException("FL160103",
                        "待办版本回退已拒绝，当前版本 " + existing.version(),
                        HttpStatus.CONFLICT);
            }
            if (version == existing.version()) {
                // 同一版本重复投影：幂等返回，不产生第二条待办
                return view(existing);
            }
        }
        Instant now = Instant.now();
        String status = request.status() == null ? "PENDING"
                : request.status().trim().toUpperCase(Locale.ROOT);
        boolean terminal = TERMINAL.contains(status);
        Instant submittedAt = request.submittedAt() == null ? now : request.submittedAt();
        Instant slaDueAt = parseInstant(request.slaDueAt(), request.dueAt());
        String orgId = blank(request.orgId())
                ? first(request.dataScope() == null ? null : request.dataScope().orgIds())
                : request.orgId();
        List<String> actions = request.actions() == null || request.actions().isEmpty()
                ? defaultActions(status) : request.actions();
        TodoRow row = new TodoRow(
                existing == null ? todoId : existing.id(),
                tenantId,
                request.type(),
                request.title(),
                status,
                request.priority() == null ? "MEDIUM"
                        : request.priority().trim().toUpperCase(Locale.ROOT),
                !terminal,
                request.sourceAppId(),
                existing == null ? request.sourceAppId() : existing.sourceAppName(),
                request.applicant(),
                request.amount(),
                request.currency() == null ? "CNY" : request.currency(),
                request.businessId(),
                request.businessNo(),
                request.category(),
                submittedAt,
                request.dueAt(),
                request.summary(),
                request.link(),
                version,
                request.assignee().type().toUpperCase(Locale.ROOT),
                request.assignee().id(),
                orgId,
                request.orgPath(),
                request.dataScope() == null ? null : toJson(request.dataScope()),
                slaDueAt,
                String.join(",", actions),
                sourceKey,
                request.sourceEventId(),
                existing == null ? null : existing.claimedBy(),
                existing == null ? null : existing.claimedAt(),
                terminal ? (existing == null ? now : existing.resolvedAt()) : null,
                terminal ? "SOURCE_SYNC" : null,
                terminal ? "source" : null,
                terminal ? "来源系统同步终态" : null,
                existing == null ? now : existing.createdAt());
        if (existing == null) {
            int inserted = repository.insert(row);
            if (inserted == 0) {
                existing = repository.findBySource(tenantId, request.sourceAppId(), sourceKey)
                        .orElseThrow(() -> new IllegalStateException("并发写入待办失败"));
                if (version < existing.version()) {
                    throw new ApiException("FL160103", "待办版本回退已拒绝", HttpStatus.CONFLICT);
                }
                repository.updateProjection(row);
            }
        } else {
            repository.updateProjection(row);
        }
        TodoRow saved = repository.findBySource(tenantId, request.sourceAppId(), sourceKey)
                .orElseThrow(() -> new IllegalStateException("待办投影读取失败"));
        publish(saved, existing == null ? "created" : "updated");
        return view(saved);
    }

    // ---------------------------------------------------------------- 状态机动作

    @Transactional
    public UnifiedTodoDtos.TodoView act(String todoId, UnifiedTodoDtos.ActionRequest request,
                                       String idempotencyKey) {
        String tenantId = requireTenant();
        String user = TenantContext.userId();
        if (user == null || user.isBlank()) {
            throw ApiException.unauthorized("缺少用户上下文");
        }
        String action = request.action() == null ? ""
                : request.action().trim().toUpperCase(Locale.ROOT);
        if (!ACTIONS.contains(action)) {
            throw ApiException.badRequest("action 取值非法：" + request.action());
        }
        var cached = idempotencyStore.find(tenantId, idempotencyKey);
        if (cached.isPresent()) {
            try {
                return objectMapper.readValue(cached.get(), UnifiedTodoDtos.TodoView.class);
            } catch (JsonProcessingException ex) {
                // 缓存损坏：重新执行（幂等）


                    log.debug("缓存损坏：重新执行（幂等）", ex);

                }
        }
        TodoRow row = repository.lockById(tenantId, todoId)
                .orElseThrow(() -> ApiException.notFound("待办不存在：" + todoId));
        ensureVisible(row, user);
        Instant now = Instant.now();
        switch (action) {
            case "CLAIM" -> {
                requireStatus(row, "PENDING");
                if (row.claimedBy() != null && !row.claimedBy().isBlank()
                        && !row.claimedBy().equals(user)) {
                    throw conflict("待办已被 " + row.claimedBy() + " 认领");
                }
                if (!assigneeMatches(row, user, TenantContext.roles())) {
                    throw conflict("当前用户不是该待办处理人");
                }
                transition(row, "CLAIMED", user, now, null, null, null, null, null);
            }
            case "RELEASE" -> {
                requireStatus(row, "CLAIMED");
                if (!user.equals(row.claimedBy())) {
                    throw conflict("只有认领人本人可以释放待办");
                }
                transition(row, "PENDING", null, null, null, null, null, null, null);
            }
            case "TRANSFER" -> {
                if (request.assigneeId() == null || request.assigneeId().isBlank()) {
                    throw ApiException.badRequest("转办必须指定 assigneeId");
                }
                requireActive(row);
                transition(row, "PENDING", null, null, null, null, null, "USER",
                        request.assigneeId());
            }
            case "URGE" -> {
                requireActive(row);
                if (repository.countActions(tenantId, todoId, "URGE", now.minus(Duration.ofDays(1)))
                        >= 3) {
                    throw new ApiException("FL160106", "催办过于频繁（每日最多 3 次）",
                            HttpStatus.TOO_MANY_REQUESTS);
                }
                repository.logAction("al_" + UUID.randomUUID().toString().replace("-", ""),
                        tenantId, todoId, "URGE", user, row.status(), row.status(),
                        request.comment());
                publish(row, "urged");
                return view(repository.findById(tenantId, todoId).orElse(row));
            }
            case "COMPLETE" -> {
                requireActive(row);
                TodoSourceCallbackClient.Result result = callbackClient.complete(row, "COMPLETE",
                        request.comment(), request.resolution());
                if (!result.ok()) {
                    throw new ApiException("FL160104",
                            "源域回调失败，待办状态未变更：" + result.message(),
                            HttpStatus.FAILED_DEPENDENCY);
                }
                String resolutionAction = request.resolution() == null ? "COMPLETE"
                        : String.valueOf(request.resolution().getOrDefault("action", "COMPLETE"));
                transition(row, "DONE", row.claimedBy(), row.claimedAt(), resolutionAction, user,
                        request.comment(), null, null);
            }
            case "CANCEL" -> {
                requireActive(row);
                transition(row, "CANCELLED", row.claimedBy(), row.claimedAt(), "CANCEL", user,
                        request.comment(), null, null);
            }
            default -> throw ApiException.badRequest("不支持的待办动作：" + action);
        }
        TodoRow saved = repository.findById(tenantId, todoId)
                .orElseThrow(() -> new IllegalStateException("待办读取失败"));
        repository.logAction("al_" + UUID.randomUUID().toString().replace("-", ""), tenantId,
                todoId, action, user, row.status(), saved.status(), request.comment());
        publish(saved, action.toLowerCase(Locale.ROOT));
        UnifiedTodoDtos.TodoView result = view(saved);
        idempotencyStore.save(tenantId, idempotencyKey, "todo-action", toJson(result));
        return result;
    }

    /** 源域终态同步：CANCELLED/EXPIRED/DONE，版本严格单调。 */
    @Transactional
    public UnifiedTodoDtos.TodoView syncStatus(String todoId, UnifiedTodoDtos.SyncRequest request) {
        String tenantId = requireTenant();
        String target = request.status() == null ? ""
                : request.status().trim().toUpperCase(Locale.ROOT);
        if (!Set.of("DONE", "CANCELLED", "EXPIRED").contains(target)) {
            throw ApiException.badRequest("status 仅支持 DONE/CANCELLED/EXPIRED");
        }
        if (request.version() == null) {
            throw ApiException.badRequest("version 不能为空");
        }
        TodoRow row = repository.lockById(tenantId, todoId)
                .orElseThrow(() -> ApiException.notFound("待办不存在：" + todoId));
        if (request.version() < row.version()) {
            throw new ApiException("FL160103",
                    "待办版本回退已拒绝，当前版本 " + row.version(), HttpStatus.CONFLICT);
        }
        if (mappedStatus(row.status()).equals(target)) {
            return view(row);
        }
        int updated = repository.transition(tenantId, todoId, row.version(), target,
                row.claimedBy(), row.claimedAt(),
                request.resolutionAction() == null ? "SOURCE_SYNC" : request.resolutionAction(),
                TenantContext.userId(), request.resolutionComment(), Instant.now(), null, null);
        if (updated == 0) {
            throw conflict("待办状态已变更，请刷新后重试");
        }
        repository.logAction("al_" + UUID.randomUUID().toString().replace("-", ""), tenantId,
                todoId, "SOURCE_SYNC", TenantContext.userId(), row.status(), target,
                request.resolutionComment());
        TodoRow saved = repository.findById(tenantId, todoId).orElse(row);
        publish(saved, "status-synced");
        return view(saved);
    }

    // ---------------------------------------------------------------- 查询

    public UnifiedTodoDtos.TodoPage list(String type, List<String> statuses, String priority,
                                         String sourceAppId, Instant dueBefore, String keyword,
                                         String sort, int page, int size) {
        String tenantId = requireTenant();
        String user = TenantContext.userId();
        List<String> resolvedStatuses = contractStatuses(statuses);
        List<UnifiedTodoDtos.TodoView> items = repository.list(tenantId, user, TenantContext.roles(),
                        currentOrgPath(), resolvedStatuses, type, priority, sourceAppId,
                        dueBefore, keyword, sort, size, (page - 1) * size)
                .stream().map(this::view).toList();
        int total = repository.count(tenantId, user, TenantContext.roles(),
                currentOrgPath(), resolvedStatuses, type, priority, sourceAppId, dueBefore,
                keyword);
        return new UnifiedTodoDtos.TodoPage(items,
                new UnifiedTodoDtos.PageInfo(page, size, total));
    }

    /**
     * 处理明细，入参依次为待办。
     *
     * @param todoId 待办
     *
     * @return 明细
     */
    public UnifiedTodoDtos.TodoDetail detail(String todoId) {
        String tenantId = requireTenant();
        TodoRow row = repository.findById(tenantId, todoId)
                .orElseThrow(() -> ApiException.notFound("待办不存在：" + todoId));
        long overdue = 0;
        if (row.dueAt() != null && !TERMINAL.contains(mappedStatus(row.status()))
                && row.dueAt().isBefore(Instant.now())) {
            overdue = Duration.between(row.dueAt(), Instant.now()).toMinutes();
        }
        return new UnifiedTodoDtos.TodoDetail(view(row), row.link(),
                new UnifiedTodoDtos.Sla(iso(row.slaDueAt() == null ? row.dueAt() : row.slaDueAt()),
                        Math.max(0, overdue)),
                repository.history(tenantId, todoId, 30));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public UnifiedTodoDtos.TodoStats stats() {
        String tenantId = requireTenant();
        int[] values = repository.stats(tenantId, TenantContext.userId(), TenantContext.roles(),
                currentOrgPath());
        return new UnifiedTodoDtos.TodoStats(values[0], values[1], values[2], values[3],
                repository.statsByApp(tenantId, TenantContext.userId(), TenantContext.roles(),
                        currentOrgPath()));
    }

    /**
     * 处理相关数据，入参依次为主键集合。
     *
     * @param ids 主键集合
     *
     * @return 相关数据
     */
    public UnifiedTodoDtos.ReadResult markRead(List<String> ids) {
        String tenantId = requireTenant();
        if (ids != null && ids.size() > 500) {
            throw ApiException.badRequest("一次最多标记 500 条待办");
        }
        return new UnifiedTodoDtos.ReadResult(repository.markRead(tenantId, ids,
                TenantContext.userId(), TenantContext.roles(), currentOrgPath()));
    }

    // ---------------------------------------------------------------- 内部

    private void transition(TodoRow row, String target, String claimedBy, Instant claimedAt,
                            String resolutionAction, String resolutionOperator, String comment,
                            String assigneeType, String assigneeId) {
        Instant resolvedAt = TERMINAL.contains(target) ? Instant.now() : null;
        int updated = repository.transition(row.tenantId(), row.id(), row.version(), target,
                claimedBy, claimedAt, resolutionAction, resolutionOperator, comment, resolvedAt,
                assigneeType, assigneeId);
        if (updated == 0) {
            throw conflict("待办状态已变更，请刷新后重试");
        }
    }

    private void ensureVisible(TodoRow row, String user) {
        if (user == null || user.isBlank()) {
            throw ApiException.unauthorized("缺少用户上下文");
        }
        boolean visible = row.assigneeId() == null || row.assigneeId().isBlank()
                || assigneeMatches(row, user, TenantContext.roles());
        String orgPath = currentOrgPath();
        if (!visible && orgPath != null && row.orgPath() != null
                && row.orgPath().startsWith(orgPath)) {
            visible = true;
        }
        if (!visible) {
            // 不暴露“存在但无权”，统一按不存在处理，避免越权探测
            throw ApiException.notFound("待办不存在：" + row.id());
        }
    }

    private static boolean assigneeMatches(TodoRow row, String user, Set<String> roles) {
        String type = row.assigneeType() == null ? "" : row.assigneeType();
        return switch (type) {
            case "USER" -> user.equals(row.assigneeId());
            case "ROLE" -> roles != null && roles.contains(row.assigneeId());
            case "ORG" -> currentOrgPath() != null && row.orgPath() != null
                    && row.orgPath().startsWith(currentOrgPath());
            default -> true;
        };
    }

    private static void requireStatus(TodoRow row, String expected) {
        if (!expected.equals(mappedStatus(row.status()))) {
            if (TERMINAL.contains(mappedStatus(row.status()))) {
                throw new ApiException("FL160102", "待办已结束，不能继续操作", HttpStatus.CONFLICT);
            }
            throw conflict("当前状态 " + mappedStatus(row.status()) + " 不允许该操作");
        }
    }

    private static void requireActive(TodoRow row) {
        if (TERMINAL.contains(mappedStatus(row.status()))) {
            throw new ApiException("FL160102", "待办已结束，不能继续操作", HttpStatus.CONFLICT);
        }
    }

    private static ApiException conflict(String message) {
        return new ApiException("FL160101", message, HttpStatus.CONFLICT);
    }

    private UnifiedTodoDtos.TodoView view(TodoRow row) {
        return new UnifiedTodoDtos.TodoView(row.id(), row.type(), row.title(),
                mappedStatus(row.status()), row.priority(), row.unread(), row.sourceAppId(),
                row.sourceAppName(), row.applicant(), row.amount(), row.currency(),
                row.businessId(), row.businessNo(), row.category(), iso(row.submittedAt()),
                iso(row.dueAt()), row.summary(), actions(row), row.version());
    }

    private static List<String> actions(TodoRow row) {
        if (row.actionsJson() != null && !row.actionsJson().isBlank()) {
            return List.of(row.actionsJson().split(","));
        }
        return defaultActions(mappedStatus(row.status()));
    }

    private static List<String> defaultActions(String status) {
        return switch (mappedStatus(status)) {
            case "PENDING" -> List.of("CLAIM", "TRANSFER", "COMPLETE", "CANCEL", "URGE");
            case "CLAIMED" -> List.of("RELEASE", "TRANSFER", "COMPLETE", "CANCEL", "URGE");
            default -> List.of();
        };
    }

    private static String mappedStatus(String status) {
        if ("APPROVED".equals(status) || "REJECTED".equals(status)) {
            return "DONE";
        }
        return status;
    }

    private static List<String> contractStatuses(List<String> statuses) {
        if (statuses == null || statuses.isEmpty()) {
            return List.of();
        }
        List<String> resolved = new ArrayList<>();
        for (String raw : statuses) {
            for (String part : raw.split(",")) {
                String status = part.trim().toUpperCase(Locale.ROOT);
                if (status.isEmpty() || "ALL".equals(status)) {
                    return List.of();
                }
                if ("DONE".equals(status)) {
                    resolved.addAll(List.of("DONE", "APPROVED", "REJECTED"));
                } else {
                    resolved.add(status);
                }
            }
        }
        return resolved.stream().distinct().toList();
    }

    private static void validate(UnifiedTodoDtos.Upsert request) {
        if (request.sourceAppId() == null || request.sourceAppId().isBlank()
                || request.sourceAppId().length() > 32) {
            throw ApiException.badRequest("sourceAppId 必填且不超过 32 字符");
        }
        if (request.businessId() == null || request.businessId().isBlank()) {
            throw ApiException.badRequest("businessId 不能为空");
        }
        if (request.type() == null || request.type().isBlank()) {
            throw ApiException.badRequest("type 不能为空");
        }
        if (request.title() == null || request.title().isBlank()
                || request.title().length() > 200) {
            throw ApiException.badRequest("title 必填且不超过 200 字符");
        }
        if (request.status() != null && !STATUSES.contains(request.status().toUpperCase(Locale.ROOT))) {
            throw ApiException.badRequest("status 取值非法：" + request.status());
        }
        if (request.priority() != null
                && !PRIORITIES.contains(request.priority().toUpperCase(Locale.ROOT))) {
            throw ApiException.badRequest("priority 取值非法：" + request.priority());
        }
        if (request.version() != null && request.version() < 1) {
            throw ApiException.badRequest("version 必须大于等于 1");
        }
        if (request.assignee() == null || request.assignee().id() == null
                || request.assignee().id().isBlank()) {
            throw ApiException.badRequest("assignee 必填");
        }
        if (!ASSIGNEE_TYPES.contains(request.assignee().type() == null ? ""
                : request.assignee().type().toUpperCase(Locale.ROOT))) {
            throw ApiException.badRequest("assignee.type 仅支持 USER/ROLE/ORG");
        }
    }

    private static String deterministicId(String tenantId, String sourceAppId, String sourceKey) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((tenantId + '|' + sourceAppId + '|' + sourceKey)
                    .getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte value : hash) {
                hex.append(String.format("%02x", value));
            }
            return "td_" + hex.substring(0, 24);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("待办 ID 生成失败", ex);
        }
    }

    private void publish(TodoRow row, String action) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("todoId", row.id());
            payload.put("tenantId", row.tenantId());
            payload.put("sourceAppId", row.sourceAppId());
            payload.put("businessId", row.businessId());
            payload.put("status", mappedStatus(row.status()));
            payload.put("version", row.version());
            payload.put("action", action);
            eventPublisher.publish("fl.workbench.todo.changed.v1",
                    "fl.workbench.todo.changed.v1", payload);
        } catch (RuntimeException ex) {
            log.debug("待办变更事件发送失败（不影响主流程）", ex);
        }
    }

    /** 组织路径由网关受信头注入，不落令牌，避免组织调整需要重新签发令牌。 */
    private static String currentOrgPath() {
        var attributes = (ServletRequestAttributes)
                RequestContextHolder.getRequestAttributes();
        return attributes == null ? null
                : attributes.getRequest().getHeader("X-FL-Org-Path");
    }

    private static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return tenantId;
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String first(List<String> values) {
        return values == null || values.isEmpty() ? null : values.get(0);
    }

    private static Instant parseInstant(String value, Instant fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Instant.parse(value);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("时间格式非法：" + value);
        }
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}

package com.fenglin.cloud.workbench.service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.workbench.dao.MessageCenterRepository;
import com.fenglin.cloud.workbench.dao.MessageCenterRepository.MessageViewRow;
import com.fenglin.cloud.workbench.dto.WorkbenchDtos;

/**
 * 消息中心（设计 03 §8）：投递去重、用户维度已读/归档、订阅偏好与频控。
 *
 * <p>本期渠道适配器只落 INBOX 与回执（PENDING），EMAIL/SMS/IM/PUSH 的真实发送由
 * {@code wb_message_receipt} 驱动的外发任务接入；不引入额外外部依赖。</p>
 */
@Service
public class MessageCenterService {

    private static final Set<String> CATEGORIES = Set.of("APPROVAL", "SYSTEM", "ALERT", "BUSINESS",
            "MARKETING");
    private static final Set<String> LEVELS = Set.of("INFO", "WARN", "ERROR");
    private static final Set<String> CHANNELS = Set.of("INBOX", "EMAIL", "SMS", "IM", "PUSH");
    private static final String DEFAULT_PREFERENCES = """
            {"channels":{"INBOX":true,"EMAIL":true,"SMS":false,"IM":true,"PUSH":true},
             "quietHours":{"enabled":false,"start":"22:00","end":"08:00","timezone":"Asia/Shanghai"},
             "digest":{"enabled":false,"frequency":"DAILY"}}
            """;

    private final MessageCenterRepository repository;
    private final ObjectMapper objectMapper;

    public MessageCenterService(MessageCenterRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    public WorkbenchDtos.MessagePage list(List<String> categories, String status, String level,
                                          Boolean unreadOnly, Boolean archived, String keyword,
                                          String page, String size) {
        String tenantId = requireTenant();
        String userId = requireUser();
        List<String> resolvedCategories = categories == null ? List.of()
                : categories.stream().flatMap(item -> Arrays.stream(item.split(",")))
                .map(String::trim).filter(item -> !item.isEmpty())
                .map(item -> item.toUpperCase(Locale.ROOT)).toList();
        int currentPage = Math.max(1, parseInt(page, 1));
        int pageSize = Math.min(100, Math.max(1, parseInt(size, 20)));
        List<WorkbenchDtos.Message> items = repository.list(tenantId, userId, resolvedCategories,
                        status, level, unreadOnly, archived, keyword, pageSize,
                        (currentPage - 1) * pageSize)
                .stream().map(this::message).toList();
        int total = repository.count(tenantId, userId, resolvedCategories, status, level,
                unreadOnly, archived, keyword);
        Map<String, Object> counts = repository.counts(tenantId, userId);
        Map<String, Integer> byCategory = new LinkedHashMap<>();
        byCategory.put("APPROVAL", intValue(counts.get("approval")));
        byCategory.put("SYSTEM", intValue(counts.get("system")));
        byCategory.put("BUSINESS", intValue(counts.get("business")));
        WorkbenchDtos.MessageCounts messageCounts = new WorkbenchDtos.MessageCounts(
                intValue(counts.get("total")), intValue(counts.get("unread")), byCategory);
        return new WorkbenchDtos.MessagePage(items, total,
                new WorkbenchDtos.PageInfo(currentPage, pageSize, total), pageSize, messageCounts,
                messageCounts.unread());
    }

    /**
     * 处理明细，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 明细
     */
    public WorkbenchDtos.Message detail(String messageId) {
        String tenantId = requireTenant();
        String userId = requireUser();
        MessageViewRow row = repository.find(tenantId, messageId, userId)
                .orElseThrow(() -> ApiException.notFound("消息不存在：" + messageId));
        repository.markRead(tenantId, messageId, userId);
        MessageViewRow read = repository.find(tenantId, messageId, userId).orElse(row);
        return message(read);
    }

    /**
     * 处理相关数据，入参依次为消息。
     *
     * @param messageId 消息
     *
     * @return 相关数据
     */
    @Transactional
    public WorkbenchDtos.MessageReadResult read(String messageId) {
        String tenantId = requireTenant();
        String userId = requireUser();
        repository.find(tenantId, messageId, userId)
                .orElseThrow(() -> ApiException.notFound("消息不存在：" + messageId));
        repository.markRead(tenantId, messageId, userId);
        return new WorkbenchDtos.MessageReadResult(messageId, messageId, true,
                Instant.now().toString(), intValue(repository.counts(tenantId, userId).get("unread")));
    }

    /**
     * 处理相关数据，入参依次为分类。
     *
     * @param category 分类
     *
     * @return 相关数据
     */
    public WorkbenchDtos.MessageReadResult readAll(String category) {
        String tenantId = requireTenant();
        String userId = requireUser();
        repository.readAll(tenantId, userId, category);
        return new WorkbenchDtos.MessageReadResult(null, null, true, Instant.now().toString(),
                intValue(repository.counts(tenantId, userId).get("unread")));
    }

    /**
     * 归档相关数据，入参依次为消息、archived 入参。
     *
     * @param messageId 消息
     *
     * @param archived archived 入参
     *
     * @return 相关数据
     */
    public WorkbenchDtos.Message archive(String messageId, boolean archived) {
        String tenantId = requireTenant();
        String userId = requireUser();
        if (!repository.archive(tenantId, messageId, userId, archived)) {
            throw ApiException.notFound("消息不存在：" + messageId);
        }
        return message(repository.find(tenantId, messageId, userId)
                .orElseThrow(() -> ApiException.notFound("消息不存在：" + messageId)));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public Map<String, Object> preferences() {
        String tenantId = requireTenant();
        String userId = requireUser();
        String json = repository.findPreference(tenantId, userId).orElse(DEFAULT_PREFERENCES);
        try {
            return objectMapper.readValue(json, new com.fasterxml.jackson.core.type
                    .TypeReference<Map<String, Object>>() {
            });
        } catch (JsonProcessingException ex) {
            return objectMapper.convertValue(readTree(DEFAULT_PREFERENCES), Map.class);
        }
    }

    /**
     * 保存相关数据，入参依次为preferences 入参。
     *
     * @param preferences preferences 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> savePreferences(Map<String, Object> preferences) {
        String tenantId = requireTenant();
        String userId = requireUser();
        if (preferences == null) {
            throw ApiException.badRequest("偏好不能为空");
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(preferences);
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("偏好序列化失败");
        }
        if (json.length() > 4000) {
            throw ApiException.badRequest("偏好配置过大");
        }
        repository.savePreference(tenantId, userId, json);
        return preferences;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MessageCreateResult create(MessageCreate request) {
        String tenantId = requireTenant();
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String category = upper(request.category(), "SYSTEM");
        if (!CATEGORIES.contains(category)) {
            throw ApiException.badRequest("category 取值非法：" + request.category());
        }
        String level = upper(request.level(), "INFO");
        if (!LEVELS.contains(level)) {
            throw ApiException.badRequest("level 取值非法：" + request.level());
        }
        String title = request.title();
        String body = request.body();
        String templateCode = request.templateCode();
        String templateChannels = null;
        if (templateCode != null && !templateCode.isBlank()) {
            MessageCenterRepository.TemplateRow template = repository.findTemplate(templateCode)
                    .orElseThrow(() -> new ApiException("FL160105", "消息模板不存在：" + templateCode,
                            HttpStatus.UNPROCESSABLE_ENTITY));
            Map<String, String> variables = request.variables() == null ? Map.of()
                    : request.variables();
            String missing = missingVariable(template.variables(), variables);
            if (missing != null) {
                throw new ApiException("FL160105", "消息模板缺少变量：" + missing,
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            title = render(template.titleTemplate(), variables);
            body = render(template.bodyTemplate(), variables);
            templateChannels = template.channels();
            if (request.category() == null || request.category().isBlank()) {
                category = template.category();
            }
            if (request.level() == null || request.level().isBlank()) {
                level = template.level();
            }
        }
        if (title == null || title.isBlank() || title.length() > 200) {
            throw ApiException.badRequest("title 必填且不超过 200 字符");
        }
        if (body == null || body.isBlank() || body.length() > 5000) {
            throw ApiException.badRequest("body 必填且不超过 5000 字符");
        }
        if (request.dedupeKey() != null && !request.dedupeKey().isBlank()) {
            var existing = repository.findDedupe(tenantId, request.dedupeKey(),
                    Instant.now().minus(Duration.ofHours(24)));
            if (existing.isPresent()) {
                MessageViewRow row = repository.findAny(tenantId, existing.get()).orElse(null);
                if (row != null) {
                    return new MessageCreateResult(row.id(), row.category(), row.title(),
                            row.body(), row.level(), row.read(), iso(row.createdAt()),
                            row.link(), iso(row.readAt()));
                }
            }
        }
        Audience audience = request.audience();
        if (audience == null) {
            throw ApiException.badRequest("audience 必填");
        }
        boolean tenantWide = Boolean.TRUE.equals(audience.tenantWide());
        if (!tenantWide && (audience.userId() == null || audience.userId().isBlank())) {
            if ((audience.roleCode() != null && !audience.roleCode().isBlank())
                    || (audience.orgId() != null && !audience.orgId().isBlank())) {
                // 角色/组织成员目录属于 IAM 域，未接入前显式失败而不是静默群发，避免越权扩散
                throw new ApiException("FL160105",
                        "角色/组织收件人需接入 IAM 目录，当前仅支持 userId 或 tenantWide",
                        HttpStatus.UNPROCESSABLE_ENTITY);
            }
            throw ApiException.badRequest("audience 必须指定 userId、roleCode、orgId 或 tenantWide");
        }
        if (!tenantWide && !"ALERT".equals(category)
                && repository.countRecentMessages(tenantId, audience.userId(),
                Instant.now().minus(Duration.ofHours(1))) >= 20) {
            throw new ApiException("FL160106", "消息频率超限（每小时最多 20 条，非告警类）",
                    HttpStatus.TOO_MANY_REQUESTS);
        }
        Set<String> channels = resolveChannels(request.channels(), templateChannels, category,
                tenantId, audience.userId());
        String messageId = "msg_" + UUID.randomUUID().toString().replace("-", "");
        Instant now = Instant.now();
        repository.insertMessage(messageId, tenantId, category, title, body, level, request.link(),
                templateCode, request.dedupeKey(), variablesJson(request.variables()),
                request.sender() == null ? "system" : request.sender(), request.expireAt(), now);
        if (!tenantWide) {
            repository.insertRecipient("mr_" + UUID.randomUUID().toString().replace("-", ""),
                    tenantId, messageId, audience.userId(), String.join(",", channels),
                    channels.contains("INBOX") ? "INBOX" : "");
            for (String channel : channels) {
                if (!"INBOX".equals(channel)) {
                    repository.insertReceipt("rc_" + UUID.randomUUID().toString()
                                    .replace("-", ""), tenantId, messageId, audience.userId(),
                            channel, "PENDING");
                }
            }
        }
        return new MessageCreateResult(messageId, category, title, body, level, false,
                now.toString(), request.link(), null);
    }

    // ---------------------------------------------------------------- 内部

    private Set<String> resolveChannels(List<String> requested, String templateChannels,
                                        String category, String tenantId, String userId) {
        List<String> source = requested != null && !requested.isEmpty() ? requested
                : templateChannels != null && !templateChannels.isBlank()
                ? List.of(templateChannels.split(",")) : defaultChannels(category);
        Set<String> channels = new LinkedHashSet<>();
        for (String channel : source) {
            String value = channel == null ? "" : channel.trim().toUpperCase(Locale.ROOT);
            if (CHANNELS.contains(value)) {
                channels.add(value);
            }
        }
        channels.add("INBOX");
        JsonNode prefs = readTree(repository.findPreference(tenantId, userId)
                .orElse(DEFAULT_PREFERENCES));
        JsonNode channelPrefs = prefs.path("channels");
        channels.removeIf(channel -> "INBOX".equals(channel) ? false
                : channelPrefs.has(channel) && !channelPrefs.path(channel).asBoolean(true));
        if (!"ALERT".equals(category) && !"SYSTEM".equals(category) && inQuietHours(prefs)) {
            channels.removeIf(channel -> !"INBOX".equals(channel));
        }
        return channels;
    }

    private static List<String> defaultChannels(String category) {
        return switch (category) {
            case "ALERT" -> List.of("INBOX", "EMAIL", "SMS");
            case "SYSTEM" -> List.of("INBOX", "EMAIL");
            case "MARKETING" -> List.of("INBOX");
            default -> List.of("INBOX", "IM");
        };
    }

    private boolean inQuietHours(JsonNode prefs) {
        JsonNode quiet = prefs.path("quietHours");
        if (!quiet.path("enabled").asBoolean(false)) {
            return false;
        }
        try {
            ZoneId zone = ZoneId.of(quiet.path("timezone").asText("Asia/Shanghai"));
            LocalTime now = LocalTime.now(zone);
            LocalTime start = LocalTime.parse(quiet.path("start").asText("22:00"));
            LocalTime end = LocalTime.parse(quiet.path("end").asText("08:00"));
            return start.isAfter(end) ? now.isAfter(start) || now.isBefore(end)
                    : now.isAfter(start) && now.isBefore(end);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static String missingVariable(String variables, Map<String, String> values) {
        if (variables == null || variables.isBlank()) {
            return null;
        }
        for (String variable : variables.split(",")) {
            String name = variable.trim();
            if (!name.isEmpty() && !values.containsKey(name)) {
                return name;
            }
        }
        return null;
    }

    private static String render(String template, Map<String, String> variables) {
        String result = template == null ? "" : template;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            result = result.replace("${" + entry.getKey() + "}",
                    entry.getValue() == null ? "" : entry.getValue());
        }
        return result;
    }

    private WorkbenchDtos.Message message(MessageViewRow row) {
        return new WorkbenchDtos.Message(row.id(), row.category(), row.title(), row.body(),
                row.level(), row.read(), iso(row.createdAt()), row.link(), row.id(),
                iso(row.readAt()), row.archived());
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException ex) {
            return objectMapper.createObjectNode();
        }
    }

    private String variablesJson(Map<String, String> variables) {
        try {
            return variables == null || variables.isEmpty() ? null
                    : objectMapper.writeValueAsString(variables);
        } catch (JsonProcessingException ex) {
            return null;
        }
    }

    private static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文");
        }
        return tenantId;
    }

    private static String requireUser() {
        String userId = TenantContext.userId();
        if (userId == null || userId.isBlank()) {
            throw ApiException.unauthorized("缺少用户上下文");
        }
        return userId;
    }

    private static String upper(String value, String fallback) {
        return value == null || value.isBlank() ? fallback
                : value.trim().toUpperCase(Locale.ROOT);
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    private static int intValue(Object value) {
        return value instanceof Number number ? number.intValue() : 0;
    }

    private static String iso(Instant instant) {
        return instant == null ? null : instant.toString();
    }

    /**
     * 统一工作台记录，作为统一工作台域内部传递的数据载体。
     */
    public record Audience(String userId, String roleCode, String orgId, Boolean tenantWide) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageCreate(String category, String title, String body, String level,
                                String link, Audience audience, List<String> channels,
                                String templateCode, Map<String, String> variables,
                                String dedupeKey, Instant expireAt, String sender) {
    }

    /**
     * 消息记录，作为统一工作台域内部传递的数据载体。
     */
    public record MessageCreateResult(String messageId, String category, String title, String body,
                                      String level, boolean read, String createdAt, String link,
                                      String readAt) {
    }

}

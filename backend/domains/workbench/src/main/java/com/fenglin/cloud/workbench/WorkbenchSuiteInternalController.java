package com.fenglin.cloud.workbench;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 套件安装内部接口：按套件清单物化/停用工作台应用（设计 04 §2.3.1）。
 *
 * <p>只由租户中台通过服务令牌调用；{@code X-FL-Tenant} 与请求体 tenantId 必须一致。
 * 物化按 {@code (tenant_id, app_id)} upsert，重复调用返回 created/updated/skipped 统计。</p>
 */
@Tag(name = "统一工作台 · WorkbenchSuiteInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/workbench/apps", "/api/internal/workbench/apps"})
public class WorkbenchSuiteInternalController {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public WorkbenchSuiteInternalController(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 应用项目记录，作为统一工作台域内部传递的数据载体。
     */
    public record AppItem(String appId, String name, String brand, String domain,
                          String description, String entryPath, String unitCode,
                          boolean required, int sortOrder) {
    }

    /**
     * 统一工作台请求体，字段与契约 schema 一一对应。
     */
    public record MaterializeRequest(String tenantId, String suiteCode, String version,
                                     List<AppItem> apps) {
    }

    /**
     * 统一工作台请求体，字段与契约 schema 一一对应。
     */
    public record DisableRequest(String tenantId, String suiteCode, List<String> appIds,
                                 String reason) {
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/materialize")
    @Transactional
    public ApiResponse<Map<String, Object>> materialize(@Valid @RequestBody MaterializeRequest request) {
        String tenantId = requireTenant(request == null ? null : request.tenantId());
        if (request.suiteCode() == null || request.suiteCode().isBlank()) {
            throw ApiException.badRequest("suiteCode 不能为空");
        }
        if (request.apps() == null || request.apps().isEmpty()) {
            throw ApiException.badRequest("apps 不能为空");
        }
        int created = 0;
        int updated = 0;
        int skipped = 0;
        for (AppItem app : request.apps()) {
            if (app.appId() == null || app.appId().isBlank()) {
                throw ApiException.badRequest("appId 不能为空");
            }
            var rows = jdbc.query("""
                            SELECT name, brand, domain, description, entry_path, sort_order,
                                   unit_code, suite_code, source
                              FROM wb_app WHERE tenant_id = ? AND app_id = ?
                            """,
                    (rs, i) -> new String[]{
                            rs.getString("name"), rs.getString("brand"), rs.getString("domain"),
                            rs.getString("description"), rs.getString("entry_path"),
                            String.valueOf(rs.getInt("sort_order")), rs.getString("unit_code"),
                            rs.getString("suite_code"), rs.getString("source")},
                    tenantId, app.appId());
            boolean changed;
            if (rows.isEmpty()) {
                jdbc.update("""
                                INSERT INTO wb_app (tenant_id, app_id, name, brand, domain,
                                    description, availability, entry_path, sort_order, unit_code,
                                    suite_code, source, created_at)
                                VALUES (?, ?, ?, ?, ?, ?, 'READY', ?, ?, ?, ?, 'SUITE', ?)
                                """,
                        tenantId, app.appId(), text(app.name(), app.appId()),
                        text(app.brand(), "丰麟云枢"), text(app.domain(), "APP"),
                        text(app.description(), app.name()), app.entryPath(), app.sortOrder(),
                        app.unitCode(), request.suiteCode(), Timestamp.from(Instant.now()));
                changed = true;
                created++;
            } else {
                String[] row = rows.get(0);
                changed = !Objects.equals(row[0], text(app.name(), app.appId()))
                        || !Objects.equals(row[1], text(app.brand(), "丰麟云枢"))
                        || !Objects.equals(row[2], text(app.domain(), "APP"))
                        || !Objects.equals(row[3], text(app.description(), app.name()))
                        || !Objects.equals(row[4], app.entryPath())
                        || !row[5].equals(String.valueOf(app.sortOrder()))
                        || !Objects.equals(row[6], app.unitCode())
                        || !Objects.equals(row[7], request.suiteCode())
                        || !"SUITE".equals(row[8]);
                if (changed) {
                    jdbc.update("""
                                    UPDATE wb_app SET name = ?, brand = ?, domain = ?,
                                           description = ?, entry_path = ?, sort_order = ?,
                                           unit_code = ?, suite_code = ?, source = 'SUITE'
                                     WHERE tenant_id = ? AND app_id = ?
                                    """,
                            text(app.name(), app.appId()), text(app.brand(), "丰麟云枢"),
                            text(app.domain(), "APP"), text(app.description(), app.name()),
                            app.entryPath(), app.sortOrder(), app.unitCode(),
                            request.suiteCode(), tenantId, app.appId());
                    updated++;
                } else {
                    skipped++;
                }
            }
            int subscription = jdbc.update("""
                            UPDATE wb_app_subscription
                               SET status = 'SUBSCRIBED', mock_flag = FALSE, source = 'SUITE',
                                   unit_code = ?, suite_code = ?
                             WHERE tenant_id = ? AND app_id = ?
                            """,
                    app.unitCode(), request.suiteCode(), tenantId, app.appId());
            if (subscription == 0) {
                jdbc.update("""
                                INSERT INTO wb_app_subscription (tenant_id, app_id, status,
                                    mock_flag, subscribed_at, last_used_at, source, unit_code,
                                    suite_code)
                                VALUES (?, ?, 'SUBSCRIBED', FALSE, ?, NULL, 'SUITE', ?, ?)
                                """,
                        tenantId, app.appId(), Timestamp.from(Instant.now()),
                        app.unitCode(), request.suiteCode());
            }
        }
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(),
                "WORKBENCH_SUITE_APPS_MATERIALIZE", "wb_app", request.suiteCode(), "SUCCESS",
                "套件应用物化：created=" + created + "，updated=" + updated
                        + "，skipped=" + skipped, null, null, Instant.now()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("skipped", skipped);
        result.put("suiteCode", request.suiteCode());
        return ApiResponse.ok(result);
    }

    /**
     * 停用相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/disable")
    @Transactional
    public ApiResponse<Map<String, Object>> disable(@Valid @RequestBody DisableRequest request) {
        String tenantId = requireTenant(request == null ? null : request.tenantId());
        if (request.appIds() == null || request.appIds().isEmpty()) {
            return ApiResponse.ok(Map.of("disabled", 0));
        }
        String placeholders = String.join(",", request.appIds().stream()
                .map(id -> "?").toList());
        List<Object> params = new ArrayList<>();
        params.addAll(request.appIds());
        params.add(tenantId);
        params.add(request.suiteCode());
        int disabled = jdbc.update("""
                        UPDATE wb_app_subscription SET status = 'DISABLED'
                         WHERE app_id IN (""" + placeholders + """
                        )
                           AND tenant_id = ? AND suite_code = ?
                        """, params.toArray());
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(),
                "WORKBENCH_SUITE_APPS_DISABLE", "wb_app_subscription", request.suiteCode(),
                "SUCCESS", "套件停用应用入口 " + disabled + " 个，原因："
                        + text(request.reason(), "套件卸载"), null, null, Instant.now()));
        return ApiResponse.ok(Map.of("disabled", disabled));
    }

    private static String requireTenant(String bodyTenantId) {
        String contextTenant = TenantContext.tenantId();
        if (bodyTenantId == null || bodyTenantId.isBlank()) {
            throw ApiException.badRequest("tenantId 不能为空");
        }
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(bodyTenantId)) {
            throw ApiException.forbidden("X-FL-Tenant 与请求体 tenantId 不一致");
        }
        return bodyTenantId;
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

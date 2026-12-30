package com.fenglin.cloud.workbench.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 套件应用物化与停用的落库编排（设计 04 §2.3.1）。
 *
 * <p>物化按 {@code (tenant_id, app_id)} upsert 应用目录，并把订阅置为已订阅、来源标记为套件；
 * 停用只改订阅状态，不动应用目录。整批应用要么一起生效、要么一起回滚，
 * 审计事件与业务写入同事务，保证审计不早于数据落库。</p>
 */
@Service
public class WorkbenchSuiteInternalService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    /**
     * 组装物化编排依赖：数据库用于应用目录与订阅的批量读写，审计客户端用于记录套件安装/卸载动作。
     *
     * @param jdbc        JDBC 模板，读写 {@code wb_app} 与 {@code wb_app_subscription}
     * @param auditClient 审计投递入口，写入同事务的审计 Outbox 供审计中心消费
     */
    public WorkbenchSuiteInternalService(JdbcTemplate jdbc, AuditClient auditClient) {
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
     * 按套件清单物化工作台应用与订阅，重复调用按「新建/更新/跳过」统计。
     *
     * @param tenantId 已与调用头 {@code X-FL-Tenant} 校验一致的租户标识，作为应用目录与订阅的写入范围
     * @param request  物化请求体，{@code suiteCode} 与 {@code apps} 必填，每个应用项的
     *                 {@code appId} 必填，名称/品牌/域/描述为空时按约定缺省值补齐
     * @return 物化统计，含 {@code created}、{@code updated}、{@code skipped} 与回显的 {@code suiteCode}
     */
    @Transactional
    public Map<String, Object> materialize(String tenantId, MaterializeRequest request) {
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
        return result;
    }

    /**
     * 停用指定套件下的应用入口订阅，未传应用清单时视为无需停用。
     *
     * @param tenantId 已与调用头 {@code X-FL-Tenant} 校验一致的租户标识，限定被停用订阅的归属
     * @param request  停用请求体，{@code appIds} 为空时直接返回停用 0 个，{@code suiteCode} 限定套件范围
     * @return 停用结果，{@code disabled} 为实际被置为停用状态的订阅数
     */
    @Transactional
    public Map<String, Object> disable(String tenantId, DisableRequest request) {
        if (request.appIds() == null || request.appIds().isEmpty()) {
            return Map.of("disabled", 0);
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
        return Map.of("disabled", disabled);
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}

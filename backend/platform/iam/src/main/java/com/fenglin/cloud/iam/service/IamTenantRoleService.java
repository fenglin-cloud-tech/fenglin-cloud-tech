package com.fenglin.cloud.iam.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 套件角色下发服务（设计 04 §2.3.1、01 §2.2）。
 *
 * <p>GLOBAL 角色模板只做存在性校验，不下发到租户；TENANT 角色写入 {@code iam_tenant_role}
 * 与其权限表，登录/切租户时再与全局角色权限合并。租户角色禁止持有 {@code admin.*} 平台权限，
 * 停用时若仍有成员绑定则置为 {@code ORPHANED} 而不是直接删除，便于审计追溯。</p>
 */
@Service
public class IamTenantRoleService {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    /**
     * 组装套件角色下发依赖：数据库用于角色模板校验与租户角色三表写入，审计客户端记录下发与停用动作。
     *
     * @param jdbc        JDBC 模板，读写 {@code role_permission}、{@code iam_tenant_role} 及其权限/绑定表
     * @param auditClient 审计投递入口，写入同事务的审计 Outbox 供审计中心消费
     */
    public IamTenantRoleService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 套件角色条目，字段与内部契约 schema 一一对应。
     */
    public record RoleItem(String roleCode, String roleName, String roleType,
                           List<String> permissions, Map<String, Object> dataScope) {
    }

    /**
     * 套件角色下发请求体，字段与契约 schema 一一对应。
     */
    public record ApplyRolesRequest(String suiteCode, String version, List<RoleItem> roles) {
    }

    /**
     * 套件角色停用请求体，字段与契约 schema 一一对应。
     */
    public record DisableRolesRequest(String suiteCode) {
    }

    /**
     * 下发套件角色：GLOBAL 角色只校验模板存在，TENANT 角色按角色编码 upsert 并整体替换其权限。
     *
     * @param tenantId 路径上的租户标识，调用前已与调用头 {@code X-FL-Tenant} 校验一致
     * @param request  下发请求体，{@code roles} 必填，每个角色需有 {@code roleCode}，
     *                 {@code roleType} 缺省为 {@code GLOBAL}，{@code dataScope} 序列化后随角色落库
     * @return 下发统计，含新建/更新角色数 {@code created}/{@code updated}、全局角色授予权限数
     *         {@code granted} 与写入的租户角色编码列表 {@code tenantRoles}
     */
    @Transactional
    public Map<String, Object> apply(String tenantId, ApplyRolesRequest request) {
        if (request == null || request.roles() == null) {
            throw ApiException.badRequest("roles 不能为空");
        }
        int created = 0;
        int updated = 0;
        int granted = 0;
        List<String> tenantRoles = new ArrayList<>();
        for (RoleItem role : request.roles()) {
            if (role.roleCode() == null || role.roleCode().isBlank()) {
                throw ApiException.badRequest("roleCode 不能为空");
            }
            String roleType = role.roleType() == null
                    ? "GLOBAL" : role.roleType().toUpperCase(Locale.ROOT);
            List<String> permissions = role.permissions() == null ? List.of() : role.permissions();
            if ("GLOBAL".equals(roleType)) {
                Integer exist = jdbc.queryForObject(
                        "SELECT COUNT(*) FROM role_permission WHERE role = ?",
                        Integer.class, role.roleCode());
                if (exist == null || exist == 0) {
                    throw ApiException.unprocessable("全局角色不存在：" + role.roleCode());
                }
                granted += permissions.size();
                continue;
            }
            if (!"TENANT".equals(roleType)) {
                throw ApiException.badRequest("roleType 只能是 GLOBAL 或 TENANT");
            }
            for (String permission : permissions) {
                if (permission.startsWith("admin.")) {
                    throw ApiException.badRequest("租户角色不得授予平台权限："
                            + role.roleCode() + " → " + permission);
                }
            }
            Timestamp now = Timestamp.from(Instant.now());
            String dataScopeJson = requestDataScope(role);
            Integer exist = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM iam_tenant_role
                             WHERE tenant_id = ? AND role_code = ?
                            """, Integer.class, tenantId, role.roleCode());
            String roleName = role.roleName() == null || role.roleName().isBlank()
                    ? role.roleCode() : role.roleName();
            if (exist == null || exist == 0) {
                jdbc.update("""
                                INSERT INTO iam_tenant_role (tenant_id, role_code, role_name,
                                    source, suite_code, status, data_scope_json, created_at, updated_at)
                                VALUES (?, ?, ?, 'SUITE', ?, 'ACTIVE', ?, ?, ?)
                                """,
                        tenantId, role.roleCode(), roleName, request.suiteCode(),
                        dataScopeJson, now, now);
                created++;
            } else {
                jdbc.update("""
                                UPDATE iam_tenant_role SET role_name = ?, suite_code = ?,
                                       status = 'ACTIVE', data_scope_json = ?, updated_at = ?
                                 WHERE tenant_id = ? AND role_code = ?
                                """,
                        roleName, request.suiteCode(), dataScopeJson, now,
                        tenantId, role.roleCode());
                updated++;
            }
            jdbc.update("""
                            DELETE FROM iam_tenant_role_permission
                             WHERE tenant_id = ? AND role_code = ?
                            """, tenantId, role.roleCode());
            for (String permission : permissions) {
                jdbc.update("""
                                INSERT INTO iam_tenant_role_permission
                                    (tenant_id, role_code, permission)
                                VALUES (?, ?, ?)
                                """, tenantId, role.roleCode(), permission);
            }
            tenantRoles.add(role.roleCode());
        }
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "IAM_SUITE_ROLES_APPLY",
                "iam_tenant_role", request.suiteCode(), "SUCCESS",
                "套件角色下发：created=" + created + "，updated=" + updated
                        + "，tenantRoles=" + tenantRoles, null, null, Instant.now()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("created", created);
        result.put("updated", updated);
        result.put("granted", granted);
        result.put("tenantRoles", tenantRoles);
        return result;
    }

    /**
     * 停用某个套件下发的角色，仍被成员绑定的角色转 {@code ORPHANED} 保留绑定关系。
     *
     * @param tenantId 路径上的租户标识，调用前已与调用头 {@code X-FL-Tenant} 校验一致
     * @param request  停用请求体，{@code suiteCode} 必填，用于定位该套件下发的全部在用角色
     * @return 停用结果，{@code disabled} 为被停用的角色数，{@code orphaned} 表示是否存在仍被绑定的角色
     */
    @Transactional
    public Map<String, Object> disable(String tenantId, DisableRolesRequest request) {
        String suiteCode = request == null ? null : request.suiteCode();
        if (suiteCode == null || suiteCode.isBlank()) {
            throw ApiException.badRequest("suiteCode 不能为空");
        }
        int bound = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM iam_tenant_role_binding b
                          JOIN iam_tenant_role r ON r.tenant_id = b.tenant_id
                           AND r.role_code = b.role_code
                         WHERE b.tenant_id = ? AND r.suite_code = ? AND r.status = 'ACTIVE'
                        """, Integer.class, tenantId, suiteCode);
        int disabled = jdbc.update("""
                        UPDATE iam_tenant_role SET status = ?, updated_at = ?
                         WHERE tenant_id = ? AND suite_code = ? AND status = 'ACTIVE'
                        """,
                bound > 0 ? "ORPHANED" : "DISABLED", Timestamp.from(Instant.now()),
                tenantId, suiteCode);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "IAM_SUITE_ROLES_DISABLE",
                "iam_tenant_role", suiteCode, "SUCCESS",
                "套件角色停用 " + disabled + " 个，仍被绑定的置 ORPHANED（绑定数 " + bound + "）",
                null, null, Instant.now()));
        return Map.of("disabled", disabled, "orphaned", bound > 0);
    }

    private static String requestDataScope(RoleItem role) {
        if (role.dataScope() == null || role.dataScope().isEmpty()) {
            return null;
        }
        try {
            return new ObjectMapper()
                    .writeValueAsString(role.dataScope());
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("dataScope 序列化失败：" + ex.getMessage());
        }
    }
}

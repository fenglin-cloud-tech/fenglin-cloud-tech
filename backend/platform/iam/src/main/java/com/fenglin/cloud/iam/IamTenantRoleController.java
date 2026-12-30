package com.fenglin.cloud.iam;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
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
 * 套件角色下发内部接口（设计 04 §2.3.1、01 §2.2）。
 *
 * <p>GLOBAL 角色模板只做存在性与绑定校验；TENANT 角色写入 {@code iam_tenant_role} 三表，
 * 并在登录/切租户时与全局角色权限合并。租户角色禁止持有 {@code admin.*} 平台权限。</p>
 */
@Tag(name = "身份与权限 · IamTenantRole")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/iam/tenants/{tenantId}/roles", "/api/internal/iam/tenants/{tenantId}/roles"})
public class IamTenantRoleController {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public IamTenantRoleController(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 项目记录，作为身份与权限域内部传递的数据载体。
     */
    public record RoleItem(String roleCode, String roleName, String roleType,
                           List<String> permissions, Map<String, Object> dataScope) {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record ApplyRolesRequest(String suiteCode, String version, List<RoleItem> roles) {
    }

    /**
     * 身份与权限请求体，字段与契约 schema 一一对应。
     */
    public record DisableRolesRequest(String suiteCode) {
    }

    @PostMapping
    @Transactional
    public ApiResponse<Map<String, Object>> apply(@PathVariable String tenantId,
                                                  @Valid @RequestBody ApplyRolesRequest request) {
        requireTenant(tenantId);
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
        return ApiResponse.ok(result);
    }

    @PostMapping("/disable")
    @Transactional
    public ApiResponse<Map<String, Object>> disable(@PathVariable String tenantId,
                                                    @Valid @RequestBody DisableRolesRequest request) {
        requireTenant(tenantId);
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
        return ApiResponse.ok(Map.of("disabled", disabled, "orphaned", bound > 0));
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

    private static void requireTenant(String tenantId) {
        String contextTenant = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.badRequest("tenantId 不能为空");
        }
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden("X-FL-Tenant 与路径 tenantId 不一致");
        }
    }
}

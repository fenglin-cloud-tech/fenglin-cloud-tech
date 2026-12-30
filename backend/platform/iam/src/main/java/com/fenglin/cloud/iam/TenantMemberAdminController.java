package com.fenglin.cloud.iam;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 管理端「租户成员与角色」控制台接口（设计 01 §2.2、04 §4.3）。
 *
 * <p>租户成员的角色存放在 {@code tenant_membership.roles}（登录/切租户时据此合并权限），
 * 套件角色同时维护 {@code iam_tenant_role_binding}。授权变更后自增令牌版本，
 * 旧令牌立即失效，用户端需重新登录才按新权限渲染菜单与按钮。</p>
 */
@Tag(name = "身份与权限 · TenantMemberAdmin")
@RestController
@RequestMapping({"/api/v1/admin/console/tenants/{tenantId}/members", "/api/admin/console/tenants/{tenantId}/members"})
public class TenantMemberAdminController {

    private final JdbcTemplate jdbc;
    private final IamRepository repository;
    private final AuditClient auditClient;

    public TenantMemberAdminController(JdbcTemplate jdbc, IamRepository repository,
                                       AuditClient auditClient) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.auditClient = auditClient;
    }

    /**
     * 租户记录，作为身份与权限域内部传递的数据载体。
     */
    public record TenantMember(String userId, String username, String displayName,
                               String status, List<String> roles) {
    }

    /**
     * 租户请求体，字段与契约 schema 一一对应。
     */
    public record AssignTenantRolesRequest(List<String> roles) {
    }

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @GetMapping
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<Map<String, Object>> members(@PathVariable String tenantId) {
        requireTenant(tenantId);
        List<TenantMember> members = jdbc.query("""
                        SELECT m.user_id, u.username, u.display_name, u.status, m.roles
                          FROM tenant_membership m
                          JOIN app_user u ON u.id = m.user_id
                         WHERE m.tenant_id = ?
                         ORDER BY u.username
                        """,
                (rs, rowNum) -> new TenantMember(rs.getString("user_id"),
                        rs.getString("username"), rs.getString("display_name"),
                        rs.getString("status"), splitRoles(rs.getString("roles"))),
                tenantId);
        List<Map<String, Object>> tenantRoles = jdbc.query("""
                        SELECT role_code, role_name, source, status
                          FROM iam_tenant_role
                         WHERE tenant_id = ?
                         ORDER BY role_code
                        """,
                (rs, rowNum) -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("roleCode", rs.getString("role_code"));
                    item.put("roleName", rs.getString("role_name"));
                    item.put("source", rs.getString("source"));
                    item.put("status", rs.getString("status"));
                    return item;
                },
                tenantId);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("members", members);
        data.put("tenantRoles", tenantRoles);
        return ApiResponse.ok(data);
    }

    @PostMapping("/{userId}/roles")
    @Transactional
    @RequirePermission({"admin.tenant.write"})
    public ApiResponse<Map<String, Object>> assignRoles(@PathVariable String tenantId,
                                                        @PathVariable String userId,
                                                        @Valid @RequestBody AssignTenantRolesRequest request) {
        requireTenant(tenantId);
        Integer member = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM tenant_membership WHERE tenant_id = ? AND user_id = ?
                        """, Integer.class, tenantId, userId);
        if (member == null || member == 0) {
            throw ApiException.notFound("该账号不是本租户成员：" + userId);
        }
        List<String> roles = request == null || request.roles() == null ? List.of()
                : request.roles().stream()
                .filter(role -> role != null && !role.isBlank())
                .map(String::trim).map(role -> role.toUpperCase(Locale.ROOT))
                .distinct().toList();
        if (roles.isEmpty()) {
            throw ApiException.badRequest("至少保留一个角色；如需停用请使用平台账号停用接口");
        }
        for (String role : roles) {
            if (PlatformRoles.ADMIN_CONSOLE_ROLES.contains(role)) {
                throw ApiException.badRequest("租户成员不得授予平台控制台角色：" + role);
            }
            Integer global = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM role_permission WHERE role = ?", Integer.class, role);
            Integer tenantRole = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM iam_tenant_role
                             WHERE tenant_id = ? AND role_code = ? AND status = 'ACTIVE'
                            """, Integer.class, tenantId, role);
            boolean known = (global != null && global > 0) || (tenantRole != null && tenantRole > 0);
            if (!known) {
                throw ApiException.unprocessable("角色不存在或未在本租户启用：" + role);
            }
        }
        Set<String> permissions = repository.permissions(tenantId, roles);
        List<String> platformPermissions = permissions.stream()
                .filter(permission -> permission.startsWith("admin.")).sorted().toList();
        if (!platformPermissions.isEmpty()) {
            throw ApiException.badRequest("租户成员不得持有平台权限：" + platformPermissions);
        }
        String before = jdbc.queryForObject("""
                        SELECT roles FROM tenant_membership WHERE tenant_id = ? AND user_id = ?
                        """, String.class, tenantId, userId);
        repository.updateMembershipRoles(userId, tenantId, String.join(",", roles));
        // 套件角色同步绑定关系，保证停用套件时能识别仍被绑定的角色
        jdbc.update("DELETE FROM iam_tenant_role_binding WHERE tenant_id = ? AND user_id = ?",
                tenantId, userId);
        for (String role : roles) {
            Integer tenantRole = jdbc.queryForObject("""
                            SELECT COUNT(*) FROM iam_tenant_role
                             WHERE tenant_id = ? AND role_code = ? AND status = 'ACTIVE'
                            """, Integer.class, tenantId, role);
            if (tenantRole != null && tenantRole > 0) {
                jdbc.update("""
                                INSERT INTO iam_tenant_role_binding (tenant_id, user_id, role_code)
                                VALUES (?, ?, ?)
                                """, tenantId, userId, role);
            }
        }
        repository.bumpTokenVersion(userId);
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), "IAM_TENANT_MEMBER_ROLES",
                "tenant_membership", userId, "SUCCESS",
                "租户成员角色变更：" + splitRoles(before) + " → " + roles + "，令牌版本已自增",
                null, null, Instant.now()));
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("tenantId", tenantId);
        data.put("userId", userId);
        data.put("before", splitRoles(before));
        data.put("roles", roles);
        data.put("permissions", new ArrayList<>(permissions));
        return ApiResponse.ok(data);
    }

    private static List<String> splitRoles(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        Set<String> roles = new LinkedHashSet<>();
        for (String item : raw.split(",")) {
            if (!item.isBlank()) {
                roles.add(item.trim());
            }
        }
        return List.copyOf(roles);
    }

    private static void requireTenant(String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.badRequest("tenantId 不能为空");
        }
        String contextTenant = TenantContext.tenantId();
        if (contextTenant != null && !contextTenant.isBlank()
                && !contextTenant.equals(tenantId)) {
            throw ApiException.forbidden("X-FL-Tenant 与路径 tenantId 不一致");
        }
    }
}

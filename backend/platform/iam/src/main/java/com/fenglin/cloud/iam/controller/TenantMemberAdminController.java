package com.fenglin.cloud.iam.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.service.TenantMemberAdminService;
import com.fenglin.cloud.iam.service.TenantMemberAdminService.AssignTenantRolesRequest;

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
    private final TenantMemberAdminService memberAdminService;

    public TenantMemberAdminController(JdbcTemplate jdbc,
                                       TenantMemberAdminService memberAdminService) {
        this.jdbc = jdbc;
        this.memberAdminService = memberAdminService;
    }

    /**
     * 租户记录，作为身份与权限域内部传递的数据载体。
     */
    public record TenantMember(String userId, String username, String displayName,
                               String status, List<String> roles) {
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
                        rs.getString("status"),
                        TenantMemberAdminService.splitRoles(rs.getString("roles"))),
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

    /**
     * 覆盖式设置租户成员角色，入参依次为租户标识、成员用户标识、请求体。
     *
     * @param tenantId 路径上的租户标识，需与调用头 {@code X-FL-Tenant} 一致
     * @param userId   待授权的成员用户标识
     * @param request  角色授权请求体，{@code roles} 为成员最终应持有的角色清单
     *
     * @return 授权结果，含变更前后角色与合并后的权限集合
     */
    @PostMapping("/{userId}/roles")
    @RequirePermission({"admin.tenant.write"})
    public ApiResponse<Map<String, Object>> assignRoles(@PathVariable String tenantId,
                                                        @PathVariable String userId,
                                                        @Valid @RequestBody AssignTenantRolesRequest request) {
        requireTenant(tenantId);
        return ApiResponse.ok(memberAdminService.assignRoles(tenantId, userId, request));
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

package com.fenglin.cloud.iam.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.dao.IamRepository;

/**
 * 管理端租户成员角色授权服务（设计 01 §2.2、04 §4.3）。
 *
 * <p>租户成员的角色写入 {@code tenant_membership.roles}，套件角色同时同步
 * {@code iam_tenant_role_binding}，保证停用套件时能识别仍被绑定的角色。
 * 授权成功后自增令牌版本，旧令牌立即失效，用户需重新登录才能按新权限渲染。</p>
 */
@Service
public class TenantMemberAdminService {

    private final JdbcTemplate jdbc;
    private final IamRepository repository;
    private final AuditClient auditClient;

    /**
     * 组装租户成员授权依赖：数据库用于成员/角色存在性校验与套件绑定维护，
     * 仓储负责权限合并与令牌版本自增，审计客户端记录角色变更前后差异。
     *
     * @param jdbc        JDBC 模板，校验成员归属、角色有效性并维护 {@code iam_tenant_role_binding}
     * @param repository  身份仓储，提供角色权限合并 {@code permissions} 与令牌版本自增能力
     * @param auditClient 审计投递入口，写入同事务的审计 Outbox 供审计中心消费
     */
    public TenantMemberAdminService(JdbcTemplate jdbc, IamRepository repository,
                                    AuditClient auditClient) {
        this.jdbc = jdbc;
        this.repository = repository;
        this.auditClient = auditClient;
    }

    /**
     * 租户请求体，字段与契约 schema 一一对应。
     */
    public record AssignTenantRolesRequest(List<String> roles) {
    }

    /**
     * 覆盖式设置租户成员的角色，并同步套件角色绑定与令牌版本。
     *
     * @param tenantId 路径上的租户标识，调用前已与调用头 {@code X-FL-Tenant} 校验一致
     * @param userId   待授权成员的用户标识，必须已是该租户成员，否则按成员不存在处理
     * @param request  授权请求体，{@code roles} 去空、转大写并去重后整体替换原角色；
     *                 不允许为空、不允许包含平台控制台角色或 {@code admin.*} 平台权限
     * @return 授权结果，含租户与成员标识、变更前角色 {@code before}、变更后角色 {@code roles}
     *         以及合并后的权限集合 {@code permissions}
     */
    @Transactional
    public Map<String, Object> assignRoles(String tenantId, String userId,
                                          AssignTenantRolesRequest request) {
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
        return data;
    }

    /**
     * 把库内逗号分隔的角色串解析为去重后的角色列表，供授权前后对比与成员列表展示共用。
     *
     * @param raw {@code tenant_membership.roles} 列的原始值，为 {@code null} 或空白时视为无角色
     * @return 保序去重的角色编码列表，不会返回 {@code null}
     */
    public static List<String> splitRoles(String raw) {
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
}

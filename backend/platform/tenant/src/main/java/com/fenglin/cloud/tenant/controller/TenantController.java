package com.fenglin.cloud.tenant.controller;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.common.tenant.TenantContext;
/**
 * tenant 对外接口控制器，路径与参数遵循 ecosystem/contracts/openapi 契约。
 */
@Tag(name = "租户 · Tenant")
@RestController
public class TenantController {

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public TenantController(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    @GetMapping({"/api/v1/admin/tenants", "/api/admin/tenants"})
    @RequirePermission({"admin.tenant.read"})
    public ApiResponse<List<TenantView>> listAll() {
        List<TenantView> tenants = jdbc.query("""
                        SELECT tenant_id, tenant_code, tenant_name, isolation_level, plan_code,
                               status, seat_quota, created_at
                        FROM tenant ORDER BY tenant_code
                        """,
                (rs, i) -> new TenantView(rs.getString("tenant_id"), rs.getString("tenant_code"),
                        rs.getString("tenant_name"), rs.getInt("isolation_level"),
                        rs.getString("plan_code"), rs.getString("status"),
                        rs.getInt("seat_quota"), rs.getTimestamp("created_at").toInstant().toString()));
        auditClient.record(new AuditEvent(null, null, null, null, null,
                "TENANT_LIST_VIEW", "tenant", null, "SUCCESS",
                "管理端查询租户列表，共 " + tenants.size() + " 个", null, null, Instant.now()));
        return ApiResponse.ok(tenants);
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    @AuthenticatedEndpoint
    @GetMapping({"/api/v1/tenants/current", "/api/tenants/current"})
    public ApiResponse<TenantView> current() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("尚未选择租户，请先完成租户选择");
        }
        return jdbc.query("""
                        SELECT tenant_id, tenant_code, tenant_name, isolation_level, plan_code,
                               status, seat_quota, created_at
                        FROM tenant WHERE tenant_id = ?
                        """,
                (rs, i) -> new TenantView(rs.getString("tenant_id"), rs.getString("tenant_code"),
                        rs.getString("tenant_name"), rs.getInt("isolation_level"),
                        rs.getString("plan_code"), rs.getString("status"),
                        rs.getInt("seat_quota"), rs.getTimestamp("created_at").toInstant().toString()),
                tenantId).stream().findFirst()
                .map(ApiResponse::ok)
                .orElseThrow(() -> ApiException.notFound("租户不存在：" + tenantId));
    }

    /**
     * 租户视图对象，仅承载对外展示字段。
     */
    public record TenantView(String tenantId, String tenantCode, String tenantName,
                             int isolationLevel, String planCode, String status,
                             int seatQuota, String createdAt) {
    }
}

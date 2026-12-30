package com.fenglin.cloud.pm.controller;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;

/** 项目内部接口：供费用等业务域校验项目状态与编码，不经过用户端网关。 */
@Tag(name = "项目管理 · PmInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/pm", "/api/internal/pm"})
public class PmInternalController {

    private final JdbcTemplate jdbc;

    public PmInternalController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}")
    public ApiResponse<Map<String, Object>> project(@PathVariable String projectId) {
        String tenantId = TenantContext.requireTenantId();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, project_no, name, status, customer_id, customer_name, currency,
                       contract_amount, tax_rate, contract_id
                FROM pm_project WHERE tenant_id = ? AND id = ?
                """, tenantId, projectId);
        if (rows.isEmpty()) {
            return ApiResponse.ok(Map.of("id", projectId, "status", "NOT_FOUND"));
        }
        Map<String, Object> row = new LinkedHashMap<>(rows.get(0));
        return ApiResponse.ok(row);
    }
}

package com.fenglin.cloud.iam.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.iam.dao.IamRepository;
import com.fenglin.cloud.iam.dto.IamDtos;

/**
 * 内部审批人查询：费用域在“员工无直属上级 / 上级不可审批 / 金额超阈值”时回退到
 * 租户管理员或 HR 管理员。仅服务间调用，用户端网关不暴露 /api/internal/**。
 */
@Tag(name = "身份与权限 · IamApprover")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/iam", "/api/internal/iam"})
public class IamApproverController {

    private final IamRepository repository;

    public IamApproverController(IamRepository repository) {
        this.repository = repository;
    }

    @GetMapping("/approvers")
    public ApiResponse<List<IamDtos.ApproverCandidate>> approvers(
            @RequestParam(required = false) String excludeUserId) {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw ApiException.unauthorized("缺少租户上下文，内部审批人接口只允许服务间调用");
        }
        List<IamDtos.ApproverCandidate> items = repository.findApprovers(tenantId, excludeUserId)
                .stream()
                .map(row -> new IamDtos.ApproverCandidate(row.userId(), row.displayName(),
                        row.role()))
                .toList();
        return ApiResponse.ok(items);
    }
}

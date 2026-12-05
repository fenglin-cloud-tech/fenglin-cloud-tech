package com.fenglin.auth.web;

import com.fenglin.auth.service.PlatformWriteService;
import com.fenglin.auth.web.dto.ApproveWriteGrantRequest;
import com.fenglin.auth.web.dto.CreateWriteGrantRequest;
import com.fenglin.auth.web.dto.RevokeWriteGrantRequest;
import com.fenglin.auth.web.dto.WriteGrantView;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.security.PermissionGuard;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * OPEN-06 二期 2.1：跨租户写工单申请、审批、撤销与查看。
 *
 * <p>网关注入可信 X-Permissions / X-User-Id；写工单接口在这里做二次权限校验，
 * 审批步骤由服务层按当前步骤动态判定 OPERATOR / SECURITY。</p>
 */
@RestController
@RequestMapping("/api/hub/v1/admin/platform-write-grants")
public class PlatformWriteController {

    private final PlatformWriteService platformWriteService;

    public PlatformWriteController(PlatformWriteService platformWriteService) {
        this.platformWriteService = platformWriteService;
    }

    @PostMapping
    public ApiResponse<WriteGrantView> create(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @Valid @RequestBody CreateWriteGrantRequest request) {
        PermissionGuard.require(permissions, PlatformWriteService.PERM_REQUEST);
        return ApiResponse.success(platformWriteService.createGrant(request, requireOperatorId(operatorId)));
    }

    @GetMapping
    public ApiResponse<List<WriteGrantView>> list(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, PlatformWriteService.PERM_READ);
        return ApiResponse.success(platformWriteService.listGrants(status));
    }

    @GetMapping("/{id}")
    public ApiResponse<WriteGrantView> get(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long id) {
        PermissionGuard.require(permissions, PlatformWriteService.PERM_READ);
        return ApiResponse.success(platformWriteService.getGrant(id));
    }

    @PostMapping("/{id}:approve")
    public ApiResponse<WriteGrantView> approve(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id,
            @RequestBody(required = false) ApproveWriteGrantRequest request) {
        PermissionGuard.requireAny(permissions, PlatformWriteService.PERM_APPROVE,
                PlatformWriteService.PERM_APPROVE_SECURITY);
        return ApiResponse.success(platformWriteService.approve(id,
                request == null ? null : request.comment(), requireOperatorId(operatorId), permissions));
    }

    @PostMapping("/{id}:reject")
    public ApiResponse<WriteGrantView> reject(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id,
            @RequestBody(required = false) ApproveWriteGrantRequest request) {
        PermissionGuard.requireAny(permissions, PlatformWriteService.PERM_APPROVE,
                PlatformWriteService.PERM_APPROVE_SECURITY);
        return ApiResponse.success(platformWriteService.reject(id,
                request == null ? null : request.comment(), requireOperatorId(operatorId), permissions));
    }

    @PostMapping("/{id}:revoke")
    public ApiResponse<WriteGrantView> revoke(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id,
            @Valid @RequestBody RevokeWriteGrantRequest request) {
        PermissionGuard.require(permissions, PlatformWriteService.PERM_REVOKE);
        return ApiResponse.success(platformWriteService.revoke(id, request.reason(),
                requireOperatorId(operatorId)));
    }

    private long requireOperatorId(Long operatorId) {
        if (operatorId == null || operatorId <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少可信的用户身份");
        }
        return operatorId;
    }
}

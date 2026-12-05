package com.fenglin.auth.web;

import com.fenglin.auth.service.PlatformOperatorAdminService;
import com.fenglin.auth.web.dto.AppointmentView;
import com.fenglin.auth.web.dto.ApproveAppointmentRequest;
import com.fenglin.auth.web.dto.CreateAppointmentRequest;
import com.fenglin.auth.web.dto.PlatformOperatorView;
import com.fenglin.auth.web.dto.RevokeOperatorRequest;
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
 * OPEN-06 二期 P2-2：平台超管任命、审批、撤销、续期、名单与平台运维 MFA 重置。
 *
 * <p>网关注入可信的 X-Permissions / X-User-Id；写接口在这里做二次校验，
 * 审批步骤所需的权限由服务层按“当前步骤”动态判定。</p>
 */
@RestController
@RequestMapping("/api/hub/v1/admin/platform-operators")
public class PlatformOperatorController {

    private final PlatformOperatorAdminService operatorAdminService;

    public PlatformOperatorController(PlatformOperatorAdminService operatorAdminService) {
        this.operatorAdminService = operatorAdminService;
    }

    @PostMapping("/appointments")
    public ApiResponse<AppointmentView> createAppointment(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @Valid @RequestBody CreateAppointmentRequest request) {
        PermissionGuard.require(permissions, PlatformOperatorAdminService.PERM_APPOINT_REQUEST);
        return ApiResponse.success(operatorAdminService.createAppointment(request,
                requireOperatorId(operatorId)));
    }

    @PostMapping("/appointments/{id}:approve")
    public ApiResponse<AppointmentView> approve(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id,
            @RequestBody(required = false) ApproveAppointmentRequest request) {
        PermissionGuard.requireAny(permissions, PlatformOperatorAdminService.PERM_APPOINT_APPROVE,
                PlatformOperatorAdminService.PERM_APPOINT_APPROVE_SECURITY,
                PlatformOperatorAdminService.PERM_MFA_RESET);
        return ApiResponse.success(operatorAdminService.approve(id,
                request == null ? null : request.comment(), requireOperatorId(operatorId), permissions));
    }

    @PostMapping("/appointments/{id}:reject")
    public ApiResponse<AppointmentView> reject(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id,
            @RequestBody(required = false) ApproveAppointmentRequest request) {
        PermissionGuard.requireAny(permissions, PlatformOperatorAdminService.PERM_APPOINT_APPROVE,
                PlatformOperatorAdminService.PERM_APPOINT_APPROVE_SECURITY,
                PlatformOperatorAdminService.PERM_MFA_RESET);
        return ApiResponse.success(operatorAdminService.reject(id,
                request == null ? null : request.comment(), requireOperatorId(operatorId), permissions));
    }

    @PostMapping("/{userId}:revoke")
    public ApiResponse<AppointmentView> revoke(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long userId,
            @Valid @RequestBody RevokeOperatorRequest request) {
        PermissionGuard.require(permissions, PlatformOperatorAdminService.PERM_REVOKE);
        return ApiResponse.success(operatorAdminService.requestRevoke(userId, request.reason(),
                requireOperatorId(operatorId)));
    }

    @PostMapping("/{userId}/mfa:reset")
    public ApiResponse<AppointmentView> resetMfa(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long userId) {
        PermissionGuard.require(permissions, PlatformOperatorAdminService.PERM_MFA_RESET);
        return ApiResponse.success(operatorAdminService.requestMfaReset(userId,
                requireOperatorId(operatorId)));
    }

    @GetMapping
    public ApiResponse<List<PlatformOperatorView>> list(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) String status) {
        PermissionGuard.require(permissions, PlatformOperatorAdminService.PERM_READ);
        return ApiResponse.success(operatorAdminService.listOperators(status));
    }

    @GetMapping("/{userId}")
    public ApiResponse<PlatformOperatorView> get(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable long userId) {
        PermissionGuard.require(permissions, PlatformOperatorAdminService.PERM_READ);
        return ApiResponse.success(operatorAdminService.getOperator(userId));
    }

    private long requireOperatorId(Long operatorId) {
        if (operatorId == null || operatorId <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少可信的用户身份");
        }
        return operatorId;
    }
}

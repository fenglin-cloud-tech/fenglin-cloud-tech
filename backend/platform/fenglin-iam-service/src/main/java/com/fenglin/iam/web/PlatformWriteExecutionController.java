package com.fenglin.iam.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.iam.entity.PlatformWriteExecutionEntity;
import com.fenglin.iam.service.PlatformWriteExecutionService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * OPEN-06 二期 2.1：跨租户写执行记录查看与可逆动作回滚。
 *
 * <p>查询与回滚使用平台运维自己的 home 租户令牌；回滚服务会临时切到目标租户执行补偿，
 * 并追加 ROLLED_BACK 执行记录与双份 HIGH 审计。</p>
 */
@RestController
public class PlatformWriteExecutionController {

    private static final String PERM_READ = "platform:tenant:write:read";
    private static final String PERM_ROLLBACK = "platform:tenant:write:rollback";

    private final PlatformWriteExecutionService executionService;

    public PlatformWriteExecutionController(PlatformWriteExecutionService executionService) {
        this.executionService = executionService;
    }

    @GetMapping("/api/hub/v1/admin/platform-write-executions")
    public ApiResponse<List<PlatformWriteExecutionEntity>> list(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) Integer limit) {
        PermissionGuard.require(permissions, PERM_READ);
        return ApiResponse.success(executionService.list(limit));
    }

    @PostMapping("/api/hub/v1/admin/platform-write-executions/{id}:rollback")
    public ApiResponse<PlatformWriteExecutionEntity> rollback(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestHeader(value = "X-User-Id", required = false) Long operatorId,
            @PathVariable long id) {
        PermissionGuard.require(permissions, PERM_ROLLBACK);
        if (operatorId == null || operatorId <= 0) {
            throw new BizException(CommonErrorCode.UNAUTHORIZED, "缺少可信的用户身份");
        }
        return ApiResponse.success(executionService.rollback(id, operatorId));
    }
}

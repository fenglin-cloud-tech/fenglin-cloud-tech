package com.fenglin.auth.web;

import com.fenglin.auth.service.PlatformWriteService;
import com.fenglin.auth.web.dto.PlatformWriteActionView;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.security.PermissionGuard;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * OPEN-06 二期 2.1：跨租户写动作目录（只读）。
 */
@RestController
public class PlatformWriteActionController {

    private final PlatformWriteService platformWriteService;

    public PlatformWriteActionController(PlatformWriteService platformWriteService) {
        this.platformWriteService = platformWriteService;
    }

    @GetMapping("/api/hub/v1/admin/platform-write-actions")
    public ApiResponse<List<PlatformWriteActionView>> list(
            @RequestHeader(value = "X-Permissions", required = false) String permissions) {
        PermissionGuard.require(permissions, PlatformWriteService.PERM_READ);
        return ApiResponse.success(platformWriteService.listActions());
    }
}

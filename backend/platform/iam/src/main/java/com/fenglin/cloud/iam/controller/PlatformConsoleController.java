package com.fenglin.cloud.iam.controller;

import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.AuthenticatedEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.iam.dto.PlatformConsoleDtos;
import com.fenglin.cloud.iam.service.PlatformAdminService;

/**
 * 平台三员控制台：三个入口物理分离，权限点在服务端二次校验（不依赖前端隐藏）。
 */
@Tag(name = "身份与权限 · PlatformConsole")
@RestController
@AuthenticatedEndpoint
@RequestMapping({"/api/v1/admin/console", "/api/admin/console"})
public class PlatformConsoleController {

    private final PlatformAdminService service;

    public PlatformConsoleController(PlatformAdminService service) {
        this.service = service;
    }

    /** 当前账号可用的控制台入口（前端按此渲染，不展示无权限入口）。 */
    @GetMapping("/entry")
    public ApiResponse<PlatformConsoleDtos.EntryResponse> entry() {
        return ApiResponse.ok(service.entry());
    }

    @GetMapping("/users")
    @RequirePermission({"admin.user.read"})
    public ApiResponse<List<PlatformConsoleDtos.PlatformUser>> users(
            @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(service.users(keyword));
    }

    @PostMapping("/users")
    @RequirePermission({"admin.user.write"})
    public ApiResponse<PlatformConsoleDtos.CreatedUser> createUser(
            @Valid @RequestBody PlatformConsoleDtos.CreateUserRequest request) {
        return ApiResponse.ok(service.createUser(request));
    }

    @PostMapping("/users/{userId}/roles")
    @RequirePermission({"admin.role.grant"})
    public ApiResponse<Map<String, Object>> assignRoles(
            @PathVariable String userId,
            @Valid @RequestBody PlatformConsoleDtos.AssignRolesRequest request) {
        service.assignRoles(userId, request);
        return ApiResponse.ok(Map.of("status", "OK"));
    }

    @PostMapping("/users/{userId}/disable")
    @RequirePermission({"admin.user.write"})
    public ApiResponse<Map<String, Object>> disable(@PathVariable String userId,
                                                    @Valid @RequestBody(required = false) Map<String, String> body) {
        service.disable(userId, body == null ? null : body.get("reason"));
        return ApiResponse.ok(Map.of("status", "DISABLED"));
    }

    /**
     * 手工解锁被登录失败锁定的账号（锁定窗口到期也会自动解锁）。
     */
    @PostMapping("/users/{userId}/unlock")
    @RequirePermission({"admin.user.write"})
    public ApiResponse<Map<String, Object>> unlock(@PathVariable String userId,
                                                   @Valid @RequestBody(required = false) Map<String, String> body) {
        return ApiResponse.ok(service.unlock(userId, body == null ? null : body.get("reason")));
    }

    @GetMapping("/security/policies")    @RequirePermission({"admin.policy.read"})
    public ApiResponse<List<PlatformConsoleDtos.Policy>> policies() {
        return ApiResponse.ok(service.policies());
    }

    @PutMapping("/security/policies")
    @RequirePermission({"admin.policy.write"})
    public ApiResponse<PlatformConsoleDtos.Policy> updatePolicy(
            @Valid @RequestBody PlatformConsoleDtos.UpdatePolicyRequest request) {
        return ApiResponse.ok(service.updatePolicy(request));
    }

    @GetMapping("/security/keys")
    @RequirePermission({"admin.kms.read"})
    public ApiResponse<List<PlatformConsoleDtos.KeyInfo>> keys() {
        return ApiResponse.ok(service.keys());
    }

    @PostMapping("/security/keys/rotate")
    @RequirePermission({"admin.kms.rotate"})
    public ApiResponse<PlatformConsoleDtos.KeyInfo> rotate(
            @Valid @RequestBody(required = false) Map<String, String> body) {
        return ApiResponse.ok(service.rotateKey(body == null ? null : body.get("reason")));
    }
}

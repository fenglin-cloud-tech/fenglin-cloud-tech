package com.fenglin.intelligence.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.intelligence.service.WorkbenchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * B16 员工 AI 工作台：个性化待办与推荐。
 */
@RestController
@RequestMapping("/api/intelligence/v1/workbench")
public class WorkbenchController {

    private final WorkbenchService service;

    public WorkbenchController(WorkbenchService service) {
        this.service = service;
    }

    @GetMapping("/todos")
    public ApiResponse<List<Map<String, Object>>> todos(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) Integer limit) {
        PermissionGuard.requireAny(permissions, "ai:chat:use", "ai:bi:view");
        return ApiResponse.success(service.todos(limit));
    }

    @GetMapping("/recommendations")
    public ApiResponse<List<Map<String, Object>>> recommendations(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @RequestParam(required = false) Integer limit) {
        PermissionGuard.requireAny(permissions, "ai:chat:use", "ai:bi:view");
        return ApiResponse.success(service.recommendations(limit));
    }
}

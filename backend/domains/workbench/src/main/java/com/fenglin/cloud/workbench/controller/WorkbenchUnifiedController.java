package com.fenglin.cloud.workbench.controller;

import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.workbench.dto.UnifiedTodoDtos;
import com.fenglin.cloud.workbench.service.TodoStateMachineService;

/**
 * 统一待办接口（契约 todo-message.openapi.yaml）：
 * 状态机动作、批量已读、统计，以及内部投影/终态同步。
 *
 * <p>列表 GET /api/workbench/todos 由历史控制器承载，响应已按契约扩展
 * （page 对象、todoId/actions/version/link 字段）。</p>
 */
@Tag(name = "统一工作台 · WorkbenchUnified")
@RestController
public class WorkbenchUnifiedController {

    private final TodoStateMachineService todoService;

    public WorkbenchUnifiedController(TodoStateMachineService todoService) {
        this.todoService = todoService;
    }

    /**
     * 统一工作台请求体，字段与契约 schema 一一对应。
     */
    public record ReadRequest(List<String> todoIds) {
    }

    @GetMapping({"/api/v1/workbench/todos/stats", "/api/workbench/todos/stats"})
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.TodoStats> stats() {
        return ApiResponse.ok(todoService.stats());
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping({"/api/v1/workbench/todos/read", "/api/workbench/todos/read"})
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.ReadResult> read(@Valid @RequestBody(required = false) ReadRequest request) {
        return ApiResponse.ok(todoService.markRead(request == null ? List.of() : request.todoIds()));
    }

    @PostMapping({"/api/v1/workbench/todos/{todoId}/actions", "/api/workbench/todos/{todoId}/actions"})
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.TodoView> act(
            @PathVariable String todoId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody(required = false) UnifiedTodoDtos.ActionRequest request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? "todo-action-" + UUID.randomUUID() : idempotencyKey;
        return ApiResponse.ok(todoService.act(todoId, request, key));
    }

    @InternalEndpoint
    @PutMapping({"/api/v1/internal/workbench/todos", "/api/internal/workbench/todos"})
    public ApiResponse<UnifiedTodoDtos.TodoView> upsert(
            @Valid @RequestBody(required = false) UnifiedTodoDtos.Upsert request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return ApiResponse.ok(todoService.upsert(request));
    }

    @InternalEndpoint
    @PutMapping({"/api/v1/internal/workbench/todos/{todoId}/status", "/api/internal/workbench/todos/{todoId}/status"})
    public ApiResponse<UnifiedTodoDtos.TodoView> syncStatus(
            @PathVariable String todoId,
            @Valid @RequestBody(required = false) UnifiedTodoDtos.SyncRequest request) {
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        return ApiResponse.ok(todoService.syncStatus(todoId, request));
    }

    /**
     * 处理内部明细，入参依次为待办。
     *
     * @param todoId 待办
     *
     * @return 内部明细
     */
    @InternalEndpoint
    @GetMapping({"/api/v1/internal/workbench/todos/{todoId}", "/api/internal/workbench/todos/{todoId}"})
    public ApiResponse<UnifiedTodoDtos.TodoDetail> internalDetail(@PathVariable String todoId) {
        return ApiResponse.ok(todoService.detail(todoId));
    }
}

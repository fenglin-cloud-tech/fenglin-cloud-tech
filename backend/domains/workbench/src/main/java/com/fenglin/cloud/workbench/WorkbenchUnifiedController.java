package com.fenglin.cloud.workbench;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * 统一待办接口（契约 todo-message.openapi.yaml）：
 * 状态机动作、批量已读、统计，以及内部投影/终态同步。
 *
 * <p>列表 GET /api/workbench/todos 由历史控制器承载，响应已按契约扩展
 * （page 对象、todoId/actions/version/link 字段）。</p>
 */
@RestController
public class WorkbenchUnifiedController {

    private final TodoStateMachineService todoService;

    public WorkbenchUnifiedController(TodoStateMachineService todoService) {
        this.todoService = todoService;
    }

    public record ReadRequest(List<String> todoIds) {
    }

    @GetMapping("/api/workbench/todos/stats")
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.TodoStats> stats() {
        return ApiResponse.ok(todoService.stats());
    }

    @PostMapping("/api/workbench/todos/read")
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.ReadResult> read(@RequestBody(required = false) ReadRequest request) {
        return ApiResponse.ok(todoService.markRead(request == null ? List.of() : request.todoIds()));
    }

    @PostMapping("/api/workbench/todos/{todoId}/actions")
    @RequirePermission({"workbench:read"})
    public ApiResponse<UnifiedTodoDtos.TodoView> act(
            @PathVariable String todoId,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody(required = false) UnifiedTodoDtos.ActionRequest request) {
        if (request == null) {
            throw com.fenglin.cloud.common.api.ApiException.badRequest("请求体不能为空");
        }
        String key = idempotencyKey == null || idempotencyKey.isBlank()
                ? "todo-action-" + UUID.randomUUID() : idempotencyKey;
        return ApiResponse.ok(todoService.act(todoId, request, key));
    }

    @PutMapping("/api/internal/workbench/todos")
    public ApiResponse<UnifiedTodoDtos.TodoView> upsert(
            @RequestBody(required = false) UnifiedTodoDtos.Upsert request) {
        if (request == null) {
            throw com.fenglin.cloud.common.api.ApiException.badRequest("请求体不能为空");
        }
        return ApiResponse.ok(todoService.upsert(request));
    }

    @PutMapping("/api/internal/workbench/todos/{todoId}/status")
    public ApiResponse<UnifiedTodoDtos.TodoView> syncStatus(
            @PathVariable String todoId,
            @RequestBody(required = false) UnifiedTodoDtos.SyncRequest request) {
        if (request == null) {
            throw com.fenglin.cloud.common.api.ApiException.badRequest("请求体不能为空");
        }
        return ApiResponse.ok(todoService.syncStatus(todoId, request));
    }

    @GetMapping("/api/internal/workbench/todos/{todoId}")
    public ApiResponse<UnifiedTodoDtos.TodoDetail> internalDetail(@PathVariable String todoId) {
        return ApiResponse.ok(todoService.detail(todoId));
    }
}

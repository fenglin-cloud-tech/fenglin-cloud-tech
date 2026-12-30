package com.fenglin.cloud.workbench;

import java.time.Instant;
import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.workbench.WorkbenchDtos.ActivityFeed;
import com.fenglin.cloud.workbench.WorkbenchDtos.App;
import com.fenglin.cloud.workbench.WorkbenchDtos.AppCatalog;
import com.fenglin.cloud.workbench.WorkbenchDtos.LaunchResult;
import com.fenglin.cloud.workbench.WorkbenchDtos.MessagePage;
import com.fenglin.cloud.workbench.WorkbenchDtos.MessageReadResult;
import com.fenglin.cloud.workbench.WorkbenchDtos.ReadAllResult;
import com.fenglin.cloud.workbench.WorkbenchDtos.Summary;
import com.fenglin.cloud.workbench.WorkbenchDtos.Todo;
import com.fenglin.cloud.workbench.WorkbenchDtos.TodoReadResult;

/**
 * 统一工作台对外接口，契约见 ecosystem/contracts/openapi/workbench.yaml。
 */
@Tag(name = "统一工作台 · Workbench")
@RestController
@RequestMapping({"/api/v1/workbench", "/api/workbench"})
public class WorkbenchController {

    private final WorkbenchService service;
    private final MessageCenterService messageService;
    private final TodoStateMachineService todoStateMachine;

    public WorkbenchController(WorkbenchService service, MessageCenterService messageService,
                               TodoStateMachineService todoStateMachine) {
        this.service = service;
        this.messageService = messageService;
        this.todoStateMachine = todoStateMachine;
    }

    // ---------------------------------------------------------------- 首页

    @GetMapping("/summary")
    @RequirePermission({"workbench:read"})
    public ApiResponse<Summary> summary() {
        return ApiResponse.ok(service.summary());
    }

    @GetMapping("/activities")
    @RequirePermission({"workbench:read"})
    public ApiResponse<ActivityFeed> activities(
            @RequestParam(required = false) String limit) {
        return ApiResponse.ok(service.activities(limit));
    }

    // ---------------------------------------------------------------- 待办

    @GetMapping("/todos")
    @RequirePermission({"workbench:read"})
    public ApiResponse<?> todos(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) List<String> status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String sourceAppId,
            @RequestParam(required = false) String dueBefore,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String sort,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size,
            HttpServletRequest request) {
        // 网关注入数据范围时启用「指派人/组织」可见性（契约路径）；历史调用无该头时保持原视图
        if (request.getHeader("X-FL-Data-Scope") != null) {
            int currentPage = Math.max(1, parseInt(page, 1));
            int pageSize = Math.min(100, Math.max(1, parseInt(size, 20)));
            Instant due = null;
            if (dueBefore != null && !dueBefore.isBlank()) {
                try {
                    due = Instant.parse(dueBefore);
                } catch (RuntimeException ex) {
                    throw ApiException.badRequest(
                            "dueBefore 必须为 ISO-8601 时间");
                }
            }
            return ApiResponse.ok(todoStateMachine.list(type, status, priority, sourceAppId, due,
                    keyword, sort, currentPage, pageSize));
        }
        return ApiResponse.ok(service.listTodos(type, status, priority, sourceAppId, dueBefore,
                keyword, sort, page, size));
    }

    private static int parseInt(String value, int fallback) {
        try {
            return value == null ? fallback : Integer.parseInt(value);
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    @GetMapping("/todos/{todoId}")
    @RequirePermission({"workbench:read"})
    public ApiResponse<Todo> todo(@PathVariable String todoId) {
        return ApiResponse.ok(service.todo(todoId));
    }

    @PostMapping("/todos/{todoId}/read")
    @RequirePermission({"workbench:read"})
    public ApiResponse<TodoReadResult> readTodo(@PathVariable String todoId) {
        return ApiResponse.ok(service.readTodo(todoId));
    }

    @PostMapping("/todos/{todoId}/approve")
    @RequirePermission({"workbench:todo:approve"})
    public ApiResponse<Todo> approveTodo(@PathVariable String todoId,
                                         @Valid @RequestBody(required = false) DecisionRequest body) {
        return ApiResponse.ok(service.approveTodo(todoId, body == null ? null : body.comment()));
    }

    @PostMapping("/todos/{todoId}/reject")
    @RequirePermission({"workbench:todo:approve"})
    public ApiResponse<Todo> rejectTodo(@PathVariable String todoId,
                                        @Valid @RequestBody(required = false) RejectRequest body) {
        return ApiResponse.ok(service.rejectTodo(todoId, body == null ? null : body.reason()));
    }

    // ---------------------------------------------------------------- 消息

    @GetMapping("/messages")
    @RequirePermission({"workbench:read"})
    public ApiResponse<MessagePage> messages(
            @RequestParam(required = false) List<String> category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String level,
            @RequestParam(required = false) Boolean unreadOnly,
            @RequestParam(required = false) Boolean archived,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(messageService.list(category, status, level, unreadOnly, archived,
                keyword, page, size));
    }

    @PostMapping("/messages/{messageId}/read")
    @RequirePermission({"workbench:message:write"})
    public ApiResponse<MessageReadResult> readMessage(@PathVariable String messageId) {
        return ApiResponse.ok(messageService.read(messageId));
    }

    @PostMapping("/messages/read-all")
    @RequirePermission({"workbench:message:write"})
    public ApiResponse<ReadAllResult> readAllMessages(
            @Valid @RequestBody(required = false) ReadAllRequest body) {
        var result = messageService.readAll(body == null ? null : body.category());
        return ApiResponse.ok(new ReadAllResult(result.unreadCount()));
    }

    // ---------------------------------------------------------------- 应用

    @GetMapping("/apps")
    @RequirePermission({"workbench:read"})
    public ApiResponse<AppCatalog> apps(@RequestParam(required = false) String keyword) {
        return ApiResponse.ok(service.apps(keyword));
    }

    @PostMapping("/apps/{appId}/subscribe")
    @RequirePermission({"workbench:app:subscribe"})
    public ApiResponse<App> subscribe(@PathVariable String appId) {
        return ApiResponse.ok(service.subscribe(appId));
    }

    @PostMapping("/apps/{appId}/launch")
    @RequirePermission({"workbench:read"})
    public ApiResponse<LaunchResult> launch(@PathVariable String appId) {
        return ApiResponse.ok(service.launch(appId));
    }

    public record DecisionRequest(String comment) {
    }

    public record RejectRequest(String reason) {
    }

    public record ReadAllRequest(String category) {
    }
}

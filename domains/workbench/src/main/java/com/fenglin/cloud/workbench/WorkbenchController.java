package com.fenglin.cloud.workbench;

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
import com.fenglin.cloud.workbench.WorkbenchDtos.TodoPage;
import com.fenglin.cloud.workbench.WorkbenchDtos.TodoReadResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 统一工作台对外接口，契约见 ecosystem/contracts/openapi/workbench.yaml。
 */
@RestController
@RequestMapping("/api/workbench")
public class WorkbenchController {

    private final WorkbenchService service;

    public WorkbenchController(WorkbenchService service) {
        this.service = service;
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
    public ApiResponse<TodoPage> todos(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.listTodos(type, status, priority, keyword, page, size));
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
                                         @RequestBody(required = false) DecisionRequest body) {
        return ApiResponse.ok(service.approveTodo(todoId, body == null ? null : body.comment()));
    }

    @PostMapping("/todos/{todoId}/reject")
    @RequirePermission({"workbench:todo:approve"})
    public ApiResponse<Todo> rejectTodo(@PathVariable String todoId,
                                        @RequestBody(required = false) RejectRequest body) {
        return ApiResponse.ok(service.rejectTodo(todoId, body == null ? null : body.reason()));
    }

    // ---------------------------------------------------------------- 消息

    @GetMapping("/messages")
    @RequirePermission({"workbench:read"})
    public ApiResponse<MessagePage> messages(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(service.listMessages(category, status, keyword, page, size));
    }

    @PostMapping("/messages/{messageId}/read")
    @RequirePermission({"workbench:message:write"})
    public ApiResponse<MessageReadResult> readMessage(@PathVariable String messageId) {
        return ApiResponse.ok(service.readMessage(messageId));
    }

    @PostMapping("/messages/read-all")
    @RequirePermission({"workbench:message:write"})
    public ApiResponse<ReadAllResult> readAllMessages(
            @RequestBody(required = false) ReadAllRequest body) {
        return ApiResponse.ok(service.readAllMessages(body == null ? null : body.category()));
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

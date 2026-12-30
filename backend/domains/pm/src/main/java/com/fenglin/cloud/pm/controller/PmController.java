package com.fenglin.cloud.pm.controller;

import java.util.List;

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
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Baseline;
import com.fenglin.cloud.pm.dto.PmDtos.BaselineRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Budget;
import com.fenglin.cloud.pm.dto.PmDtos.BudgetRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Change;
import com.fenglin.cloud.pm.dto.PmDtos.ChangeRequestInput;
import com.fenglin.cloud.pm.dto.PmDtos.Charter;
import com.fenglin.cloud.pm.dto.PmDtos.CharterRequest;
import com.fenglin.cloud.pm.dto.PmDtos.CostEntry;
import com.fenglin.cloud.pm.dto.PmDtos.CostRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Dependency;
import com.fenglin.cloud.pm.dto.PmDtos.DependencyRequest;
import com.fenglin.cloud.pm.dto.PmDtos.InvoiceIssuedRequest;
import com.fenglin.cloud.pm.dto.PmDtos.InvoicePlan;
import com.fenglin.cloud.pm.dto.PmDtos.InvoicePlanRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Issue;
import com.fenglin.cloud.pm.dto.PmDtos.IssueRequest;
import com.fenglin.cloud.pm.dto.PmDtos.IssueStatusRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Milestone;
import com.fenglin.cloud.pm.dto.PmDtos.MilestoneReachRequest;
import com.fenglin.cloud.pm.dto.PmDtos.MilestoneRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ProfitLoss;
import com.fenglin.cloud.pm.dto.PmDtos.Project;
import com.fenglin.cloud.pm.dto.PmDtos.ProjectPage;
import com.fenglin.cloud.pm.dto.PmDtos.ProjectRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ResourcePlan;
import com.fenglin.cloud.pm.dto.PmDtos.ResourcePlanRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Revenue;
import com.fenglin.cloud.pm.dto.PmDtos.RevenueRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Task;
import com.fenglin.cloud.pm.dto.PmDtos.TaskRequest;
import com.fenglin.cloud.pm.dto.PmDtos.TaskStatusRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Timesheet;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetPage;
import com.fenglin.cloud.pm.dto.PmDtos.TimesheetRequest;
import com.fenglin.cloud.pm.dto.PmDtos.WbsNode;
import com.fenglin.cloud.pm.dto.PmDtos.WbsRequest;
import com.fenglin.cloud.pm.service.PmExecutionService;
import com.fenglin.cloud.pm.service.PmFinanceService;
import com.fenglin.cloud.pm.service.PmProjectService;
import com.fenglin.cloud.pm.service.PmTimesheetService;

/**
 * 丰麟云项目域对外接口，契约见 ecosystem/contracts/openapi/pm.yaml。
 * 权限点：pm:project:read/write/approve、pm:task:write、pm:timesheet:read/write/approve、
 * pm:cost:write、pm:revenue:write。
 */
@Tag(name = "项目管理 · Pm")
@RestController
@RequestMapping({"/api/v1/pm", "/api/pm"})
public class PmController {

    private final PmProjectService projectService;
    private final PmExecutionService executionService;
    private final PmTimesheetService timesheetService;
    private final PmFinanceService financeService;

    public PmController(PmProjectService projectService, PmExecutionService executionService,
                        PmTimesheetService timesheetService, PmFinanceService financeService) {
        this.projectService = projectService;
        this.executionService = executionService;
        this.timesheetService = timesheetService;
        this.financeService = financeService;
    }

    // ---------------------------------------------------------------- 立项与计划

    @GetMapping("/projects")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<ProjectPage> projects(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) String status,
                                             @RequestParam(required = false) String managerId,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(projectService.projects(keyword, status, managerId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/projects")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Project> createProject(@Valid @RequestBody ProjectRequest request) {
        return ApiResponse.ok(projectService.create(request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<Project> project(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.detail(projectId));
    }

    @PutMapping("/projects/{projectId}")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Project> updateProject(@PathVariable String projectId,
                                              @Valid @RequestBody ProjectRequest request) {
        return ApiResponse.ok(projectService.update(projectId, request));
    }

    /**
     * 提交相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @PostMapping("/projects/{projectId}/submit")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Project> submitProject(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.submit(projectId));
    }

    @PostMapping("/projects/{projectId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<Project> approveProject(@PathVariable String projectId,
                                               @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(projectService.approve(projectId, request));
    }

    @PostMapping("/projects/{projectId}/reject")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<Project> rejectProject(@PathVariable String projectId,
                                              @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(projectService.reject(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/charter")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<Charter> charter(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.charter(projectId));
    }

    @PutMapping("/projects/{projectId}/charter")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Charter> saveCharter(@PathVariable String projectId,
                                            @Valid @RequestBody CharterRequest request) {
        return ApiResponse.ok(projectService.saveCharter(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/wbs")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<WbsNode>> wbs(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.wbs(projectId));
    }

    @PostMapping("/projects/{projectId}/wbs")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<WbsNode> createWbs(@PathVariable String projectId,
                                          @Valid @RequestBody WbsRequest request) {
        return ApiResponse.ok(projectService.createWbs(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/milestones")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Milestone>> milestones(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.milestones(projectId));
    }

    @PostMapping("/projects/{projectId}/milestones")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Milestone> createMilestone(@PathVariable String projectId,
                                                  @Valid @RequestBody MilestoneRequest request) {
        return ApiResponse.ok(projectService.createMilestone(projectId, request));
    }

    @PostMapping("/projects/{projectId}/milestones/{milestoneId}/reach")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Milestone> reachMilestone(@PathVariable String projectId,
                                                 @PathVariable String milestoneId,
                                                 @Valid @RequestBody(required = false)
                                                 MilestoneReachRequest request) {
        return ApiResponse.ok(projectService.reachMilestone(projectId, milestoneId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/dependencies")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Dependency>> dependencies(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.dependencies(projectId));
    }

    @PostMapping("/projects/{projectId}/dependencies")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Dependency> createDependency(@PathVariable String projectId,
                                                    @Valid @RequestBody DependencyRequest request) {
        return ApiResponse.ok(projectService.createDependency(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/baselines")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Baseline>> baselines(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.baselines(projectId));
    }

    @PostMapping("/projects/{projectId}/baselines")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Baseline> createBaseline(@PathVariable String projectId,
                                                @Valid @RequestBody BaselineRequest request) {
        return ApiResponse.ok(projectService.createBaseline(projectId, request));
    }

    @PostMapping("/baselines/{baselineId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<Baseline> approveBaseline(@PathVariable String baselineId,
                                                 @Valid @RequestBody(required = false)
                                                 ActionRequest request) {
        return ApiResponse.ok(projectService.approveBaseline(baselineId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/resources")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<ResourcePlan>> resources(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.resources(projectId));
    }

    @PostMapping("/projects/{projectId}/resources")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<ResourcePlan> createResource(@PathVariable String projectId,
                                                    @Valid @RequestBody ResourcePlanRequest request) {
        return ApiResponse.ok(projectService.createResource(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/budgets")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Budget>> budgets(@PathVariable String projectId) {
        return ApiResponse.ok(projectService.budgets(projectId));
    }

    @PostMapping("/projects/{projectId}/budgets")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Budget> createBudget(@PathVariable String projectId,
                                            @Valid @RequestBody BudgetRequest request) {
        return ApiResponse.ok(projectService.createBudget(projectId, request));
    }

    // ---------------------------------------------------------------- 执行与工时

    @GetMapping("/projects/{projectId}/tasks")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Task>> tasks(@PathVariable String projectId,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String assigneeId) {
        return ApiResponse.ok(executionService.tasks(projectId, status, assigneeId));
    }

    @PostMapping("/projects/{projectId}/tasks")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<Task> createTask(@PathVariable String projectId,
                                        @Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok(executionService.createTask(projectId, request));
    }

    @PutMapping("/tasks/{taskId}")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<Task> updateTask(@PathVariable String taskId,
                                        @Valid @RequestBody TaskRequest request) {
        return ApiResponse.ok(executionService.updateTask(taskId, request));
    }

    @PostMapping("/tasks/{taskId}/status")
    @RequirePermission({"pm:task:write"})
    public ApiResponse<Task> updateTaskStatus(@PathVariable String taskId,
                                              @Valid @RequestBody TaskStatusRequest request) {
        return ApiResponse.ok(executionService.updateTaskStatus(taskId, request));
    }

    @GetMapping("/timesheets")
    @RequirePermission({"pm:timesheet:read"})
    public ApiResponse<TimesheetPage> timesheets(@RequestParam(required = false) String projectId,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String userId,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(timesheetService.timesheets(projectId, status, userId, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/timesheets")
    @RequirePermission({"pm:timesheet:write"})
    public ApiResponse<Timesheet> createTimesheet(@Valid @RequestBody TimesheetRequest request) {
        return ApiResponse.ok(timesheetService.create(request));
    }

    /**
     * 处理相关数据，入参依次为timesheetId 入参。
     *
     * @param timesheetId timesheetId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/timesheets/{timesheetId}")
    @RequirePermission({"pm:timesheet:read"})
    public ApiResponse<Timesheet> timesheet(@PathVariable String timesheetId) {
        return ApiResponse.ok(timesheetService.detail(timesheetId));
    }

    /**
     * 提交相关数据，入参依次为timesheetId 入参。
     *
     * @param timesheetId timesheetId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/timesheets/{timesheetId}/submit")
    @RequirePermission({"pm:timesheet:write"})
    public ApiResponse<Timesheet> submitTimesheet(@PathVariable String timesheetId) {
        return ApiResponse.ok(timesheetService.submit(timesheetId));
    }

    @PostMapping("/timesheets/{timesheetId}/approve")
    @RequirePermission({"pm:timesheet:approve"})
    public ApiResponse<Timesheet> approveTimesheet(@PathVariable String timesheetId,
                                                   @Valid @RequestBody(required = false)
                                                   ActionRequest request) {
        return ApiResponse.ok(timesheetService.approve(timesheetId, request));
    }

    @PostMapping("/timesheets/{timesheetId}/reject")
    @RequirePermission({"pm:timesheet:approve"})
    public ApiResponse<Timesheet> rejectTimesheet(@PathVariable String timesheetId,
                                                  @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(timesheetService.reject(timesheetId, request));
    }

    @GetMapping("/projects/{projectId}/issues")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Issue>> issues(@PathVariable String projectId,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String itemType) {
        return ApiResponse.ok(executionService.issues(projectId, status, itemType));
    }

    @PostMapping("/projects/{projectId}/issues")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Issue> createIssue(@PathVariable String projectId,
                                          @Valid @RequestBody IssueRequest request) {
        return ApiResponse.ok(executionService.createIssue(projectId, request));
    }

    @PostMapping("/issues/{issueId}/status")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Issue> updateIssueStatus(@PathVariable String issueId,
                                                @Valid @RequestBody IssueStatusRequest request) {
        return ApiResponse.ok(executionService.updateIssueStatus(issueId, request));
    }

    @GetMapping("/projects/{projectId}/change-requests")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Change>> changes(@PathVariable String projectId,
                                             @RequestParam(required = false) String status) {
        return ApiResponse.ok(executionService.changes(projectId, status));
    }

    @PostMapping("/projects/{projectId}/change-requests")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Change> createChange(@PathVariable String projectId,
                                            @Valid @RequestBody ChangeRequestInput request) {
        return ApiResponse.ok(executionService.createChange(projectId, request));
    }

    @PostMapping("/change-requests/{changeId}/submit")
    @RequirePermission({"pm:project:write"})
    public ApiResponse<Change> submitChange(@PathVariable String changeId,
                                            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(executionService.submitChange(changeId, request));
    }

    @PostMapping("/change-requests/{changeId}/approve")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<Change> approveChange(@PathVariable String changeId,
                                             @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(executionService.decideChange(changeId, true, request));
    }

    @PostMapping("/change-requests/{changeId}/reject")
    @RequirePermission({"pm:project:approve"})
    public ApiResponse<Change> rejectChange(@PathVariable String changeId,
                                            @Valid @RequestBody ActionRequest request) {
        return ApiResponse.ok(executionService.decideChange(changeId, false, request));
    }

    // ---------------------------------------------------------------- 成本与收入

    @GetMapping("/projects/{projectId}/costs")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<CostEntry>> costs(@PathVariable String projectId,
                                              @RequestParam(required = false) String costType) {
        return ApiResponse.ok(financeService.costs(projectId, costType));
    }

    @PostMapping("/projects/{projectId}/costs")
    @RequirePermission({"pm:cost:write"})
    public ApiResponse<CostEntry> createCost(@PathVariable String projectId,
                                             @Valid @RequestBody CostRequest request) {
        return ApiResponse.ok(financeService.createCost(projectId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/revenues")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<Revenue>> revenues(@PathVariable String projectId) {
        return ApiResponse.ok(financeService.revenues(projectId));
    }

    @PostMapping("/projects/{projectId}/revenues")
    @RequirePermission({"pm:revenue:write"})
    public ApiResponse<Revenue> recognizeRevenue(@PathVariable String projectId,
                                                 @Valid @RequestBody RevenueRequest request) {
        return ApiResponse.ok(financeService.recognizeRevenue(projectId, request));
    }

    /**
     * 处理发票，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 发票
     */
    @GetMapping("/projects/{projectId}/invoice-plans")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<List<InvoicePlan>> invoicePlans(@PathVariable String projectId) {
        return ApiResponse.ok(financeService.invoicePlans(projectId));
    }

    @PostMapping("/projects/{projectId}/invoice-plans")
    @RequirePermission({"pm:revenue:write"})
    public ApiResponse<InvoicePlan> createInvoicePlan(@PathVariable String projectId,
                                                      @Valid @RequestBody InvoicePlanRequest request) {
        return ApiResponse.ok(financeService.createInvoicePlan(projectId, request));
    }

    @PostMapping("/invoice-plans/{planId}/issue")
    @RequirePermission({"pm:revenue:write"})
    public ApiResponse<InvoicePlan> issueInvoice(@PathVariable String planId,
                                                 @Valid @RequestBody(required = false)
                                                 InvoiceIssuedRequest request) {
        return ApiResponse.ok(financeService.markInvoiceIssued(planId, request));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @GetMapping("/projects/{projectId}/profit-loss")
    @RequirePermission({"pm:project:read"})
    public ApiResponse<ProfitLoss> profitLoss(@PathVariable String projectId) {
        return ApiResponse.ok(financeService.profitLoss(projectId));
    }
}

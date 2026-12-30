package com.fenglin.cloud.fin.controller;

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
import com.fenglin.cloud.fin.dto.FinBudgetDtos.Budget;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetAlertPage;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetCheckResult;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetExecution;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.BudgetPage;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.CreateBudgetRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.ExecutionRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.UpdateBudgetRequest;
import com.fenglin.cloud.fin.dto.FinBudgetDtos.VarianceReport;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.service.FinBudgetService;

/**
 * 全面预算接口：预算编制与版本状态机、执行数、差异分析、预警与预算检查。
 */
@Tag(name = "财务 · FinBudget")
@RestController
@RequestMapping({"/api/v1/fin/budget", "/api/fin/budget"})
public class FinBudgetController {

    private final FinBudgetService budgetService;

    public FinBudgetController(FinBudgetService budgetService) {
        this.budgetService = budgetService;
    }

    @GetMapping("/budgets")
    @RequirePermission({"fin:budget:read"})
    public ApiResponse<BudgetPage> list(@RequestParam(required = false) String fiscalYear,
                                        @RequestParam(required = false) String periodType,
                                        @RequestParam(required = false) String status,
                                        @RequestParam(required = false) String keyword,
                                        @RequestParam(required = false) String page,
                                        @RequestParam(required = false) String size) {
        return ApiResponse.ok(budgetService.list(fiscalYear, periodType, status, keyword, page,
                size));
    }

    /**
     * 处理预算，入参依次为预算。
     *
     * @param budgetId 预算
     *
     * @return 预算
     */
    @GetMapping("/budgets/{budgetId}")
    @RequirePermission({"fin:budget:read"})
    public ApiResponse<Budget> budget(@PathVariable String budgetId) {
        return ApiResponse.ok(budgetService.budget(budgetId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/budgets")
    @RequirePermission({"fin:budget:write"})
    public ApiResponse<Budget> create(@Valid @RequestBody CreateBudgetRequest request) {
        return ApiResponse.ok(budgetService.create(request));
    }

    @PutMapping("/budgets/{budgetId}")
    @RequirePermission({"fin:budget:write"})
    public ApiResponse<Budget> update(@PathVariable String budgetId,
                                      @Valid @RequestBody UpdateBudgetRequest request) {
        return ApiResponse.ok(budgetService.update(budgetId, request));
    }

    @PostMapping("/budgets/{budgetId}/submit")
    @RequirePermission({"fin:budget:write"})
    public ApiResponse<Budget> submit(@PathVariable String budgetId,
                                      @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(budgetService.submit(budgetId, request));
    }

    @PostMapping("/budgets/{budgetId}/approve")
    @RequirePermission({"fin:budget:approve"})
    public ApiResponse<Budget> approve(@PathVariable String budgetId,
                                       @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(budgetService.approve(budgetId, request));
    }

    @PostMapping("/budgets/{budgetId}/lock")
    @RequirePermission({"fin:budget:approve"})
    public ApiResponse<Budget> lock(@PathVariable String budgetId,
                                    @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(budgetService.lock(budgetId, request));
    }

    @PostMapping("/budgets/{budgetId}/executions")
    @RequirePermission({"fin:budget:write"})
    public ApiResponse<BudgetExecution> recordExecution(@PathVariable String budgetId,
                                                        @Valid @RequestBody ExecutionRequest request) {
        return ApiResponse.ok(budgetService.recordExecution(budgetId, request));
    }

    /**
     * 处理相关数据，入参依次为预算。
     *
     * @param budgetId 预算
     *
     * @return 相关数据
     */
    @GetMapping("/budgets/{budgetId}/variance")
    @RequirePermission({"fin:budget:read"})
    public ApiResponse<VarianceReport> variance(@PathVariable String budgetId) {
        return ApiResponse.ok(budgetService.variance(budgetId));
    }

    @GetMapping("/alerts")
    @RequirePermission({"fin:budget:read"})
    public ApiResponse<BudgetAlertPage> alerts(@RequestParam(required = false) String budgetId,
                                               @RequestParam(required = false) String level,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(budgetService.alerts(budgetId, level, status));
    }

    /**
     * 校验相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/check")
    @RequirePermission({"fin:budget:read"})
    public ApiResponse<BudgetCheckResult> check(@Valid @RequestBody BudgetCheckRequest request) {
        return ApiResponse.ok(budgetService.check(request));
    }
}

package com.fenglin.cloud.hcm.controller;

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

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.hcm.dto.PerfDtos.Calibration;
import com.fenglin.cloud.hcm.dto.PerfDtos.CalibrationRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Cycle;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleDetail;
import com.fenglin.cloud.hcm.dto.PerfDtos.CyclePage;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.CycleStatusRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Goal;
import com.fenglin.cloud.hcm.dto.PerfDtos.GoalProgressRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.GoalRequest;
import com.fenglin.cloud.hcm.dto.PerfDtos.Result;
import com.fenglin.cloud.hcm.dto.PerfDtos.Review;
import com.fenglin.cloud.hcm.dto.PerfDtos.ReviewRequest;
import com.fenglin.cloud.hcm.service.PerfService;

/**
 * 丰麟云人力·绩效与目标对外接口，契约见 ecosystem/contracts/openapi/hcm.yaml 的 performance 部分。
 * 权限点：hcm:perf:read / hcm:perf:write / hcm:perf:close。
 */
@Tag(name = "人力资本 · Perf")
@RestController
@RequestMapping({"/api/v1/hcm/performance", "/api/hcm/performance"})
public class PerfController {

    private final PerfService perfService;

    public PerfController(PerfService perfService) {
        this.perfService = perfService;
    }

    // ---------------------------------------------------------------- 周期

    @GetMapping("/cycles")
    @RequirePermission({"hcm:perf:read"})
    public ApiResponse<CyclePage> cycles(@RequestParam(required = false) String status,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        List<Cycle> items = perfService.cycles(status, page, size);
        return ApiResponse.ok(new CyclePage(items, perfService.countCycles(status),
                parsePositive(page, 1, "page"), parsePositive(size, 20, "size")));
    }

    /**
     * 处理明细，入参依次为cycleId 入参。
     *
     * @param cycleId cycleId 入参
     *
     * @return 明细
     */
    @GetMapping("/cycles/{cycleId}")
    @RequirePermission({"hcm:perf:read"})
    public ApiResponse<CycleDetail> detail(@PathVariable String cycleId) {
        return ApiResponse.ok(perfService.detail(cycleId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/cycles")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Cycle> createCycle(@Valid @RequestBody CycleRequest request) {
        return ApiResponse.ok(perfService.createCycle(request));
    }

    @PutMapping("/cycles/{cycleId}")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Cycle> updateCycle(@PathVariable String cycleId,
                                          @Valid @RequestBody CycleRequest request) {
        return ApiResponse.ok(perfService.updateCycle(cycleId, request));
    }

    @PostMapping("/cycles/{cycleId}/status")
    @RequirePermission({"hcm:perf:write", "hcm:perf:close"})
    public ApiResponse<Cycle> changeCycleStatus(@PathVariable String cycleId,
                                                @Valid @RequestBody CycleStatusRequest request) {
        return ApiResponse.ok(perfService.changeCycleStatus(cycleId, request));
    }

    // ---------------------------------------------------------------- 目标

    @GetMapping("/cycles/{cycleId}/goals")
    @RequirePermission({"hcm:perf:read"})
    public ApiResponse<List<Goal>> goals(@PathVariable String cycleId,
                                         @RequestParam(required = false) String employeeId) {
        return ApiResponse.ok(perfService.goals(cycleId, employeeId));
    }

    @PostMapping("/cycles/{cycleId}/goals")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Goal> createGoal(@PathVariable String cycleId,
                                        @Valid @RequestBody GoalRequest request) {
        return ApiResponse.ok(perfService.createGoal(cycleId, request));
    }

    @PutMapping("/goals/{goalId}")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Goal> updateGoal(@PathVariable String goalId,
                                        @Valid @RequestBody GoalRequest request) {
        return ApiResponse.ok(perfService.updateGoal(goalId, request));
    }

    @PostMapping("/goals/{goalId}/progress")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Goal> updateProgress(@PathVariable String goalId,
                                            @Valid @RequestBody GoalProgressRequest request) {
        return ApiResponse.ok(perfService.updateProgress(goalId, request));
    }

    // ---------------------------------------------------------------- 评价

    @GetMapping("/cycles/{cycleId}/reviews")
    @RequirePermission({"hcm:perf:read"})
    public ApiResponse<List<Review>> reviews(@PathVariable String cycleId,
                                             @RequestParam(required = false) String employeeId,
                                             @RequestParam(required = false) String reviewType) {
        return ApiResponse.ok(perfService.reviews(cycleId, employeeId, reviewType));
    }

    @PostMapping("/cycles/{cycleId}/reviews")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Review> submitReview(@PathVariable String cycleId,
                                            @Valid @RequestBody ReviewRequest request) {
        return ApiResponse.ok(perfService.submitReview(cycleId, request));
    }

    // ---------------------------------------------------------------- 校准与结果

    @PostMapping("/cycles/{cycleId}/calibrations")
    @RequirePermission({"hcm:perf:write"})
    public ApiResponse<Calibration> calibrate(@PathVariable String cycleId,
                                              @Valid @RequestBody CalibrationRequest request) {
        return ApiResponse.ok(perfService.calibrate(cycleId, request));
    }

    /**
     * 处理相关数据，入参依次为cycleId 入参。
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/cycles/{cycleId}/results")
    @RequirePermission({"hcm:perf:read"})
    public ApiResponse<List<Result>> results(@PathVariable String cycleId) {
        return ApiResponse.ok(perfService.results(cycleId));
    }

    private static int parsePositive(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed < 1) {
                throw ApiException.badRequest(field + " 必须大于等于 1");
            }
            return parsed;
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
    }
}

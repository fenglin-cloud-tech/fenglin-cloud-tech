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
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBooking;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingCancel;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingChange;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingCreate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelBookingPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelExpensePendingPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestCreate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestPage;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelRequestUpdate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandard;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardList;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardLookup;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStandardRequest;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatement;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatementGenerate;
import com.fenglin.cloud.fin.dto.FinTravelDtos.TravelStatementPage;
import com.fenglin.cloud.fin.service.FinTravelService;

/**
 * 商旅与差旅接口：差旅标准、出差申请与审批、机票/酒店/用车预订、改签取消、
 * 月度对账与待报销单回写。
 *
 * <p>权限点：{@code fin:travel:read/write/approve}；审批通过发布
 * {@code fl.fin.travel.approved.v1}。</p>
 */
@Tag(name = "财务 · FinTravel")
@RestController
@RequestMapping({"/api/v1/fin/travel", "/api/fin/travel"})
public class FinTravelController {

    private final FinTravelService travelService;

    public FinTravelController(FinTravelService travelService) {
        this.travelService = travelService;
    }

    // ---------------------------------------------------------------- 出差申请

    @GetMapping("/requests")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelRequestPage> requests(@RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(travelService.requests(status, keyword, page, size));
    }

    /**
     * 处理请求体，入参依次为请求体。
     *
     * @param requestId 请求体
     *
     * @return 请求体
     */
    @GetMapping("/requests/{requestId}")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelRequest> request(@PathVariable String requestId) {
        return ApiResponse.ok(travelService.request(requestId));
    }

    /**
     * 创建请求体，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 请求体
     */
    @PostMapping("/requests")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelRequest> createRequest(@Valid @RequestBody TravelRequestCreate request) {
        return ApiResponse.ok(travelService.createRequest(request));
    }

    @PutMapping("/requests/{requestId}")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelRequest> updateRequest(@PathVariable String requestId,
                                                    @Valid @RequestBody TravelRequestUpdate request) {
        return ApiResponse.ok(travelService.updateRequest(requestId, request));
    }

    @PostMapping("/requests/{requestId}/submit")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelRequest> submit(@PathVariable String requestId,
                                             @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(travelService.submit(requestId, request));
    }

    @PostMapping("/requests/{requestId}/approve")
    @RequirePermission({"fin:travel:approve"})
    public ApiResponse<TravelRequest> approve(@PathVariable String requestId,
                                              @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(travelService.approve(requestId, request));
    }

    @PostMapping("/requests/{requestId}/reject")
    @RequirePermission({"fin:travel:approve"})
    public ApiResponse<TravelRequest> reject(@PathVariable String requestId,
                                             @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(travelService.reject(requestId, request));
    }

    @PostMapping("/requests/{requestId}/cancel")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelRequest> cancelRequest(@PathVariable String requestId,
                                                    @Valid @RequestBody(required = false)
                                                    ActionRequest request) {
        return ApiResponse.ok(travelService.cancelRequest(requestId, request));
    }

    // ---------------------------------------------------------------- 差旅标准

    @GetMapping("/standards")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelStandardList> standards(@RequestParam(required = false) String grade,
                                                     @RequestParam(required = false)
                                                     String cityTier,
                                                     @RequestParam(required = false) String season) {
        return ApiResponse.ok(travelService.standards(grade, cityTier, season));
    }

    @GetMapping("/standards/lookup")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelStandardLookup> lookupStandard(
            @RequestParam String grade,
            @RequestParam(required = false) String cityTier,
            @RequestParam(required = false) String season,
            @RequestParam(required = false) String days,
            @RequestParam(required = false) String travelDate) {
        return ApiResponse.ok(travelService.lookupStandard(grade, cityTier, season, days,
                travelDate));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/standards")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelStandard> createStandard(@Valid @RequestBody TravelStandardRequest request) {
        return ApiResponse.ok(travelService.createStandard(request));
    }

    @PutMapping("/standards/{standardId}")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelStandard> updateStandard(@PathVariable String standardId,
                                                      @Valid @RequestBody TravelStandardRequest request) {
        return ApiResponse.ok(travelService.updateStandard(standardId, request));
    }

    // ---------------------------------------------------------------- 预订

    @GetMapping("/bookings")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelBookingPage> bookings(@RequestParam(required = false) String requestId,
                                                   @RequestParam(required = false) String periodNo,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false)
                                                   String bookingType,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(travelService.bookings(requestId, periodNo, status, bookingType,
                page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/bookings")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelBooking> createBooking(@Valid @RequestBody TravelBookingCreate request) {
        return ApiResponse.ok(travelService.createBooking(request));
    }

    @PostMapping("/bookings/{bookingId}/change")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelBooking> changeBooking(@PathVariable String bookingId,
                                                    @Valid @RequestBody TravelBookingChange request) {
        return ApiResponse.ok(travelService.changeBooking(bookingId, request));
    }

    @PostMapping("/bookings/{bookingId}/cancel")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelBooking> cancelBooking(@PathVariable String bookingId,
                                                    @Valid @RequestBody(required = false)
                                                    TravelBookingCancel request) {
        return ApiResponse.ok(travelService.cancelBooking(bookingId, request));
    }

    // ---------------------------------------------------------------- 月度对账

    @GetMapping("/statements")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelStatementPage> statements(
            @RequestParam(required = false) String periodNo) {
        return ApiResponse.ok(travelService.statements(periodNo));
    }

    /**
     * 处理相关数据，入参依次为statementId 入参。
     *
     * @param statementId statementId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/statements/{statementId}")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelStatement> statement(@PathVariable String statementId) {
        return ApiResponse.ok(travelService.statement(statementId));
    }

    @PostMapping("/statements/generate")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelStatement> generateStatement(
            @Valid @RequestBody TravelStatementGenerate request) {
        return ApiResponse.ok(travelService.generateStatement(request));
    }

    @PostMapping("/statements/{statementId}/confirm")
    @RequirePermission({"fin:travel:write"})
    public ApiResponse<TravelStatement> confirmStatement(@PathVariable String statementId,
                                                         @Valid @RequestBody(required = false)
                                                         ActionRequest request) {
        return ApiResponse.ok(travelService.confirmStatement(statementId, request));
    }

    @GetMapping("/expense-pending")
    @RequirePermission({"fin:travel:read"})
    public ApiResponse<TravelExpensePendingPage> expensePending(
            @RequestParam(required = false) String statementId,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(travelService.expensePending(statementId, status));
    }
}

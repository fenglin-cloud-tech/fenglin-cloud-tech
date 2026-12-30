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

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinDtos.CreateVoucherRequest;
import com.fenglin.cloud.fin.dto.FinDtos.UpdateVoucherRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.dto.FinDtos.VoucherPage;
import com.fenglin.cloud.fin.service.FinVoucherService;

/**
 * 凭证接口：录入、修改、提交、审核、记账与红冲。
 */
@Tag(name = "财务 · FinVoucher")
@RestController
@RequestMapping({"/api/v1/fin/vouchers", "/api/fin/vouchers"})
public class FinVoucherController {

    private final FinVoucherService voucherService;

    public FinVoucherController(FinVoucherService voucherService) {
        this.voucherService = voucherService;
    }

    @GetMapping
    @RequirePermission({"fin:read"})
    public ApiResponse<VoucherPage> list(@RequestParam(required = false) String status,
                                         @RequestParam(required = false) String periodId,
                                         @RequestParam(required = false) String periodNo,
                                         @RequestParam(required = false) String source,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(voucherService.list(status, periodId, periodNo, source, keyword,
                page, size));
    }

    /**
     * 处理明细，入参依次为voucherId 入参。
     *
     * @param voucherId voucherId 入参
     *
     * @return 明细
     */
    @GetMapping("/{voucherId}")
    @RequirePermission({"fin:read"})
    public ApiResponse<Voucher> detail(@PathVariable String voucherId) {
        return ApiResponse.ok(voucherService.detail(voucherId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<Voucher> create(@Valid @RequestBody CreateVoucherRequest request) {
        return ApiResponse.ok(voucherService.create(request));
    }

    /**
     * 更新相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PutMapping
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<Voucher> update(@Valid @RequestBody UpdateVoucherRequest request) {
        if (request.id() == null || request.id().isBlank()) {
            throw ApiException.badRequest("缺少凭证 ID");
        }
        return ApiResponse.ok(voucherService.update(request.id(), request));
    }

    @PutMapping("/{voucherId}")
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<Voucher> updateById(@PathVariable String voucherId,
                                           @Valid @RequestBody UpdateVoucherRequest request) {
        return ApiResponse.ok(voucherService.update(voucherId, request));
    }

    /**
     * 提交相关数据，入参依次为voucherId 入参。
     *
     * @param voucherId voucherId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/{voucherId}/submit")
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<Voucher> submit(@PathVariable String voucherId) {
        return ApiResponse.ok(voucherService.submit(voucherId));
    }

    @PostMapping("/{voucherId}/review")
    @RequirePermission({"fin:voucher:review"})
    public ApiResponse<Voucher> review(@PathVariable String voucherId,
                                       @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(voucherService.review(voucherId, request));
    }

    @PostMapping("/{voucherId}/post")
    @RequirePermission({"fin:voucher:post"})
    public ApiResponse<Voucher> post(@PathVariable String voucherId,
                                     @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(voucherService.post(voucherId, request));
    }

    @PostMapping("/{voucherId}/reverse")
    @RequirePermission({"fin:voucher:post"})
    public ApiResponse<Voucher> reverse(@PathVariable String voucherId,
                                        @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(voucherService.reverse(voucherId, request));
    }
}

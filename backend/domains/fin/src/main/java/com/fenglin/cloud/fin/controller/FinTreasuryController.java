package com.fenglin.cloud.fin.controller;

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
import com.fenglin.cloud.fin.dto.FinDtos.ActionRequest;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccount;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BankAccountUpdate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.Bill;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.BillStatusChange;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashPool;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashPoolCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.CashSweepResult;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlan;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.FundPlanUpdate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentExecuteRequest;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstruction;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstructionCreate;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.PaymentInstructionPage;
import com.fenglin.cloud.fin.dto.FinTreasuryDtos.TreasuryPosition;
import com.fenglin.cloud.fin.service.FinTreasuryService;

/**
 * 资金与银企接口：银行账户、周/月资金计划、收付款指令与银企直联执行、资金归集、
 * 头寸与余额、票据管理。
 *
 * <p>权限点：{@code fin:treasury:read/write/execute}；指令执行成功发布
 * {@code fl.fin.treasury.payment.executed.v1}。</p>
 */
@Tag(name = "财务 · FinTreasury")
@RestController
@RequestMapping({"/api/v1/fin/treasury", "/api/fin/treasury"})
public class FinTreasuryController {

    private final FinTreasuryService treasuryService;

    public FinTreasuryController(FinTreasuryService treasuryService) {
        this.treasuryService = treasuryService;
    }

    // ---------------------------------------------------------------- 银行账户

    @GetMapping("/accounts")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<BankAccountPage> accounts(@RequestParam(required = false) String type,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(treasuryService.accounts(type, status, keyword));
    }

    /**
     * 处理账号，入参依次为账号。
     *
     * @param accountId 账号
     *
     * @return 账号
     */
    @GetMapping("/accounts/{accountId}")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<BankAccount> account(@PathVariable String accountId) {
        return ApiResponse.ok(treasuryService.account(accountId));
    }

    /**
     * 创建账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @PostMapping("/accounts")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<BankAccount> createAccount(@Valid @RequestBody BankAccountCreate request) {
        return ApiResponse.ok(treasuryService.createAccount(request));
    }

    @PutMapping("/accounts/{accountId}")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<BankAccount> updateAccount(@PathVariable String accountId,
                                                  @Valid @RequestBody BankAccountUpdate request) {
        return ApiResponse.ok(treasuryService.updateAccount(accountId, request));
    }

    // ---------------------------------------------------------------- 资金计划

    @GetMapping("/plans")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<FundPlanPage> plans(@RequestParam(required = false) String periodType,
                                           @RequestParam(required = false) String periodNo,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(treasuryService.plans(periodType, periodNo, status, page, size));
    }

    /**
     * 处理相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/plans/{planId}")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<FundPlan> plan(@PathVariable String planId) {
        return ApiResponse.ok(treasuryService.plan(planId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/plans")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<FundPlan> createPlan(@Valid @RequestBody FundPlanCreate request) {
        return ApiResponse.ok(treasuryService.createPlan(request));
    }

    @PutMapping("/plans/{planId}")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<FundPlan> updatePlan(@PathVariable String planId,
                                            @Valid @RequestBody FundPlanUpdate request) {
        return ApiResponse.ok(treasuryService.updatePlan(planId, request));
    }

    @PostMapping("/plans/{planId}/submit")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<FundPlan> submitPlan(@PathVariable String planId,
                                            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(treasuryService.submitPlan(planId, request));
    }

    @PostMapping("/plans/{planId}/approve")
    @RequirePermission({"fin:treasury:execute"})
    public ApiResponse<FundPlan> approvePlan(@PathVariable String planId,
                                             @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(treasuryService.approvePlan(planId, request));
    }

    @PostMapping("/plans/{planId}/close")
    @RequirePermission({"fin:treasury:execute"})
    public ApiResponse<FundPlan> closePlan(@PathVariable String planId,
                                           @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(treasuryService.closePlan(planId, request));
    }

    // ---------------------------------------------------------------- 收付款指令

    @GetMapping("/payments")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<PaymentInstructionPage> payments(
            @RequestParam(required = false) String direction,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String planId,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return ApiResponse.ok(treasuryService.payments(direction, status, planId, page, size));
    }

    /**
     * 处理支付，入参依次为instructionId 入参。
     *
     * @param instructionId instructionId 入参
     *
     * @return 支付
     */
    @GetMapping("/payments/{instructionId}")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<PaymentInstruction> payment(@PathVariable String instructionId) {
        return ApiResponse.ok(treasuryService.payment(instructionId));
    }

    @PostMapping("/payments")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<PaymentInstruction> createPayment(
            @Valid @RequestBody PaymentInstructionCreate request) {
        return ApiResponse.ok(treasuryService.createPayment(request));
    }

    @PostMapping("/payments/{instructionId}/execute")
    @RequirePermission({"fin:treasury:execute"})
    public ApiResponse<PaymentInstruction> executePayment(
            @PathVariable String instructionId,
            @Valid @RequestBody(required = false) PaymentExecuteRequest request) {
        return ApiResponse.ok(treasuryService.executePayment(instructionId, request));
    }

    @PostMapping("/payments/{instructionId}/cancel")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<PaymentInstruction> cancelPayment(
            @PathVariable String instructionId,
            @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(treasuryService.cancelPayment(instructionId, request));
    }

    // ---------------------------------------------------------------- 头寸

    @GetMapping("/positions")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<TreasuryPosition> position(@RequestParam(required = false) String asOfDate,
                                                  @RequestParam(required = false)
                                                  String entityCode) {
        return ApiResponse.ok(treasuryService.position(asOfDate, entityCode));
    }

    // ---------------------------------------------------------------- 资金归集

    @GetMapping("/pools")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<List<CashPool>> pools() {
        return ApiResponse.ok(treasuryService.pools());
    }

    /**
     * 处理相关数据，入参依次为poolId 入参。
     *
     * @param poolId poolId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/pools/{poolId}")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<CashPool> pool(@PathVariable String poolId) {
        return ApiResponse.ok(treasuryService.pool(poolId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/pools")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<CashPool> createPool(@Valid @RequestBody CashPoolCreate request) {
        return ApiResponse.ok(treasuryService.createPool(request));
    }

    /**
     * 处理相关数据，入参依次为poolId 入参。
     *
     * @param poolId poolId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/pools/{poolId}/sweep")
    @RequirePermission({"fin:treasury:execute"})
    public ApiResponse<CashSweepResult> sweep(@PathVariable String poolId) {
        return ApiResponse.ok(treasuryService.sweep(poolId));
    }

    // ---------------------------------------------------------------- 票据

    @GetMapping("/bills")
    @RequirePermission({"fin:treasury:read"})
    public ApiResponse<BillPage> bills(@RequestParam(required = false) String direction,
                                       @RequestParam(required = false) String status,
                                       @RequestParam(required = false) String keyword) {
        return ApiResponse.ok(treasuryService.bills(direction, status, keyword));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/bills")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<Bill> createBill(@Valid @RequestBody BillCreate request) {
        return ApiResponse.ok(treasuryService.createBill(request));
    }

    @PutMapping("/bills/{billId}/status")
    @RequirePermission({"fin:treasury:write"})
    public ApiResponse<Bill> changeBillStatus(@PathVariable String billId,
                                              @Valid @RequestBody BillStatusChange request) {
        return ApiResponse.ok(treasuryService.changeBillStatus(billId, request));
    }
}

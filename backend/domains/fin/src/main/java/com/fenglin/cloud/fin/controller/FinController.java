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

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinDtos.Account;
import com.fenglin.cloud.fin.dto.FinDtos.AccountTree;
import com.fenglin.cloud.fin.dto.FinDtos.CreateAccountRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Currency;
import com.fenglin.cloud.fin.dto.FinDtos.Dimension;
import com.fenglin.cloud.fin.dto.FinDtos.ExchangeRate;
import com.fenglin.cloud.fin.dto.FinDtos.ExchangeRateRequest;
import com.fenglin.cloud.fin.dto.FinDtos.MetaOptions;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalancePage;
import com.fenglin.cloud.fin.dto.FinDtos.OpeningBalanceUpsertRequest;
import com.fenglin.cloud.fin.dto.FinDtos.Period;
import com.fenglin.cloud.fin.dto.FinDtos.PeriodCloseRequest;
import com.fenglin.cloud.fin.dto.FinDtos.PeriodCloseResult;
import com.fenglin.cloud.fin.dto.FinDtos.UpdateAccountRequest;
import com.fenglin.cloud.fin.service.FinAccountService;
import com.fenglin.cloud.fin.service.FinPeriodService;
import com.fenglin.cloud.fin.service.FinSupport;

/**
 * 丰麟云财务·财务会计基础资料与期间接口，契约见 ecosystem/contracts/openapi/fin.yaml。
 */
@Tag(name = "财务 · Fin")
@RestController
@RequestMapping({"/api/v1/fin", "/api/fin"})
public class FinController {

    private final FinAccountService accountService;
    private final FinPeriodService periodService;

    public FinController(FinAccountService accountService, FinPeriodService periodService) {
        this.accountService = accountService;
        this.periodService = periodService;
    }

    // ---------------------------------------------------------------- 科目

    @GetMapping("/accounts/tree")
    @RequirePermission({"fin:read"})
    public ApiResponse<AccountTree> tree(@RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String type,
                                         @RequestParam(required = false) String includeDisabled) {
        return ApiResponse.ok(accountService.tree(keyword, type,
                Boolean.parseBoolean(includeDisabled)));
    }

    @GetMapping("/accounts")
    @RequirePermission({"fin:read"})
    public ApiResponse<List<Account>> accounts(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String type,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(accountService.accounts(keyword, type, status));
    }

    /**
     * 创建账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @PostMapping("/accounts")
    @RequirePermission({"fin:account:write"})
    public ApiResponse<Account> createAccount(@Valid @RequestBody CreateAccountRequest request) {
        return ApiResponse.ok(accountService.createAccount(request));
    }

    /**
     * 更新账号，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 账号
     */
    @PutMapping("/accounts")
    @RequirePermission({"fin:account:write"})
    public ApiResponse<Account> updateAccount(@Valid @RequestBody UpdateAccountRequest request) {
        if (request.id() == null || request.id().isBlank()) {
            throw ApiException.badRequest("缺少科目 ID");
        }
        return ApiResponse.ok(accountService.updateAccount(request.id(), request));
    }

    @PutMapping("/accounts/{accountId}")
    @RequirePermission({"fin:account:write"})
    public ApiResponse<Account> updateAccountById(@PathVariable String accountId,
                                                  @Valid @RequestBody UpdateAccountRequest request) {
        return ApiResponse.ok(accountService.updateAccount(accountId, request));
    }

    // ---------------------------------------------------------------- 期间

    /**
     * 处理相关数据，入参依次为年度。
     *
     * @param year 年度
     *
     * @return 相关数据
     */
    @GetMapping("/periods")
    @RequirePermission({"fin:read"})
    public ApiResponse<List<Period>> periods(@RequestParam(required = false) String year) {
        Integer resolved = year == null || year.isBlank()
                ? null : FinSupport.intValue(year, 2026, "year");
        return ApiResponse.ok(periodService.list(resolved));
    }

    @PostMapping("/periods/{periodId}/close")
    @RequirePermission({"fin:period:close"})
    public ApiResponse<PeriodCloseResult> closePeriod(
            @PathVariable String periodId,
            @Valid @RequestBody(required = false) PeriodCloseRequest request) {
        return ApiResponse.ok(periodService.close(periodId, request));
    }

    @PostMapping("/periods/{periodId}/reopen")
    @RequirePermission({"fin:period:close"})
    public ApiResponse<Period> reopenPeriod(
            @PathVariable String periodId,
            @Valid @RequestBody(required = false) PeriodCloseRequest request) {
        return ApiResponse.ok(periodService.reopen(periodId, request));
    }

    // ---------------------------------------------------------------- 币种与汇率

    @GetMapping("/currencies")
    @RequirePermission({"fin:read"})
    public ApiResponse<List<Currency>> currencies() {
        return ApiResponse.ok(accountService.currencies());
    }

    @GetMapping("/exchange-rates")
    @RequirePermission({"fin:read"})
    public ApiResponse<List<ExchangeRate>> exchangeRates(
            @RequestParam(required = false) String fromCurrency) {
        return ApiResponse.ok(accountService.exchangeRates(fromCurrency));
    }

    @PostMapping("/exchange-rates")
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<ExchangeRate> addExchangeRate(
            @Valid @RequestBody ExchangeRateRequest request) {
        return ApiResponse.ok(accountService.addExchangeRate(request));
    }

    // ---------------------------------------------------------------- 核算维度与期初

    /**
     * 处理相关数据，入参依次为类型。
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    @GetMapping("/dimensions")
    @RequirePermission({"fin:read"})
    public ApiResponse<List<Dimension>> dimensions(@RequestParam(required = false) String type) {
        return ApiResponse.ok(accountService.dimensions(type));
    }

    @GetMapping("/opening-balances")
    @RequirePermission({"fin:read"})
    public ApiResponse<OpeningBalancePage> openingBalances(
            @RequestParam(required = false) String fiscalYear) {
        Integer year = fiscalYear == null || fiscalYear.isBlank()
                ? null : FinSupport.intValue(fiscalYear, 2026, "fiscalYear");
        return ApiResponse.ok(accountService.openingBalances(year));
    }

    @PutMapping("/opening-balances")
    @RequirePermission({"fin:voucher:write"})
    public ApiResponse<OpeningBalancePage> upsertOpeningBalances(
            @Valid @RequestBody OpeningBalanceUpsertRequest request) {
        return ApiResponse.ok(accountService.upsertOpeningBalances(request));
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"fin:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(accountService.metaOptions());
    }
}

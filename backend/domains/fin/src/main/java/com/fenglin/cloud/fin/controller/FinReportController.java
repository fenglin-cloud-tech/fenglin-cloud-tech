package com.fenglin.cloud.fin.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.dto.FinDtos.BalanceSheet;
import com.fenglin.cloud.fin.dto.FinDtos.CashFlow;
import com.fenglin.cloud.fin.dto.FinDtos.Ledger;
import com.fenglin.cloud.fin.dto.FinDtos.ProfitLoss;
import com.fenglin.cloud.fin.service.FinReportService;

/**
 * 财务报表接口：资产负债表、利润表、现金流量表与科目余额表/明细账。
 */
@Tag(name = "财务 · FinReport")
@RestController
@RequestMapping({"/api/v1/fin/reports", "/api/fin/reports"})
public class FinReportController {

    private final FinReportService reportService;

    public FinReportController(FinReportService reportService) {
        this.reportService = reportService;
    }

    @GetMapping("/balance-sheet")
    @RequirePermission({"fin:report:read"})
    public ApiResponse<BalanceSheet> balanceSheet(
            @RequestParam(required = false) String periodId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(reportService.balanceSheet(periodId, period));
    }

    @GetMapping("/profit-loss")
    @RequirePermission({"fin:report:read"})
    public ApiResponse<ProfitLoss> profitLoss(
            @RequestParam(required = false) String periodId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(reportService.profitLoss(periodId, period));
    }

    @GetMapping("/cash-flow")
    @RequirePermission({"fin:report:read"})
    public ApiResponse<CashFlow> cashFlow(
            @RequestParam(required = false) String periodId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(reportService.cashFlow(periodId, period));
    }

    @GetMapping("/ledger")
    @RequirePermission({"fin:report:read"})
    public ApiResponse<Ledger> ledger(
            @RequestParam(required = false) String periodId,
            @RequestParam(required = false) String period,
            @RequestParam(required = false) String accountId) {
        return ApiResponse.ok(reportService.ledger(periodId, period, accountId));
    }
}

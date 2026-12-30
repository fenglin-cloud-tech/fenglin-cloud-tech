package com.fenglin.cloud.pay.controller;

import java.util.List;
import java.util.Map;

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
import com.fenglin.cloud.pay.dto.PayDtos.ActionRequest;
import com.fenglin.cloud.pay.dto.PayDtos.ApprovalRequest;
import com.fenglin.cloud.pay.dto.PayDtos.AttendanceSyncResult;
import com.fenglin.cloud.pay.dto.PayDtos.BankFile;
import com.fenglin.cloud.pay.dto.PayDtos.MetaOptions;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatch;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchDetail;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchPage;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchRequest;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollItem;
import com.fenglin.cloud.pay.dto.PayDtos.Payslip;
import com.fenglin.cloud.pay.dto.PayDtos.PayslipIssueResult;
import com.fenglin.cloud.pay.dto.PayDtos.PayslipPage;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryItem;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryItemRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfile;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfilePage;
import com.fenglin.cloud.pay.dto.PayDtos.SalaryProfileRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SocialConfig;
import com.fenglin.cloud.pay.dto.PayDtos.SocialConfigRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SpecialDeduction;
import com.fenglin.cloud.pay.dto.PayDtos.SpecialDeductionRequest;
import com.fenglin.cloud.pay.dto.PayDtos.SubmitRequest;
import com.fenglin.cloud.pay.dto.PayDtos.TaxRecord;
import com.fenglin.cloud.pay.service.PayAttendanceService;
import com.fenglin.cloud.pay.service.PayMasterDataService;
import com.fenglin.cloud.pay.service.PayPayslipService;
import com.fenglin.cloud.pay.service.PayProfileService;
import com.fenglin.cloud.pay.service.PayrollService;

/**
 * 丰麟云人力·薪酬与个税对外接口，契约见 ecosystem/contracts/openapi/pay.yaml。
 * 权限点：pay:read / pay:salary:write / pay:payroll:run / pay:payroll:approve /
 * pay:payslip:read / pay:tax:read。
 */
@Tag(name = "薪酬 · Pay")
@RestController
@RequestMapping({"/api/v1/pay", "/api/pay"})
public class PayController {

    private final PayMasterDataService masterDataService;
    private final PayProfileService profileService;
    private final PayrollService payrollService;
    private final PayPayslipService payslipService;
    private final PayAttendanceService attendanceService;

    public PayController(PayMasterDataService masterDataService, PayProfileService profileService,
                         PayrollService payrollService, PayPayslipService payslipService,
                         PayAttendanceService attendanceService) {
        this.masterDataService = masterDataService;
        this.profileService = profileService;
        this.payrollService = payrollService;
        this.payslipService = payslipService;
        this.attendanceService = attendanceService;
    }

    // ---------------------------------------------------------------- 元数据

    @GetMapping("/meta/options")
    @RequirePermission({"pay:read"})
    public ApiResponse<MetaOptions> metaOptions() {
        return ApiResponse.ok(masterDataService.metaOptions());
    }

    // ---------------------------------------------------------------- 薪资项目

    @GetMapping("/salary-items")
    @RequirePermission({"pay:read"})
    public ApiResponse<List<SalaryItem>> salaryItems(@RequestParam(required = false) String keyword,
                                                     @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.salaryItems(keyword, status));
    }

    /**
     * 创建薪资项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 薪资项目
     */
    @PostMapping("/salary-items")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SalaryItem> createSalaryItem(@Valid @RequestBody SalaryItemRequest request) {
        return ApiResponse.ok(masterDataService.createSalaryItem(request));
    }

    @PutMapping("/salary-items/{itemId}")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SalaryItem> updateSalaryItem(@PathVariable String itemId,
                                                    @Valid @RequestBody SalaryItemRequest request) {
        return ApiResponse.ok(masterDataService.updateSalaryItem(itemId, request));
    }

    // ---------------------------------------------------------------- 薪资档案

    @GetMapping("/profiles")
    @RequirePermission({"pay:read"})
    public ApiResponse<SalaryProfilePage> profiles(@RequestParam(required = false) String keyword,
                                                   @RequestParam(required = false) String departmentId,
                                                   @RequestParam(required = false) String status,
                                                   @RequestParam(required = false) String page,
                                                   @RequestParam(required = false) String size) {
        return ApiResponse.ok(profileService.profiles(keyword, departmentId, status, page, size));
    }

    /**
     * 处理档案，入参依次为档案。
     *
     * @param profileId 档案
     *
     * @return 档案
     */
    @GetMapping("/profiles/{profileId}")
    @RequirePermission({"pay:read"})
    public ApiResponse<SalaryProfile> profile(@PathVariable String profileId) {
        return ApiResponse.ok(profileService.profile(profileId));
    }

    /**
     * 创建档案，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 档案
     */
    @PostMapping("/profiles")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SalaryProfile> createProfile(@Valid @RequestBody SalaryProfileRequest request) {
        return ApiResponse.ok(profileService.create(request));
    }

    @PutMapping("/profiles/{profileId}")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SalaryProfile> updateProfile(@PathVariable String profileId,
                                                    @Valid @RequestBody SalaryProfileRequest request) {
        return ApiResponse.ok(profileService.update(profileId, request));
    }

    // ---------------------------------------------------------------- 社保公积金配置

    @GetMapping("/social-configs")
    @RequirePermission({"pay:read"})
    public ApiResponse<List<SocialConfig>> socialConfigs(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.socialConfigs(city, status));
    }

    /**
     * 创建配置，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 配置
     */
    @PostMapping("/social-configs")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SocialConfig> createSocialConfig(@Valid @RequestBody SocialConfigRequest request) {
        return ApiResponse.ok(masterDataService.createSocialConfig(request));
    }

    @PutMapping("/social-configs/{configId}")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SocialConfig> updateSocialConfig(@PathVariable String configId,
                                                        @Valid @RequestBody SocialConfigRequest request) {
        return ApiResponse.ok(masterDataService.updateSocialConfig(configId, request));
    }

    // ---------------------------------------------------------------- 专项附加扣除

    @GetMapping("/special-deductions")
    @RequirePermission({"pay:read"})
    public ApiResponse<List<SpecialDeduction>> specialDeductions(
            @RequestParam(required = false) String employeeId,
            @RequestParam(required = false) String period) {
        return ApiResponse.ok(masterDataService.specialDeductions(employeeId, period));
    }

    @PostMapping("/special-deductions")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SpecialDeduction> createSpecialDeduction(
            @Valid @RequestBody SpecialDeductionRequest request) {
        return ApiResponse.ok(masterDataService.createSpecialDeduction(request));
    }

    @PutMapping("/special-deductions/{deductionId}")
    @RequirePermission({"pay:salary:write"})
    public ApiResponse<SpecialDeduction> updateSpecialDeduction(
            @PathVariable String deductionId, @Valid @RequestBody SpecialDeductionRequest request) {
        return ApiResponse.ok(masterDataService.updateSpecialDeduction(deductionId, request));
    }

    // ---------------------------------------------------------------- 算薪批次与工资表

    @GetMapping("/payroll/batches")
    @RequirePermission({"pay:read"})
    public ApiResponse<PayrollBatchPage> batches(@RequestParam(required = false) String period,
                                                 @RequestParam(required = false) String status,
                                                 @RequestParam(required = false) String page,
                                                 @RequestParam(required = false) String size) {
        return ApiResponse.ok(payrollService.batches(period, status, page, size));
    }

    /**
     * 处理批次，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 批次
     */
    @GetMapping("/payroll/batches/{batchId}")
    @RequirePermission({"pay:read"})
    public ApiResponse<PayrollBatchDetail> batch(@PathVariable String batchId) {
        return ApiResponse.ok(payrollService.detail(batchId));
    }

    /**
     * 处理相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    @GetMapping("/payroll/batches/{batchId}/items")
    @RequirePermission({"pay:read"})
    public ApiResponse<List<PayrollItem>> items(@PathVariable String batchId) {
        return ApiResponse.ok(payrollService.items(batchId));
    }

    /**
     * 创建批次，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次
     */
    @PostMapping("/payroll/batches")
    @RequirePermission({"pay:payroll:run"})
    public ApiResponse<PayrollBatch> createBatch(@Valid @RequestBody PayrollBatchRequest request) {
        return ApiResponse.ok(payrollService.create(request));
    }

    /**
     * 计算相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    @PostMapping("/payroll/batches/{batchId}/calculate")
    @RequirePermission({"pay:payroll:run"})
    public ApiResponse<PayrollBatch> calculate(@PathVariable String batchId) {
        return ApiResponse.ok(payrollService.calculate(batchId));
    }

    @PostMapping("/payroll/batches/{batchId}/submit")
    @RequirePermission({"pay:payroll:approve"})
    public ApiResponse<PayrollBatch> submit(@PathVariable String batchId,
                                            @Valid @RequestBody(required = false) SubmitRequest request) {
        return ApiResponse.ok(payrollService.submit(batchId, request));
    }

    @PostMapping("/payroll/batches/{batchId}/approve")
    @RequirePermission({"pay:payroll:approve"})
    public ApiResponse<PayrollBatch> approve(@PathVariable String batchId,
                                             @Valid @RequestBody(required = false) ApprovalRequest request) {
        return ApiResponse.ok(payrollService.approve(batchId, request));
    }

    @PostMapping("/payroll/batches/{batchId}/lock")
    @RequirePermission({"pay:payroll:approve"})
    public ApiResponse<PayrollBatch> lock(@PathVariable String batchId,
                                          @Valid @RequestBody(required = false) ActionRequest request) {
        return ApiResponse.ok(payrollService.lock(batchId, request));
    }

    /**
     * 处理相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    @PostMapping("/payroll/batches/{batchId}/payslips")
    @RequirePermission({"pay:payroll:run"})
    public ApiResponse<PayslipIssueResult> issuePayslips(@PathVariable String batchId) {
        return ApiResponse.ok(payslipService.issue(batchId));
    }

    /**
     * 处理银行文件，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 银行文件
     */
    @GetMapping("/payroll/batches/{batchId}/bank-file")
    @RequirePermission({"pay:payroll:run"})
    public ApiResponse<BankFile> bankFile(@PathVariable String batchId) {
        return ApiResponse.ok(payslipService.bankFile(batchId));
    }

    // ---------------------------------------------------------------- 工资条与个税明细

    @GetMapping("/payslips")
    @RequirePermission({"pay:payslip:read"})
    public ApiResponse<PayslipPage> payslips(@RequestParam(required = false) String period,
                                             @RequestParam(required = false) String batchId,
                                             @RequestParam(required = false) String employeeId,
                                             @RequestParam(required = false) String page,
                                             @RequestParam(required = false) String size) {
        return ApiResponse.ok(payslipService.list(period, batchId, employeeId, page, size));
    }

    /**
     * 处理相关数据，入参依次为payslipId 入参。
     *
     * @param payslipId payslipId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/payslips/{payslipId}")
    @RequirePermission({"pay:payslip:read"})
    public ApiResponse<Payslip> payslip(@PathVariable String payslipId) {
        return ApiResponse.ok(payslipService.detail(payslipId));
    }

    @GetMapping("/tax-details")
    @RequirePermission({"pay:tax:read"})
    public ApiResponse<List<TaxRecord>> taxDetails(@RequestParam(required = false) String period,
                                                   @RequestParam(required = false) String employeeId) {
        return ApiResponse.ok(payrollService.taxRecords(period, employeeId));
    }

    // ---------------------------------------------------------------- 考勤月结同步

    @PostMapping("/attendance/sync")
    @RequirePermission({"pay:payroll:run"})
    public ApiResponse<AttendanceSyncResult> syncAttendance(
            @RequestParam(required = false) String month,
            @Valid @RequestBody(required = false) Map<String, String> body) {
        String resolved = month != null && !month.isBlank() ? month
                : body == null ? null : body.get("month");
        return ApiResponse.ok(attendanceService.sync(resolved));
    }
}

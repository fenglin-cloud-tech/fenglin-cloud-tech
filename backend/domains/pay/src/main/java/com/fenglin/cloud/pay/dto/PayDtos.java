package com.fenglin.cloud.pay.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 薪酬与个税接口出参/入参：与 ecosystem/contracts/openapi/pay.yaml 的 schema 一一对应。
 */
public final class PayDtos {

    private PayDtos() {
    }

    /**
     * 选项记录，作为薪酬域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 元数据记录，作为薪酬域内部传递的数据载体。
     */
    public record MetaOptions(List<Option> salaryItemTypes, List<Option> salaryItemCategories,
                              List<Option> deductionTypes, List<Option> batchStatuses,
                              List<Option> socialCities, List<Option> bankCodes,
                              String defaultCity, List<String> taxBrackets) {
    }

    // ---------------------------------------------------------------- 薪资项目

    /**
     * 薪资项目记录，作为薪酬域内部传递的数据载体。
     */
    public record SalaryItem(String id, String code, String name, String itemType,
                             String itemTypeLabel, String category, String categoryLabel,
                             boolean taxable, boolean affectsSocialBase, BigDecimal defaultAmount,
                             String status, int sortOrder, String createdAt, String updatedAt) {
    }

    /**
     * 薪资项目请求体，字段与契约 schema 一一对应。
     */
    public record SalaryItemRequest(@NotBlank String code, @NotBlank String name, String itemType, String category,
                                    Boolean taxable, Boolean affectsSocialBase,
                                    BigDecimal defaultAmount, String status, Integer sortOrder) {
    }

    // ---------------------------------------------------------------- 薪资档案

    /**
     * 薪资档案记录，作为薪酬域内部传递的数据载体。
     */
    public record SalaryProfile(String id, String employeeId, String employeeNo,
                                String employeeName, String departmentId, String departmentName,
                                String legalEntityId, BigDecimal baseSalary,
                                BigDecimal allowanceAmount, BigDecimal bonusAmount,
                                BigDecimal otherDeduction, String socialCity, String socialCityName,
                                BigDecimal socialBase, BigDecimal housingFundBase, String bankName,
                                String bankAccountName, String bankAccountNo, String effectiveDate,
                                String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 薪资档案请求体，字段与契约 schema 一一对应。
     */
    public record SalaryProfileRequest(@NotBlank String employeeId, @NotBlank String employeeNo,
                                       @NotBlank String employeeName, String departmentId, String departmentName,
                                       String legalEntityId, BigDecimal baseSalary, BigDecimal allowanceAmount,
                                       BigDecimal bonusAmount, BigDecimal otherDeduction,
                                       @NotBlank String socialCity, BigDecimal socialBase,
                                       BigDecimal housingFundBase, String bankName, String bankAccountName,
                                       String bankAccountNo, @NotBlank String effectiveDate, String status,
                                       String remark) {
    }

    /**
     * 薪资档案分页记录，作为薪酬域内部传递的数据载体。
     */
    public record SalaryProfilePage(List<SalaryProfile> items, int total, int page, int size) {
    }

    // ---------------------------------------------------------------- 社保公积金配置

    /**
     * 薪酬记录，作为薪酬域内部传递的数据载体。
     */
    public record SocialConfig(String id, String city, String cityName, BigDecimal socialBaseMin,
                               BigDecimal socialBaseMax, BigDecimal pensionEmployeeRate,
                               BigDecimal pensionEmployerRate, BigDecimal medicalEmployeeRate,
                               BigDecimal medicalEmployerRate, BigDecimal unemploymentEmployeeRate,
                               BigDecimal unemploymentEmployerRate, BigDecimal injuryEmployerRate,
                               BigDecimal maternityEmployerRate, BigDecimal housingFundBaseMin,
                               BigDecimal housingFundBaseMax, BigDecimal housingFundEmployeeRate,
                               BigDecimal housingFundEmployerRate, String effectiveDate,
                               String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 薪酬请求体，字段与契约 schema 一一对应。
     */
    public record SocialConfigRequest(@NotBlank String city, @NotBlank String cityName, BigDecimal socialBaseMin,
                                      BigDecimal socialBaseMax, BigDecimal pensionEmployeeRate,
                                      BigDecimal pensionEmployerRate, BigDecimal medicalEmployeeRate,
                                      BigDecimal medicalEmployerRate,
                                      BigDecimal unemploymentEmployeeRate,
                                      BigDecimal unemploymentEmployerRate,
                                      BigDecimal injuryEmployerRate,
                                      BigDecimal maternityEmployerRate,
                                      BigDecimal housingFundBaseMin, BigDecimal housingFundBaseMax,
                                      BigDecimal housingFundEmployeeRate,
                                      BigDecimal housingFundEmployerRate, @NotBlank String effectiveDate,
                                      String status, String remark) {
    }

    // ---------------------------------------------------------------- 专项附加扣除

    /**
     * 扣款记录，作为薪酬域内部传递的数据载体。
     */
    public record SpecialDeduction(String id, String employeeId, String employeeName,
                                   String deductionType, String deductionTypeLabel,
                                   BigDecimal monthlyAmount, String startMonth, String endMonth,
                                   String status, String remark, String createdAt,
                                   String updatedAt) {
    }

    /**
     * 扣款请求体，字段与契约 schema 一一对应。
     */
    public record SpecialDeductionRequest(@NotBlank String employeeId, @NotBlank String employeeName,
                                          String deductionType, BigDecimal monthlyAmount,
                                          String startMonth, String endMonth, String status,
                                          String remark) {
    }

    // ---------------------------------------------------------------- 算薪批次与工资表

    /**
     * 批次记录，作为薪酬域内部传递的数据载体。
     */
    public record PayrollBatch(String id, String batchNo, String periodNo, String status,
                               String statusLabel, int employeeCount, BigDecimal grossTotal,
                               BigDecimal socialEmployeeTotal, BigDecimal socialEmployerTotal,
                               BigDecimal fundEmployeeTotal, BigDecimal fundEmployerTotal,
                               BigDecimal taxTotal, BigDecimal netTotal, boolean attendanceClosed,
                               String calculatedAt, String submittedAt, String approvedAt,
                               String approvedBy, String lockedAt, String remark, String createdAt,
                               String updatedAt) {
    }

    /**
     * 批次请求体，字段与契约 schema 一一对应。
     */
    public record PayrollBatchRequest(String periodNo, String remark) {
    }

    /**
     * 批次分页记录，作为薪酬域内部传递的数据载体。
     */
    public record PayrollBatchPage(List<PayrollBatch> items, int total, int page, int size,
                                   Map<String, Integer> statusCounts) {
    }

    /**
     * 项目记录，作为薪酬域内部传递的数据载体。
     */
    public record PayrollItem(String id, String batchId, String employeeId, String employeeNo,
                              String employeeName, String departmentId, String departmentName,
                              BigDecimal baseSalary, BigDecimal allowanceAmount,
                              BigDecimal bonusAmount, BigDecimal overtimePay,
                              BigDecimal attendanceDeduction, BigDecimal otherDeduction,
                              BigDecimal grossAmount, BigDecimal socialEmployee,
                              BigDecimal socialEmployer, BigDecimal fundEmployee,
                              BigDecimal fundEmployer, BigDecimal specialDeduction,
                              BigDecimal taxableIncome, BigDecimal taxAmount, BigDecimal netAmount,
                              BigDecimal absentDays, BigDecimal unpaidLeaveDays,
                              BigDecimal leaveDays, BigDecimal overtimeHours,
                              BigDecimal cumulativeIncome, BigDecimal cumulativeTax,
                              String remark) {
    }

    /**
     * 薪酬记录，作为薪酬域内部传递的数据载体。
     */
    public record ApprovalRecord(String id, String action, String decision, String operatorId,
                                 String operatorName, String comment, String createdAt) {
    }

    /**
     * 批次明细记录，作为薪酬域内部传递的数据载体。
     */
    public record PayrollBatchDetail(PayrollBatch batch, List<PayrollItem> items,
                                     List<ApprovalRecord> approvals, List<TaxRecord> taxRecords) {
    }

    /**
     * 薪酬请求体，字段与契约 schema 一一对应。
     */
    public record SubmitRequest(String comment) {
    }

    /**
     * 薪酬请求体，字段与契约 schema 一一对应。
     */
    public record ApprovalRequest(String decision, String comment) {
    }

    /**
     * 薪酬请求体，字段与契约 schema 一一对应。
     */
    public record ActionRequest(String comment) {
    }

    // ---------------------------------------------------------------- 个税明细

    /**
     * 个税记录，作为薪酬域内部传递的数据载体。
     */
    public record TaxRecord(String id, String periodNo, String employeeId, String employeeName,
                            BigDecimal grossAmount, BigDecimal socialEmployee,
                            BigDecimal fundEmployee, BigDecimal specialDeduction,
                            BigDecimal basicDeduction, BigDecimal taxableIncome,
                            BigDecimal cumulativeIncome, BigDecimal cumulativeTaxable,
                            BigDecimal taxRate, BigDecimal quickDeduction,
                            BigDecimal cumulativeTax, BigDecimal periodTax) {
    }

    // ---------------------------------------------------------------- 工资条

    /**
     * 薪酬记录，作为薪酬域内部传递的数据载体。
     */
    public record Payslip(String id, String batchId, String periodNo, String employeeId,
                          String employeeNo, String employeeName, String departmentName,
                          BigDecimal baseSalary, BigDecimal allowanceAmount,
                          BigDecimal bonusAmount, BigDecimal overtimePay,
                          BigDecimal attendanceDeduction, BigDecimal otherDeduction,
                          BigDecimal grossAmount, BigDecimal socialInsurance,
                          BigDecimal housingFund, BigDecimal taxAmount, BigDecimal netAmount,
                          String status, String issuedAt, String issuedBy) {
    }

    /**
     * 分页记录，作为薪酬域内部传递的数据载体。
     */
    public record PayslipPage(List<Payslip> items, int total, int page, int size) {
    }

    /**
     * 薪酬记录，作为薪酬域内部传递的数据载体。
     */
    public record PayslipIssueResult(String batchId, String periodNo, int issuedCount,
                                     int existingCount, List<Payslip> payslips) {
    }

    // ---------------------------------------------------------------- 银行代发文件

    /**
     * 银行文件记录，作为薪酬域内部传递的数据载体。
     */
    public record BankFile(String id, String batchId, String fileNo, String bankCode,
                           String fileName, BigDecimal totalAmount, int recordCount, String status,
                           String generatedAt, String generatedBy, String content) {
    }

    // ---------------------------------------------------------------- 考勤同步

    /**
     * 考勤同步记录，作为薪酬域内部传递的数据载体。
     */
    public record AttendanceSyncResult(String month, int employeeCount, boolean monthClosed,
                                       String syncedAt) {
    }
}

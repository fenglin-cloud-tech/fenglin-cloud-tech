package com.fenglin.cloud.pay.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 薪酬持久化行模型与结果集映射：字段与 V1__init.sql 一一对应。
 */
public final class PayRepository {

    private PayRepository() {
    }

    /**
     * 薪资项目行模型：薪资项目的编码、类型、默认金额与启停状态。
     */
    public record SalaryItemRow(String id, String code, String name, String itemType, String category,
                         boolean taxable, boolean affectsSocialBase, BigDecimal defaultAmount,
                         String status, int sortOrder, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * 员工薪资档案行模型：基本工资、津贴、奖金、社保基数与银行代发账户。
     */
    public record ProfileRow(String id, String employeeId, String employeeNo, String employeeName,
                      String departmentId, String departmentName, String legalEntityId,
                      BigDecimal baseSalary, BigDecimal allowanceAmount, BigDecimal bonusAmount,
                      BigDecimal otherDeduction, String socialCity, BigDecimal socialBase,
                      BigDecimal housingFundBase, String bankName, String bankAccountName,
                      String bankAccountNo, LocalDate effectiveDate, String status, String remark,
                      Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * 社保公积金配置行模型：城市、缴费基数上下限与各险种比例。
     */
    public record SocialConfigRow(String id, String city, String cityName, BigDecimal socialBaseMin,
                           BigDecimal socialBaseMax, BigDecimal pensionEmployeeRate,
                           BigDecimal pensionEmployerRate, BigDecimal medicalEmployeeRate,
                           BigDecimal medicalEmployerRate, BigDecimal unemploymentEmployeeRate,
                           BigDecimal unemploymentEmployerRate, BigDecimal injuryEmployerRate,
                           BigDecimal maternityEmployerRate, BigDecimal housingFundBaseMin,
                           BigDecimal housingFundBaseMax, BigDecimal housingFundEmployeeRate,
                           BigDecimal housingFundEmployerRate, LocalDate effectiveDate,
                           String status, String remark, Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * 专项附加扣除行模型：扣除类型、月度金额与生效区间。
     */
    public record SpecialDeductionRow(String id, String employeeId, String employeeName,
                               String deductionType, BigDecimal monthlyAmount, String startMonth,
                               String endMonth, String status, String remark, Timestamp createdAt,
                               Timestamp updatedAt) {
    }

    /**
     * 算薪批次行模型：期间、状态、汇总金额与审批锁定时间。
     */
    public record BatchRow(String id, String batchNo, String periodNo, String status, int employeeCount,
                    BigDecimal grossTotal, BigDecimal socialEmployeeTotal,
                    BigDecimal socialEmployerTotal, BigDecimal fundEmployeeTotal,
                    BigDecimal fundEmployerTotal, BigDecimal taxTotal, BigDecimal netTotal,
                    boolean attendanceClosed, Timestamp calculatedAt, Timestamp submittedAt,
                    Timestamp approvedAt, String approvedBy, Timestamp lockedAt, String remark,
                    Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * 算薪明细行模型：单名员工在某批次的应发、各项扣除、个税与实发金额。
     */
    public record ItemRow(String id, String batchId, String employeeId, String employeeNo,
                   String employeeName, String departmentId, String departmentName,
                   BigDecimal baseSalary, BigDecimal allowanceAmount, BigDecimal bonusAmount,
                   BigDecimal overtimePay, BigDecimal attendanceDeduction,
                   BigDecimal otherDeduction, BigDecimal grossAmount, BigDecimal socialEmployee,
                   BigDecimal socialEmployer, BigDecimal fundEmployee, BigDecimal fundEmployer,
                   BigDecimal specialDeduction, BigDecimal taxableIncome, BigDecimal taxAmount,
                   BigDecimal netAmount, BigDecimal absentDays, BigDecimal unpaidLeaveDays,
                   BigDecimal leaveDays, BigDecimal overtimeHours, BigDecimal cumulativeIncome,
                   BigDecimal cumulativeTax, String remark) {
    }

    /**
     * 个税明细行模型：累计收入、累计扣除、适用税率与本期税额。
     */
    public record TaxRow(String id, String periodNo, String employeeId, String employeeName,
                  BigDecimal grossAmount, BigDecimal socialEmployee, BigDecimal fundEmployee,
                  BigDecimal specialDeduction, BigDecimal basicDeduction,
                  BigDecimal taxableIncome, BigDecimal cumulativeIncome,
                  BigDecimal cumulativeTaxable, BigDecimal taxRate, BigDecimal quickDeduction,
                  BigDecimal cumulativeTax, BigDecimal periodTax) {
    }

    /**
     * 工资条行模型：发放状态、发放时间与发放人。
     */
    public record PayslipRow(String id, String batchId, String periodNo, String employeeId,
                      String employeeNo, String employeeName, String departmentName,
                      BigDecimal baseSalary, BigDecimal allowanceAmount, BigDecimal bonusAmount,
                      BigDecimal overtimePay, BigDecimal attendanceDeduction,
                      BigDecimal otherDeduction, BigDecimal grossAmount,
                      BigDecimal socialInsurance, BigDecimal housingFund, BigDecimal taxAmount,
                      BigDecimal netAmount, String status, Timestamp issuedAt, String issuedBy) {
    }

    /**
     * 银行代发文件行模型：文件编号、银行、金额合计与文件内容。
     */
    public record BankFileRow(String id, String batchId, String fileNo, String bankCode, String fileName,
                       BigDecimal totalAmount, int recordCount, String status, String content,
                       Timestamp generatedAt, String generatedBy) {
    }

    /**
     * 审批记录行模型：审批动作、决定、操作人与意见。
     */
    public record ApprovalRow(String id, String action, String decision, String operatorId,
                       String operatorName, String comment, Timestamp createdAt) {
    }

    /**
     * 考勤月结行模型：出勤、请假、缺勤与加班口径。
     */
    public record AttendanceRow(String employeeId, int workDays, int presentDays, BigDecimal absentDays,
                         BigDecimal leaveDays, BigDecimal unpaidLeaveDays,
                         BigDecimal overtimeHours, boolean monthClosed) {
    }

    public static final RowMapper<SalaryItemRow> SALARY_ITEM_MAPPER = (rs, index) -> new SalaryItemRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getString("item_type"), rs.getString("category"), rs.getBoolean("taxable"),
            rs.getBoolean("affects_social_base"), rs.getBigDecimal("default_amount"),
            rs.getString("status"), rs.getInt("sort_order"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<ProfileRow> PROFILE_MAPPER = (rs, index) -> new ProfileRow(
            rs.getString("id"), rs.getString("employee_id"), rs.getString("employee_no"),
            rs.getString("employee_name"), rs.getString("department_id"),
            rs.getString("department_name"), rs.getString("legal_entity_id"),
            rs.getBigDecimal("base_salary"), rs.getBigDecimal("allowance_amount"),
            rs.getBigDecimal("bonus_amount"), rs.getBigDecimal("other_deduction"),
            rs.getString("social_city"), rs.getBigDecimal("social_base"),
            rs.getBigDecimal("housing_fund_base"), rs.getString("bank_name"),
            rs.getString("bank_account_name"), rs.getString("bank_account_no"),
            localDate(rs.getDate("effective_date")), rs.getString("status"),
            rs.getString("remark"), rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<SocialConfigRow> SOCIAL_CONFIG_MAPPER = (rs, index) ->
            new SocialConfigRow(rs.getString("id"), rs.getString("city"),
                    rs.getString("city_name"), rs.getBigDecimal("social_base_min"),
                    rs.getBigDecimal("social_base_max"),
                    rs.getBigDecimal("pension_employee_rate"),
                    rs.getBigDecimal("pension_employer_rate"),
                    rs.getBigDecimal("medical_employee_rate"),
                    rs.getBigDecimal("medical_employer_rate"),
                    rs.getBigDecimal("unemployment_employee_rate"),
                    rs.getBigDecimal("unemployment_employer_rate"),
                    rs.getBigDecimal("injury_employer_rate"),
                    rs.getBigDecimal("maternity_employer_rate"),
                    rs.getBigDecimal("housing_fund_base_min"),
                    rs.getBigDecimal("housing_fund_base_max"),
                    rs.getBigDecimal("housing_fund_employee_rate"),
                    rs.getBigDecimal("housing_fund_employer_rate"),
                    localDate(rs.getDate("effective_date")), rs.getString("status"),
                    rs.getString("remark"), rs.getTimestamp("created_at"),
                    rs.getTimestamp("updated_at"));

    public static final RowMapper<SpecialDeductionRow> SPECIAL_DEDUCTION_MAPPER = (rs, index) ->
            new SpecialDeductionRow(rs.getString("id"), rs.getString("employee_id"),
                    rs.getString("employee_name"), rs.getString("deduction_type"),
                    rs.getBigDecimal("monthly_amount"), rs.getString("start_month"),
                    rs.getString("end_month"), rs.getString("status"), rs.getString("remark"),
                    rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<BatchRow> BATCH_MAPPER = (rs, index) -> new BatchRow(
            rs.getString("id"), rs.getString("batch_no"), rs.getString("period_no"),
            rs.getString("status"), rs.getInt("employee_count"), rs.getBigDecimal("gross_total"),
            rs.getBigDecimal("social_employee_total"), rs.getBigDecimal("social_employer_total"),
            rs.getBigDecimal("fund_employee_total"), rs.getBigDecimal("fund_employer_total"),
            rs.getBigDecimal("tax_total"), rs.getBigDecimal("net_total"),
            rs.getBoolean("attendance_closed"), rs.getTimestamp("calculated_at"),
            rs.getTimestamp("submitted_at"), rs.getTimestamp("approved_at"),
            rs.getString("approved_by"), rs.getTimestamp("locked_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"), rs.getTimestamp("updated_at"));

    public static final RowMapper<ItemRow> ITEM_MAPPER = (rs, index) -> new ItemRow(
            rs.getString("id"), rs.getString("batch_id"), rs.getString("employee_id"),
            rs.getString("employee_no"), rs.getString("employee_name"),
            rs.getString("department_id"), rs.getString("department_name"),
            rs.getBigDecimal("base_salary"), rs.getBigDecimal("allowance_amount"),
            rs.getBigDecimal("bonus_amount"), rs.getBigDecimal("overtime_pay"),
            rs.getBigDecimal("attendance_deduction"), rs.getBigDecimal("other_deduction"),
            rs.getBigDecimal("gross_amount"), rs.getBigDecimal("social_employee"),
            rs.getBigDecimal("social_employer"), rs.getBigDecimal("fund_employee"),
            rs.getBigDecimal("fund_employer"), rs.getBigDecimal("special_deduction"),
            rs.getBigDecimal("taxable_income"), rs.getBigDecimal("tax_amount"),
            rs.getBigDecimal("net_amount"), rs.getBigDecimal("absent_days"),
            rs.getBigDecimal("unpaid_leave_days"), rs.getBigDecimal("leave_days"),
            rs.getBigDecimal("overtime_hours"), rs.getBigDecimal("cumulative_income"),
            rs.getBigDecimal("cumulative_tax"), rs.getString("remark"));

    public static final RowMapper<TaxRow> TAX_MAPPER = (rs, index) -> new TaxRow(
            rs.getString("id"), rs.getString("period_no"), rs.getString("employee_id"),
            rs.getString("employee_name"), rs.getBigDecimal("gross_amount"),
            rs.getBigDecimal("social_employee"), rs.getBigDecimal("fund_employee"),
            rs.getBigDecimal("special_deduction"), rs.getBigDecimal("basic_deduction"),
            rs.getBigDecimal("taxable_income"), rs.getBigDecimal("cumulative_income"),
            rs.getBigDecimal("cumulative_taxable"), rs.getBigDecimal("tax_rate"),
            rs.getBigDecimal("quick_deduction"), rs.getBigDecimal("cumulative_tax"),
            rs.getBigDecimal("period_tax"));

    public static final RowMapper<PayslipRow> PAYSLIP_MAPPER = (rs, index) -> new PayslipRow(
            rs.getString("id"), rs.getString("batch_id"), rs.getString("period_no"),
            rs.getString("employee_id"), rs.getString("employee_no"),
            rs.getString("employee_name"), rs.getString("department_name"),
            rs.getBigDecimal("base_salary"), rs.getBigDecimal("allowance_amount"),
            rs.getBigDecimal("bonus_amount"), rs.getBigDecimal("overtime_pay"),
            rs.getBigDecimal("attendance_deduction"), rs.getBigDecimal("other_deduction"),
            rs.getBigDecimal("gross_amount"), rs.getBigDecimal("social_insurance"),
            rs.getBigDecimal("housing_fund"), rs.getBigDecimal("tax_amount"),
            rs.getBigDecimal("net_amount"), rs.getString("status"), rs.getTimestamp("issued_at"),
            rs.getString("issued_by"));

    public static final RowMapper<BankFileRow> BANK_FILE_MAPPER = (rs, index) -> new BankFileRow(
            rs.getString("id"), rs.getString("batch_id"), rs.getString("file_no"),
            rs.getString("bank_code"), rs.getString("file_name"),
            rs.getBigDecimal("total_amount"), rs.getInt("record_count"), rs.getString("status"),
            rs.getString("content"), rs.getTimestamp("generated_at"), rs.getString("generated_by"));

    public static final RowMapper<AttendanceRow> ATTENDANCE_MAPPER = (rs, index) -> new AttendanceRow(
            rs.getString("employee_id"), rs.getInt("work_days"), rs.getInt("present_days"),
            rs.getBigDecimal("absent_days"), rs.getBigDecimal("leave_days"),
            rs.getBigDecimal("unpaid_leave_days"), rs.getBigDecimal("overtime_hours"),
            rs.getBoolean("month_closed"));

    public static final RowMapper<ApprovalRow> APPROVAL_MAPPER = (rs, index) -> new ApprovalRow(
            rs.getString("id"), rs.getString("action"), rs.getString("decision"),
            rs.getString("operator_id"), rs.getString("operator_name"), rs.getString("comment"),
            rs.getTimestamp("created_at"));

    private static LocalDate localDate(Date date) {
        return date == null ? null : date.toLocalDate();
    }
}

package com.fenglin.cloud.pay.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pay.dao.PayRepository;
import com.fenglin.cloud.pay.dao.PayRepository.AttendanceRow;
import com.fenglin.cloud.pay.dao.PayRepository.BatchRow;
import com.fenglin.cloud.pay.dao.PayRepository.ItemRow;
import com.fenglin.cloud.pay.dao.PayRepository.ProfileRow;
import com.fenglin.cloud.pay.dao.PayRepository.SocialConfigRow;
import com.fenglin.cloud.pay.dao.PayRepository.TaxRow;
import com.fenglin.cloud.pay.dto.PayDtos.ActionRequest;
import com.fenglin.cloud.pay.dto.PayDtos.ApprovalRecord;
import com.fenglin.cloud.pay.dto.PayDtos.ApprovalRequest;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatch;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchDetail;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchPage;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollBatchRequest;
import com.fenglin.cloud.pay.dto.PayDtos.PayrollItem;
import com.fenglin.cloud.pay.dto.PayDtos.SubmitRequest;
import com.fenglin.cloud.pay.dto.PayDtos.TaxRecord;
import com.fenglin.cloud.pay.event.PayTopics;

/**
 * 月度算薪：拉取在职员工薪资档案与考勤月结结果，计算应发、社保、公积金、应纳税所得额、
 * 个税（累计预扣）与实发；工资表经提交、审批、锁定后发放工资条并生成银行代发文件。
 */
@Service
public class PayrollService {

    private static final String BATCH_COLUMNS = """
            id, batch_no, period_no, status, employee_count, gross_total, social_employee_total,
            social_employer_total, fund_employee_total, fund_employer_total, tax_total, net_total,
            attendance_closed, calculated_at, submitted_at, approved_at, approved_by, locked_at,
            remark, created_at, updated_at
            """;

    private static final String ITEM_COLUMNS = """
            id, batch_id, employee_id, employee_no, employee_name, department_id, department_name,
            base_salary, allowance_amount, bonus_amount, overtime_pay, attendance_deduction,
            other_deduction, gross_amount, social_employee, social_employer, fund_employee,
            fund_employer, special_deduction, taxable_income, tax_amount, net_amount, absent_days,
            unpaid_leave_days, leave_days, overtime_hours, cumulative_income, cumulative_tax, remark
            """;

    private static final String TAX_COLUMNS = """
            id, period_no, employee_id, employee_name, gross_amount, social_employee,
            fund_employee, special_deduction, basic_deduction, taxable_income, cumulative_income,
            cumulative_taxable, tax_rate, quick_deduction, cumulative_tax, period_tax
            """;

    private record PriorTax(BigDecimal gross, BigDecimal social, BigDecimal fund,
                            BigDecimal special, BigDecimal tax, int months) {
        static PriorTax empty() {
            return new PriorTax(PaySupport.ZERO, PaySupport.ZERO, PaySupport.ZERO,
                    PaySupport.ZERO, PaySupport.ZERO, 0);
        }
    }

    private record Calculation(BigDecimal baseSalary, BigDecimal allowance, BigDecimal bonus,
                               BigDecimal overtimePay, BigDecimal attendanceDeduction,
                               BigDecimal otherDeduction, BigDecimal gross,
                               BigDecimal socialEmployee, BigDecimal socialEmployer,
                               BigDecimal fundEmployee, BigDecimal fundEmployer,
                               BigDecimal specialDeduction, BigDecimal taxableIncome,
                               BigDecimal taxAmount, BigDecimal netAmount, BigDecimal absentDays,
                               BigDecimal unpaidLeaveDays, BigDecimal leaveDays,
                               BigDecimal overtimeHours, BigDecimal cumulativeIncome,
                               BigDecimal cumulativeTax, BigDecimal basicDeduction,
                               BigDecimal cumulativeTaxable, BigDecimal taxRate,
                               BigDecimal quickDeduction) {
    }

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final PayMasterDataService masterDataService;
    private final PayProfileService profileService;
    private final PayAttendanceService attendanceService;

    public PayrollService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                          AuditClient auditClient, PayMasterDataService masterDataService,
                          PayProfileService profileService, PayAttendanceService attendanceService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.masterDataService = masterDataService;
        this.profileService = profileService;
        this.attendanceService = attendanceService;
    }

    // ---------------------------------------------------------------- 查询

    /**
     * 处理相关数据，入参依次为periodNo 入参、状态、页码、每页条数。
     *
     * @param periodNo periodNo 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public PayrollBatchPage batches(String periodNo, String status, String page, String size) {
        String tenantId = PaySupport.requireTenant();
        int currentPage = PaySupport.page(page);
        int pageSize = PaySupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(periodNo) != null) {
            where.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        if (PaySupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM pay_payroll_batch" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<PayrollBatch> items = jdbc.query("SELECT " + BATCH_COLUMNS
                                + " FROM pay_payroll_batch" + where
                                + " ORDER BY period_no DESC LIMIT ? OFFSET ?",
                        PayRepository.BATCH_MAPPER, pageArgs.toArray()).stream()
                .map(this::toBatch)
                .toList();
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String value : List.of("DRAFT", "PENDING_APPROVAL", "APPROVED", "LOCKED")) {
            counts.put(value, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM pay_payroll_batch WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return new PayrollBatchPage(items, total == null ? 0 : total, currentPage, pageSize, counts);
    }

    /**
     * 处理明细，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 明细
     */
    public PayrollBatchDetail detail(String batchId) {
        String tenantId = PaySupport.requireTenant();
        BatchRow row = requireBatch(tenantId, batchId);
        return new PayrollBatchDetail(toBatch(row), items(batchId), approvals(tenantId, batchId),
                taxRecords(row.periodNo(), null));
    }

    /**
     * 处理相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    public List<PayrollItem> items(String batchId) {
        String tenantId = PaySupport.requireTenant();
        requireBatch(tenantId, batchId);
        return itemRows(tenantId, batchId).stream()
                .map(this::toItem)
                .toList();
    }

    List<ItemRow> itemRows(String tenantId, String batchId) {
        return jdbc.query("SELECT " + ITEM_COLUMNS
                        + " FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?"
                        + " ORDER BY employee_no",
                PayRepository.ITEM_MAPPER, tenantId, batchId);
    }

    /**
     * 处理个税，入参依次为periodNo 入参、员工标识。
     *
     * @param periodNo periodNo 入参
     *
     * @param employeeId 员工标识
     *
     * @return 个税
     */
    public List<TaxRecord> taxRecords(String periodNo, String employeeId) {
        String tenantId = PaySupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(periodNo) != null) {
            where.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        if (PaySupport.trimToNull(employeeId) != null) {
            where.append(" AND employee_id = ?");
            args.add(employeeId.trim());
        }
        return jdbc.query("SELECT " + TAX_COLUMNS + " FROM pay_tax_record" + where
                                + " ORDER BY period_no DESC, employee_id",
                        PayRepository.TAX_MAPPER, args.toArray()).stream()
                .map(this::toTax)
                .toList();
    }

    // ---------------------------------------------------------------- 建批次与算薪

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PayrollBatch create(PayrollBatchRequest request) {
        String tenantId = PaySupport.requireTenant();
        YearMonth period = PaySupport.month(request.periodNo(), "算薪期间");
        String id = PaySupport.id("pbt");
        String batchNo = nextBatchNo(tenantId, period);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pay_payroll_batch (id, tenant_id, batch_no, period_no, status,
                        employee_count, gross_total, social_employee_total, social_employer_total,
                        fund_employee_total, fund_employer_total, tax_total, net_total,
                        attendance_closed, calculated_at, submitted_at, approved_at, approved_by,
                        locked_at, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'DRAFT', 0, 0, 0, 0, 0, 0, 0, 0, FALSE, NULL, NULL, NULL,
                        NULL, NULL, ?, ?, ?)
                    """, id, tenantId, batchNo, period.toString(),
                    PaySupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw PaySupport.conflict("期间 " + period + " 已存在算薪批次，请直接使用该批次");
        }
        audit(tenantId, "PAY_PAYROLL_CREATE", id, "创建算薪批次 " + batchNo + "，期间 " + period);
        return toBatch(requireBatch(tenantId, id));
    }

    /**
     * 计算相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    @Transactional
    public PayrollBatch calculate(String batchId) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = requireBatch(tenantId, batchId);
        requireStatus(batch, PaySupport.STATUS_DRAFT, "算薪");
        List<ProfileRow> profiles = profileService.activeProfiles(tenantId);
        if (profiles.isEmpty()) {
            throw ApiException.unprocessable("当前租户没有启用的员工薪资档案，无法算薪");
        }
        Map<String, AttendanceRow> snapshots = attendanceService.snapshots(tenantId, batch.periodNo());
        boolean attendanceClosed = attendanceService.monthClosed(snapshots);
        Map<String, PriorTax> priorTaxes = priorTaxes(tenantId, batch.periodNo());
        Map<String, SocialConfigRow> configs = new HashMap<>();

        jdbc.update("DELETE FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?",
                tenantId, batchId);
        jdbc.update("DELETE FROM pay_tax_record WHERE tenant_id = ? AND period_no = ?",
                tenantId, batch.periodNo());
        Timestamp now = Timestamp.from(Instant.now());
        for (ProfileRow profile : profiles) {
            SocialConfigRow config = configs.computeIfAbsent(
                    profile.socialCity() == null ? "" : profile.socialCity(),
                    city -> masterDataService.requireConfig(tenantId, city));
            AttendanceRow attendance = snapshots.get(profile.employeeId());
            // 只有 HCM 已月结的快照才参与扣减，避免用未月结的当日口径误扣工资
            if (attendance != null && !attendance.monthClosed()) {
                attendance = null;
            }
            Calculation calculation = calculate(tenantId, batch.periodNo(), profile, config,
                    attendance, priorTaxes.getOrDefault(profile.employeeId(), PriorTax.empty()));
            insertItem(tenantId, batchId, profile, calculation, now);
            insertTaxRecord(tenantId, batch.periodNo(), profile, calculation, now);
        }
        jdbc.update("""
                UPDATE pay_payroll_batch SET
                    employee_count = (SELECT COUNT(*) FROM pay_payroll_item
                        WHERE tenant_id = ? AND batch_id = ?),
                    gross_total = (SELECT COALESCE(SUM(gross_amount), 0) FROM pay_payroll_item
                        WHERE tenant_id = ? AND batch_id = ?),
                    social_employee_total = (SELECT COALESCE(SUM(social_employee), 0)
                        FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?),
                    social_employer_total = (SELECT COALESCE(SUM(social_employer), 0)
                        FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?),
                    fund_employee_total = (SELECT COALESCE(SUM(fund_employee), 0)
                        FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?),
                    fund_employer_total = (SELECT COALESCE(SUM(fund_employer), 0)
                        FROM pay_payroll_item WHERE tenant_id = ? AND batch_id = ?),
                    tax_total = (SELECT COALESCE(SUM(tax_amount), 0) FROM pay_payroll_item
                        WHERE tenant_id = ? AND batch_id = ?),
                    net_total = (SELECT COALESCE(SUM(net_amount), 0) FROM pay_payroll_item
                        WHERE tenant_id = ? AND batch_id = ?),
                    attendance_closed = ?, calculated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, tenantId, batchId, tenantId, batchId, tenantId, batchId, tenantId, batchId,
                tenantId, batchId, tenantId, batchId, tenantId, batchId, tenantId, batchId,
                attendanceClosed, now, now, tenantId, batchId);
        audit(tenantId, "PAY_PAYROLL_CALCULATE", batchId, "算薪批次 " + batch.batchNo()
                + " 计算完成，员工 " + profiles.size() + " 人，考勤月结="
                + (attendanceClosed ? "已同步" : "未同步"));
        return toBatch(requireBatch(tenantId, batchId));
    }

    /**
     * 提交相关数据，入参依次为批次、请求体。
     *
     * @param batchId 批次
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PayrollBatch submit(String batchId, SubmitRequest request) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = requireBatch(tenantId, batchId);
        requireStatus(batch, PaySupport.STATUS_DRAFT, "提交审批");
        if (batch.employeeCount() <= 0) {
            throw ApiException.unprocessable("工资表为空，请先执行算薪");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE pay_payroll_batch SET status = 'PENDING_APPROVAL', submitted_at = ?,"
                        + " updated_at = ? WHERE tenant_id = ? AND id = ?",
                now, now, tenantId, batchId);
        insertApproval(tenantId, batchId, "SUBMIT", null,
                request == null ? null : request.comment(), now);
        audit(tenantId, "PAY_PAYROLL_SUBMIT", batchId, "提交工资表审批 " + batch.batchNo());
        return toBatch(requireBatch(tenantId, batchId));
    }

    /**
     * 审批通过相关数据，入参依次为批次、请求体。
     *
     * @param batchId 批次
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PayrollBatch approve(String batchId, ApprovalRequest request) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = requireBatch(tenantId, batchId);
        requireStatus(batch, PaySupport.STATUS_PENDING_APPROVAL, "审批");
        String decision = PaySupport.enumValue(request == null ? null : request.decision(),
                PaySupport.APPROVAL_DECISIONS, "审批决定", "APPROVE");
        boolean approved = "APPROVE".equals(decision);
        Timestamp now = Timestamp.from(Instant.now());
        if (approved) {
            jdbc.update("""
                    UPDATE pay_payroll_batch SET status = 'APPROVED', approved_at = ?,
                        approved_by = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, now, PaySupport.operatorName(), now, tenantId, batchId);
        } else {
            jdbc.update("""
                    UPDATE pay_payroll_batch SET status = 'DRAFT', updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, batchId);
        }
        insertApproval(tenantId, batchId, approved ? "APPROVE" : "REJECT", decision,
                request == null ? null : request.comment(), now);
        BatchRow updated = requireBatch(tenantId, batchId);
        if (approved) {
            publishApproved(tenantId, updated, now);
        }
        audit(tenantId, approved ? "PAY_PAYROLL_APPROVE" : "PAY_PAYROLL_REJECT", batchId,
                (approved ? "审批通过工资表 " : "驳回工资表 ") + batch.batchNo());
        return toBatch(updated);
    }

    /**
     * 锁定相关数据，入参依次为批次、请求体。
     *
     * @param batchId 批次
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public PayrollBatch lock(String batchId, ActionRequest request) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = requireBatch(tenantId, batchId);
        requireStatus(batch, PaySupport.STATUS_APPROVED, "锁定");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("UPDATE pay_payroll_batch SET status = 'LOCKED', locked_at = ?, updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, now, tenantId, batchId);
        insertApproval(tenantId, batchId, "LOCK", "APPROVE",
                request == null ? null : request.comment(), now);
        audit(tenantId, "PAY_PAYROLL_LOCK", batchId, "锁定工资表 " + batch.batchNo());
        return toBatch(requireBatch(tenantId, batchId));
    }

    // ---------------------------------------------------------------- 计算内核

    private Calculation calculate(String tenantId, String periodNo, ProfileRow profile,
                                  SocialConfigRow config, AttendanceRow attendance,
                                  PriorTax prior) {
        BigDecimal base = PaySupport.money(profile.baseSalary());
        BigDecimal allowance = PaySupport.money(profile.allowanceAmount());
        BigDecimal bonus = PaySupport.money(profile.bonusAmount());
        BigDecimal otherDeduction = PaySupport.money(profile.otherDeduction());
        BigDecimal absentDays = attendance == null ? PaySupport.ZERO
                : PaySupport.money(attendance.absentDays());
        BigDecimal unpaidLeaveDays = attendance == null ? PaySupport.ZERO
                : PaySupport.money(attendance.unpaidLeaveDays());
        BigDecimal leaveDays = attendance == null ? PaySupport.ZERO
                : PaySupport.money(attendance.leaveDays());
        BigDecimal overtimeHours = attendance == null ? PaySupport.ZERO
                : PaySupport.money(attendance.overtimeHours());

        BigDecimal dailyWage = base.divide(PaySupport.MONTHLY_PAY_DAYS, 6, RoundingMode.HALF_UP);
        BigDecimal hourlyWage = dailyWage.divide(new BigDecimal("8"), 6, RoundingMode.HALF_UP);
        BigDecimal overtimePay = PaySupport.money(hourlyWage.multiply(overtimeHours)
                .multiply(new BigDecimal("1.5")));
        BigDecimal attendanceDeduction = PaySupport.money(dailyWage
                .multiply(absentDays.add(unpaidLeaveDays)));
        BigDecimal gross = PaySupport.maxZero(base.add(allowance).add(bonus).add(overtimePay)
                .subtract(attendanceDeduction).subtract(otherDeduction));

        BigDecimal socialBase = PaySupport.clamp(
                profile.socialBase() == null ? base : profile.socialBase(),
                config.socialBaseMin(), config.socialBaseMax());
        BigDecimal socialEmployeeRate = config.pensionEmployeeRate()
                .add(config.medicalEmployeeRate()).add(config.unemploymentEmployeeRate());
        BigDecimal socialEmployerRate = config.pensionEmployerRate()
                .add(config.medicalEmployerRate()).add(config.unemploymentEmployerRate())
                .add(config.injuryEmployerRate()).add(config.maternityEmployerRate());
        BigDecimal socialEmployee = PaySupport.money(socialBase.multiply(socialEmployeeRate));
        BigDecimal socialEmployer = PaySupport.money(socialBase.multiply(socialEmployerRate));
        BigDecimal fundBase = PaySupport.clamp(
                profile.housingFundBase() == null ? base : profile.housingFundBase(),
                config.housingFundBaseMin(), config.housingFundBaseMax());
        BigDecimal fundEmployee = PaySupport.money(fundBase.multiply(config.housingFundEmployeeRate()));
        BigDecimal fundEmployer = PaySupport.money(fundBase.multiply(config.housingFundEmployerRate()));

        BigDecimal special = masterDataService.specialDeductionTotal(tenantId,
                profile.employeeId(), periodNo);
        BigDecimal monthlyTaxable = PaySupport.maxZero(gross.subtract(socialEmployee)
                .subtract(fundEmployee).subtract(PaySupport.BASIC_DEDUCTION).subtract(special));
        int months = prior.months() + 1;
        BigDecimal basicDeduction = PaySupport.money(PaySupport.BASIC_DEDUCTION
                .multiply(BigDecimal.valueOf(months)));
        BigDecimal cumulativeIncome = PaySupport.money(prior.gross().add(gross));
        BigDecimal cumulativeDeduction = basicDeduction.add(prior.social()).add(socialEmployee)
                .add(prior.fund()).add(fundEmployee).add(prior.special()).add(special);
        BigDecimal cumulativeTaxable = PaySupport.maxZero(cumulativeIncome
                .subtract(cumulativeDeduction));
        PayTaxCalculator.Result tax = PayTaxCalculator.compute(cumulativeTaxable, prior.tax());
        BigDecimal net = PaySupport.maxZero(gross.subtract(socialEmployee).subtract(fundEmployee)
                .subtract(tax.periodTax()));
        return new Calculation(base, allowance, bonus, overtimePay, attendanceDeduction,
                otherDeduction, gross, socialEmployee, socialEmployer, fundEmployee, fundEmployer,
                special, monthlyTaxable, tax.periodTax(), net, absentDays, unpaidLeaveDays,
                leaveDays, overtimeHours, cumulativeIncome, tax.cumulativeTax(), basicDeduction,
                cumulativeTaxable, tax.rate(), tax.quickDeduction());
    }

    private Map<String, PriorTax> priorTaxes(String tenantId, String periodNo) {
        YearMonth period = YearMonth.parse(periodNo);
        String yearStart = period.getYear() + "-01";
        Map<String, PriorTax> result = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT employee_id, COALESCE(SUM(gross_amount), 0) gross_total,
                               COALESCE(SUM(social_employee), 0) social_total,
                               COALESCE(SUM(fund_employee), 0) fund_total,
                               COALESCE(SUM(special_deduction), 0) special_total,
                               COALESCE(SUM(period_tax), 0) tax_total, COUNT(*) months
                        FROM pay_tax_record
                        WHERE tenant_id = ? AND period_no >= ? AND period_no < ?
                        GROUP BY employee_id
                        """,
                rs -> {
                    result.put(rs.getString("employee_id"),
                            new PriorTax(rs.getBigDecimal("gross_total"),
                                    rs.getBigDecimal("social_total"),
                                    rs.getBigDecimal("fund_total"),
                                    rs.getBigDecimal("special_total"),
                                    rs.getBigDecimal("tax_total"), rs.getInt("months")));
                }, tenantId, yearStart, periodNo);
        return result;
    }

    private void insertItem(String tenantId, String batchId, ProfileRow profile,
                            Calculation calculation, Timestamp now) {
        jdbc.update("""
                INSERT INTO pay_payroll_item (id, tenant_id, batch_id, employee_id, employee_no,
                    employee_name, department_id, department_name, base_salary, allowance_amount,
                    bonus_amount, overtime_pay, attendance_deduction, other_deduction, gross_amount,
                    social_employee, social_employer, fund_employee, fund_employer,
                    special_deduction, taxable_income, tax_amount, net_amount, absent_days,
                    unpaid_leave_days, leave_days, overtime_hours, cumulative_income,
                    cumulative_tax, remark, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    ?, ?, ?, ?, ?, ?, ?)
                """, PaySupport.id("pit"), tenantId, batchId, profile.employeeId(),
                profile.employeeNo(), profile.employeeName(), profile.departmentId(),
                profile.departmentName(), calculation.baseSalary(), calculation.allowance(),
                calculation.bonus(), calculation.overtimePay(), calculation.attendanceDeduction(),
                calculation.otherDeduction(), calculation.gross(),
                calculation.socialEmployee(), calculation.socialEmployer(),
                calculation.fundEmployee(), calculation.fundEmployer(),
                calculation.specialDeduction(), calculation.taxableIncome(),
                calculation.taxAmount(), calculation.netAmount(), calculation.absentDays(),
                calculation.unpaidLeaveDays(), calculation.leaveDays(),
                calculation.overtimeHours(), calculation.cumulativeIncome(),
                calculation.cumulativeTax(), "按薪资档案与考勤月结结果计算", now);
    }

    private void insertTaxRecord(String tenantId, String periodNo, ProfileRow profile,
                                 Calculation calculation, Timestamp now) {
        jdbc.update("""
                INSERT INTO pay_tax_record (id, tenant_id, period_no, employee_id, employee_name,
                    gross_amount, social_employee, fund_employee, special_deduction,
                    basic_deduction, taxable_income, cumulative_income, cumulative_taxable,
                    tax_rate, quick_deduction, cumulative_tax, period_tax, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, PaySupport.id("ptr"), tenantId, periodNo, profile.employeeId(),
                profile.employeeName(), calculation.gross(), calculation.socialEmployee(),
                calculation.fundEmployee(), calculation.specialDeduction(),
                calculation.basicDeduction(), calculation.taxableIncome(),
                calculation.cumulativeIncome(), calculation.cumulativeTaxable(),
                calculation.taxRate(), calculation.quickDeduction(),
                calculation.cumulativeTax(), calculation.taxAmount(), now);
    }

    // ---------------------------------------------------------------- 内部

    BatchRow requireBatch(String tenantId, String batchId) {
        return jdbc.query("SELECT " + BATCH_COLUMNS
                                + " FROM pay_payroll_batch WHERE tenant_id = ? AND id = ?",
                        PayRepository.BATCH_MAPPER, tenantId, batchId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("算薪批次不存在：" + batchId));
    }

    private void requireStatus(BatchRow row, String expected, String action) {
        if (!expected.equals(row.status())) {
            throw PaySupport.conflict("只有状态为" + PaySupport.statusLabel(expected)
                    + "的批次可以" + action + "，当前状态：" + PaySupport.statusLabel(row.status()));
        }
    }

    private String nextBatchNo(String tenantId, YearMonth period) {
        Integer total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pay_payroll_batch WHERE tenant_id = ? AND period_no = ?
                """, Integer.class, tenantId, period.toString());
        return "PAY-" + period.toString().replace("-", "") + "-"
                + String.format("%03d", (total == null ? 0 : total) + 1);
    }

    private List<ApprovalRecord> approvals(String tenantId, String batchId) {
        return jdbc.query("""
                        SELECT id, action, decision, operator_id, operator_name, comment, created_at
                        FROM pay_approval WHERE tenant_id = ? AND batch_id = ?
                        ORDER BY created_at, id
                        """, PayRepository.APPROVAL_MAPPER, tenantId, batchId).stream()
                .map(row -> new ApprovalRecord(row.id(), row.action(), row.decision(),
                        row.operatorId(), row.operatorName(), row.comment(),
                        PaySupport.iso(row.createdAt())))
                .toList();
    }

    private void insertApproval(String tenantId, String batchId, String action, String decision,
                                String comment, Timestamp now) {
        jdbc.update("""
                INSERT INTO pay_approval (id, tenant_id, batch_id, action, decision, operator_id,
                    operator_name, comment, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, PaySupport.id("pap"), tenantId, batchId, action, decision,
                PaySupport.operatorId(), PaySupport.operatorName(),
                PaySupport.trimToNull(comment), now);
    }

    private void publishApproved(String tenantId, BatchRow row, Timestamp approvedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("batchId", row.id());
        payload.put("batchNo", row.batchNo());
        payload.put("periodNo", row.periodNo());
        payload.put("tenantId", tenantId);
        payload.put("employeeCount", row.employeeCount());
        payload.put("grossTotal", row.grossTotal());
        payload.put("socialEmployeeTotal", row.socialEmployeeTotal());
        payload.put("socialEmployerTotal", row.socialEmployerTotal());
        payload.put("fundEmployeeTotal", row.fundEmployeeTotal());
        payload.put("fundEmployerTotal", row.fundEmployerTotal());
        payload.put("taxTotal", row.taxTotal());
        payload.put("netTotal", row.netTotal());
        payload.put("currency", PaySupport.DEFAULT_CURRENCY);
        payload.put("approvedBy", row.approvedBy());
        payload.put("approvedAt", approvedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(PayTopics.PAYROLL_APPROVED, PayTopics.PAYROLL_APPROVED, payload);
    }

    private PayrollBatch toBatch(BatchRow row) {
        return new PayrollBatch(row.id(), row.batchNo(), row.periodNo(), row.status(),
                PaySupport.statusLabel(row.status()), row.employeeCount(),
                PaySupport.money(row.grossTotal()), PaySupport.money(row.socialEmployeeTotal()),
                PaySupport.money(row.socialEmployerTotal()),
                PaySupport.money(row.fundEmployeeTotal()),
                PaySupport.money(row.fundEmployerTotal()), PaySupport.money(row.taxTotal()),
                PaySupport.money(row.netTotal()), row.attendanceClosed(),
                PaySupport.iso(row.calculatedAt()), PaySupport.iso(row.submittedAt()),
                PaySupport.iso(row.approvedAt()), row.approvedBy(),
                PaySupport.iso(row.lockedAt()), row.remark(), PaySupport.iso(row.createdAt()),
                PaySupport.iso(row.updatedAt()));
    }

    private PayrollItem toItem(ItemRow row) {
        return new PayrollItem(row.id(), row.batchId(), row.employeeId(), row.employeeNo(),
                row.employeeName(), row.departmentId(), row.departmentName(),
                PaySupport.money(row.baseSalary()), PaySupport.money(row.allowanceAmount()),
                PaySupport.money(row.bonusAmount()), PaySupport.money(row.overtimePay()),
                PaySupport.money(row.attendanceDeduction()),
                PaySupport.money(row.otherDeduction()), PaySupport.money(row.grossAmount()),
                PaySupport.money(row.socialEmployee()), PaySupport.money(row.socialEmployer()),
                PaySupport.money(row.fundEmployee()), PaySupport.money(row.fundEmployer()),
                PaySupport.money(row.specialDeduction()), PaySupport.money(row.taxableIncome()),
                PaySupport.money(row.taxAmount()), PaySupport.money(row.netAmount()),
                PaySupport.money(row.absentDays()), PaySupport.money(row.unpaidLeaveDays()),
                PaySupport.money(row.leaveDays()), PaySupport.money(row.overtimeHours()),
                PaySupport.money(row.cumulativeIncome()), PaySupport.money(row.cumulativeTax()),
                row.remark());
    }

    private TaxRecord toTax(TaxRow row) {
        return new TaxRecord(row.id(), row.periodNo(), row.employeeId(), row.employeeName(),
                PaySupport.money(row.grossAmount()), PaySupport.money(row.socialEmployee()),
                PaySupport.money(row.fundEmployee()), PaySupport.money(row.specialDeduction()),
                PaySupport.money(row.basicDeduction()), PaySupport.money(row.taxableIncome()),
                PaySupport.money(row.cumulativeIncome()),
                PaySupport.money(row.cumulativeTaxable()), PaySupport.rate(row.taxRate()),
                PaySupport.money(row.quickDeduction()), PaySupport.money(row.cumulativeTax()),
                PaySupport.money(row.periodTax()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pay_payroll_batch",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    static LocalDate periodEnd(String periodNo) {
        return YearMonth.parse(periodNo).atEndOfMonth();
    }

    static Set<String> statuses() {
        return PaySupport.BATCH_STATUSES;
    }
}

package com.fenglin.cloud.pay.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pay.dao.PayRepository;
import com.fenglin.cloud.pay.dao.PayRepository.BatchRow;
import com.fenglin.cloud.pay.dao.PayRepository.ItemRow;
import com.fenglin.cloud.pay.dao.PayRepository.ProfileRow;
import com.fenglin.cloud.pay.dto.PayDtos.BankFile;
import com.fenglin.cloud.pay.dto.PayDtos.Payslip;
import com.fenglin.cloud.pay.dto.PayDtos.PayslipIssueResult;
import com.fenglin.cloud.pay.dto.PayDtos.PayslipPage;
import com.fenglin.cloud.pay.event.PayTopics;

/**
 * 工资条发放与银行代发文件：审批通过后按工资表逐人生成工资条并发布
 * {@code fl.pay.payslip.issued.v1}；银行文件按批次幂等生成，供财务提交代发。
 */
@Service
public class PayPayslipService {

    private static final String PAYSLIP_COLUMNS = """
            s.id, s.batch_id, s.period_no, s.employee_id, s.employee_no, s.employee_name,
            s.department_name, s.gross_amount, s.social_insurance, s.housing_fund, s.tax_amount,
            s.net_amount, s.status, s.issued_at, s.issued_by,
            i.base_salary, i.allowance_amount, i.bonus_amount, i.overtime_pay,
            i.attendance_deduction, i.other_deduction
            """;

    private static final String PAYSLIP_FROM = """
            FROM pay_payslip s
            JOIN pay_payroll_item i
              ON i.tenant_id = s.tenant_id AND i.batch_id = s.batch_id
             AND i.employee_id = s.employee_id
            """;

    private static final RowMapper<Payslip> PAYSLIP_MAPPER = (rs, index) -> new Payslip(
            rs.getString("id"), rs.getString("batch_id"), rs.getString("period_no"),
            rs.getString("employee_id"), rs.getString("employee_no"), rs.getString("employee_name"),
            rs.getString("department_name"), rs.getBigDecimal("base_salary"),
            rs.getBigDecimal("allowance_amount"), rs.getBigDecimal("bonus_amount"),
            rs.getBigDecimal("overtime_pay"), rs.getBigDecimal("attendance_deduction"),
            rs.getBigDecimal("other_deduction"), rs.getBigDecimal("gross_amount"),
            rs.getBigDecimal("social_insurance"), rs.getBigDecimal("housing_fund"),
            rs.getBigDecimal("tax_amount"), rs.getBigDecimal("net_amount"),
            rs.getString("status"), PaySupport.iso(rs.getTimestamp("issued_at")),
            rs.getString("issued_by"));

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final PayrollService payrollService;
    private final PayAttendanceClient hcmClient;
    private final PayAudit audit;

    public PayPayslipService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                             PayrollService payrollService, PayAttendanceClient hcmClient,
                             PayAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.payrollService = payrollService;
        this.hcmClient = hcmClient;
        this.audit = audit;
    }

    /**
     * 员工自助范围：仅持有工资条权限（无 pay:read）的账号强制本人，未绑定员工时返回空范围。
     * 返回 null 表示全量薪酬权限，不需要追加员工过滤。
     */
    private String selfEmployeeScope(String tenantId) {
        if (TenantContext.permissions().contains("pay:read")) {
            return null;
        }
        String employeeId = hcmClient.findEmployeeIdByUser(tenantId, TenantContext.userId());
        return employeeId == null ? "" : employeeId;
    }

    /**
     * 处理相关数据，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 相关数据
     */
    @Transactional
    public PayslipIssueResult issue(String batchId) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = payrollService.requireBatch(tenantId, batchId);
        if (!Set.of(PaySupport.STATUS_APPROVED, PaySupport.STATUS_LOCKED).contains(batch.status())) {
            throw PaySupport.conflict("只有审批通过或已锁定的工资表可以发放工资条，当前状态："
                    + PaySupport.statusLabel(batch.status()));
        }
        List<ItemRow> items = payrollService.itemRows(tenantId, batchId);
        int issued = 0;
        int existing = 0;
        Timestamp now = Timestamp.from(Instant.now());
        for (ItemRow item : items) {
            if (findPayslip(tenantId, batchId, item.employeeId()).isPresent()) {
                existing++;
                continue;
            }
            String payslipId = PaySupport.id("psl");
            try {
                jdbc.update("""
                        INSERT INTO pay_payslip (id, tenant_id, batch_id, period_no, employee_id,
                            employee_no, employee_name, department_name, gross_amount,
                            social_insurance, housing_fund, tax_amount, net_amount, status,
                            issued_at, issued_by, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?, ?)
                        """, payslipId, tenantId, batchId, batch.periodNo(), item.employeeId(),
                        item.employeeNo(), item.employeeName(), item.departmentName(),
                        item.grossAmount(), item.socialEmployee(), item.fundEmployee(),
                        item.taxAmount(), item.netAmount(), now, PaySupport.operatorName(), now);
            } catch (DuplicateKeyException ex) {
                existing++;
                continue;
            }
            issued++;
            publishIssued(tenantId, batch, item, payslipId, now);
        }
        List<Payslip> payslips = list(null, batchId, null, "1", "100").items();
        audit.record("PAY_PAYSLIP_ISSUE", "pay_batch", batchId,
                "发放工资条：期间=" + batch.periodNo() + "，新增=" + issued + "，已存在=" + existing);
        return new PayslipIssueResult(batchId, batch.periodNo(), issued, existing, payslips);
    }

    public PayslipPage list(String periodNo, String batchId, String employeeId, String page,
                            String size) {
        String tenantId = PaySupport.requireTenant();
        int currentPage = PaySupport.page(page);
        int pageSize = PaySupport.size(size);
        String scoped = selfEmployeeScope(tenantId);
        if (scoped != null) {
            if (scoped.isBlank()) {
                return new PayslipPage(List.of(), 0, currentPage, pageSize);
            }
            employeeId = scoped;
        }
        StringBuilder where = new StringBuilder(" WHERE s.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (PaySupport.trimToNull(periodNo) != null) {
            where.append(" AND s.period_no = ?");
            args.add(periodNo.trim());
        }
        if (PaySupport.trimToNull(batchId) != null) {
            where.append(" AND s.batch_id = ?");
            args.add(batchId.trim());
        }
        if (PaySupport.trimToNull(employeeId) != null) {
            where.append(" AND s.employee_id = ?");
            args.add(employeeId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) " + PAYSLIP_FROM + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Payslip> items = jdbc.query("SELECT " + PAYSLIP_COLUMNS + " " + PAYSLIP_FROM + where
                        + " ORDER BY s.period_no DESC, s.employee_no LIMIT ? OFFSET ?",
                PAYSLIP_MAPPER, pageArgs.toArray());
        return new PayslipPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为payslipId 入参。
     *
     * @param payslipId payslipId 入参
     *
     * @return 明细
     */
    public Payslip detail(String payslipId) {
        String tenantId = PaySupport.requireTenant();
        Payslip payslip = jdbc.query("SELECT " + PAYSLIP_COLUMNS + " " + PAYSLIP_FROM
                                + " WHERE s.tenant_id = ? AND s.id = ?",
                        PAYSLIP_MAPPER, tenantId, payslipId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("工资条不存在：" + payslipId));
        String scoped = selfEmployeeScope(tenantId);
        if (scoped != null && !scoped.equals(payslip.employeeId())) {
            throw ApiException.forbidden("员工自助只能查看本人工资条");
        }
        return payslip;
    }

    /**
     * 处理银行文件，入参依次为批次。
     *
     * @param batchId 批次
     *
     * @return 银行文件
     */
    @Transactional
    public BankFile bankFile(String batchId) {
        String tenantId = PaySupport.requireTenant();
        BatchRow batch = payrollService.requireBatch(tenantId, batchId);
        if (!Set.of(PaySupport.STATUS_APPROVED, PaySupport.STATUS_LOCKED).contains(batch.status())) {
            throw PaySupport.conflict("只有审批通过或已锁定的工资表可以生成银行代发文件，当前状态："
                    + PaySupport.statusLabel(batch.status()));
        }
        Optional<BankFile> existing = findBankFile(tenantId, batchId);
        if (existing.isPresent()) {
            return existing.get();
        }
        List<ItemRow> items = payrollService.itemRows(tenantId, batchId);
        if (items.isEmpty()) {
            throw ApiException.unprocessable("工资表为空，无法生成银行代发文件");
        }
        Map<String, ProfileRow> profiles = new LinkedHashMap<>();
        jdbc.query("SELECT id, employee_id, employee_no, employee_name, department_id,"
                        + " department_name, legal_entity_id, base_salary, allowance_amount,"
                        + " bonus_amount, other_deduction, social_city, social_base,"
                        + " housing_fund_base, bank_name, bank_account_name, bank_account_no,"
                        + " effective_date, status, remark, created_at, updated_at"
                        + " FROM pay_salary_profile WHERE tenant_id = ?",
                PayRepository.PROFILE_MAPPER, tenantId)
                .forEach(profile -> profiles.put(profile.employeeId(), profile));
        StringBuilder content = new StringBuilder("工号,姓名,开户银行,银行账号,实发金额,摘要\n");
        BigDecimal total = PaySupport.ZERO;
        for (ItemRow item : items) {
            ProfileRow profile = profiles.get(item.employeeId());
            content.append(csv(item.employeeNo())).append(',')
                    .append(csv(item.employeeName())).append(',')
                    .append(csv(profile == null ? null : profile.bankName())).append(',')
                    .append(csv(profile == null ? null : profile.bankAccountNo())).append(',')
                    .append(item.netAmount().toPlainString()).append(',')
                    .append(csv("工资发放 " + batch.periodNo())).append('\n');
            total = total.add(item.netAmount());
        }
        String id = PaySupport.id("pbf");
        String fileNo = "BANK-" + batch.periodNo().replace("-", "") + "-001";
        String fileName = "代发工资-" + batch.periodNo() + ".csv";
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pay_bank_file (id, tenant_id, batch_id, file_no, bank_code, file_name,
                    total_amount, record_count, status, content, generated_at, generated_by,
                    created_at)
                VALUES (?, ?, ?, ?, 'ICBC', ?, ?, ?, 'GENERATED', ?, ?, ?, ?)
                """, id, tenantId, batchId, fileNo, fileName, PaySupport.money(total), items.size(),
                content.toString(), now, PaySupport.operatorName(), now);
        audit.record("PAY_BANK_FILE_EXPORT", "pay_bank_file", id,
                "导出银行代发文件：期间=" + batch.periodNo() + "，笔数=" + items.size()
                        + "，合计=" + PaySupport.money(total));
        return findBankFile(tenantId, batchId)
                .orElseThrow(() -> ApiException.conflict("银行代发文件生成失败，请重试"));
    }

    private Optional<BankFile> findBankFile(String tenantId, String batchId) {
        return jdbc.query("""
                        SELECT id, batch_id, file_no, bank_code, file_name, total_amount,
                               record_count, status, content, generated_at, generated_by
                        FROM pay_bank_file WHERE tenant_id = ? AND batch_id = ?
                        """, PayRepository.BANK_FILE_MAPPER, tenantId, batchId).stream()
                .findFirst()
                .map(row -> new BankFile(row.id(), row.batchId(), row.fileNo(), row.bankCode(),
                        row.fileName(), PaySupport.money(row.totalAmount()), row.recordCount(),
                        row.status(), PaySupport.iso(row.generatedAt()), row.generatedBy(),
                        row.content()));
    }

    private Optional<Payslip> findPayslip(String tenantId, String batchId, String employeeId) {
        return jdbc.query("SELECT " + PAYSLIP_COLUMNS + " " + PAYSLIP_FROM
                                + " WHERE s.tenant_id = ? AND s.batch_id = ? AND s.employee_id = ?",
                        PAYSLIP_MAPPER, tenantId, batchId, employeeId).stream().findFirst();
    }

    private void publishIssued(String tenantId, BatchRow batch, ItemRow item, String payslipId,
                               Timestamp issuedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("payslipId", payslipId);
        payload.put("batchId", batch.id());
        payload.put("batchNo", batch.batchNo());
        payload.put("periodNo", batch.periodNo());
        payload.put("tenantId", tenantId);
        payload.put("employeeId", item.employeeId());
        payload.put("employeeNo", item.employeeNo());
        payload.put("employeeName", item.employeeName());
        payload.put("grossAmount", item.grossAmount());
        payload.put("taxAmount", item.taxAmount());
        payload.put("netAmount", item.netAmount());
        payload.put("currency", PaySupport.DEFAULT_CURRENCY);
        payload.put("issuedBy", TenantContext.userName());
        payload.put("issuedAt", issuedAt.toInstant().toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(PayTopics.PAYSLIP_ISSUED, PayTopics.PAYSLIP_ISSUED, payload);
    }

    private static String csv(String value) {
        if (value == null) {
            return "";
        }
        String text = value.trim();
        if (text.contains(",") || text.contains("\"") || text.contains("\n")) {
            return "\"" + text.replace("\"", "\"\"") + "\"";
        }
        return text;
    }
}

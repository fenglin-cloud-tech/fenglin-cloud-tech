package com.fenglin.talent.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.PageResult;
import com.fenglin.common.security.FieldVisibilityPolicy;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.talent.TalentErrorCode;
import com.fenglin.talent.client.FinanceClient;
import com.fenglin.talent.mapper.PayrollMapper;
import com.fenglin.talent.support.Rows;
import com.fenglin.talent.support.TalentAudit;
import com.fenglin.talent.support.TalentContext;
import com.fenglin.talent.support.TalentCrypto;
import com.fenglin.talent.web.dto.TalentDtos.BankAccountUpsertRequest;
import com.fenglin.talent.web.dto.TalentDtos.BankAccountView;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchCreateRequest;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchFailure;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchItemView;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchReceiptRequest;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchReceiptResult;
import com.fenglin.talent.web.dto.TalentDtos.PayBatchView;
import com.fenglin.talent.web.dto.TalentDtos.VoucherDraftResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * TAL-14 薪酬发放批次：代发银行账户、批次生成、银行代发文件、人工回单、凭证草稿。
 *
 * <p>不做银企直连：银行文件由人工下载后上传银行，回单由人工登记；全部回单成功才把发放单置 PAID。
 * 个税在核算阶段按累计预扣法本地计算，批次金额取核算结果快照。</p>
 */
@Service
@Transactional(readOnly = true)
public class PayrollBatchService {

    private static final String SUBJECT_SALARY_PAYABLE = "2211";
    private static final String SUBJECT_BANK = "1002";
    private static final String SUBJECT_IIT = "2221";
    private static final String SUBJECT_OTHER_PAYABLE = "2241";

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final PayrollMapper payrollMapper;
    private final TalentCrypto crypto;
    private final TalentAudit audit;
    private final FinanceClient financeClient;

    public PayrollBatchService(PayrollMapper payrollMapper, TalentCrypto crypto, TalentAudit audit,
                               FinanceClient financeClient) {
        this.payrollMapper = payrollMapper;
        this.crypto = crypto;
        this.audit = audit;
        this.financeClient = financeClient;
    }

    // ---------- 员工代发银行账户 ----------

    @Transactional
    public BankAccountView upsertBankAccount(BankAccountUpsertRequest request) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        if (request == null || request.employeeId() == null || blank(request.accountName())
                || blank(request.bankName()) || blank(request.accountNo())) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "员工、户名、开户行与账号不能为空");
        }
        long employeeId = request.employeeId();
        if (payrollMapper.findEmployeeBasic(tenantId, employeeId) == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "员工不存在");
        }
        String accountNo = request.accountNo().trim();
        String enc = crypto.encrypt(tenantId, "talent_employee_bank_account", "account_no", accountNo);
        String hash = crypto.hash(tenantId, accountNo);
        String masked = maskAccount(accountNo);
        Map<String, Object> existing = payrollMapper.findActiveBankAccount(tenantId, employeeId);
        if (existing == null) {
            payrollMapper.insertBankAccount(IdWorker.getId(), tenantId, employeeId,
                    request.accountName().trim(), request.bankName().trim(), enc, hash, masked, userId);
        } else if (payrollMapper.updateBankAccount(tenantId, Rows.lngVal(existing, "id"),
                request.accountName().trim(), request.bankName().trim(), enc, hash, masked, userId) == 0) {
            throw new BizException(TalentErrorCode.STATE_CONFLICT, "银行账户已被并发修改，请刷新后重试");
        }
        audit.publish("TALENT_BANK_ACCOUNT_UPSERTED", "UPDATE", "talent_employee_bank_account", employeeId,
                "HIGH");
        return toBankAccountView(payrollMapper.listBankAccounts(tenantId, employeeId).get(0));
    }

    public List<BankAccountView> bankAccounts(Long employeeId) {
        long tenantId = TalentContext.tenantId();
        List<BankAccountView> views = new ArrayList<>();
        for (Map<String, Object> row : payrollMapper.listBankAccounts(tenantId, employeeId)) {
            views.add(toBankAccountView(row));
        }
        return views;
    }

    // ---------- 发放批次 ----------

    @Transactional
    public PayBatchView createBatch(PayBatchCreateRequest request, String permissions) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        if (request == null || request.slipId() == null) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "发放单不能为空");
        }
        long slipId = request.slipId();
        Map<String, Object> slip = payrollMapper.findSlip(tenantId, slipId);
        if (slip == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "发放单不存在");
        }
        if (!"APPROVED".equals(Rows.str(slip, "slipStatus"))) {
            throw new BizException(TalentErrorCode.PAYROLL_SLIP_STATE_INVALID, "仅审批通过的发放单可生成发放批次");
        }
        if (payrollMapper.findBatchBySlip(tenantId, slipId) != null) {
            throw new BizException(TalentErrorCode.STATE_CONFLICT, "该发放单已存在发放批次");
        }
        long periodId = Rows.lngVal(slip, "periodId");
        List<Map<String, Object>> records = payrollMapper.listRecordsForBatch(tenantId, periodId);
        if (records.isEmpty()) {
            throw new BizException(TalentErrorCode.PAYROLL_CALCULATION_EMPTY, "发放单对应周期没有核算明细");
        }
        List<String> missing = new ArrayList<>();
        List<Map<String, Object>> items = new ArrayList<>();
        BigDecimal grossTotal = BigDecimal.ZERO;
        BigDecimal taxTotal = BigDecimal.ZERO;
        BigDecimal otherTotal = BigDecimal.ZERO;
        BigDecimal netTotal = BigDecimal.ZERO;
        for (Map<String, Object> record : records) {
            long employeeId = Rows.lngVal(record, "employeeId");
            Map<String, Object> account = payrollMapper.findActiveBankAccount(tenantId, employeeId);
            if (account == null || blank(Rows.str(account, "accountNoEnc"))) {
                missing.add(Rows.str(record, "employeeName") + "(" + Rows.lngVal(record, "employeeId") + ")");
                continue;
            }
            BigDecimal gross = money(Rows.dec(record, "grossPay"));            BigDecimal tax = money(Rows.dec(record, "taxAmount"));
            BigDecimal deduction = money(Rows.dec(record, "deductionTotal"));
            BigDecimal other = money(deduction.subtract(tax));
            if (other.signum() < 0) {
                other = BigDecimal.ZERO;
            }
            BigDecimal net = money(Rows.dec(record, "netPay"));
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("employeeId", employeeId);
            item.put("employeeName", Rows.str(record, "employeeName"));
            item.put("bankName", Rows.str(account, "bankName"));
            item.put("accountName", Rows.str(account, "accountName"));
            item.put("accountNoEnc", Rows.str(account, "accountNoEnc"));
            item.put("accountNoMasked", Rows.str(account, "accountNoMasked"));
            item.put("grossPay", gross);
            item.put("taxAmount", tax);
            item.put("otherDeduction", other);
            item.put("netPay", net);
            items.add(item);
            grossTotal = grossTotal.add(gross);
            taxTotal = taxTotal.add(tax);
            otherTotal = otherTotal.add(other);
            netTotal = netTotal.add(net);
        }
        if (!missing.isEmpty()) {
            throw new BizException(TalentErrorCode.PAYROLL_BANK_ACCOUNT_MISSING,
                    "以下员工未维护代发银行账户：" + String.join("、", missing));
        }
        long batchId = IdWorker.getId();
        String batchNo = payrollMapper.nextBatchNo();
        payrollMapper.insertBatch(batchId, tenantId, batchNo, slipId, periodId, items.size(), grossTotal,
                taxTotal, otherTotal, netTotal, trimToNull(request.bankCode()), trimToNull(request.remark()),
                userId);
        for (Map<String, Object> item : items) {
            payrollMapper.insertBatchItem(IdWorker.getId(), tenantId, batchId,
                    Rows.lngVal(item, "employeeId"), Rows.str(item, "employeeName"),
                    Rows.str(item, "bankName"), Rows.str(item, "accountName"),
                    Rows.str(item, "accountNoEnc"), Rows.str(item, "accountNoMasked"),
                    Rows.dec(item, "grossPay"), Rows.dec(item, "taxAmount"),
                    Rows.dec(item, "otherDeduction"), Rows.dec(item, "netPay"), userId);
        }
        audit.publish("TALENT_PAY_BATCH_CREATED", "CREATE", "talent_pay_batch", batchId, "HIGH");
        return batch(batchId, permissions);
    }

    public PageResult<PayBatchView> batches(Integer page, Integer size, String permissions) {
        long tenantId = TalentContext.tenantId();
        int pageNo = TalentContext.page(page);
        int pageSize = TalentContext.size(size);
        boolean visible = amountVisible(permissions);
        List<PayBatchView> views = payrollMapper
                .listBatches(tenantId, pageSize, (pageNo - 1) * pageSize)
                .stream().map(row -> toBatchView(row, null, visible)).toList();
        return PageResult.of(views, payrollMapper.countBatches(tenantId), pageNo, pageSize);
    }

    public PayBatchView batch(long batchId, String permissions) {
        long tenantId = TalentContext.tenantId();
        Map<String, Object> row = requireBatch(tenantId, batchId);
        List<PayBatchItemView> items = new ArrayList<>();
        for (Map<String, Object> item : payrollMapper.listBatchItems(tenantId, batchId)) {
            items.add(toItemView(item, amountVisible(permissions)));
        }
        return toBatchView(row, items, amountVisible(permissions));
    }

    /** 银行代发文件：CSV（UTF-8），包含明细、合计与批次号，供人工上传银行。 */
    @Transactional
    public BankFile exportBankFile(long batchId, String permissions) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        Map<String, Object> batch = requireBatch(tenantId, batchId);
        String status = Rows.str(batch, "batchStatus");
        if (!"CREATED".equals(status) && !"EXPORTED".equals(status)) {
            throw new BizException(TalentErrorCode.PAYROLL_BATCH_STATE_INVALID, "当前批次状态不可导出银行文件");
        }
        List<Map<String, Object>> items = payrollMapper.listBatchItems(tenantId, batchId);
        StringBuilder csv = new StringBuilder();
        String batchNo = Rows.str(batch, "batchNo");
        csv.append("# 代发批次,").append(batchNo)
                .append(",日期,").append(LocalDate.now().format(DATE_FORMAT))
                .append(",笔数,").append(items.size())
                .append(",合计,").append(money(Rows.dec(batch, "netTotal")).toPlainString())
                .append("\r\n");
        csv.append("序号,收款人户名,收款账号,开户行,金额,摘要\r\n");
        int index = 1;
        for (Map<String, Object> item : items) {
            String accountNo = crypto.decrypt(tenantId, "talent_employee_bank_account", "account_no",
                    Rows.str(item, "accountNoEnc"));
            if (blank(accountNo)) {
                throw new BizException(TalentErrorCode.PAYROLL_BANK_ACCOUNT_MISSING, "批次中存在账号缺失的明细");
            }
            csv.append(index++).append(',')
                    .append(csvCell(Rows.str(item, "accountName"))).append(',')
                    .append(csvCell(accountNo)).append(',')
                    .append(csvCell(Rows.str(item, "bankName"))).append(',')
                    .append(money(Rows.dec(item, "netPay")).toPlainString()).append(',')
                    .append("工资\r\n");
        }
        csv.append("# 合计,").append(items.size()).append(',')
                .append(money(Rows.dec(batch, "netTotal")).toPlainString()).append("\r\n");
        byte[] content = csv.toString().getBytes(StandardCharsets.UTF_8);
        String fileName = "bank-" + batchNo + ".csv";
        String sha256 = sha256(content);
        if (payrollMapper.markBatchExported(tenantId, batchId, fileName, sha256, userId) == 0) {
            throw new BizException(TalentErrorCode.STATE_CONFLICT, "批次状态已变化，请刷新后重试");
        }
        audit.publish("TALENT_PAY_BATCH_EXPORTED", "UPDATE", "talent_pay_batch", batchId, "HIGH");
        return new BankFile(content, fileName);
    }

    /** 人工回单登记：全部成功才把发放单置 PAID、周期置 CLOSED。 */
    @Transactional
    public PayBatchReceiptResult registerReceipt(long batchId, PayBatchReceiptRequest request,
                                                 String permissions) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        if (request == null || blank(request.receiptRef())) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "回单编号不能为空");
        }
        Map<String, Object> batch = requireBatch(tenantId, batchId);
        String status = Rows.str(batch, "batchStatus");
        if (!"EXPORTED".equals(status) && !"RECEIPT_PARTIAL".equals(status)) {
            throw new BizException(TalentErrorCode.PAYROLL_BATCH_STATE_INVALID, "当前批次状态不可登记回单");
        }
        List<Map<String, Object>> items = payrollMapper.listBatchItems(tenantId, batchId);
        Set<Long> employeeIds = new HashSet<>();
        for (Map<String, Object> item : items) {
            employeeIds.add(Rows.lngVal(item, "employeeId"));
        }
        Map<Long, String> failures = new LinkedHashMap<>();
        if (request.failures() != null) {
            for (PayBatchFailure failure : request.failures()) {
                if (failure == null || failure.employeeId() == null) {
                    throw new BizException(TalentErrorCode.PAYROLL_RECEIPT_INVALID, "失败明细缺少员工");
                }
                if (!employeeIds.contains(failure.employeeId())) {
                    throw new BizException(TalentErrorCode.PAYROLL_RECEIPT_INVALID,
                            "员工不在本批次：" + failure.employeeId());
                }
                if (failures.put(failure.employeeId(),
                        blank(failure.reason()) ? "银行退回" : failure.reason().trim()) != null) {
                    throw new BizException(TalentErrorCode.PAYROLL_RECEIPT_INVALID,
                            "回单中员工重复：" + failure.employeeId());
                }
            }
        }
        if ("RECEIPT_PARTIAL".equals(status)) {
            payrollMapper.resetBatchItems(tenantId, batchId, userId);
        }
        int failed = 0;
        for (Map<String, Object> item : items) {
            long employeeId = Rows.lngVal(item, "employeeId");
            String reason = failures.get(employeeId);
            if (reason == null) {
                payrollMapper.updateBatchItemStatus(tenantId, batchId, employeeId, "SUCCESS", null, userId);
            } else {
                payrollMapper.updateBatchItemStatus(tenantId, batchId, employeeId, "FAILED", reason, userId);
                failed++;
            }
        }
        int success = items.size() - failed;
        String nextStatus = failed == 0 ? "RECEIPT_REGISTERED" : "RECEIPT_PARTIAL";
        if (failed == 0) {
            long slipId = Rows.lngVal(batch, "slipId");
            if (payrollMapper.markPaid(tenantId, slipId, userId) == 0) {
                throw new BizException(TalentErrorCode.STATE_CONFLICT, "发放单状态已变化，无法置为已发放");
            }
            if (payrollMapper.updatePeriodStatus(tenantId, Rows.lngVal(batch, "periodId"), "APPROVED",
                    "CLOSED", userId) == 0) {
                throw new BizException(TalentErrorCode.STATE_CONFLICT, "薪资周期状态已变化，无法关闭");
            }
        }
        LocalDate receiptDate = request.receiptDate() == null ? LocalDate.now() : request.receiptDate();
        if (payrollMapper.markBatchReceipt(tenantId, batchId, nextStatus, request.receiptRef().trim(),
                receiptDate, userId) == 0) {
            throw new BizException(TalentErrorCode.STATE_CONFLICT, "批次状态已变化，请刷新后重试");
        }
        audit.publish("TALENT_PAY_BATCH_RECEIPT", "UPDATE", "talent_pay_batch", batchId, "HIGH");
        return new PayBatchReceiptResult(batchId, nextStatus, success, failed);
    }

    /** 生成凭证草稿：借应付职工薪酬；贷银行存款、应交税费（个税）与其他应付款（其他扣款）。 */
    @Transactional
    public VoucherDraftResult createVoucherDraft(long batchId, String permissions) {
        long tenantId = TalentContext.tenantId();
        long userId = TalentContext.userId();
        Map<String, Object> batch = requireBatch(tenantId, batchId);
        Long existingVoucher = Rows.lng(batch, "voucherId");
        if (existingVoucher != null) {
            return new VoucherDraftResult(batchId, existingVoucher, null, Rows.str(batch, "voucherStatus"));
        }
        String status = Rows.str(batch, "batchStatus");
        if ("RECEIPT_PARTIAL".equals(status)) {
            throw new BizException(TalentErrorCode.PAYROLL_BATCH_STATE_INVALID,
                    "回单部分失败的批次不可生成凭证草稿");
        }
        BigDecimal gross = money(Rows.dec(batch, "grossTotal"));
        BigDecimal tax = money(Rows.dec(batch, "taxTotal"));
        BigDecimal other = money(Rows.dec(batch, "otherDeductionTotal"));
        BigDecimal net = money(Rows.dec(batch, "netTotal"));
        if (gross.signum() <= 0) {
            throw new BizException(TalentErrorCode.PARAM_INVALID, "批次金额为 0，无法生成凭证");
        }
        String summary = "工资发放 " + Rows.str(batch, "batchNo");
        List<FinanceClient.VoucherEntry> entries = new ArrayList<>();
        entries.add(new FinanceClient.VoucherEntry(summary, SUBJECT_SALARY_PAYABLE, "DEBIT", gross));
        if (tax.signum() > 0) {
            entries.add(new FinanceClient.VoucherEntry("代扣个人所得税 " + Rows.str(batch, "batchNo"),
                    SUBJECT_IIT, "CREDIT", tax));
        }
        if (other.signum() > 0) {
            entries.add(new FinanceClient.VoucherEntry("代扣其他款项 " + Rows.str(batch, "batchNo"),
                    SUBJECT_OTHER_PAYABLE, "CREDIT", other));
        }
        if (net.signum() > 0) {
            entries.add(new FinanceClient.VoucherEntry(summary, SUBJECT_BANK, "CREDIT", net));
        }
        FinanceClient.VoucherDraftResult result;
        try {
            result = financeClient.createPayrollVoucherDraft(tenantId, userId, LocalDate.now(), summary,
                    "PAYROLL_BATCH", batchId, entries);
        } catch (RuntimeException ex) {
            throw new BizException(TalentErrorCode.PAYROLL_VOUCHER_FAILED, ex.getMessage());
        }
        if (payrollMapper.markBatchVoucher(tenantId, batchId, result.voucherId(), result.status(), userId) == 0) {
            throw new BizException(TalentErrorCode.STATE_CONFLICT, "批次已生成凭证，请刷新后查看");
        }
        audit.publish("TALENT_PAY_BATCH_VOUCHER_DRAFT", "UPDATE", "talent_pay_batch", batchId, "HIGH");
        return new VoucherDraftResult(batchId, result.voucherId(), result.voucherNo(), result.status());
    }

    /** 银行代发文件产物。 */
    public record BankFile(byte[] content, String filename) {
    }

    // ---------- 内部 ----------

    private Map<String, Object> requireBatch(long tenantId, long batchId) {
        Map<String, Object> row = payrollMapper.findBatch(tenantId, batchId);
        if (row == null) {
            throw new BizException(TalentErrorCode.RESOURCE_NOT_FOUND, "发放批次不存在");
        }
        return row;
    }

    private boolean amountVisible(String permissions) {
        return FieldVisibilityPolicy.visible(permissions, FieldVisibilityPolicy.FieldGroup.PAYROLL,
                TenantContext.isCrossTenant());
    }

    private static BankAccountView toBankAccountView(Map<String, Object> row) {
        return new BankAccountView(Rows.lngVal(row, "id"), Rows.lngVal(row, "employeeId"),
                Rows.str(row, "employeeName"), Rows.str(row, "accountName"), Rows.str(row, "bankName"),
                Rows.str(row, "accountNoMasked"), Rows.str(row, "status"));
    }

    private static PayBatchView toBatchView(Map<String, Object> row, List<PayBatchItemView> items,
                                            boolean visible) {
        return new PayBatchView(Rows.lngVal(row, "id"), Rows.str(row, "batchNo"),
                Rows.lngVal(row, "slipId"), Rows.lngVal(row, "periodId"), Rows.str(row, "periodCode"),
                Rows.str(row, "batchStatus"), Rows.intVal(row, "employeeCount"),
                visible ? Rows.dec(row, "grossTotal") : null,
                visible ? Rows.dec(row, "taxTotal") : null,
                visible ? Rows.dec(row, "otherDeductionTotal") : null,
                visible ? Rows.dec(row, "netTotal") : null,
                Rows.str(row, "bankCode"), Rows.str(row, "fileName"), Rows.str(row, "fileSha256"),
                Rows.lng(row, "voucherId"), Rows.str(row, "voucherStatus"), Rows.str(row, "receiptRef"),
                Rows.date(row, "receiptDate"), items, !visible);
    }

    private static PayBatchItemView toItemView(Map<String, Object> row, boolean visible) {
        return new PayBatchItemView(Rows.lngVal(row, "id"), Rows.lngVal(row, "employeeId"),
                Rows.str(row, "employeeName"), Rows.str(row, "bankName"), Rows.str(row, "accountNoMasked"),
                visible ? Rows.dec(row, "grossPay") : null,
                visible ? Rows.dec(row, "taxAmount") : null,
                visible ? Rows.dec(row, "otherDeduction") : null,
                visible ? Rows.dec(row, "netPay") : null,
                Rows.str(row, "itemStatus"), Rows.str(row, "failureReason"));
    }

    private static String maskAccount(String accountNo) {
        if (accountNo.length() <= 8) {
            return "****";
        }
        return accountNo.substring(0, 4) + "****" + accountNo.substring(accountNo.length() - 4);
    }

    private static String csvCell(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private static String sha256(byte[] content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(content);
            StringBuilder builder = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                builder.append(String.format("%02x", b));
            }
            return builder.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }
}

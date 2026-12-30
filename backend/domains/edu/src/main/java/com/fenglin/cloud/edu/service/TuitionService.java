package com.fenglin.cloud.edu.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.AdmissionDtos;
import com.fenglin.cloud.edu.dto.TuitionDtos.BatchDeductRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.BillBatchRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.BillLineRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.BillRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.FeeItemRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.InvoiceRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.PaymentNotifyRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.PaymentRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.ReceiptRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.ReductionRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundQuoteRequest;
import com.fenglin.cloud.edu.dto.TuitionDtos.RefundRequest;
import com.fenglin.cloud.edu.event.EduTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 教育收费与退费（FIN-V02）：收费项目、学期账单与批量出账、缴费与票据、减免、退费试算/审批/打款、欠费账龄。
 *
 * <p>金额口径：账单 total/reduction/payable/paid/refunded 均为 numeric(20,4)；
 * 收款、退费均按账单行加锁扣减（{@code UPDATE ... WHERE} 条件原子更新），超收/超退返回 FL240223/FL240224。</p>
 */
@Service
public class TuitionService {

    private final JdbcTemplate jdbc;
    private final EduSequence sequence;
    private final EduCrypto crypto;
    private final DomainEventPublisher eventPublisher;
    private final StudentService studentService;
    private final AdmissionService admissionService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final int billBatchMax;
    private final boolean allowOverpay;
    private final BigDecimal refundLevelTwo;
    private final BigDecimal refundLevelThree;

    TuitionService(JdbcTemplate jdbc, EduSequence sequence, EduCrypto crypto,
                   DomainEventPublisher eventPublisher, StudentService studentService,
                   AdmissionService admissionService, TransactionTemplate transactionTemplate,
                   ObjectMapper objectMapper,
                   @Value("${fl.edu.fin.bill-batch-max:5000}") int billBatchMax,
                   @Value("${fl.edu.fin.allow-overpay-to-prepay:false}") boolean allowOverpay,
                   @Value("${fl.edu.fin.refund-approval-thresholds:5000,50000}") String thresholds) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.crypto = crypto;
        this.eventPublisher = eventPublisher;
        this.studentService = studentService;
        this.admissionService = admissionService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.billBatchMax = billBatchMax;
        this.allowOverpay = allowOverpay;
        String[] parts = thresholds.split(",");
        this.refundLevelTwo = new BigDecimal(parts[0].trim());
        this.refundLevelThree = parts.length > 1 ? new BigDecimal(parts[1].trim())
                : refundLevelTwo.multiply(BigDecimal.TEN);
    }

    // ---------------------------------------------------------------- 收费项目

    /**
     * 创建项目，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 项目
     */
    @Transactional
    public Map<String, Object> createFeeItem(FeeItemRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String itemCode = EduSupport.requireText(request.itemCode(), "itemCode");
        String name = EduSupport.requireText(request.name(), "name");
        String feeType = EduSupport.enumValue(request.feeType(), EduSupport.FEE_TYPES, "feeType",
                "TUITION");
        String term = EduSupport.term(request.term(), "term");
        String level = EduSupport.enumValue(request.level(), EduSupport.LEVELS, "level", null);
        String majorCode = EduSupport.trimToNull(request.majorCode());
        BigDecimal amount = EduSupport.nonNegative(request.amount(), "amount");
        String invoiceType = EduSupport.enumValue(request.invoiceType(), EduSupport.INVOICE_TYPES,
                "invoiceType", "NONE");
        String itemId = EduSupport.id("fee");
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO fin_edu_fee_item (id, tenant_id, item_code, name, fee_type,
                        school_year, term, level, major_code, amount, currency, tax_code,
                        invoice_type, reduction_allowed, refund_rule_code, effective_from,
                        effective_to, status, version, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', 0, ?, ?, ?)
                    """, itemId, tenantId, itemCode, name, feeType,
                    request.schoolYear() == null ? EduSupport.schoolYearOfTerm(term)
                            : EduSupport.schoolYear(request.schoolYear(), "schoolYear"),
                    term, level, majorCode == null ? "" : majorCode, amount,
                    request.currency() == null ? "CNY" : request.currency().toUpperCase(),
                    EduSupport.trimToNull(request.taxCode()), invoiceType,
                    request.reductionAllowed() == null || request.reductionAllowed(),
                    EduSupport.trimToNull(request.refundRuleCode()),
                    request.effectiveFrom() == null ? null
                            : Date.valueOf(EduSupport.requireDate(request.effectiveFrom(),
                            "effectiveFrom", "生效日期")),
                    // 失效日期可选：前端清空时提交空串，按未设置处理
                    EduSupport.trimToNull(request.effectiveTo()) == null ? null
                            : Date.valueOf(EduSupport.requireDate(request.effectiveTo(),
                            "effectiveTo", "失效日期")),
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.finParam("收费项目已存在（同编码/学期/层次/专业）");
        }
        return feeItemView(requireFeeItem(tenantId, itemId));
    }

    @Transactional
    public Map<String, Object> updateFeeItem(String itemId, FeeItemRequest request,
                                             Integer ifMatchVersion) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireFeeItem(tenantId, itemId);
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        int version = request.version() != null ? request.version()
                : ifMatchVersion != null ? ifMatchVersion : EduRows.intOr(row, "version", 0);
        if (version != EduRows.intOr(row, "version", 0)) {
            throw EduErrors.finConcurrency();
        }
        String name = request.name() == null ? EduRows.str(row, "name")
                : EduSupport.requireText(request.name(), "name");
        BigDecimal amount = request.amount() == null ? EduRows.dec(row, "amount")
                : EduSupport.nonNegative(request.amount(), "amount");
        String invoiceType = request.invoiceType() == null ? EduRows.str(row, "invoice_type")
                : EduSupport.enumValue(request.invoiceType(), EduSupport.INVOICE_TYPES,
                "invoiceType", null);
        String status = request.status() == null ? EduRows.str(row, "status")
                : EduSupport.enumValue(request.status(), Set.of("ACTIVE", "INACTIVE"),
                "status", null);
        boolean reductionAllowed = request.reductionAllowed() == null
                ? EduRows.bool(row, "reduction_allowed") : request.reductionAllowed();
        int updated = jdbc.update("""
                UPDATE fin_edu_fee_item SET name = ?, amount = ?, invoice_type = ?,
                    reduction_allowed = ?, status = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, name, amount, invoiceType, reductionAllowed, status, EduSupport.now(), tenantId,
                itemId, version);
        if (updated == 0) {
            throw EduErrors.finConcurrency();
        }
        return feeItemView(requireFeeItem(tenantId, itemId));
    }

    public Map<String, Object> listFeeItems(String term, String level, String majorCode,
                                            String feeType, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(EduSupport.enumValue(level, EduSupport.LEVELS, "level", null));
        }
        if (majorCode != null && !majorCode.isBlank()) {
            where.append(" AND (major_code = ? OR major_code = '')");
            args.add(majorCode.trim());
        }
        if (feeType != null && !feeType.isBlank()) {
            where.append(" AND fee_type = ?");
            args.add(EduSupport.enumValue(feeType, EduSupport.FEE_TYPES, "feeType", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_edu_fee_item" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, item_code, name, fee_type, school_year, term, level, major_code, amount, "
                        + "currency, tax_code, invoice_type, reduction_allowed, refund_rule_code, effective_from, "
                        + "effective_to, status, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM fin_edu_fee_item" + where + " ORDER BY item_code LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::feeItemView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 账单

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createBill(BillRequest request) {
        String tenantId = EduSupport.requireTenant();
        return createOneBill(tenantId, request);
    }

    private Map<String, Object> createOneBill(String tenantId, BillRequest request) {
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        String billType = EduSupport.enumValue(request.billType(), EduSupport.BILL_TYPES, "billType",
                "TERM");
        String studentId = EduSupport.trimToNull(request.studentId());
        String applicantRef = EduSupport.trimToNull(request.applicantRef());
        if (studentId == null && applicantRef == null) {
            throw EduErrors.finParam("studentId 与 applicantRef 至少填写一项");
        }
        Map<String, Object> student = null;
        if (studentId != null) {
            student = EduRows.one(jdbc, "SELECT id, tenant_id, student_no, name, gender, birth_date, "
                    + "id_card_encrypted, id_card_hash, phone_encrypted, phone_hash, guardian_name_encrypted, "
                    + "guardian_phone_encrypted, campus_id, department_id, major_code, major_name, class_id, grade, "
                    + "level, study_form, enrollment_date, expected_graduation_date, actual_graduation_date, status, "
                    + "fee_status, application_id, offer_id, enrollment_id, external_ref, remark, active_token, "
                    + "version, created_by, created_at, updated_at FROM edu_student WHERE tenant_id = ? AND id = ?",
                    tenantId, studentId);
            if (student == null) {
                throw EduErrors.finNotFound();
            }
            EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL240421");
            Map<String, Object> existing = EduRows.one(jdbc, """
                    SELECT bill_no FROM fin_edu_bill WHERE tenant_id = ? AND student_id = ?
                      AND term = ? AND bill_type = ? AND active_token = 'Y'
                    """, tenantId, studentId, term, billType);
            if (existing != null) {
                throw EduErrors.billDuplicate();
            }
        }
        List<Map<String, Object>> resolvedLines = resolveLines(tenantId, student, term, request);
        if (resolvedLines.isEmpty()) {
            throw EduErrors.finPrecondition("无可用收费项目，无法出账");
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map<String, Object> line : resolvedLines) {
            total = total.add(EduRows.dec(line, "amount"));
        }
        total = EduSupport.amount(total);
        if (total.signum() <= 0) {
            throw EduErrors.finPrecondition("账单金额必须大于 0");
        }
        String billId = EduSupport.id("bil");
        String billNo = sequence.next("education-bill", "TBL");
        Timestamp now = EduSupport.now();
        LocalDate dueDate = request.dueDate() == null ? EduSupport.today().plusDays(30)
                : EduSupport.requireDate(request.dueDate(), "dueDate");
        String sourceType = EduSupport.optionalEnumValue(request.sourceType(),
                Set.of("ADMISSION", "STUDENT", "OFFLINE"), "sourceType");
        String status = "ISSUED";
        jdbc.update("""
                INSERT INTO fin_edu_bill (id, tenant_id, bill_no, student_id, student_no, campus_id,
                    department_id, major_code, grade, term, bill_type, total_amount,
                    reduction_amount, payable_amount, paid_amount, refunded_amount, status,
                    payment_status, due_date, issued_at, batch_no, source_type, source_id,
                    applicant_ref, currency, active_token, version, created_by, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, 0, 0, ?, 'UNPAID', ?, ?, ?, ?, ?,
                    ?, 'CNY', ?, 0, ?, ?, ?)
                """, billId, tenantId, billNo, studentId,
                student == null ? null : EduRows.str(student, "student_no"),
                student == null ? "UNKNOWN" : EduRows.str(student, "campus_id"),
                student == null ? null : EduRows.str(student, "department_id"),
                student == null ? null : EduRows.str(student, "major_code"),
                student == null ? null : EduRows.str(student, "grade"), term, billType, total,
                total, status, Date.valueOf(dueDate), now, null,
                sourceType, EduSupport.trimToNull(request.sourceId()), applicantRef,
                "TERM".equals(billType) ? "Y" : null, EduSupport.operatorId(), now, now);
        int lineNo = 1;
        for (Map<String, Object> line : resolvedLines) {
            jdbc.update("""
                    INSERT INTO fin_edu_bill_line (id, tenant_id, bill_id, line_no, fee_item_id,
                        item_name, fee_type, quantity, unit_price, amount, reduction_amount,
                        payable_amount, refund_rule_code, remark)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, EduSupport.id("bll"), tenantId, billId, lineNo++,
                    EduRows.str(line, "fee_item_id"), EduRows.str(line, "item_name"),
                    EduRows.str(line, "fee_type"), EduRows.dec(line, "quantity"),
                    EduRows.dec(line, "unit_price"), EduRows.dec(line, "amount"),
                    EduRows.dec(line, "amount"), EduRows.str(line, "refund_rule_code"),
                    EduRows.str(line, "remark"));
        }
        if ("ADMISSION".equals(sourceType) && request.sourceId() != null) {
            admissionService.attachBill(tenantId, request.sourceId(), billId);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("billId", billId);
        payload.put("billNo", billNo);
        payload.put("studentId", studentId);
        payload.put("studentNo", student == null ? null : EduRows.str(student, "student_no"));
        payload.put("term", term);
        payload.put("billType", billType);
        payload.put("totalAmount", total.toPlainString());
        payload.put("payableAmount", total.toPlainString());
        payload.put("dueDate", dueDate.toString());
        payload.put("campusId", student == null ? "UNKNOWN" : EduRows.str(student, "campus_id"));
        payload.put("revision", 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.FIN_BILL_ISSUED, EduTopics.FIN_BILL_ISSUED, payload);
        return billView(requireBill(tenantId, billId), true);
    }

    private List<Map<String, Object>> resolveLines(String tenantId, Map<String, Object> student,
                                                   String term, BillRequest request) {
        List<Map<String, Object>> lines = new ArrayList<>();
        if (request.items() != null && !request.items().isEmpty()) {
            for (BillLineRequest item : request.items()) {
                Map<String, Object> feeItem = requireFeeItem(tenantId,
                        EduSupport.requireText(item.feeItemId(), "feeItemId"));
                BigDecimal quantity = item.quantity() == null ? BigDecimal.ONE : item.quantity();
                if (quantity.signum() <= 0) {
                    throw EduErrors.finParam("quantity 必须大于 0");
                }
                BigDecimal unitPrice = item.unitPrice() == null ? EduRows.dec(feeItem, "amount")
                        : EduSupport.amount(item.unitPrice());
                BigDecimal amount = item.amount() == null
                        ? EduSupport.amount(unitPrice.multiply(quantity)) : EduSupport.amount(item.amount());
                lines.add(lineMap(feeItem, quantity, unitPrice, amount,
                        EduSupport.trimToNull(item.remark())));
            }
            return lines;
        }
        if (student == null) {
            return lines;
        }
        List<Map<String, Object>> items = EduRows.query(jdbc, """
                SELECT id, tenant_id, item_code, name, fee_type, school_year, term, level, major_code, amount,
                       currency, tax_code, invoice_type, reduction_allowed, refund_rule_code, effective_from,
                       effective_to, status, version, created_by, created_at,
                       updated_at FROM fin_edu_fee_item WHERE tenant_id = ? AND term = ? AND level = ?
                  AND (major_code = ? OR major_code = '') AND status = 'ACTIVE'
                ORDER BY fee_type, item_code
                """, tenantId, term, EduRows.str(student, "level"), EduRows.str(student, "major_code"));
        for (Map<String, Object> feeItem : items) {
            lines.add(lineMap(feeItem, BigDecimal.ONE, EduRows.dec(feeItem, "amount"),
                    EduRows.dec(feeItem, "amount"), null));
        }
        return lines;
    }

    private Map<String, Object> lineMap(Map<String, Object> feeItem, BigDecimal quantity,
                                        BigDecimal unitPrice, BigDecimal amount, String remark) {
        Map<String, Object> line = new LinkedHashMap<>();
        line.put("fee_item_id", EduRows.str(feeItem, "id"));
        line.put("item_name", EduRows.str(feeItem, "name"));
        line.put("fee_type", EduRows.str(feeItem, "fee_type"));
        line.put("quantity", quantity);
        line.put("unit_price", unitPrice);
        line.put("amount", amount);
        line.put("refund_rule_code", EduRows.str(feeItem, "refund_rule_code"));
        line.put("remark", remark);
        return line;
    }

    /**
     * 创建批次，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次
     */
    public Map<String, Object> createBillBatch(BillBatchRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String batchNo = EduSupport.requireText(request.batchNo(), "batchNo");
        Map<String, Object> existing = EduRows.one(jdbc, """
                SELECT tenant_id, batch_no, term, total, succeeded, skipped, failed, total_amount, status,
                       failed_items, elapsed_ms, created_at,
                       updated_at FROM fin_edu_bill_batch WHERE tenant_id = ? AND batch_no = ?
                """, tenantId, batchNo);
        if (existing != null) {
            return batchView(existing);
        }
        String term = EduSupport.term(request.term(), "term");
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        List<String> statuses = request.includeStatuses() == null || request.includeStatuses().isEmpty()
                ? List.of("ENROLLED") : request.includeStatuses();
        where.append(" AND status IN (")
                .append(String.join(",", Collections.nCopies(statuses.size(), "?")))
                .append(")");
        args.addAll(statuses);
        if (request.campusIds() != null && !request.campusIds().isEmpty()) {
            appendIn(where, args, "campus_id", request.campusIds());
        }
        if (request.grades() != null && !request.grades().isEmpty()) {
            appendIn(where, args, "grade", request.grades());
        }
        if (request.majorCodes() != null && !request.majorCodes().isEmpty()) {
            appendIn(where, args, "major_code", request.majorCodes());
        }
        if (request.classIds() != null && !request.classIds().isEmpty()) {
            appendIn(where, args, "class_id", request.classIds());
        }
        if (request.studentIds() != null && !request.studentIds().isEmpty()) {
            appendIn(where, args, "id", request.studentIds());
        }
        appendCampusScope(where, args);
        List<Map<String, Object>> students = EduRows.query(jdbc,
                "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                        + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                        + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                        + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                        + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_student" + where + " ORDER BY student_no", args.toArray());
        if (students.size() > billBatchMax) {
            throw EduErrors.finCapacity("单批出账不得超过 " + billBatchMax + " 人");
        }
        long startedAt = System.currentTimeMillis();
        Timestamp now = EduSupport.now();
        jdbc.update("""
                INSERT INTO fin_edu_bill_batch (tenant_id, batch_no, term, total, succeeded, skipped,
                    failed, total_amount, status, failed_items, elapsed_ms, created_at, updated_at)
                VALUES (?, ?, ?, ?, 0, 0, 0, 0, 'RUNNING', NULL, 0, ?, ?)
                """, tenantId, batchNo, term, students.size(), now, now);
        int succeeded = 0;
        int skipped = 0;
        int failed = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        List<String> failures = new ArrayList<>();
        List<BillLineRequest> lineRequests = request.feeItemIds() == null ? null
                : request.feeItemIds().stream().map(id -> new BillLineRequest(id, null, null, null,
                null)).toList();
        for (Map<String, Object> student : students) {
            String studentId = EduRows.str(student, "id");
            try {
                Map<String, Object> bill = transactionTemplate.execute(status -> createOneBill(tenantId,
                        new BillRequest(studentId, null, term, "TERM", null, null,
                                request.dueDate(), lineRequests)));
                if (bill != null) {
                    jdbc.update("""
                            UPDATE fin_edu_bill SET batch_no = ?, updated_at = ?
                            WHERE tenant_id = ? AND id = ?
                            """, batchNo, EduSupport.now(), tenantId, EduRows.str(bill, "billId"));
                    succeeded++;
                    totalAmount = totalAmount.add(EduRows.dec(bill, "totalAmount"));
                }
            } catch (ApiException ex) {
                if ("FL240221".equals(ex.getCode())) {
                    skipped++;
                } else {
                    failed++;
                    failures.add(studentId + ":" + ex.getCode());
                }
            }
        }
        long elapsed = System.currentTimeMillis() - startedAt;
        String failedItems = String.join(",", failures);
        if (failedItems.length() > 4000) {
            failedItems = failedItems.substring(0, 4000);
        }
        jdbc.update("""
                UPDATE fin_edu_bill_batch SET succeeded = ?, skipped = ?, failed = ?,
                    total_amount = ?, status = 'COMPLETED', failed_items = ?, elapsed_ms = ?,
                    updated_at = ? WHERE tenant_id = ? AND batch_no = ?
                """, succeeded, skipped, failed, totalAmount, failedItems, elapsed, EduSupport.now(),
                tenantId, batchNo);
        return batchView(EduRows.one(jdbc,
                "SELECT tenant_id, batch_no, term, total, succeeded, skipped, failed, total_amount, status, "
                        + "failed_items, elapsed_ms, created_at, "
                        + "updated_at FROM fin_edu_bill_batch WHERE tenant_id = ? AND batch_no = ?",
                tenantId, batchNo));
    }

    /**
     * 获取批次，入参依次为批次。
     *
     * @param batchNo 批次
     *
     * @return 批次
     */
    public Map<String, Object> getBillBatch(String batchNo) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc, """
                SELECT tenant_id, batch_no, term, total, succeeded, skipped, failed, total_amount, status,
                       failed_items, elapsed_ms, created_at,
                       updated_at FROM fin_edu_bill_batch WHERE tenant_id = ? AND batch_no = ?
                """, tenantId, batchNo);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return batchView(row);
    }

    /**
     * 获取相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> getBill(String billId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> bill = requireBill(tenantId, billId);
        EduSupport.assertCampus(EduRows.str(bill, "campus_id"), "FL240421");
        return billView(bill, true);
    }

    public Map<String, Object> listBills(String studentId, String term, String status,
                                         String paymentStatus, String campusId, String page,
                                         String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (studentId != null && !studentId.isBlank()) {
            where.append(" AND student_id = ?");
            args.add(studentId.trim());
        }
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.BILL_STATUSES, "status", null));
        }
        if (paymentStatus != null && !paymentStatus.isBlank()) {
            where.append(" AND payment_status = ?");
            args.add(EduSupport.enumValue(paymentStatus, EduSupport.BILL_PAYMENT_STATUSES,
                    "paymentStatus", null));
        }
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_edu_bill" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, major_code, grade, "
                        + "term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, "
                        + "refunded_amount, status, payment_status, due_date, issued_at, batch_no, source_type, "
                        + "source_id, applicant_ref, ar_invoice_id, ar_sync_status, currency, adjust_reason, "
                        + "active_token, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM fin_edu_bill" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(row -> billView(row, false)).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 取消相关数据，入参依次为billId 入参、变更原因。
     *
     * @param billId billId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> cancelBill(String billId, String reason) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> bill = requireBill(tenantId, billId);
        EduSupport.assertCampus(EduRows.str(bill, "campus_id"), "FL240421");
        if (EduRows.dec(bill, "paid_amount").signum() > 0) {
            throw EduErrors.billState("账单已有收款，不能作废，请走退费");
        }
        if (!List.of("ISSUED", "OVERDUE", "DRAFT").contains(EduRows.str(bill, "status"))) {
            throw EduErrors.billState("账单状态 " + EduRows.str(bill, "status") + " 不允许作废");
        }
        jdbc.update("""
                UPDATE fin_edu_bill SET status = 'CANCELLED', active_token = NULL,
                    adjust_reason = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, reason, EduSupport.now(), tenantId, billId);
        return billView(requireBill(tenantId, billId), true);
    }

    /**
     * 处理相关数据，入参依次为billId 入参。
     *
     * @param billId billId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> recalculateBill(String billId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> bill = requireBill(tenantId, billId);
        BigDecimal reduction = EduSupport.amount(sumReductions(tenantId, billId));
        BigDecimal total = EduRows.dec(bill, "total_amount");
        BigDecimal payable = EduSupport.amount(total.subtract(reduction));
        BigDecimal paid = EduRows.dec(bill, "paid_amount");
        if (payable.signum() < 0 || payable.compareTo(paid) < 0) {
            throw EduErrors.reductionBelowPaid("减免后应收低于已收金额");
        }
        jdbc.update("""
                UPDATE fin_edu_bill SET reduction_amount = ?, payable_amount = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, reduction, payable, EduSupport.now(), tenantId, billId);
        return billView(requireBill(tenantId, billId), true);
    }

    // ---------------------------------------------------------------- 缴费

    /**
     * 创建支付，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public Map<String, Object> createPayment(PaymentRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String billId = EduSupport.requireText(request.billId(), "billId");
        Map<String, Object> bill = requireBill(tenantId, billId);
        EduSupport.assertCampus(EduRows.str(bill, "campus_id"), "FL240421");
        String channel = EduSupport.enumValue(request.channel(), EduSupport.PAYMENT_CHANNELS,
                "channel", null);
        String tradeNo = EduSupport.trimToNull(request.channelTradeNo());
        if (tradeNo != null) {
            Map<String, Object> duplicated = EduRows.one(jdbc, """
                    SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel,
                           channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no,
                           receipt_status, operator_id, operator_name, original_payment_id, version, created_at,
                           updated_at FROM fin_edu_payment WHERE tenant_id = ? AND channel = ?
                      AND channel_trade_no = ?
                    """, tenantId, channel, tradeNo);
            if (duplicated != null) {
                return paymentView(duplicated);
            }
        }
        BigDecimal amount = EduSupport.amount(request.amount());
        if (amount.signum() <= 0) {
            throw EduErrors.finParam("缴费金额必须大于 0");
        }
        validateBillPayable(bill);
        BigDecimal payable = EduRows.dec(bill, "payable_amount");
        BigDecimal paid = EduRows.dec(bill, "paid_amount");
        BigDecimal outstanding = EduSupport.amount(payable.subtract(paid));
        if (amount.compareTo(outstanding) > 0 && !allowOverpay) {
            throw EduErrors.paymentMismatch("缴费金额超过应收余额 " + outstanding);
        }
        String paymentId = EduSupport.id("pay");
        String paymentNo = sequence.next("education-payment", "PAY");
        Timestamp paidAt = EduSupport.ts(EduSupport.instant(request.paidAt(), "paidAt",
                Instant.now()));
        jdbc.update("""
                INSERT INTO fin_edu_payment (id, tenant_id, payment_no, bill_id, student_id,
                    student_no, amount, currency, channel, channel_trade_no, paid_at, status,
                    receipt_status, operator_id, operator_name, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'CNY', ?, ?, ?, 'SUCCESS', 'MANUAL', ?, ?, 0, ?, ?)
                """, paymentId, tenantId, paymentNo, billId, EduRows.str(bill, "student_id"),
                EduRows.str(bill, "student_no"), amount, channel, tradeNo, paidAt,
                EduSupport.trimToNull(request.operatorId()) == null ? EduSupport.operatorId()
                        : EduSupport.trimToNull(request.operatorId()),
                EduSupport.operatorName(), EduSupport.now(), EduSupport.now());
        applyPaymentSuccess(tenantId, requirePayment(tenantId, paymentId), bill, amount);
        return paymentView(requirePayment(tenantId, paymentId));
    }

    /**
     * 处理支付，入参依次为支付、请求体。
     *
     * @param paymentId 支付
     *
     * @param request 请求体
     *
     * @return 支付
     */
    @Transactional
    public Map<String, Object> notifyPayment(String paymentId, PaymentNotifyRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String channel = EduSupport.enumValue(request.channel(), EduSupport.PAYMENT_CHANNELS,
                "channel", null);
        String tradeNo = EduSupport.requireText(request.channelTradeNo(), "channelTradeNo");
        Map<String, Object> payment = null;
        if (paymentId != null && !paymentId.isBlank()) {
            payment = EduRows.one(jdbc,
                    "SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel, "
                            + "channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no, "
                            + "receipt_status, operator_id, operator_name, original_payment_id, version, created_at, "
                            + "updated_at FROM fin_edu_payment WHERE tenant_id = ? AND id = ?", tenantId,
                    paymentId);
            if (payment != null && (!channel.equals(EduRows.str(payment, "channel"))
                    || !tradeNo.equals(EduRows.str(payment, "channel_trade_no")))) {
                throw EduErrors.paymentMismatch("回调渠道/流水号与支付单不一致");
            }
        }
        if (payment == null) {
            payment = EduRows.one(jdbc, """
                    SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel,
                           channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no,
                           receipt_status, operator_id, operator_name, original_payment_id, version, created_at,
                           updated_at FROM fin_edu_payment WHERE tenant_id = ? AND channel = ?
                      AND channel_trade_no = ?
                    """, tenantId, channel, tradeNo);
        }
        if (payment == null) {
            throw EduErrors.finNotFound();
        }
        String status = EduRows.str(payment, "status");
        if ("SUCCESS".equals(status)) {
            return paymentView(payment);
        }
        String result = EduSupport.enumValue(request.result(), Set.of("SUCCESS",
                "FAILED", "PENDING"), "result", "SUCCESS");
        if ("FAILED".equals(result)) {
            jdbc.update("""
                    UPDATE fin_edu_payment SET status = 'FAILED', fail_code = ?, fail_reason = ?,
                        version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, EduSupport.trimToNull(request.failCode()),
                    EduSupport.trimToNull(request.failReason()), EduSupport.now(), tenantId,
                    EduRows.str(payment, "id"));
            return paymentView(requirePayment(tenantId, EduRows.str(payment, "id")));
        }
        if (!"SUCCESS".equals(result)) {
            return paymentView(payment);
        }
        BigDecimal amount = EduSupport.amount(EduRows.dec(payment, "amount"));
        if (request.amount() != null && EduSupport.amount(request.amount()).compareTo(amount) != 0) {
            throw EduErrors.paymentMismatch("回调金额与支付单金额不一致");
        }
        Map<String, Object> bill = requireBill(tenantId, EduRows.str(payment, "bill_id"));
        validateBillPayable(bill);
        jdbc.update("""
                UPDATE fin_edu_payment SET status = 'SUCCESS', paid_at = ?, version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ? AND status <> 'SUCCESS'
                """, EduSupport.ts(EduSupport.instant(request.paidAt(), "paidAt", Instant.now())),
                EduSupport.now(), tenantId, EduRows.str(payment, "id"));
        applyPaymentSuccess(tenantId, requirePayment(tenantId, EduRows.str(payment, "id")), bill,
                amount);
        return paymentView(requirePayment(tenantId, EduRows.str(payment, "id")));
    }

    private void applyPaymentSuccess(String tenantId, Map<String, Object> payment,
                                     Map<String, Object> bill, BigDecimal amount) {
        String billId = EduRows.str(bill, "id");
        int updated = jdbc.update("""
                UPDATE fin_edu_bill SET paid_amount = paid_amount + ?,
                    payment_status = CASE WHEN paid_amount + ? >= payable_amount THEN 'PAID'
                        ELSE 'PARTIALLY_PAID' END,
                    status = CASE WHEN paid_amount + ? >= payable_amount THEN 'PAID'
                        ELSE 'PARTIALLY_PAID' END,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND payment_status IN ('UNPAID','PARTIALLY_PAID','OVERDUE')
                    AND paid_amount + ? <= payable_amount + 0.0001
                """, amount, amount, amount, EduSupport.now(), tenantId, billId, amount);
        if (updated == 0) {
            throw EduErrors.billState("账单状态已变化，请刷新后重试");
        }
        recomputeFeeStatus(tenantId, EduRows.str(bill, "student_id"), EduRows.str(bill, "term"));
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("paymentId", EduRows.str(payment, "id"));
        payload.put("paymentNo", EduRows.str(payment, "payment_no"));
        payload.put("billId", billId);
        payload.put("billNo", EduRows.str(bill, "bill_no"));
        payload.put("studentId", EduRows.str(bill, "student_id"));
        payload.put("studentNo", EduRows.str(bill, "student_no"));
        payload.put("amount", amount.toPlainString());
        payload.put("channel", EduRows.str(payment, "channel"));
        payload.put("channelTradeNo", EduRows.str(payment, "channel_trade_no"));
        payload.put("paidAt", EduRows.iso(payment, "paid_at"));
        payload.put("sourceType", EduRows.str(bill, "source_type"));
        payload.put("sourceId", EduRows.str(bill, "source_id"));
        payload.put("revision", 1);
        payload.put("effectiveAt", EduSupport.now().toInstant().toString());
        eventPublisher.publish(EduTopics.FIN_PAYMENT_RECEIVED, EduTopics.FIN_PAYMENT_RECEIVED,
                payload);
    }

    /**
     * 处理支付，入参依次为支付、变更原因。
     *
     * @param paymentId 支付
     *
     * @param reason 变更原因
     *
     * @return 支付
     */
    @Transactional
    public Map<String, Object> reversePayment(String paymentId, String reason) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> payment = requirePayment(tenantId, paymentId);
        if ("REVERSED".equals(EduRows.str(payment, "status"))) {
            return paymentView(payment);
        }
        if (!"SUCCESS".equals(EduRows.str(payment, "status"))) {
            throw EduErrors.billState("仅成功支付可冲正");
        }
        Map<String, Object> bill = requireBill(tenantId, EduRows.str(payment, "bill_id"));
        if (EduRows.dec(bill, "refunded_amount").signum() > 0) {
            throw EduErrors.billState("账单已发生退费，不能冲正收款");
        }
        BigDecimal amount = EduRows.dec(payment, "amount");
        jdbc.update("""
                UPDATE fin_edu_payment SET status = 'REVERSED', fail_reason = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, reason, EduSupport.now(), tenantId, paymentId);
        jdbc.update("""
                UPDATE fin_edu_bill SET paid_amount = CASE WHEN paid_amount >= ? THEN paid_amount - ?
                        ELSE 0 END,
                    payment_status = CASE WHEN paid_amount - ? <= 0 THEN 'UNPAID'
                        ELSE 'PARTIALLY_PAID' END,
                    status = CASE WHEN paid_amount - ? <= 0 THEN 'ISSUED' ELSE 'PARTIALLY_PAID' END,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, amount, amount, amount, amount, EduSupport.now(), tenantId,
                EduRows.str(bill, "id"));
        return paymentView(requirePayment(tenantId, paymentId));
    }

    /**
     * 处理相关数据，入参依次为支付、请求体。
     *
     * @param paymentId 支付
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> issueReceipt(String paymentId, ReceiptRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> payment = requirePayment(tenantId, paymentId);
        if (!"SUCCESS".equals(EduRows.str(payment, "status"))) {
            throw EduErrors.billState("仅成功支付可开票");
        }
        String receiptNo = EduSupport.requireText(request == null ? null : request.receiptNo(),
                "receiptNo");
        jdbc.update("""
                UPDATE fin_edu_payment SET receipt_no = ?, receipt_status = 'ISSUED',
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, receiptNo, EduSupport.now(), tenantId, paymentId);
        return paymentView(requirePayment(tenantId, paymentId));
    }

    /**
     * 处理批次，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次
     */
    public Map<String, Object> batchDeduct(BatchDeductRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String batchNo = EduSupport.requireText(request.batchNo(), "batchNo");
        Integer existing = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_edu_payment WHERE tenant_id = ? AND batch_no = ?
                """, Integer.class, tenantId, batchNo);
        if (existing != null && existing > 0) {
            Map<String, Object> duplicated = new LinkedHashMap<>();
            duplicated.put("batchNo", batchNo);
            duplicated.put("submitted", existing);
            duplicated.put("status", "SUBMITTED");
            return duplicated;
        }
        StringBuilder where = new StringBuilder("""
                 WHERE tenant_id = ? AND status IN ('ISSUED','PARTIALLY_PAID','OVERDUE')
                   AND payment_status IN ('UNPAID','PARTIALLY_PAID')
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (request.term() != null && !request.term().isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(request.term(), "term"));
        }
        if (request.billIds() != null && !request.billIds().isEmpty()) {
            appendIn(where, args, "id", request.billIds());
        }
        if (request.campusIds() != null && !request.campusIds().isEmpty()) {
            appendIn(where, args, "campus_id", request.campusIds());
        }
        if (request.grades() != null && !request.grades().isEmpty()) {
            appendIn(where, args, "grade", request.grades());
        }
        appendCampusScope(where, args);
        List<Map<String, Object>> bills = EduRows.query(jdbc,
                "SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, major_code, grade, "
                        + "term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, "
                        + "refunded_amount, status, payment_status, due_date, issued_at, batch_no, source_type, "
                        + "source_id, applicant_ref, ar_invoice_id, ar_sync_status, currency, adjust_reason, "
                        + "active_token, version, created_by, created_at, "
                        + "updated_at FROM fin_edu_bill" + where, args.toArray());
        if (bills.size() > billBatchMax) {
            throw EduErrors.finCapacity("单批代扣不得超过 " + billBatchMax + " 笔");
        }
        int submitted = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (Map<String, Object> bill : bills) {
            BigDecimal outstanding = EduSupport.amount(EduRows.dec(bill, "payable_amount")
                    .subtract(EduRows.dec(bill, "paid_amount")));
            if (outstanding.signum() <= 0) {
                continue;
            }
            String tradeNo = batchNo + "-" + EduRows.str(bill, "bill_no");
            try {
                jdbc.update("""
                        INSERT INTO fin_edu_payment (id, tenant_id, payment_no, bill_id, student_id,
                            student_no, amount, currency, channel, channel_trade_no, status,
                            batch_no, receipt_status, operator_id, operator_name, version,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, 'CNY', 'BATCH_DEDUCT', ?, 'PENDING', ?, 'NONE',
                            ?, ?, 0, ?, ?)
                        """, EduSupport.id("pay"), tenantId,
                        sequence.next("education-payment", "PAY"), EduRows.str(bill, "id"),
                        EduRows.str(bill, "student_id"), EduRows.str(bill, "student_no"), outstanding,
                        tradeNo, batchNo, EduSupport.operatorId(), EduSupport.operatorName(),
                        EduSupport.now(), EduSupport.now());
                submitted++;
                totalAmount = totalAmount.add(outstanding);
            } catch (DuplicateKeyException ex) {
                throw EduErrors.batchDuplicate("代扣指令重复：" + tradeNo);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchNo", batchNo);
        result.put("submitted", submitted);
        result.put("totalAmount", totalAmount);
        result.put("status", "SUBMITTED");
        return result;
    }

    /**
     * 处理批次，入参依次为批次。
     *
     * @param batchNo 批次
     *
     * @return 批次
     */
    @Transactional
    public Map<String, Object> retryBatchDeduct(String batchNo) {
        String tenantId = EduSupport.requireTenant();
        List<Map<String, Object>> failed = EduRows.query(jdbc, """
                SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel,
                       channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no,
                       receipt_status, operator_id, operator_name, original_payment_id, version, created_at,
                       updated_at FROM fin_edu_payment WHERE tenant_id = ? AND batch_no = ?
                  AND status = 'FAILED'
                """, tenantId, batchNo);
        Integer any = jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_edu_payment WHERE tenant_id = ? AND batch_no = ?
                """, Integer.class, tenantId, batchNo);
        if (any == null || any == 0) {
            throw EduErrors.finNotFound();
        }
        int retried = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        Timestamp now = EduSupport.now();
        for (Map<String, Object> payment : failed) {
            Map<String, Object> bill = requireBill(tenantId, EduRows.str(payment, "bill_id"));
            if (!"SUCCESS".equals(EduRows.str(payment, "status")) && EduRows.dec(bill, "paid_amount")
                    .compareTo(EduRows.dec(bill, "payable_amount")) >= 0) {
                continue;
            }
            jdbc.update("""
                    UPDATE fin_edu_payment SET status = 'CLOSED', version = version + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'FAILED'
                    """, now, tenantId, EduRows.str(payment, "id"));
            String tradeNo = batchNo + "-R" + sequence.nextPlain("batch-deduct-retry");
            jdbc.update("""
                    INSERT INTO fin_edu_payment (id, tenant_id, payment_no, bill_id, student_id,
                        student_no, amount, currency, channel, channel_trade_no, status, batch_no,
                        receipt_status, operator_id, operator_name, version, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'CNY', 'BATCH_DEDUCT', ?, 'PENDING', ?, 'NONE', ?, ?,
                        0, ?, ?)
                    """, EduSupport.id("pay"), tenantId, sequence.next("education-payment", "PAY"),
                    EduRows.str(payment, "bill_id"), EduRows.str(payment, "student_id"),
                    EduRows.str(payment, "student_no"), EduRows.dec(payment, "amount"), tradeNo,
                    batchNo, EduSupport.operatorId(), EduSupport.operatorName(), now, now);
            retried++;
            totalAmount = totalAmount.add(EduRows.dec(payment, "amount"));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchNo", batchNo);
        result.put("retried", retried);
        result.put("submitted", retried);
        result.put("totalAmount", totalAmount);
        result.put("status", "SUBMITTED");
        return result;
    }

    /**
     * 查询列表相关数据，入参依次为billId 入参、状态、页码、每页条数。
     *
     * @param billId billId 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Map<String, Object> listPayments(String billId, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (billId != null && !billId.isBlank()) {
            where.append(" AND bill_id = ?");
            args.add(billId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.PAYMENT_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_edu_payment" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel, "
                        + "channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no, "
                        + "receipt_status, operator_id, operator_name, original_payment_id, version, created_at, "
                        + "updated_at FROM fin_edu_payment" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::paymentView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 退费

    /**
     * 处理报价，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 报价
     */
    public Map<String, Object> quoteRefund(RefundQuoteRequest request) {
        String tenantId = EduSupport.requireTenant();
        return refundQuote(tenantId, request);
    }

    private Map<String, Object> refundQuote(String tenantId, RefundQuoteRequest request) {
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        Map<String, Object> bill = requireBill(tenantId,
                EduSupport.requireText(request.billId(), "billId"));
        EduSupport.assertCampus(EduRows.str(bill, "campus_id"), "FL240421");
        BigDecimal paid = EduRows.dec(bill, "paid_amount");
        BigDecimal refunded = EduRows.dec(bill, "refunded_amount");
        BigDecimal base = EduSupport.amount(paid.subtract(refunded));
        if (base.signum() <= 0) {
            throw EduErrors.refundExceeds("该账单无可退金额（已收 " + paid + "，已退 " + refunded + "）");
        }
        String refundType = EduSupport.enumValue(request.refundType(), EduSupport.REFUND_TYPES,
                "refundType", null);
        String calcMode = EduSupport.enumValue(request.calcMode(), EduSupport.CALC_MODES, "calcMode",
                "BY_COURSE_HOURS");
        LocalDate effectiveDate = EduSupport.date(request.effectiveDate(), "effectiveDate",
                EduSupport.today());
        BigDecimal ratio;
        BigDecimal consumedHours = request.consumedHours();
        BigDecimal totalHours = request.totalHours();
        switch (calcMode) {
            case "BY_COURSE_HOURS" -> {
                if (totalHours == null || totalHours.signum() <= 0) {
                    throw EduErrors.finParam("按课时退费必须提供 totalHours");
                }
                consumedHours = consumedHours == null ? BigDecimal.ZERO : consumedHours;
                if (consumedHours.signum() < 0 || consumedHours.compareTo(totalHours) > 0) {
                    throw EduErrors.finParam("consumedHours 必须在 0-totalHours 之间");
                }
                ratio = BigDecimal.ONE.subtract(consumedHours.divide(totalHours, 4,
                        RoundingMode.HALF_UP));
            }
            case "BY_TERM_RATIO" -> {
                LocalDate termStart = request.termStartDate() == null
                        ? EduSupport.termStartDate(EduRows.str(bill, "term"))
                        : EduSupport.requireDate(request.termStartDate(), "termStartDate");
                long days = ChronoUnit.DAYS.between(termStart, effectiveDate);
                if (days <= 14) {
                    ratio = new BigDecimal("0.9000");
                } else if (days <= 30) {
                    ratio = new BigDecimal("0.7000");
                } else {
                    ratio = BigDecimal.ZERO;
                }
            }
            case "FULL" -> {
                if (!List.of("OVERPAY", "SCHOOL_FAULT").contains(refundType)) {
                    throw EduErrors.finParam("全额退费仅适用于重复缴费或校方原因");
                }
                ratio = BigDecimal.ONE;
            }
            default -> {
                if (request.customAmount() == null) {
                    throw EduErrors.finParam("CUSTOM 模式必须提供 customAmount");
                }
                BigDecimal custom = EduSupport.nonNegative(request.customAmount(), "customAmount");
                ratio = custom.divide(base, 4, RoundingMode.HALF_UP);
            }
        }
        BigDecimal refundAmount = EduSupport.amount(base.multiply(ratio));
        if (refundAmount.compareTo(base) > 0) {
            throw EduErrors.refundExceeds("退费金额不得超过可退金额 " + base);
        }
        List<Map<String, Object>> breakdown = new ArrayList<>();
        List<Map<String, Object>> lines = EduRows.query(jdbc, """
                SELECT id, tenant_id, bill_id, line_no, fee_item_id, item_name, fee_type, quantity, unit_price,
                       amount, reduction_amount, payable_amount, refund_rule_code,
                       remark FROM fin_edu_bill_line WHERE tenant_id = ? AND bill_id = ? ORDER BY line_no
                """, tenantId, EduRows.str(bill, "id"));
        BigDecimal payableTotal = EduRows.dec(bill, "payable_amount");
        BigDecimal remainingRefund = refundAmount;
        for (int i = 0; i < lines.size(); i++) {
            Map<String, Object> line = lines.get(i);
            BigDecimal linePayable = EduRows.dec(line, "payable_amount");
            BigDecimal lineRefund = i == lines.size() - 1 ? remainingRefund
                    : payableTotal.signum() == 0 ? BigDecimal.ZERO
                    : EduSupport.amount(refundAmount.multiply(linePayable)
                            .divide(payableTotal, 8, RoundingMode.HALF_UP));
            if (lineRefund.compareTo(remainingRefund) > 0) {
                lineRefund = remainingRefund;
            }
            remainingRefund = remainingRefund.subtract(lineRefund);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("feeItemId", EduRows.str(line, "fee_item_id"));
            item.put("itemName", EduRows.str(line, "item_name"));
            item.put("feeType", EduRows.str(line, "fee_type"));
            item.put("paidAmount", linePayable);
            item.put("refundAmount", lineRefund);
            breakdown.add(item);
        }
        Map<String, Object> quote = new LinkedHashMap<>();
        quote.put("billId", EduRows.str(bill, "id"));
        quote.put("refundType", refundType);
        quote.put("calcMode", calcMode);
        quote.put("baseAmount", base);
        quote.put("consumedHours", consumedHours);
        quote.put("totalHours", totalHours);
        quote.put("refundRatio", ratio);
        quote.put("refundAmount", refundAmount);
        quote.put("deductedAmount", EduSupport.amount(base.subtract(refundAmount)));
        quote.put("effectiveDate", effectiveDate.toString());
        quote.put("breakdown", breakdown);
        return quote;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createRefund(RefundRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        RefundQuoteRequest quoteRequest = new RefundQuoteRequest(request.billId(), request.refundType(),
                request.calcMode(), request.effectiveDate(), request.consumedHours(),
                request.totalHours(), request.customAmount(), null);
        Map<String, Object> quote = refundQuote(tenantId, quoteRequest);
        Map<String, Object> bill = requireBill(tenantId, EduRows.str(quote, "billId"));
        String refundId = EduSupport.id("rfd");
        String refundNo = sequence.next("education-refund", "RDC");
        BigDecimal amount = EduRows.dec(quote, "refundAmount");
        int requiredLevels = amount.compareTo(refundLevelThree) >= 0 ? 3
                : amount.compareTo(refundLevelTwo) >= 0 ? 2 : 1;
        Timestamp now = EduSupport.now();
        jdbc.update("""
                INSERT INTO fin_edu_refund (id, tenant_id, refund_no, bill_id, student_id, student_no,
                    term, refund_type, calc_mode, base_amount, consumed_hours, total_hours,
                    refund_ratio, refund_amount, deducted_amount, effective_date, status,
                    approval_chain, required_levels, approved_levels, original_payment_id,
                    payee_channel, payee_account_encrypted, invoice_action, remark, version,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING_APPROVAL', '[]',
                    ?, 0, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                """, refundId, tenantId, refundNo, EduRows.str(bill, "id"),
                EduRows.str(bill, "student_id"), EduRows.str(bill, "student_no"),
                EduRows.str(bill, "term"), EduRows.str(quote, "refundType"),
                EduRows.str(quote, "calcMode"), EduRows.dec(quote, "baseAmount"),
                quote.get("consumedHours") == null ? null : EduRows.dec(quote, "consumedHours"),
                quote.get("totalHours") == null ? null : EduRows.dec(quote, "totalHours"),
                EduRows.dec(quote, "refundRatio"), amount, EduRows.dec(quote, "deductedAmount"),
                Date.valueOf(EduSupport.requireDate(
                        String.valueOf(quote.get("effectiveDate")), "effectiveDate")),
                requiredLevels, EduSupport.trimToNull(request.originalPaymentId()),
                EduSupport.optionalEnumValue(request.payeeChannel(), EduSupport.PAYMENT_CHANNELS,
                        "payeeChannel"),
                crypto.encrypt(EduSupport.trimToNull(request.payeeAccount())),
                EduSupport.optionalEnumValue(request.invoiceAction(), EduSupport.INVOICE_ACTIONS,
                        "invoiceAction"),
                EduSupport.trimToNull(request.reason()), EduSupport.operatorId(), now, now);
        jdbc.update("""
                UPDATE fin_edu_bill SET status = 'REFUNDING',
                    payment_status = 'REFUND_PENDING', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, EduRows.str(bill, "id"));
        refundLog(tenantId, refundId, null, "SUBMIT", "提交退费申请", null);
        return refundView(requireRefund(tenantId, refundId));
    }

    /**
     * 审批通过相关数据，入参依次为refundId 入参、decision 入参、说明。
     *
     * @param refundId refundId 入参
     *
     * @param decision decision 入参
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> approveRefund(String refundId, String decision, String comment) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> refund = requireRefund(tenantId, refundId);
        if (!"PENDING_APPROVAL".equals(EduRows.str(refund, "status"))) {
            throw EduErrors.refundState("退费单状态 " + EduRows.str(refund, "status") + " 不允许审批");
        }
        String normalized = EduSupport.enumValue(decision, Set.of("APPROVE", "REJECT",
                "APPROVED", "REJECTED"), "decision", null);
        boolean approve = normalized.startsWith("APPROVE");
        if (EduSupport.operatorId().equals(EduRows.str(refund, "created_by"))) {
            // 审批人不得与申请人同一人（SoD）
            throw EduErrors.finForbidden();
        }
        if (!approve && EduSupport.trimToNull(comment) == null) {
            throw EduErrors.finParam("驳回必须填写意见");
        }
        Timestamp now = EduSupport.now();
        if (!approve) {
            jdbc.update("""
                    UPDATE fin_edu_refund SET status = 'REJECTED', version = version + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, refundId);
            jdbc.update("""
                    UPDATE fin_edu_bill SET payment_status = CASE WHEN paid_amount >= payable_amount
                            THEN 'PAID' WHEN paid_amount > 0 THEN 'PARTIALLY_PAID' ELSE 'UNPAID' END,
                        status = CASE WHEN paid_amount >= payable_amount THEN 'PAID'
                            WHEN paid_amount > 0 THEN 'PARTIALLY_PAID' ELSE 'ISSUED' END,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, EduRows.str(refund, "bill_id"));
            refundLog(tenantId, refundId, null, "REJECT", comment, null);
            return refundView(requireRefund(tenantId, refundId));
        }
        int levels = EduRows.intOr(refund, "approved_levels", 0) + 1;
        int required = EduRows.intOr(refund, "required_levels", 1);
        String chain = appendChain(EduRows.str(refund, "approval_chain"), "APPROVE", comment, now);
        String status = levels >= required ? "APPROVED" : "PENDING_APPROVAL";
        jdbc.update("""
                UPDATE fin_edu_refund SET status = ?, approval_chain = ?, approved_levels = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL'
                    AND approved_levels = ?
                """, status, chain, levels, now, tenantId, refundId,
                EduRows.intOr(refund, "approved_levels", 0));
        if (jdbc.queryForObject("""
                SELECT COUNT(*) FROM fin_edu_refund WHERE tenant_id = ? AND id = ?
                  AND approved_levels = ?
                """, Integer.class, tenantId, refundId, levels) == 0) {
            throw EduErrors.finConcurrency();
        }
        refundLog(tenantId, refundId, null, "APPROVE", comment, null);
        Map<String, Object> updated = requireRefund(tenantId, refundId);
        if ("APPROVED".equals(status)) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("refundId", refundId);
            payload.put("refundNo", EduRows.str(updated, "refund_no"));
            payload.put("billId", EduRows.str(updated, "bill_id"));
            payload.put("studentId", EduRows.str(updated, "student_id"));
            payload.put("refundAmount", EduRows.dec(updated, "refund_amount").toPlainString());
            payload.put("approvedLevels", levels);
            payload.put("revision", EduRows.intOr(updated, "version", 0));
            payload.put("effectiveAt", now.toInstant().toString());
            eventPublisher.publish(EduTopics.FIN_REFUND_APPROVED, EduTopics.FIN_REFUND_APPROVED,
                    payload);
        }
        return refundView(updated);
    }

    @Transactional
    public Map<String, Object> confirmRefundPaid(String refundId, String voucherNo, String paidAt,
                                                 String remark) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> refund = requireRefund(tenantId, refundId);
        if ("PAID".equals(EduRows.str(refund, "status"))) {
            return refundView(refund);
        }
        if (!"APPROVED".equals(EduRows.str(refund, "status"))
                && !"FAILED".equals(EduRows.str(refund, "status"))) {
            throw EduErrors.refundState("退费单状态 " + EduRows.str(refund, "status") + " 不允许确认打款");
        }
        String voucher = EduSupport.requireText(voucherNo, "voucherNo");
        BigDecimal amount = EduRows.dec(refund, "refund_amount");
        Map<String, Object> bill = requireBill(tenantId, EduRows.str(refund, "bill_id"));
        Timestamp now = EduSupport.now();
        jdbc.update("""
                UPDATE fin_edu_refund SET status = 'PAID', voucher_no = ?, paid_at = ?,
                    remark = COALESCE(?, remark), version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('APPROVED','FAILED')
                """, voucher, EduSupport.ts(EduSupport.instant(paidAt, "paidAt", Instant.now())),
                remark, now, tenantId, refundId);
        jdbc.update("""
                UPDATE fin_edu_bill SET refunded_amount = refunded_amount + ?,
                    payment_status = CASE WHEN refunded_amount + ? >= paid_amount THEN 'REFUNDED'
                        ELSE 'PARTIALLY_REFUNDED' END,
                    status = CASE WHEN refunded_amount + ? >= paid_amount THEN 'REFUNDED'
                        ELSE 'PARTIALLY_REFUNDED' END,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, amount, amount, amount, now, tenantId, EduRows.str(bill, "id"));
        recomputeFeeStatus(tenantId, EduRows.str(bill, "student_id"), EduRows.str(bill, "term"));
        refundLog(tenantId, refundId, null, "PAID", "打款完成，凭证 " + voucher, null);
        Map<String, Object> updated = requireRefund(tenantId, refundId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("refundId", refundId);
        payload.put("refundNo", EduRows.str(updated, "refund_no"));
        payload.put("billId", EduRows.str(updated, "bill_id"));
        payload.put("studentId", EduRows.str(updated, "student_id"));
        payload.put("refundAmount", amount.toPlainString());
        payload.put("voucherNo", voucher);
        payload.put("paidAt", EduRows.iso(updated, "paid_at"));
        payload.put("revision", EduRows.intOr(updated, "version", 0));
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.FIN_REFUND_PAID, EduTopics.FIN_REFUND_PAID, payload);
        return refundView(updated);
    }

    /**
     * 处理相关数据，入参依次为refundId 入参。
     *
     * @param refundId refundId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> retryRefund(String refundId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> refund = requireRefund(tenantId, refundId);
        if (!"FAILED".equals(EduRows.str(refund, "status"))) {
            throw EduErrors.refundState("仅 FAILED 退费单可重试");
        }
        jdbc.update("""
                UPDATE fin_edu_refund SET status = 'APPROVED', version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, EduSupport.now(), tenantId, refundId);
        refundLog(tenantId, refundId, null, "RETRY", "重新发起打款", null);
        return refundView(requireRefund(tenantId, refundId));
    }

    /**
     * 查询列表相关数据，入参依次为billId 入参、状态、页码、每页条数。
     *
     * @param billId billId 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
    public Map<String, Object> listRefunds(String billId, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (billId != null && !billId.isBlank()) {
            where.append(" AND bill_id = ?");
            args.add(billId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.REFUND_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_edu_refund" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, refund_no, bill_id, student_id, student_no, term, refund_type, calc_mode, "
                        + "base_amount, consumed_hours, total_hours, refund_ratio, refund_amount, deducted_amount, "
                        + "effective_date, status, approval_chain, required_levels, approved_levels, "
                        + "original_payment_id, payee_channel, payee_account_encrypted, invoice_action, invoice_no, "
                        + "paid_at, voucher_no, remark, version, created_by, created_at, "
                        + "updated_at FROM fin_edu_refund" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::refundView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 减免

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createReduction(ReductionRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String studentId = EduSupport.requireText(request.studentId(), "studentId");
        Map<String, Object> student = EduRows.one(jdbc,
                "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                        + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                        + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                        + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                        + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_student WHERE tenant_id = ? AND id = ?", tenantId, studentId);
        if (student == null) {
            throw EduErrors.finNotFound();
        }
        String term = EduSupport.term(request.term(), "term");
        String reductionType = EduSupport.enumValue(request.reductionType(),
                EduSupport.REDUCTION_TYPES, "reductionType", null);
        String billId = EduSupport.trimToNull(request.billId());
        BigDecimal amount;
        if (request.ratio() != null) {
            if (request.ratio().signum() < 0 || request.ratio().compareTo(BigDecimal.ONE) > 0) {
                throw EduErrors.finParam("ratio 取值范围为 0-1");
            }
            if (billId == null) {
                throw EduErrors.finParam("按比例减免必须指定 billId");
            }
            BigDecimal base = EduRows.dec(requireBill(tenantId, billId), "payable_amount");
            amount = EduSupport.amount(base.multiply(request.ratio()));
        } else {
            amount = EduSupport.nonNegative(request.amount(), "amount");
        }
        String reductionId = EduSupport.id("rdn");
        String reductionNo = sequence.next("education-reduction", "RDN");
        String status = "EXEMPTION".equals(reductionType) ? "APPLIED"
                : "DEFER".equals(reductionType) ? "DEFERRED" : "PENDING_APPROVAL";
        Timestamp now = EduSupport.now();
        jdbc.update("""
                INSERT INTO fin_edu_reduction (id, tenant_id, reduction_no, student_id, student_no,
                    bill_id, fee_item_id, term, reduction_type, amount, ratio, defer_to_date, status,
                    approval_chain, evidence, remark, version, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, '[]', ?, ?, 0, ?, ?, ?)
                """, reductionId, tenantId, reductionNo, studentId,
                EduRows.str(student, "student_no"), billId,
                EduSupport.trimToNull(request.feeItemId()), term, reductionType, amount,
                request.ratio(), request.deferToDate() == null ? null
                        : Date.valueOf(EduSupport.requireDate(request.deferToDate(),
                        "deferToDate")),
                status, EduSupport.jsonList(request.evidence() == null ? List.of()
                        : request.evidence().stream().map(AdmissionDtos.Attachment::fileId)
                        .filter(Objects::nonNull).toList()),
                EduSupport.trimToNull(request.reason()), EduSupport.operatorId(), now, now);
        if (billId != null && ("APPLIED".equals(status) || "DEFERRED".equals(status))) {
            applyReductionToBill(tenantId, billId, amount);
        }
        return reductionView(requireReduction(tenantId, reductionId));
    }

    /**
     * 审批通过相关数据，入参依次为reductionId 入参、decision 入参、说明。
     *
     * @param reductionId reductionId 入参
     *
     * @param decision decision 入参
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> approveReduction(String reductionId, String decision, String comment) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> reduction = requireReduction(tenantId, reductionId);
        if (!"PENDING_APPROVAL".equals(EduRows.str(reduction, "status"))) {
            throw EduErrors.refundState("减免单状态 " + EduRows.str(reduction, "status") + " 不允许审批");
        }
        String normalized = EduSupport.enumValue(decision, Set.of("APPROVE", "REJECT",
                "APPROVED", "REJECTED"), "decision", null);
        if (normalized.startsWith("APPROVE")) {
            String targetStatus = "DEFER".equals(EduRows.str(reduction, "reduction_type"))
                    ? "DEFERRED" : "APPLIED";
            jdbc.update("""
                    UPDATE fin_edu_reduction SET status = ?, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL'
                    """, targetStatus, EduSupport.now(), tenantId, reductionId);
            String billId = EduRows.str(reduction, "bill_id");
            if (billId != null) {
                applyReductionToBill(tenantId, billId, EduRows.dec(reduction, "amount"));
            }
        } else {
            jdbc.update("""
                    UPDATE fin_edu_reduction SET status = 'REJECTED', version = version + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'PENDING_APPROVAL'
                    """, EduSupport.now(), tenantId, reductionId);
        }
        return reductionView(requireReduction(tenantId, reductionId));
    }

    public Map<String, Object> listReductions(String studentId, String term, String page,
                                              String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (studentId != null && !studentId.isBlank()) {
            where.append(" AND student_id = ?");
            args.add(studentId.trim());
        }
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM fin_edu_reduction" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, reduction_no, student_id, student_no, bill_id, fee_item_id, term, "
                        + "reduction_type, amount, ratio, defer_to_date, status, approval_chain, evidence, remark, "
                        + "version, created_by, created_at, updated_at FROM fin_edu_reduction" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::reductionView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    private void applyReductionToBill(String tenantId, String billId, BigDecimal amount) {
        Map<String, Object> bill = requireBill(tenantId, billId);
        BigDecimal newReduction = EduSupport.amount(EduRows.dec(bill, "reduction_amount").add(amount));
        BigDecimal newPayable = EduSupport.amount(EduRows.dec(bill, "total_amount")
                .subtract(newReduction));
        if (newPayable.signum() < 0 || newPayable.compareTo(EduRows.dec(bill, "paid_amount")) < 0) {
            throw EduErrors.reductionBelowPaid("减免后应收低于已收金额");
        }
        jdbc.update("""
                UPDATE fin_edu_bill SET reduction_amount = ?, payable_amount = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, newReduction, newPayable, EduSupport.now(), tenantId, billId);
    }

    // ---------------------------------------------------------------- 欠费与票据

    public Map<String, Object> arrears(String term, String campusId, Integer minDaysOverdue,
                                       String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        LocalDate today = EduSupport.today();
        StringBuilder where = new StringBuilder("""
                 WHERE tenant_id = ? AND payment_status IN ('UNPAID','PARTIALLY_PAID','OVERDUE')
                   AND due_date < ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(Date.valueOf(today));
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        appendCampusScope(where, args);
        List<Map<String, Object>> rows = EduRows.query(jdbc,
                "SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, major_code, grade, "
                        + "term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, "
                        + "refunded_amount, status, payment_status, due_date, issued_at, batch_no, source_type, "
                        + "source_id, applicant_ref, ar_invoice_id, ar_sync_status, currency, adjust_reason, "
                        + "active_token, version, created_by, "
                        + "created_at, updated_at FROM fin_edu_bill" + where + " ORDER BY due_date", args.toArray());
        int minDays = minDaysOverdue == null ? 0 : minDaysOverdue;
        List<Map<String, Object>> items = new ArrayList<>();
        long d0 = 0;
        long d30 = 0;
        long d60 = 0;
        long d90 = 0;
        BigDecimal total = BigDecimal.ZERO;
        Set<String> students = new HashSet<>();
        for (Map<String, Object> row : rows) {
            long days = ChronoUnit.DAYS.between(EduRows.date(row, "due_date"), today);
            if (days < minDays) {
                continue;
            }
            BigDecimal arrears = EduSupport.amount(EduRows.dec(row, "payable_amount")
                    .subtract(EduRows.dec(row, "paid_amount")));
            if (arrears.signum() <= 0) {
                continue;
            }
            total = total.add(arrears);
            students.add(EduRows.str(row, "student_id"));
            if (days <= 30) {
                d0 += 1;
            } else if (days <= 60) {
                d30 += 1;
            } else if (days <= 90) {
                d60 += 1;
            } else {
                d90 += 1;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("billId", EduRows.str(row, "id"));
            item.put("billNo", EduRows.str(row, "bill_no"));
            item.put("studentId", EduRows.str(row, "student_id"));
            item.put("studentNo", EduRows.str(row, "student_no"));
            item.put("campusId", EduRows.str(row, "campus_id"));
            item.put("term", EduRows.str(row, "term"));
            item.put("payableAmount", EduRows.dec(row, "payable_amount"));
            item.put("paidAmount", EduRows.dec(row, "paid_amount"));
            item.put("arrearsAmount", arrears);
            item.put("dueDate", EduRows.isoDate(row, "due_date"));
            item.put("daysOverdue", days);
            items.add(item);
        }
        int from = Math.min((currentPage - 1) * pageSize, items.size());
        int to = Math.min(from + pageSize, items.size());
        Map<String, Object> result = EduSupport.page(items.subList(from, to), items.size(),
                currentPage, pageSize);
        result.put("summary", Map.of("totalArrears", total, "studentCount", students.size()));
        Map<String, Object> aging = new LinkedHashMap<>();
        aging.put("d0_30", d0);
        aging.put("d31_60", d30);
        aging.put("d61_90", d60);
        aging.put("d90_plus", d90);
        result.put("agingBuckets", aging);
        return result;
    }

    /**
     * 创建发票，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 发票
     */
    @Transactional
    public Map<String, Object> createInvoice(InvoiceRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.finParam("请求体不能为空");
        }
        String paymentId = EduSupport.requireText(request.paymentId(), "paymentId");
        Map<String, Object> payment = requirePayment(tenantId, paymentId);
        if (!"SUCCESS".equals(EduRows.str(payment, "status"))) {
            throw EduErrors.invoiceState("仅成功收款可开票");
        }
        Map<String, Object> existing = EduRows.one(jdbc,
                "SELECT id, tenant_id, payment_id, bill_id, invoice_type, invoice_no, status, title, tax_no, "
                        + "issued_at, red_flushed_at, fail_reason, "
                        + "created_at FROM fin_edu_invoice WHERE tenant_id = ? AND payment_id = ?", tenantId,
                paymentId);
        if (existing != null) {
            return invoiceView(existing);
        }
        String invoiceType = EduSupport.enumValue(request.invoiceType(), EduSupport.INVOICE_TYPES,
                "invoiceType", "NONE");
        String invoiceId = EduSupport.id("inv");
        jdbc.update("""
                INSERT INTO fin_edu_invoice (id, tenant_id, payment_id, bill_id, invoice_type,
                    status, title, tax_no, fail_reason, created_at)
                VALUES (?, ?, ?, ?, ?, 'MANUAL', ?, ?, ?, ?)
                """, invoiceId, tenantId, paymentId, EduRows.str(payment, "bill_id"), invoiceType,
                EduSupport.trimToNull(request.title()), EduSupport.trimToNull(request.taxNo()),
                "票据连接器未配置，已转手工登记（MANUAL）", EduSupport.now());
        return invoiceView(EduRows.one(jdbc,
                "SELECT id, tenant_id, payment_id, bill_id, invoice_type, invoice_no, status, title, tax_no, "
                        + "issued_at, red_flushed_at, fail_reason, "
                        + "created_at FROM fin_edu_invoice WHERE tenant_id = ? AND id = ?", tenantId, invoiceId));
    }

    /**
     * 处理发票，入参依次为发票。
     *
     * @param invoiceId 发票
     *
     * @return 发票
     */
    @Transactional
    public Map<String, Object> redFlushInvoice(String invoiceId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> invoice = EduRows.one(jdbc,
                "SELECT id, tenant_id, payment_id, bill_id, invoice_type, invoice_no, status, title, tax_no, "
                        + "issued_at, red_flushed_at, fail_reason, "
                        + "created_at FROM fin_edu_invoice WHERE tenant_id = ? AND id = ?", tenantId, invoiceId);
        if (invoice == null) {
            throw EduErrors.finNotFound();
        }
        String status = EduRows.str(invoice, "status");
        if ("RED_FLUSHED".equals(status) || "RED_FLUSH_FAILED".equals(status)) {
            return invoiceView(invoice);
        }
        String target = "ISSUED".equals(status) ? "RED_FLUSH_FAILED" : "RED_FLUSHED";
        jdbc.update("""
                UPDATE fin_edu_invoice SET status = ?, red_flushed_at = ?,
                    fail_reason = CASE WHEN ? = 'RED_FLUSH_FAILED'
                        THEN '票据连接器未配置，请人工红冲' ELSE fail_reason END
                WHERE tenant_id = ? AND id = ?
                """, target, EduSupport.now(), target, tenantId, invoiceId);
        return invoiceView(EduRows.one(jdbc,
                "SELECT id, tenant_id, payment_id, bill_id, invoice_type, invoice_no, status, title, tax_no, "
                        + "issued_at, red_flushed_at, fail_reason, "
                        + "created_at FROM fin_edu_invoice WHERE tenant_id = ? AND id = ?", tenantId, invoiceId));
    }

    // ---------------------------------------------------------------- 定时任务与投影

    /**
     * 处理相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    @Transactional
    public int markOverdue(String tenantId) {
        List<Map<String, Object>> overdue = EduRows.query(jdbc, """
                SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, major_code, grade,
                       term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, refunded_amount,
                       status, payment_status, due_date, issued_at, batch_no, source_type, source_id, applicant_ref,
                       ar_invoice_id, ar_sync_status, currency, adjust_reason, active_token, version, created_by,
                       created_at, updated_at FROM fin_edu_bill WHERE tenant_id = ? AND due_date < ?
                  AND payment_status IN ('UNPAID','PARTIALLY_PAID')
                """, tenantId, Date.valueOf(EduSupport.today()));
        int count = 0;
        for (Map<String, Object> bill : overdue) {
            int updated = jdbc.update("""
                    UPDATE fin_edu_bill SET status = 'OVERDUE', payment_status = 'OVERDUE',
                        version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, EduSupport.now(), tenantId, EduRows.str(bill, "id"));
            if (updated == 0) {
                continue;
            }
            if (EduRows.str(bill, "student_id") != null) {
                studentService.updateFeeStatus(tenantId, EduRows.str(bill, "student_id"), "ARREARS");
            }
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("billId", EduRows.str(bill, "id"));
            payload.put("billNo", EduRows.str(bill, "bill_no"));
            payload.put("studentId", EduRows.str(bill, "student_id"));
            payload.put("studentNo", EduRows.str(bill, "student_no"));
            payload.put("term", EduRows.str(bill, "term"));
            payload.put("arrearsAmount", EduSupport.amount(EduRows.dec(bill, "payable_amount")
                    .subtract(EduRows.dec(bill, "paid_amount"))).toPlainString());
            payload.put("dueDate", EduRows.isoDate(bill, "due_date"));
            payload.put("revision", EduRows.intOr(bill, "version", 0) + 1);
            payload.put("effectiveAt", EduSupport.now().toInstant().toString());
            eventPublisher.publish(EduTopics.FIN_BILL_OVERDUE, EduTopics.FIN_BILL_OVERDUE, payload);
            count++;
        }
        return count;
    }

    /**
     * 缴费到账后回填学籍费用快照：CLEAR（无欠费）/ PARTIAL（部分缴）/ ARREARS（逾期）。
     */
    public void recomputeFeeStatus(String tenantId, String studentId, String term) {
        if (studentId == null) {
            return;
        }
        List<Map<String, Object>> bills = EduRows.query(jdbc, """
                SELECT payable_amount, paid_amount, due_date, status FROM fin_edu_bill
                WHERE tenant_id = ? AND student_id = ? AND term = ?
                  AND payment_status NOT IN ('REFUNDED','REFUND_PENDING')
                """, tenantId, studentId, term);
        BigDecimal outstanding = BigDecimal.ZERO;
        boolean overdue = false;
        LocalDate today = EduSupport.today();
        for (Map<String, Object> bill : bills) {
            BigDecimal arrear = EduRows.dec(bill, "payable_amount")
                    .subtract(EduRows.dec(bill, "paid_amount"));
            if (arrear.signum() > 0) {
                outstanding = outstanding.add(arrear);
                if (EduRows.date(bill, "due_date").isBefore(today)
                        || "OVERDUE".equals(EduRows.str(bill, "status"))) {
                    overdue = true;
                }
            }
        }
        String feeStatus = outstanding.signum() <= 0 ? "CLEAR" : overdue ? "ARREARS" : "PARTIAL";
        studentService.updateFeeStatus(tenantId, studentId, feeStatus);
    }

    /**
     * 获取相关数据，入参依次为租户标识、billNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param billNo billNo 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> getBillByBillNo(String tenantId, String billNo) {
        return EduRows.one(jdbc, "SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, "
                + "major_code, grade, term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, "
                + "refunded_amount, status, payment_status, due_date, issued_at, batch_no, source_type, source_id, "
                + "applicant_ref, ar_invoice_id, ar_sync_status, currency, adjust_reason, active_token, version, "
                + "created_by, created_at, updated_at FROM fin_edu_bill WHERE tenant_id = ? AND bill_no = ?",
                tenantId, billNo);
    }

    // ---------------------------------------------------------------- 内部

    Map<String, Object> requireFeeItem(String tenantId, String itemId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, item_code, name, fee_type, school_year, term, level, major_code, amount, "
                        + "currency, tax_code, invoice_type, reduction_allowed, refund_rule_code, effective_from, "
                        + "effective_to, status, version, created_by, created_at, "
                        + "updated_at FROM fin_edu_fee_item WHERE tenant_id = ? AND id = ?", tenantId, itemId);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return row;
    }

    Map<String, Object> requireBill(String tenantId, String billId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, bill_no, student_id, student_no, campus_id, department_id, major_code, grade, "
                        + "term, bill_type, total_amount, reduction_amount, payable_amount, paid_amount, "
                        + "refunded_amount, status, payment_status, due_date, issued_at, batch_no, source_type, "
                        + "source_id, applicant_ref, ar_invoice_id, ar_sync_status, currency, adjust_reason, "
                        + "active_token, version, created_by, created_at, "
                        + "updated_at FROM fin_edu_bill WHERE tenant_id = ? AND id = ?", tenantId, billId);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return row;
    }

    Map<String, Object> requirePayment(String tenantId, String paymentId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel, "
                        + "channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no, "
                        + "receipt_status, operator_id, operator_name, original_payment_id, version, created_at, "
                        + "updated_at FROM fin_edu_payment WHERE tenant_id = ? AND id = ?", tenantId, paymentId);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return row;
    }

    Map<String, Object> requireRefund(String tenantId, String refundId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, refund_no, bill_id, student_id, student_no, term, refund_type, calc_mode, "
                        + "base_amount, consumed_hours, total_hours, refund_ratio, refund_amount, deducted_amount, "
                        + "effective_date, status, approval_chain, required_levels, approved_levels, "
                        + "original_payment_id, payee_channel, payee_account_encrypted, invoice_action, invoice_no, "
                        + "paid_at, voucher_no, remark, version, created_by, created_at, "
                        + "updated_at FROM fin_edu_refund WHERE tenant_id = ? AND id = ?", tenantId, refundId);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return row;
    }

    private Map<String, Object> requireReduction(String tenantId, String reductionId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, reduction_no, student_id, student_no, bill_id, fee_item_id, term, "
                        + "reduction_type, amount, ratio, defer_to_date, status, approval_chain, evidence, remark, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM fin_edu_reduction WHERE tenant_id = ? AND id = ?", tenantId,
                reductionId);
        if (row == null) {
            throw EduErrors.finNotFound();
        }
        return row;
    }

    private void validateBillPayable(Map<String, Object> bill) {
        String status = EduRows.str(bill, "status");
        if (List.of("CANCELLED", "REFUNDED", "REFUNDING").contains(status)) {
            throw EduErrors.billState("账单状态 " + status + " 不允许收款");
        }
        if ("PAID".equals(EduRows.str(bill, "payment_status"))) {
            throw EduErrors.paymentMismatch("账单已结清，不能重复收款");
        }
    }

    private BigDecimal sumReductions(String tenantId, String billId) {
        BigDecimal sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM fin_edu_reduction
                WHERE tenant_id = ? AND bill_id = ? AND status IN ('APPLIED','DEFERRED')
                """, BigDecimal.class, tenantId, billId);
        return sum == null ? BigDecimal.ZERO : sum;
    }

    private String appendChain(String chain, String decision, String comment, Timestamp at) {
        List<Map<String, Object>> nodes;
        try {
            nodes = chain == null || chain.isBlank() ? new ArrayList<>()
                    : objectMapper.readValue(chain, new TypeReference<>() {
                    });
        } catch (JsonProcessingException ex) {
            nodes = new ArrayList<>();
        }
        Map<String, Object> node = new LinkedHashMap<>();
        node.put("approverId", EduSupport.operatorId());
        node.put("approverName", EduSupport.operatorName());
        node.put("decision", decision);
        node.put("comment", comment);
        node.put("at", at.toInstant().toString());
        nodes.add(node);
        try {
            return objectMapper.writeValueAsString(nodes);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("审批链序列化失败", ex);
        }
    }

    private void refundLog(String tenantId, String refundId, String reductionId, String action,
                           String comment, String payload) {
        jdbc.update("""
                INSERT INTO fin_edu_refund_log (id, tenant_id, refund_id, reduction_id, node, action,
                    operator_id, operator_name, comment, payload, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, EduSupport.id("rlg"), tenantId, refundId, reductionId, "NODE", action,
                EduSupport.operatorId(), EduSupport.operatorName(), comment, payload,
                EduSupport.now());
    }

    private Map<String, Object> feeItemView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("feeItemId", EduRows.str(row, "id"));
        view.put("itemCode", EduRows.str(row, "item_code"));
        view.put("name", EduRows.str(row, "name"));
        view.put("feeType", EduRows.str(row, "fee_type"));
        view.put("schoolYear", EduRows.str(row, "school_year"));
        view.put("term", EduRows.str(row, "term"));
        view.put("level", EduRows.str(row, "level"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("amount", EduRows.dec(row, "amount"));
        view.put("currency", EduRows.str(row, "currency"));
        view.put("invoiceType", EduRows.str(row, "invoice_type"));
        view.put("reductionAllowed", EduRows.bool(row, "reduction_allowed"));
        view.put("refundRuleCode", EduRows.str(row, "refund_rule_code"));
        // 有效期回显：表单新建后列表需要展示生效/失效日期（此前视图漏字段导致列表空白）
        view.put("effectiveFrom", EduRows.isoDate(row, "effective_from"));
        view.put("effectiveTo", EduRows.isoDate(row, "effective_to"));
        view.put("status", EduRows.str(row, "status"));
        return view;
    }

    private Map<String, Object> billView(Map<String, Object> row, boolean detail) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("billId", EduRows.str(row, "id"));
        view.put("billNo", EduRows.str(row, "bill_no"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("term", EduRows.str(row, "term"));
        view.put("billType", EduRows.str(row, "bill_type"));
        view.put("totalAmount", EduRows.dec(row, "total_amount"));
        view.put("reductionAmount", EduRows.dec(row, "reduction_amount"));
        view.put("payableAmount", EduRows.dec(row, "payable_amount"));
        view.put("paidAmount", EduRows.dec(row, "paid_amount"));
        view.put("refundedAmount", EduRows.dec(row, "refunded_amount"));
        view.put("status", EduRows.str(row, "status"));
        view.put("paymentStatus", EduRows.str(row, "payment_status"));
        view.put("dueDate", EduRows.isoDate(row, "due_date"));
        view.put("issuedAt", EduRows.iso(row, "issued_at"));
        view.put("sourceType", EduRows.str(row, "source_type"));
        view.put("sourceId", EduRows.str(row, "source_id"));
        view.put("version", EduRows.intOr(row, "version", 0));
        if (detail) {
            String tenantId = EduRows.str(row, "tenant_id");
            view.put("lines", EduRows.query(jdbc, """
                    SELECT id, tenant_id, bill_id, line_no, fee_item_id, item_name, fee_type, quantity, unit_price,
                           amount, reduction_amount, payable_amount, refund_rule_code,
                           remark FROM fin_edu_bill_line WHERE tenant_id = ? AND bill_id = ?
                    ORDER BY line_no
                    """, tenantId, EduRows.str(row, "id")).stream().map(line -> {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("lineId", EduRows.str(line, "id"));
                item.put("feeItemId", EduRows.str(line, "fee_item_id"));
                item.put("itemName", EduRows.str(line, "item_name"));
                item.put("feeType", EduRows.str(line, "fee_type"));
                item.put("quantity", EduRows.dec(line, "quantity"));
                item.put("unitPrice", EduRows.dec(line, "unit_price"));
                item.put("amount", EduRows.dec(line, "amount"));
                item.put("payableAmount", EduRows.dec(line, "payable_amount"));
                return item;
            }).toList());
            view.put("payments", EduRows.query(jdbc, """
                    SELECT id, tenant_id, payment_no, bill_id, student_id, student_no, amount, currency, channel,
                           channel_trade_no, paid_at, status, batch_no, fail_code, fail_reason, receipt_no,
                           receipt_status, operator_id, operator_name, original_payment_id, version, created_at,
                           updated_at FROM fin_edu_payment WHERE tenant_id = ? AND bill_id = ?
                    ORDER BY created_at
                    """, tenantId, EduRows.str(row, "id")).stream().map(this::paymentView).toList());
            view.put("refunds", EduRows.query(jdbc, """
                    SELECT id, tenant_id, refund_no, bill_id, student_id, student_no, term, refund_type, calc_mode,
                           base_amount, consumed_hours, total_hours, refund_ratio, refund_amount, deducted_amount,
                           effective_date, status, approval_chain, required_levels, approved_levels,
                           original_payment_id, payee_channel, payee_account_encrypted, invoice_action, invoice_no,
                           paid_at, voucher_no, remark, version, created_by, created_at,
                           updated_at FROM fin_edu_refund WHERE tenant_id = ? AND bill_id = ?
                    ORDER BY created_at
                    """, tenantId, EduRows.str(row, "id")).stream().map(this::refundView).toList());
            view.put("reductions", EduRows.query(jdbc, """
                    SELECT id, tenant_id, reduction_no, student_id, student_no, bill_id, fee_item_id, term,
                           reduction_type, amount, ratio, defer_to_date, status, approval_chain, evidence, remark,
                           version, created_by, created_at,
                           updated_at FROM fin_edu_reduction WHERE tenant_id = ? AND bill_id = ?
                    ORDER BY created_at
                    """, tenantId, EduRows.str(row, "id")).stream().map(this::reductionView).toList());
        }
        return view;
    }

    private Map<String, Object> paymentView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("paymentId", EduRows.str(row, "id"));
        view.put("paymentNo", EduRows.str(row, "payment_no"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("amount", EduRows.dec(row, "amount"));
        view.put("channel", EduRows.str(row, "channel"));
        view.put("channelTradeNo", EduRows.str(row, "channel_trade_no"));
        view.put("paidAt", EduRows.iso(row, "paid_at"));
        view.put("status", EduRows.str(row, "status"));
        view.put("receiptStatus", EduRows.str(row, "receipt_status"));
        view.put("receiptNo", EduRows.str(row, "receipt_no"));
        view.put("batchNo", EduRows.str(row, "batch_no"));
        view.put("failReason", EduRows.str(row, "fail_reason"));
        return view;
    }

    private Map<String, Object> refundView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("refundId", EduRows.str(row, "id"));
        view.put("refundNo", EduRows.str(row, "refund_no"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("refundType", EduRows.str(row, "refund_type"));
        view.put("calcMode", EduRows.str(row, "calc_mode"));
        view.put("baseAmount", EduRows.dec(row, "base_amount"));
        view.put("refundRatio", EduRows.dec(row, "refund_ratio"));
        view.put("refundAmount", EduRows.dec(row, "refund_amount"));
        view.put("deductedAmount", EduRows.dec(row, "deducted_amount"));
        view.put("effectiveDate", EduRows.isoDate(row, "effective_date"));
        view.put("status", EduRows.str(row, "status"));
        view.put("requiredLevels", EduRows.intOr(row, "required_levels", 1));
        view.put("approvedLevels", EduRows.intOr(row, "approved_levels", 0));
        view.put("approvalChain", parseChain(EduRows.str(row, "approval_chain")));
        view.put("voucherNo", EduRows.str(row, "voucher_no"));
        view.put("paidAt", EduRows.iso(row, "paid_at"));
        return view;
    }

    private List<Map<String, Object>> parseChain(String chain) {
        if (chain == null || chain.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(chain, new TypeReference<>() {
            });
        } catch (JsonProcessingException ex) {
            return List.of();
        }
    }

    private Map<String, Object> reductionView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("reductionId", EduRows.str(row, "id"));
        view.put("reductionNo", EduRows.str(row, "reduction_no"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("term", EduRows.str(row, "term"));
        view.put("reductionType", EduRows.str(row, "reduction_type"));
        view.put("amount", EduRows.dec(row, "amount"));
        view.put("ratio", row.get("ratio") == null ? null : EduRows.dec(row, "ratio"));
        view.put("status", EduRows.str(row, "status"));
        view.put("deferToDate", EduRows.isoDate(row, "defer_to_date"));
        return view;
    }

    private Map<String, Object> invoiceView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("invoiceId", EduRows.str(row, "id"));
        view.put("paymentId", EduRows.str(row, "payment_id"));
        view.put("billId", EduRows.str(row, "bill_id"));
        view.put("invoiceType", EduRows.str(row, "invoice_type"));
        view.put("invoiceNo", EduRows.str(row, "invoice_no"));
        view.put("status", EduRows.str(row, "status"));
        view.put("issuedAt", EduRows.iso(row, "issued_at"));
        view.put("redFlushedAt", EduRows.iso(row, "red_flushed_at"));
        view.put("failReason", EduRows.str(row, "fail_reason"));
        return view;
    }

    private Map<String, Object> batchView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("batchNo", EduRows.str(row, "batch_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("total", EduRows.intOr(row, "total", 0));
        view.put("succeeded", EduRows.intOr(row, "succeeded", 0));
        view.put("skipped", EduRows.intOr(row, "skipped", 0));
        view.put("failed", EduRows.intOr(row, "failed", 0));
        view.put("totalAmount", EduRows.dec(row, "total_amount"));
        view.put("status", EduRows.str(row, "status"));
        view.put("failures", EduRows.str(row, "failed_items"));
        view.put("elapsedMs", EduRows.longOf(row, "elapsed_ms"));
        return view;
    }

    private void appendIn(StringBuilder where, List<Object> args, String column,
                          List<String> values) {
        where.append(" AND ").append(column).append(" IN (")
                .append(String.join(",", Collections.nCopies(values.size(), "?")))
                .append(")");
        args.addAll(values);
    }

    private void appendCampusScope(StringBuilder where, List<Object> args) {
        if (EduSupport.campusScopeAll()) {
            return;
        }
        var campuses = EduSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND campus_id IN (")
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }
}

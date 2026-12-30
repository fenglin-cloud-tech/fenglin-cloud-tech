package com.fenglin.cloud.fin.event;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.fin.dto.FinDtos.Voucher;
import com.fenglin.cloud.fin.service.FinCrossDomainService;
import com.fenglin.cloud.fin.service.FinSupport;
import com.fenglin.cloud.fin.service.FinVoucherService;

/**
 * 财务会计事件消费：订阅费用域实际发布的报销审批通过事件，自动生成记账凭证。
 *
 * <p>幂等：同一 eventId 由 consumed_event 去重；同一报销单由
 * (tenant_id, source='EXPENSE', source_ref=reportId) 唯一约束兜底，
 * 重复投递不会重复生成凭证。事件处理与凭证写入在同一事务内提交。</p>
 */
@Service
public class FinEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(FinEventConsumer.class);
    public static final String CONSUMER = "fin-expense-voucher";
    static final String CROSS_CONSUMER = "fin-cross-domain";

    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;
    private final FinVoucherService voucherService;
    private final FinCrossDomainService crossDomainService;
    private final JdbcTemplate jdbc;

    public FinEventConsumer(ObjectMapper objectMapper, IdempotentEventHandler idempotentEventHandler,
                            FinVoucherService voucherService,
                            FinCrossDomainService crossDomainService, JdbcTemplate jdbc) {
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
        this.voucherService = voucherService;
        this.crossDomainService = crossDomainService;
        this.jdbc = jdbc;
    }

    /**
     * 处理采集，入参依次为请求体、topic 入参。
     *
     * @param body 请求体
     *
     * @param topic topic 入参
     *
     * @return 采集
     */
    @Transactional
    public Map<String, Object> ingest(String body, String topic) {
        EventEnvelope envelope;
        try {
            envelope = objectMapper.readValue(body, EventEnvelope.class);
        } catch (JsonProcessingException ex) {
            throw ApiException.badRequest("事件信封解析失败");
        }
        String tenantId = TenantContext.requireTenantId();
        if (envelope.tenantId() != null && !envelope.tenantId().isBlank()
                && !tenantId.equals(envelope.tenantId())) {
            throw ApiException.badRequest("事件租户与请求租户不一致");
        }
        String eventType = envelope.eventType() == null || envelope.eventType().isBlank()
                ? topic : envelope.eventType();
        boolean handled = false;
        AtomicReference<Voucher> generated = new AtomicReference<>();
        if (FinTopics.EXPENSE_REPORT_APPROVED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> generated.set(applyExpenseApproved(tenantId, envelope, payload)));
        } else if (FinTopics.EAM_DEPRECIATION_RUN.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> generated.set(applyDepreciationRun(tenantId, envelope, payload)));
        } else if (FinTopics.PAYROLL_APPROVED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> generated.set(applyPayrollApproved(tenantId, envelope, payload)));
        } else if (FinTopics.PM_COST_POSTED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CROSS_CONSUMER, envelope, Map.class,
                    payload -> generated.set(crossDomainService.applyProjectCost(tenantId, payload)));
        } else if (FinTopics.MOM_COST_SETTLED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CROSS_CONSUMER, envelope, Map.class,
                    payload -> generated.set(applyMomCostSettled(tenantId, envelope, payload)));
        } else if (FinTopics.PM_REVENUE_RECOGNIZED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CROSS_CONSUMER, envelope, Map.class,
                    payload -> generated.set(
                            crossDomainService.applyProjectRevenue(tenantId, payload)));
        } else if (FinTopics.GRC_CONTRACT_EFFECTIVE.equals(eventType)
                || FinTopics.SCM_GOODS_RECEIPT.equals(eventType)
                || FinTopics.CRM_ACCOUNT_CHANGED.equals(eventType)
                || FinTopics.SCM_SUPPLIER_CHANGED.equals(eventType)
                || FinTopics.PM_SETTLEMENT_CONFIRMED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CROSS_CONSUMER, envelope, Map.class,
                    payload -> applyCrossDomain(tenantId, eventType, envelope.eventId(), payload));
        } else {
            log.debug("忽略财务会计不关心的事件：{}", eventType);
        }

        Voucher voucher = generated.get();
        if (voucher == null && FinTopics.PAYROLL_APPROVED.equals(eventType)) {
            Object batchId = envelope.payload() == null ? null : envelope.payload().get("batchId");
            if (batchId != null && !String.valueOf(batchId).isBlank()) {
                voucher = voucherService.findBySource(tenantId, "PAYROLL",
                        String.valueOf(batchId)).orElse(null);
            }
        }
        if (voucher == null && FinTopics.EAM_DEPRECIATION_RUN.equals(eventType)) {
            Object runId = envelope.payload() == null ? null : envelope.payload().get("runId");
            if (runId != null && !String.valueOf(runId).isBlank()) {
                voucher = voucherService.findBySource(tenantId, "EAM_DEPRECIATION",
                        String.valueOf(runId)).orElse(null);
            }
        }
        if (voucher == null && FinTopics.MOM_COST_SETTLED.equals(eventType)) {
            Object runId = envelope.payload() == null ? null : envelope.payload().get("runId");
            if (runId != null && !String.valueOf(runId).isBlank()) {
                voucher = voucherService.findBySource(tenantId, "MOM_COST",
                        String.valueOf(runId)).orElse(null);
            }
        }
        if (voucher == null) {
            Object reportId = envelope.payload() == null
                    ? null : envelope.payload().get("reportId");
            if (reportId != null && !String.valueOf(reportId).isBlank()) {
                voucher = voucherService.findBySource(tenantId, "EXPENSE",
                        String.valueOf(reportId)).orElse(null);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        result.put("voucherId", voucher == null ? null : voucher.id());
        result.put("voucherNo", voucher == null ? null : voucher.voucherNo());
        return result;
    }

    private Voucher applyExpenseApproved(String tenantId, EventEnvelope envelope,
                                         Map<String, Object> payload) {
        String reportId = FinSupport.text(payload == null ? null : payload.get("reportId"));
        if (reportId.isBlank()) {
            throw new IllegalArgumentException("报销审批事件缺少 reportId");
        }
        String payloadTenant = FinSupport.nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("报销审批事件租户与投递租户不一致，已拒绝消费");
        }
        String reportNo = FinSupport.text(payload.get("reportNo"));
        if (reportNo.isBlank()) {
            reportNo = reportId;
        }
        String applicant = FinSupport.nullableText(payload.get("applicant"));
        BigDecimal amount = FinSupport.decimal(payload.get("amount"), "报销金额");
        String currency = FinSupport.nullableText(payload.get("currency"));
        String category = FinSupport.nullableText(payload.get("category"));
        LocalDate businessDate = businessDate(payload, envelope);
        return voucherService.createExpenseVoucher(tenantId, reportId, reportNo, applicant,
                amount, currency, category, businessDate);
    }

    /**
     * 固定资产月度折旧事件：按折旧批次幂等生成折旧凭证（借费用科目、贷累计折旧）。
     */
    private Voucher applyDepreciationRun(String tenantId, EventEnvelope envelope,
                                         Map<String, Object> payload) {
        String runId = FinSupport.text(payload == null ? null : payload.get("runId"));
        if (runId.isBlank()) {
            throw new IllegalArgumentException("折旧计提事件缺少 runId");
        }
        String payloadTenant = FinSupport.nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("折旧计提事件租户与投递租户不一致，已拒绝消费");
        }
        String period = FinSupport.nullableText(payload.get("period"));
        if (period == null) {
            throw new IllegalArgumentException("折旧计提事件缺少 period");
        }
        LocalDate businessDate;
        try {
            businessDate = YearMonth.parse(period).atEndOfMonth();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("折旧计提事件的期间格式非 yyyy-MM：" + period);
        }
        List<FinVoucherService.DepreciationEntry> entries = new ArrayList<>();
        Object lineValue = payload.get("lines");
        if (lineValue instanceof List<?> lines) {
            for (Object item : lines) {
                if (!(item instanceof Map<?, ?> line)) {
                    continue;
                }
                entries.add(new FinVoucherService.DepreciationEntry(
                        FinSupport.nullableText(line.get("expenseAccountCode")),
                        FinSupport.nullableText(line.get("accumulatedAccountCode")),
                        FinSupport.decimal(line.get("amount"), "折旧金额")));
            }
        }
        return voucherService.createDepreciationVoucher(tenantId, runId, period,
                FinSupport.nullableText(payload.get("currency")), entries, businessDate);
    }

    /**
     * 工资表审批通过事件：借职工薪酬费用、贷社保/公积金/个税/银行存款，按批次幂等生成凭证。
     */
    private Voucher applyPayrollApproved(String tenantId, EventEnvelope envelope,
                                         Map<String, Object> payload) {
        String batchId = FinSupport.text(payload == null ? null : payload.get("batchId"));
        if (batchId.isBlank()) {
            throw new IllegalArgumentException("工资审批事件缺少 batchId");
        }
        String payloadTenant = FinSupport.nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("工资审批事件租户与投递租户不一致，已拒绝消费");
        }
        String batchNo = FinSupport.text(payload.get("batchNo"));
        if (batchNo.isBlank()) {
            batchNo = batchId;
        }
        String period = FinSupport.nullableText(payload.get("periodNo"));
        if (period == null) {
            throw new IllegalArgumentException("工资审批事件缺少 periodNo");
        }
        LocalDate businessDate;
        try {
            businessDate = YearMonth.parse(period).atEndOfMonth();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("工资审批事件的期间格式非 yyyy-MM：" + period);
        }
        FinVoucherService.PayrollAmounts amounts = new FinVoucherService.PayrollAmounts(
                FinSupport.decimal(payload.get("grossTotal"), "应发合计"),
                FinSupport.decimal(payload.get("socialEmployeeTotal"), "社保个人合计"),
                FinSupport.decimal(payload.get("socialEmployerTotal"), "社保单位合计"),
                FinSupport.decimal(payload.get("fundEmployeeTotal"), "公积金个人合计"),
                FinSupport.decimal(payload.get("fundEmployerTotal"), "公积金单位合计"),
                FinSupport.decimal(payload.get("taxTotal"), "个税合计"),
                FinSupport.decimal(payload.get("netTotal"), "实发合计"));
        return voucherService.createPayrollVoucher(tenantId, batchId, batchNo, period, amounts,
                businessDate);
    }

    /**
     * 制造成本结算事件：完工结转时借生产成本、贷原材料/应付职工薪酬/其他应付款。
     *
     * <p>按结算批次幂等（source=MOM_COST, source_ref=runId）；金额按料/工/费拆分，
     * 差额回填到制造费用，保证借贷平衡。</p>
     */
    private Voucher applyMomCostSettled(String tenantId, EventEnvelope envelope,
                                        Map<String, Object> payload) {
        String runId = FinSupport.text(payload == null ? null : payload.get("runId"));
        if (runId.isBlank()) {
            throw new IllegalArgumentException("制造成本结算事件缺少 runId");
        }
        String payloadTenant = FinSupport.nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("制造成本结算事件租户与投递租户不一致，已拒绝消费");
        }
        String period = FinSupport.nullableText(payload.get("period"));
        if (period == null) {
            throw new IllegalArgumentException("制造成本结算事件缺少 period");
        }
        LocalDate businessDate;
        try {
            businessDate = YearMonth.parse(period).atEndOfMonth();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest("制造成本结算事件的期间格式非 yyyy-MM：" + period);
        }
        BigDecimal total = FinSupport.money(FinSupport.decimal(payload.get("totalTransferred"),
                "结转成本"));
        if (total.signum() <= 0) {
            throw ApiException.unprocessable("制造成本结转金额必须大于 0");
        }
        BigDecimal material = decimalOrZero(payload.get("transferredMaterialTotal"), "材料结转");
        BigDecimal labor = decimalOrZero(payload.get("transferredLaborTotal"), "人工结转");
        BigDecimal overhead = decimalOrZero(payload.get("transferredOverheadTotal"), "制造费用结转");
        BigDecimal elements = material.add(labor).add(overhead);
        if (elements.signum() == 0) {
            material = total;
        } else if (elements.compareTo(total) != 0) {
            overhead = overhead.add(total.subtract(elements));
            if (overhead.signum() < 0) {
                material = material.add(overhead);
                overhead = FinSupport.ZERO;
            }
        }
        String runNo = FinSupport.text(payload.get("runNo"));
        String summary = "制造完工成本结转 " + (runNo.isBlank() ? runId : runNo);
        String memo = "来源制造域成本结算批次 " + (runNo.isBlank() ? runId : runNo)
                + "，期间 " + period;
        List<FinVoucherService.SubledgerLine> lines = new ArrayList<>();
        lines.add(new FinVoucherService.SubledgerLine("5001", summary, total, FinSupport.ZERO,
                null));
        if (material.signum() > 0) {
            lines.add(new FinVoucherService.SubledgerLine("1403", summary, FinSupport.ZERO,
                    material, null));
        }
        if (labor.signum() > 0) {
            lines.add(new FinVoucherService.SubledgerLine("2211", summary, FinSupport.ZERO,
                    labor, null));
        }
        if (overhead.signum() > 0) {
            lines.add(new FinVoucherService.SubledgerLine("224101", summary, FinSupport.ZERO,
                    overhead, null));
        }
        return voucherService.createSubledgerVoucher(tenantId, "MOM_COST", runId, summary, memo,
                FinSupport.nullableText(payload.get("currency")), businessDate, lines);
    }

    private static BigDecimal decimalOrZero(Object value, String field) {
        return value == null ? FinSupport.ZERO : FinSupport.money(FinSupport.decimal(value, field));
    }

    private void applyCrossDomain(String tenantId, String eventType, String eventId,
                                  Map<String, Object> payload) {
        String payloadTenant = FinSupport.nullableText(payload.get("tenantId"));
        if (payloadTenant != null && !payloadTenant.equals(tenantId)) {
            throw ApiException.badRequest("跨域事件租户与投递租户不一致，已拒绝消费");
        }
        if (FinTopics.GRC_CONTRACT_EFFECTIVE.equals(eventType)) {
            crossDomainService.applyContractEffective(tenantId, eventId, payload);
        } else if (FinTopics.SCM_GOODS_RECEIPT.equals(eventType)) {
            crossDomainService.applyGoodsReceipt(tenantId, eventId, payload);
        } else if (FinTopics.CRM_ACCOUNT_CHANGED.equals(eventType)) {
            crossDomainService.syncCustomer(tenantId, payload);
        } else if (FinTopics.SCM_SUPPLIER_CHANGED.equals(eventType)) {
            crossDomainService.syncSupplier(tenantId, payload);
        } else if (FinTopics.PM_SETTLEMENT_CONFIRMED.equals(eventType)) {
            crossDomainService.applySubcontractSettlement(tenantId, eventId, payload);
        }
    }

    private LocalDate businessDate(Map<String, Object> payload, EventEnvelope envelope) {
        String resolvedAt = FinSupport.nullableText(payload.get("resolvedAt"));
        Instant instant = parseInstant(resolvedAt);
        if (instant == null) {
            instant = envelope.occurredAt();
        }
        return instant == null ? LocalDate.now()
                : instant.atZone(ZoneId.systemDefault()).toLocalDate();
    }

    private static Instant parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(value.trim());
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    /**
     * 运维排查用：按消费者与事件 ID 判断是否已处理。
     */
    boolean consumed(String eventId) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM consumed_event WHERE consumer = ? AND event_id = ?
                """, Long.class, CONSUMER, eventId);
        return count != null && count > 0;
    }
}

package com.fenglin.cloud.pm.controller;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;
import com.fenglin.cloud.pm.service.PmFinanceService;
import com.fenglin.cloud.pm.service.PmSupport;

/**
 * 项目域跨域事件入口：
 * <ul>
 *   <li>C6 {@code fl.grc.contract.effective.v1} → 项目合同编号/税率与合同投影表；</li>
 *   <li>C7 {@code fl.fin.voucher.posted.v1} → 回写成本/收入凭证号；</li>
 *   <li>C8 {@code fl.expense.report.approved} → 报销金额归集为项目成本。</li>
 * </ul>
 */
@Tag(name = "项目管理 · PmEvent")
@RestController
@InternalEndpoint
public class PmEventController {

    private static final Logger log = LoggerFactory.getLogger(PmEventController.class);

    static final String CONSUMER = "pm-cross-domain";
    static final String GRC_CONTRACT_EFFECTIVE = "fl.grc.contract.effective.v1";
    static final String EXPENSE_APPROVED = "fl.expense.report.approved";
    static final String EXPENSE_APPROVED_V1 = "fl.expense.report.approved.v1";
    static final String FIN_VOUCHER_POSTED = "fl.fin.voucher.posted.v1";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;
    private final PmFinanceService financeService;

    public PmEventController(JdbcTemplate jdbc, ObjectMapper objectMapper,
                             IdempotentEventHandler idempotentEventHandler,
                             PmFinanceService financeService) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
        this.financeService = financeService;
    }

    @PostMapping({"/internal/v1/events", "/internal/events"})
    public ApiResponse<Map<String, Object>> ingest(
            @Valid @RequestBody String body,
            @RequestHeader(value = "X-FL-Event-Topic", required = false) String topic) {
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
        if (GRC_CONTRACT_EFFECTIVE.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyContractEffective(tenantId, payload));
        } else if (EXPENSE_APPROVED.equals(eventType) || EXPENSE_APPROVED_V1.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyExpenseApproved(tenantId, payload));
        } else if (FIN_VOUCHER_POSTED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyVoucherPosted(tenantId, payload));
        } else {
            log.debug("忽略项目域不关心的事件：{}", eventType);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        return ApiResponse.ok(result);
    }

    private void applyContractEffective(String tenantId, Map<String, Object> payload) {
        String contractId = text(payload.get("contractId"));
        if (contractId.isBlank()) {
            throw new IllegalArgumentException("合同生效事件缺少 contractId");
        }
        BigDecimal amount = decimal(payload.get("amount"), BigDecimal.ZERO);
        BigDecimal taxRate = decimal(payload.get("taxRate"), new BigDecimal("0.13"));
        String currency = text(payload.get("currency")).isBlank() ? "CNY"
                : text(payload.get("currency"));
        String projectId = trim(payload.get("projectId"));
        Timestamp now = Timestamp.from(Instant.now());
        LocalDate effectiveAt = date(payload.get("effectiveAt"));
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id FROM pm_project_contract WHERE tenant_id = ? AND contract_id = ?
                """, tenantId, contractId);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO pm_project_contract (id, tenant_id, project_id, contract_id,
                        contract_no, customer_name, amount, tax_rate, currency, effective_at,
                        status, source_ref, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'EFFECTIVE', ?, ?, ?)
                    """, PmSupport.id("pc"), tenantId, projectId, contractId,
                    trim(payload.get("contractNo")), trim(payload.get("counterpartyName")), amount,
                    taxRate, currency, effectiveAt, "grc-contract:" + contractId, now, now);
        } else {
            jdbc.update("""
                    UPDATE pm_project_contract SET project_id = COALESCE(?, project_id),
                        contract_no = COALESCE(?, contract_no),
                        customer_name = COALESCE(?, customer_name), amount = ?, tax_rate = ?,
                        currency = ?, effective_at = ?, status = 'EFFECTIVE', updated_at = ?
                    WHERE tenant_id = ? AND contract_id = ?
                    """, projectId, trim(payload.get("contractNo")),
                    trim(payload.get("counterpartyName")), amount, taxRate, currency, effectiveAt,
                    now, tenantId, contractId);
        }
        if (projectId != null && !projectId.isBlank()) {
            jdbc.update("""
                    UPDATE pm_project SET contract_id = ?, tax_rate = ?,
                        customer_name = COALESCE(customer_name, ?), updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, contractId, taxRate, trim(payload.get("counterpartyName")), now, tenantId,
                    projectId);
        }
    }

    private void applyExpenseApproved(String tenantId, Map<String, Object> payload) {
        String reportId = text(payload.get("reportId"));
        String projectId = trim(payload.get("projectId"));
        if (projectId == null || projectId.isBlank()) {
            log.debug("[pm] 报销单 {} 未关联项目，跳过成本归集", reportId);
            return;
        }
        BigDecimal amount = decimal(payload.get("amount"), BigDecimal.ZERO);
        if (amount.signum() <= 0) {
            return;
        }
        Integer projects = jdbc.queryForObject("""
                SELECT COUNT(*) FROM pm_project WHERE tenant_id = ? AND id = ?
                  AND status IN ('APPROVED', 'ACTIVE', 'PERFORMING')
                """, Integer.class, tenantId, projectId);
        if (projects == null || projects == 0) {
            log.warn("[pm] 报销单 {} 关联项目 {} 不存在或未立项，跳过成本归集", reportId, projectId);
            return;
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id FROM pm_cost_entry
                WHERE tenant_id = ? AND project_id = ? AND source_type = 'EXPENSE'
                  AND source_id = ? AND cost_type = 'EXPENSE'
                """, tenantId, projectId, reportId);
        if (!existing.isEmpty()) {
            return;
        }
        financeService.recordExternalExpenseCost(tenantId, projectId, reportId, amount,
                date(payload.get("approvedAt")), trim(payload.get("employeeName")),
                trim(payload.get("reportNo")));
    }

    private void applyVoucherPosted(String tenantId, Map<String, Object> payload) {
        String source = text(payload.get("source"));
        String sourceRef = text(payload.get("sourceRef"));
        String voucherNo = text(payload.get("voucherNo"));
        if (sourceRef.isBlank() || voucherNo.isBlank()) {
            return;
        }
        if ("PM_COST".equals(source)) {
            jdbc.update("""
                    UPDATE pm_cost_entry SET voucher_no = ? WHERE tenant_id = ? AND id = ?
                    """, voucherNo, tenantId, sourceRef);
        }
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String trim(Object value) {
        String text = text(value).trim();
        return text.isEmpty() ? null : text;
    }

    private static BigDecimal decimal(Object value, BigDecimal fallback) {
        return value == null ? fallback : new BigDecimal(String.valueOf(value));
    }

    private static LocalDate date(Object value) {
        String text = trim(value);
        return text == null ? LocalDate.now() : LocalDate.parse(text.substring(0, 10));
    }
}

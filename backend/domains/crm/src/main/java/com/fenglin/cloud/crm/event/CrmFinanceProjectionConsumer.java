package com.fenglin.cloud.crm.event;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.service.CrmSupport;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;

/**
 * 客户 360 财务投影消费者（C1）：把 FIN 应收发票/收款事件投影到本域只读快照。
 *
 * <p>匹配键：优先 {@code payload.externalRef.crmAccountId}，其次 {@code customerCode} 对应
 * {@code crm_account.code}；禁止按名称模糊匹配。幂等：eventId 由 consumed_event 去重，
 * 业务键 {@code (tenant, source_system='FIN', source_id=invoiceId)} 由唯一索引兜底；
 * 收款核销用 {@code crm_fin_receipt_application} 保证同一发票只累加一次。</p>
 */
@Service
public class CrmFinanceProjectionConsumer {

    private static final Logger log = LoggerFactory.getLogger(CrmFinanceProjectionConsumer.class);

    static final String CONSUMER = "crm-fin-ar-projection";
    static final String FIN_INVOICE_ISSUED = "fl.fin.ar.invoice.issued.v1";
    static final String FIN_RECEIPT_REGISTERED = "fl.fin.ar.receipt.registered.v1";
    static final String FIN_INVOICE_VOIDED = "fl.fin.ar.invoice.voided.v1";

    private static final Pattern CRM_ACCOUNT_ID =
            Pattern.compile("\"crmAccountId\"\\s*:\\s*\"([^\"]+)\"");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;

    public CrmFinanceProjectionConsumer(JdbcTemplate jdbc, ObjectMapper objectMapper,
                                        IdempotentEventHandler idempotentEventHandler) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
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
        if (FIN_INVOICE_ISSUED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyInvoiceIssued(tenantId, envelope.eventId(), payload));
        } else if (FIN_RECEIPT_REGISTERED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyReceipt(tenantId, payload));
        } else if (FIN_INVOICE_VOIDED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyVoided(tenantId, payload));
        } else {
            log.debug("忽略客户域不关心的财务事件：{}", eventType);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        return result;
    }

    private void applyInvoiceIssued(String tenantId, String eventId, Map<String, Object> payload) {
        String invoiceId = CrmSupport.trimToNull(text(payload.get("invoiceId")));
        if (invoiceId == null) {
            throw new IllegalArgumentException("FIN 发票事件缺少 invoiceId");
        }
        String accountId = resolveAccountId(tenantId, payload);
        if (accountId == null) {
            log.warn("[crm-fin] 发票 {} 无法匹配 CRM 客户（customerCode={}），跳过投影",
                    invoiceId, payload.get("customerCode"));
            return;
        }
        BigDecimal total = amount(payload.get("totalAmount"));
        String status = mapInvoiceStatus(text(payload.get("status")));
        LocalDate invoiceDate = date(payload.get("invoiceDate"));
        Timestamp now = Timestamp.from(Instant.now());
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id FROM crm_account_invoice_snapshot
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = ?
                """, tenantId, invoiceId);
        if (existing.isEmpty()) {
            jdbc.update("""
                    INSERT INTO crm_account_invoice_snapshot (id, tenant_id, account_id, invoice_no,
                        invoice_date, amount, paid_amount, currency, status, source_system,
                        synced_at, source_id, source_event_id, source_revision, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, 0.00, ?, ?, 'FIN', ?, ?, ?, 1, ?)
                    """, CrmSupport.id("cis"), tenantId, accountId, text(payload.get("invoiceNo")),
                    invoiceDate, total, currency(payload.get("currency")), status, now, invoiceId,
                    eventId, now);
        } else {
            jdbc.update("""
                    UPDATE crm_account_invoice_snapshot SET account_id = ?, invoice_no = ?,
                        invoice_date = ?, amount = ?, currency = ?, status = ?, synced_at = ?,
                        source_event_id = ?, source_revision = source_revision + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, accountId, text(payload.get("invoiceNo")), invoiceDate, total,
                    currency(payload.get("currency")), status, now, eventId, now, tenantId,
                    existing.get(0).get("id"));
        }
    }

    private void applyReceipt(String tenantId, Map<String, Object> payload) {
        String receiptId = CrmSupport.trimToNull(text(payload.get("receiptId")));
        if (receiptId == null) {
            return;
        }
        List<Map<String, Object>> allocations = allocations(payload);
        if (allocations.isEmpty()) {
            // 收款登记事件只做提示；核销事件（补 allocations）才更新发票已收金额。
            log.debug("[crm-fin] 收款 {} 无核销明细，等待核销事件", receiptId);
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (Map<String, Object> allocation : allocations) {
            String invoiceId = CrmSupport.trimToNull(text(allocation.get("invoiceId")));
            BigDecimal paid = amount(allocation.get("amount"));
            if (invoiceId == null || paid.signum() <= 0) {
                continue;
            }
            int inserted = jdbc.update("""
                    INSERT INTO crm_fin_receipt_application (tenant_id, receipt_id, invoice_id,
                        amount, applied_at) VALUES (?, ?, ?, ?, ?)
                    ON CONFLICT DO NOTHING
                    """, tenantId, receiptId, invoiceId, paid, now);
            if (inserted == 0) {
                continue;
            }
            List<Map<String, Object>> invoices = jdbc.queryForList("""
                    SELECT id, amount, paid_amount FROM crm_account_invoice_snapshot
                    WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = ?
                    """, tenantId, invoiceId);
            if (invoices.isEmpty()) {
                continue;
            }
            Map<String, Object> row = invoices.get(0);
            BigDecimal total = amount(row.get("amount"));
            BigDecimal paidTotal = amount(row.get("paid_amount")).add(paid);
            if (paidTotal.compareTo(total) > 0) {
                paidTotal = total;
            }
            String status = paidTotal.compareTo(total) >= 0 ? "PAID" : "PARTIALLY_PAID";
            jdbc.update("""
                    UPDATE crm_account_invoice_snapshot SET paid_amount = ?, status = ?,
                        synced_at = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, paidTotal, status, now, now, tenantId, row.get("id"));
        }
    }

    private void applyVoided(String tenantId, Map<String, Object> payload) {
        String invoiceId = CrmSupport.trimToNull(text(payload.get("invoiceId")));
        if (invoiceId == null) {
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_account_invoice_snapshot SET status = 'VOID', synced_at = ?, updated_at = ?
                WHERE tenant_id = ? AND source_system = 'FIN' AND source_id = ?
                """, now, now, tenantId, invoiceId);
    }

    private List<Map<String, Object>> allocations(Map<String, Object> payload) {
        Object value = payload.get("allocations");
        if (value instanceof List<?> list) {
            return list.stream().filter(item -> item instanceof Map<?, ?>)
                    .map(item -> (Map<String, Object>) item).toList();
        }
        Object invoiceIds = payload.get("invoiceIds");
        if (invoiceIds instanceof List<?> list && !list.isEmpty()) {
            BigDecimal amount = amount(payload.get("amount"));
            return list.stream().filter(id -> id != null && !String.valueOf(id).isBlank())
                    .map(id -> Map.<String, Object>of("invoiceId", String.valueOf(id),
                            "amount", amount)).toList();
        }
        return List.of();
    }

    private String resolveAccountId(String tenantId, Map<String, Object> payload) {
        String accountId = null;
        Object externalRef = payload.get("externalRef");
        if (externalRef instanceof Map<?, ?> map && map.get("crmAccountId") != null) {
            accountId = String.valueOf(map.get("crmAccountId"));
        } else if (externalRef != null) {
            Matcher matcher = CRM_ACCOUNT_ID.matcher(String.valueOf(externalRef));
            if (matcher.find()) {
                accountId = matcher.group(1);
            }
        }
        if (accountId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM crm_account WHERE tenant_id = ? AND id = ?
                    """, Integer.class, tenantId, accountId);
            if (count != null && count > 0) {
                return accountId;
            }
        }
        String code = CrmSupport.trimToNull(text(payload.get("customerCode")));
        if (code == null) {
            return null;
        }
        return jdbc.query("SELECT id FROM crm_account WHERE tenant_id = ? AND code = ?",
                        (rs, i) -> rs.getString(1), tenantId, code).stream().findFirst()
                .orElse(null);
    }

    private static String mapInvoiceStatus(String status) {
        return switch (status == null ? "" : status) {
            case "SETTLED" -> "PAID";
            case "PARTIALLY_RECEIVED" -> "PARTIALLY_PAID";
            case "CANCELLED" -> "VOID";
            default -> "OPEN";
        };
    }

    private static String currency(Object value) {
        String currency = CrmSupport.trimToNull(text(value));
        return currency == null ? "CNY" : currency;
    }

    private static BigDecimal amount(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        if (value instanceof BigDecimal decimal) {
            return decimal;
        }
        return new BigDecimal(String.valueOf(value));
    }

    private static LocalDate date(Object value) {
        String text = CrmSupport.trimToNull(text(value));
        return text == null ? null : LocalDate.parse(text.substring(0, 10));
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

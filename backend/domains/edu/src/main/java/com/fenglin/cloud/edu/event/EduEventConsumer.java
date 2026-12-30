package com.fenglin.cloud.edu.event;

import java.math.BigDecimal;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.AdmissionDtos;
import com.fenglin.cloud.edu.service.AdmissionService;
import com.fenglin.cloud.eventbus.service.EventEnvelope;
import com.fenglin.cloud.eventbus.service.IdempotentEventHandler;

/**
 * EDU 对 FIN 教育事件的消费：缴费到账驱动录取确认、退费打款驱动录取撤回/名额回退。
 * 幂等：eventId 去重 + 业务状态机条件更新，重复投递不会二次占位。
 */
@Service
public class EduEventConsumer {

    static final String CONSUMER = "edu-fin-projection";

    private final AdmissionService admissionService;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ObjectMapper objectMapper;

    EduEventConsumer(AdmissionService admissionService,
                     IdempotentEventHandler idempotentEventHandler, ObjectMapper objectMapper) {
        this.admissionService = admissionService;
        this.idempotentEventHandler = idempotentEventHandler;
        this.objectMapper = objectMapper;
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
        if (EduTopics.FIN_PAYMENT_RECEIVED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyPayment(tenantId, payload));
        } else if (EduTopics.FIN_REFUND_PAID.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyRefundPaid(tenantId, payload));
        } else if (EduTopics.FIN_BILL_ISSUED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyBillIssued(tenantId, payload));
        }
        return Map.of("eventId", envelope.eventId(), "eventType", eventType, "handled", handled);
    }

    private void applyPayment(String tenantId, Map<String, Object> payload) {
        String sourceType = string(payload, "sourceType");
        String sourceId = string(payload, "sourceId");
        if (!"ADMISSION".equals(sourceType) || sourceId == null) {
            return;
        }
        BigDecimal amount = payload.get("amount") == null ? BigDecimal.ZERO
                : new BigDecimal(String.valueOf(payload.get("amount")));
        admissionService.confirmFromPayment(tenantId, sourceId, string(payload, "billId"),
                string(payload, "paymentId"), amount);
    }

    private void applyRefundPaid(String tenantId, Map<String, Object> payload) {
        String billId = string(payload, "billId");
        if (billId == null) {
            return;
        }
        Map<String, Object> offer = admissionService.findOfferByBill(tenantId, billId);
        if (offer == null || !"ACCEPTED".equals(EduRows.str(offer, "status"))) {
            return;
        }
        admissionService.revokeOffer(EduRows.str(offer, "id"),
                new AdmissionDtos.CancelRequest("退费完成，录取撤回", "REFUND_PAID"));
    }

    private void applyBillIssued(String tenantId, Map<String, Object> payload) {
        if (!"ADMISSION".equals(string(payload, "sourceType"))) {
            return;
        }
        String offerId = string(payload, "sourceId");
        String billId = string(payload, "billId");
        if (offerId != null && billId != null) {
            admissionService.attachBill(tenantId, offerId, billId);
        }
    }

    private static String string(Map<String, Object> payload, String key) {
        Object value = payload.get(key);
        return value == null || String.valueOf(value).isBlank() ? null : String.valueOf(value);
    }
}

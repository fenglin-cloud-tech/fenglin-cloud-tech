package com.fenglin.cloud.scm.controller;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import com.fenglin.cloud.scm.event.ScmTopics;
import com.fenglin.cloud.scm.service.ScmTmsOrderService;
import com.fenglin.cloud.scm.service.ScmTmsSupport;

/**
 * 供应链事件入口：接收 FIN 应付发票登记结果，回写采购收货单，形成「入库 → 应付 → 回执」闭环。
 */
@Tag(name = "供应链 · ScmEvent")
@RestController
@InternalEndpoint
public class ScmEventController {

    static final String CONSUMER = "scm-fin-ap-writeback";
    static final String FIN_AP_REGISTERED = "fl.fin.ap.invoice.registered.v1";
    static final String TMS_MIRROR_CONSUMER = "scm-tms-order-mirror";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;
    private final ScmTmsOrderService tmsOrderService;

    public ScmEventController(JdbcTemplate jdbc, ObjectMapper objectMapper,
                              IdempotentEventHandler idempotentEventHandler,
                              ScmTmsOrderService tmsOrderService) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
        this.tmsOrderService = tmsOrderService;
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
        if (FIN_AP_REGISTERED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyApRegistered(tenantId, payload));
        } else if (ScmTopics.SHIPMENT_DELIVERED.equals(eventType)) {
            handled = idempotentEventHandler.handle(TMS_MIRROR_CONSUMER, envelope, Map.class,
                    payload -> applyTmsDelivered(tenantId, payload));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        return ApiResponse.ok(result);
    }

    private void applyTmsDelivered(String tenantId, Map<String, Object> payload) {
        String shipmentId = String.valueOf(payload.get("shipmentId"));
        if (shipmentId.isBlank() || "null".equals(shipmentId)) {
            return;
        }
        Timestamp deliveredAt = ScmTmsSupport.timestamp(
                payload.get("deliveredAt") == null ? null : String.valueOf(payload.get("deliveredAt")),
                "签收时间", ScmTmsSupport.ERR_TRACK_PRECONDITION, Timestamp.from(Instant.now()));
        String receiver = payload.get("receiver") == null ? null
                : String.valueOf(payload.get("receiver"));
        tmsOrderService.markDelivered(tenantId, shipmentId, deliveredAt, receiver);
    }

    private void applyApRegistered(String tenantId, Map<String, Object> payload) {
        if (!"SCM_RECEIPT".equals(String.valueOf(payload.get("source")))) {
            return;
        }
        String receiptId = String.valueOf(payload.get("sourceRef"));
        if (receiptId.isBlank() || "null".equals(receiptId)) {
            return;
        }
        jdbc.update("""
                UPDATE scm_goods_receipt SET ap_invoice_id = ?, ap_invoice_no = ?,
                    ap_sync_status = 'REGISTERED'
                WHERE tenant_id = ? AND id = ?
                """, payload.get("invoiceId"), payload.get("invoiceNo"), tenantId, receiptId);
    }
}

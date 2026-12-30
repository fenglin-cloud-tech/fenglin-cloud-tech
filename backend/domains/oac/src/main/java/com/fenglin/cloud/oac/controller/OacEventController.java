package com.fenglin.cloud.oac.controller;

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

/** OAC 内部事件入口：消费 EAM 工单关闭/资产领用事件，回写行政单据状态。 */
@Tag(name = "协同办公 · OacEvent")
@RestController
@InternalEndpoint
public class OacEventController {

    static final String CONSUMER = "oac-eam-writeback";
    static final String EAM_WORK_ORDER_CLOSED = "fl.eam.workorder.closed.v1";
    static final String EAM_ASSET_ISSUED = "fl.eam.asset.issued.v1";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;

    public OacEventController(JdbcTemplate jdbc, ObjectMapper objectMapper,
                              IdempotentEventHandler idempotentEventHandler) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.idempotentEventHandler = idempotentEventHandler;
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
        if (EAM_WORK_ORDER_CLOSED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> closeTicket(tenantId, payload));
        } else if (EAM_ASSET_ISSUED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> confirmAssetIssue(tenantId, payload));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        return ApiResponse.ok(result);
    }

    private void closeTicket(String tenantId, Map<String, Object> payload) {
        String workOrderId = text(payload.get("workOrderId"));
        if (workOrderId.isBlank()) {
            return;
        }
        jdbc.update("""
                UPDATE oac_admin_ticket SET eam_sync_status = 'CLOSED', updated_at = ?
                WHERE tenant_id = ? AND eam_work_order_id = ?
                """, Timestamp.from(Instant.now()), tenantId, workOrderId);
    }

    private void confirmAssetIssue(String tenantId, Map<String, Object> payload) {
        String sourceRef = text(payload.get("sourceRef"));
        if (sourceRef.isBlank()) {
            return;
        }
        jdbc.update("""
                UPDATE oac_admin_asset_issue SET status = 'EAM_ISSUED', updated_at = ?
                WHERE tenant_id = ? AND source_ref = ?
                """, Timestamp.from(Instant.now()), tenantId, sourceRef);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

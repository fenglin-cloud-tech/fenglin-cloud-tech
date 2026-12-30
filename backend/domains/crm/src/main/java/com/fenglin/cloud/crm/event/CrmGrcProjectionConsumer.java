package com.fenglin.cloud.crm.event;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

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

/**
 * CRM 合同 GRC 投影（C5）：GRC 为合同 SoR 时，CRM 只读回写状态。
 * 订阅签署/终止事件，按 {@code grc_contract_id} 定位本域合同并更新状态与同步时间。
 */
@Service
public class CrmGrcProjectionConsumer {

    private static final Logger log = LoggerFactory.getLogger(CrmGrcProjectionConsumer.class);

    static final String CONSUMER = "crm-grc-contract-projection";
    static final String GRC_SIGNED = "fl.grc.contract.signed.v1";
    static final String GRC_TERMINATED = "fl.grc.contract.terminated.v1";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;

    public CrmGrcProjectionConsumer(JdbcTemplate jdbc, ObjectMapper objectMapper,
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
        if (GRC_SIGNED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applySigned(tenantId, payload));
        } else if (GRC_TERMINATED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> applyTerminated(tenantId, payload));
        } else {
            log.debug("忽略客户域不关心的合同事件：{}", eventType);
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        result.put("duplicated", !handled);
        return result;
    }

    private void applySigned(String tenantId, Map<String, Object> payload) {
        String grcContractId = text(payload.get("contractId"));
        if (grcContractId.isBlank()) {
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_sales_contract SET status = 'SIGNED', signed_at = ?,
                    grc_sync_status = 'SIGNED', updated_at = ?
                WHERE tenant_id = ? AND grc_contract_id = ? AND status IN ('DRAFT', 'PENDING')
                """, now, now, tenantId, grcContractId);
    }

    private void applyTerminated(String tenantId, Map<String, Object> payload) {
        String grcContractId = text(payload.get("contractId"));
        if (grcContractId.isBlank()) {
            return;
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_sales_contract SET status = 'TERMINATED',
                    terminated_reason = ?, grc_sync_status = 'TERMINATED', updated_at = ?
                WHERE tenant_id = ? AND grc_contract_id = ?
                  AND status IN ('SIGNED', 'PERFORMING')
                """, text(payload.get("reason")), now, tenantId, grcContractId);
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }
}

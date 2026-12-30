package com.fenglin.cloud.mom.controller;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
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

/**
 * 物料主数据同步（MDM）：SCM 为物料 SoR，MOM 按 {@code materialCode} upsert 本地物料，
 * 保存 {@code scm_material_id} 作为跨域引用；重复投递由 eventId 与编码唯一索引双重去重。
 */
@Tag(name = "制造执行 · MomEvent")
@RestController
@InternalEndpoint
public class MomEventController {

    static final String CONSUMER = "mom-scm-material-projection";
    static final String MATERIAL_CHANGED = "fl.scm.material.changed.v1";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final IdempotentEventHandler idempotentEventHandler;

    public MomEventController(JdbcTemplate jdbc, ObjectMapper objectMapper,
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
        if (MATERIAL_CHANGED.equals(eventType)) {
            handled = idempotentEventHandler.handle(CONSUMER, envelope, Map.class,
                    payload -> apply(tenantId, payload));
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("eventId", envelope.eventId());
        result.put("eventType", eventType);
        result.put("handled", handled);
        return ApiResponse.ok(result);
    }

    private void apply(String tenantId, Map<String, Object> payload) {
        String code = text(payload.get("materialCode"));
        String name = text(payload.get("materialName"));
        if (code.isBlank() || name.isBlank()) {
            throw new IllegalArgumentException("物料事件缺少 materialCode/materialName");
        }
        Timestamp now = Timestamp.from(Instant.now());
        List<String> existing = jdbc.query("""
                        SELECT id FROM mom_material WHERE tenant_id = ? AND code = ?
                        """, (rs, i) -> rs.getString(1), tenantId, code);
        if (!existing.isEmpty()) {
            jdbc.update("""
                    UPDATE mom_material SET name = ?, spec = COALESCE(?, spec),
                        unit = COALESCE(?, unit), category = COALESCE(?, category),
                        scm_material_id = ?, status = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, name, trim(payload.get("spec")), trim(payload.get("unit")),
                    trim(payload.get("category")), trim(payload.get("materialId")),
                    status(payload.get("status")), now, tenantId, existing.get(0));
            return;
        }
        jdbc.update("""
                INSERT INTO mom_material (id, tenant_id, code, name, spec, unit, category,
                    material_type, source_type, scm_material_id, planning_strategy, lead_days,
                    safety_stock, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'RAW', 'SCM', ?, 'MTS', 0, 0, ?, ?, ?)
                """, "mat_" + java.util.UUID.randomUUID().toString().replace("-", ""), tenantId,
                code, name, trim(payload.get("spec")),
                trim(payload.get("unit")) == null ? "PCS" : trim(payload.get("unit")),
                trim(payload.get("category")) == null ? "RAW" : trim(payload.get("category")),
                trim(payload.get("materialId")), status(payload.get("status")), now, now);
    }

    private static String status(Object value) {
        String status = trim(value);
        return status == null || "ACTIVE".equalsIgnoreCase(status) ? "ACTIVE" : "INACTIVE";
    }

    private static String text(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String trim(Object value) {
        String text = text(value).trim();
        return text.isEmpty() ? null : text;
    }
}

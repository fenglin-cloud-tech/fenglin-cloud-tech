package com.fenglin.cloud.eam;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.InternalEndpoint;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.EamDtos.IssueRequest;
import com.fenglin.cloud.eam.EamFacilityDtos.WorkOrderRequest;
import com.fenglin.cloud.eventbus.DomainEventPublisher;

/**
 * 资产内部接口：供 OAC 把「报修」转为 EAM 工单、把「资产领用」转为 EAM 领用。
 * 均以 {@code (sourceType, sourceRef)} 幂等。
 */
@Tag(name = "设备资产 · EamInternal")
@RestController
@InternalEndpoint
@RequestMapping({"/api/v1/internal/eam", "/api/internal/eam"})
public class EamInternalController {

    private final EamWorkOrderService workOrderService;
    private final EamAssetService assetService;
    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;

    public EamInternalController(EamWorkOrderService workOrderService,
                                 EamAssetService assetService, JdbcTemplate jdbc,
                                 DomainEventPublisher eventPublisher) {
        this.workOrderService = workOrderService;
        this.assetService = assetService;
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 来源订单请求体，字段与契约 schema 一一对应。
     */
    public record SourceWorkOrderRequest(String sourceType, String sourceRef, String orderType,
                                         String title, String description, String locationText,
                                         String priority, String reporterId, String reporterName,
                                         String remark) {
    }

    /**
     * 来源请求体，字段与契约 schema 一一对应。
     */
    public record SourceAssetIssueRequest(String sourceType, String sourceRef, String departmentId,
                                          String departmentName, String custodianId,
                                          String custodianName, String date, String remark) {
    }

    @PostMapping("/work-orders")
    @Transactional
    public ApiResponse<Map<String, Object>> createWorkOrder(
            @Valid @RequestBody SourceWorkOrderRequest request) {
        String tenantId = TenantContext.requireTenantId();
        String sourceType = text(request.sourceType(), "OAC_REPAIR");
        String sourceRef = require(request.sourceRef(), "sourceRef");
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, order_no, status FROM eam_facility_work_order
                WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                """, tenantId, sourceType, sourceRef);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return ApiResponse.ok(Map.of("id", row.get("id"), "orderNo", row.get("order_no"),
                    "status", row.get("status"), "duplicated", true));
        }
        EamFacilityDtos.WorkOrder workOrder = workOrderService.create(new WorkOrderRequest(
                text(request.orderType(), "REPAIR"), require(request.title(), "title"),
                text(request.description(), "OAC 报修转单"), null, null, null,
                request.locationText(), request.priority(), request.reporterId(),
                request.reporterName(), null, request.remark()));
        jdbc.update("""
                UPDATE eam_facility_work_order SET source_type = ?, source_ref = ?
                WHERE tenant_id = ? AND id = ?
                """, sourceType, sourceRef, tenantId, workOrder.id());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("workOrderId", workOrder.id());
        payload.put("workOrderNo", workOrder.orderNo());
        payload.put("status", workOrder.status());
        payload.put("sourceType", sourceType);
        payload.put("sourceRef", sourceRef);
        payload.put("createdAt", Instant.now().toString());
        eventPublisher.publish(EamTopics.WORK_ORDER_CREATED, EamTopics.WORK_ORDER_CREATED, payload);
        return ApiResponse.ok(Map.of("id", workOrder.id(), "orderNo", workOrder.orderNo(),
                "status", workOrder.status(), "duplicated", false));
    }

    /**
     * 关闭订单，入参依次为订单。
     *
     * @param workOrderId 订单
     *
     * @return 订单
     */
    @PostMapping("/work-orders/{workOrderId}/close")
    @Transactional
    public ApiResponse<Map<String, Object>> closeWorkOrder(@PathVariable String workOrderId) {
        String tenantId = TenantContext.requireTenantId();
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, order_no, status, source_ref FROM eam_facility_work_order
                WHERE tenant_id = ? AND id = ?
                """, tenantId, workOrderId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("EAM 工单不存在：" + workOrderId);
        }
        Map<String, Object> row = rows.get(0);
        if (!"CLOSED".equals(row.get("status"))) {
            jdbc.update("""
                    UPDATE eam_facility_work_order SET status = 'CLOSED', closed_at = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()), tenantId,
                    workOrderId);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tenantId", tenantId);
            payload.put("workOrderId", workOrderId);
            payload.put("workOrderNo", row.get("order_no"));
            payload.put("sourceRef", row.get("source_ref"));
            payload.put("closedAt", Instant.now().toString());
            eventPublisher.publish(EamTopics.WORK_ORDER_CLOSED, EamTopics.WORK_ORDER_CLOSED,
                    payload);
        }
        return ApiResponse.ok(Map.of("id", workOrderId, "status", "CLOSED"));
    }

    @PostMapping("/assets/{assetId}/issue")
    @Transactional
    public ApiResponse<Map<String, Object>> issueAsset(@PathVariable String assetId,
                                                       @Valid @RequestBody SourceAssetIssueRequest request) {
        String tenantId = TenantContext.requireTenantId();
        String sourceType = text(request.sourceType(), "OAC_ASSET");
        String sourceRef = require(request.sourceRef(), "sourceRef");
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, asset_id, status FROM eam_external_issue
                WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                """, tenantId, sourceType, sourceRef);
        if (!existing.isEmpty()) {
            return ApiResponse.ok(Map.of("issueId", existing.get(0).get("id"),
                    "assetId", existing.get(0).get("asset_id"), "duplicated", true));
        }
        EamDtos.Asset asset = assetService.issue(assetId, new IssueRequest(
                request.departmentId(), request.departmentName(), request.custodianId(),
                request.custodianName(), null, request.date(), request.remark()));
        String issueId = EamSupport.id("eissue");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_external_issue (id, tenant_id, source_type, source_ref, asset_id,
                    custodian_id, custodian_name, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'ISSUED', ?, ?)
                """, issueId, tenantId, sourceType, sourceRef, assetId, request.custodianId(),
                asset.custodianName(), now, now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("assetId", assetId);
        payload.put("assetNo", asset.assetNo());
        payload.put("custodianId", request.custodianId());
        payload.put("custodianName", asset.custodianName());
        payload.put("sourceType", sourceType);
        payload.put("sourceRef", sourceRef);
        payload.put("issuedAt", now.toInstant().toString());
        eventPublisher.publish(EamTopics.ASSET_ISSUED, EamTopics.ASSET_ISSUED, payload);
        return ApiResponse.ok(Map.of("issueId", issueId, "assetId", assetId,
                "assetNo", asset.assetNo(), "duplicated", false));
    }

    private static String require(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(field + " 不能为空");
        }
        return value.trim();
    }

    private static String text(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value.trim();
    }
}

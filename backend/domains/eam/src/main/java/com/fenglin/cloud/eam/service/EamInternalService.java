package com.fenglin.cloud.eam.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eam.dto.EamDtos;
import com.fenglin.cloud.eam.dto.EamDtos.IssueRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrderRequest;
import com.fenglin.cloud.eam.event.EamTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * OAC 转 EAM 的内部编排：报修单转物业工单、资产领用转外部发放记录。
 *
 * <p>两条链路都以 {@code (source_type, source_ref)} 幂等，重复调用不再重复建单，
 * 直接回放首次结果并置 {@code duplicated=true}。建单/领用、来源字段回填与领域事件发布
 * 被同一个事务包住，保证「EAM 单据已生成」与「来源单已标记」不会只成立一半。</p>
 */
@Service
public class EamInternalService {

    private final EamWorkOrderService workOrderService;
    private final EamAssetService assetService;
    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;

    /**
     * 组装转单编排所需的依赖：工单与资产两个领域服务负责各自的业务校验与落库，
     * 幂等查询、来源字段回填与事件发布由本服务借助 JDBC 与事件总线完成。
     *
     * @param workOrderService 物业工单领域服务，报修转单复用其建单状态机与单号生成
     * @param assetService     资产领域服务，资产领用复用其可领用校验与保管人变更
     * @param jdbc             JDBC 模板，用于来源幂等查询、来源字段回填与外部发放记录写入
     * @param eventPublisher   领域事件发布器，向订阅方广播工单创建/闭环与资产发放事件
     */
    public EamInternalService(EamWorkOrderService workOrderService,
                              EamAssetService assetService, JdbcTemplate jdbc,
                              DomainEventPublisher eventPublisher) {
        this.workOrderService = workOrderService;
        this.assetService = assetService;
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
    }

    /**
     * 报修转单请求体，字段与内部契约 schema 一一对应。
     */
    public record SourceWorkOrderRequest(String sourceType, String sourceRef, String orderType,
                                         String title, String description, String locationText,
                                         String priority, String reporterId, String reporterName,
                                         String remark) {
    }

    /**
     * 资产领用转发放请求体，字段与内部契约 schema 一一对应。
     */
    public record SourceAssetIssueRequest(String sourceType, String sourceRef, String departmentId,
                                          String departmentName, String custodianId,
                                          String custodianName, String date, String remark) {
    }

    /**
     * 把 OAC 报修单转成 EAM 物业工单，同一来源只建一次。
     *
     * @param tenantId 调用方租户标识，取自内部调用头 {@code X-FL-Tenant}，用于幂等查询与写入的租户范围
     * @param request  来源订单请求体，{@code sourceRef} 必填，{@code sourceType} 缺省按
     *                 {@code OAC_REPAIR} 归类，{@code orderType} 缺省按 {@code REPAIR} 建单
     * @return 工单摘要，含 {@code id}、{@code orderNo}、{@code status} 与是否命中已有工单的
     *         {@code duplicated}
     */
    @Transactional
    public Map<String, Object> createWorkOrder(String tenantId, SourceWorkOrderRequest request) {
        String sourceType = text(request.sourceType(), "OAC_REPAIR");
        String sourceRef = require(request.sourceRef(), "sourceRef");
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, order_no, status FROM eam_facility_work_order
                WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                """, tenantId, sourceType, sourceRef);
        if (!existing.isEmpty()) {
            Map<String, Object> row = existing.get(0);
            return Map.of("id", row.get("id"), "orderNo", row.get("order_no"),
                    "status", row.get("status"), "duplicated", true);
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
        return Map.of("id", workOrder.id(), "orderNo", workOrder.orderNo(),
                "status", workOrder.status(), "duplicated", false);
    }

    /**
     * 关闭由 OAC 来源单转出的 EAM 工单，已闭环的工单直接返回闭环结果。
     *
     * @param tenantId    调用方租户标识，取自内部调用头 {@code X-FL-Tenant}，用于工单归属校验
     * @param workOrderId 待关闭的 EAM 工单标识，不属于该租户时按工单不存在处理
     * @return 工单摘要，含 {@code id} 与固定为 {@code CLOSED} 的 {@code status}
     */
    @Transactional
    public Map<String, Object> closeWorkOrder(String tenantId, String workOrderId) {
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
        return Map.of("id", workOrderId, "status", "CLOSED");
    }

    /**
     * 把 OAC 资产领用单转成 EAM 领用发放记录，同一来源只发放一次。
     *
     * @param tenantId 调用方租户标识，取自内部调用头 {@code X-FL-Tenant}，用于幂等查询与写入的租户范围
     * @param assetId  待领用的 EAM 资产标识，必须属于该租户且处于可领用状态
     * @param request  来源领用请求体，{@code sourceRef} 必填，{@code sourceType} 缺省按
     *                 {@code OAC_ASSET} 归类，保管人与部门为空时沿用资产现状
     * @return 发放摘要，含 {@code issueId}、{@code assetId}、{@code assetNo} 与是否命中已有发放的
     *         {@code duplicated}
     */
    @Transactional
    public Map<String, Object> issueAsset(String tenantId, String assetId,
                                          SourceAssetIssueRequest request) {
        String sourceType = text(request.sourceType(), "OAC_ASSET");
        String sourceRef = require(request.sourceRef(), "sourceRef");
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, asset_id, status FROM eam_external_issue
                WHERE tenant_id = ? AND source_type = ? AND source_ref = ?
                """, tenantId, sourceType, sourceRef);
        if (!existing.isEmpty()) {
            return Map.of("issueId", existing.get(0).get("id"),
                    "assetId", existing.get(0).get("asset_id"), "duplicated", true);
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
        return Map.of("issueId", issueId, "assetId", assetId,
                "assetNo", asset.assetNo(), "duplicated", false);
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

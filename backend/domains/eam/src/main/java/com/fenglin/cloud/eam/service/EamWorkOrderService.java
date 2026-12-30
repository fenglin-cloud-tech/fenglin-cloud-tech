package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.WorkOrderRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AcceptRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CancelRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CloseRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.CompleteRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrder;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrderPage;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkOrderRequest;

/**
 * 物业工单：报修、保洁、安保三类工单的受理、处理、完工与闭环。
 *
 * <p>状态机：{@code SUBMITTED}（待受理）→ {@code ACCEPTED}（已受理）→
 * {@code IN_PROGRESS}（处理中）→ {@code COMPLETED}（已完工）→ {@code CLOSED}（已闭环）；
 * 待受理与已受理可取消，其余状态不允许跳转。</p>
 */
@Service
public class EamWorkOrderService {

    private static final Set<String> ORDER_TYPES = Set.of("REPAIR", "CLEANING", "SECURITY");
    private static final Set<String> ORDER_STATUSES = Set.of("SUBMITTED", "ACCEPTED",
            "IN_PROGRESS", "COMPLETED", "CLOSED", "CANCELLED");
    private static final Set<String> PRIORITIES = Set.of("LOW", "NORMAL", "HIGH", "URGENT");

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public EamWorkOrderService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    public WorkOrderPage orders(String keyword, String status, String orderType, String buildingId,
                                String page, String size) {
        String tenantId = EamSupport.requireTenant();
        int currentPage = EamSupport.page(page);
        int pageSize = EamSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE w.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(w.order_no) LIKE ? OR LOWER(w.title) LIKE ?"
                    + " OR LOWER(w.location_text) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND w.status = ?");
            args.add(EamSupport.enumValue(status, ORDER_STATUSES, "工单状态", null));
        }
        if (orderType != null && !orderType.isBlank()) {
            where.append(" AND w.order_type = ?");
            args.add(EamSupport.enumValue(orderType, ORDER_TYPES, "工单类型", null));
        }
        if (buildingId != null && !buildingId.isBlank()) {
            where.append(" AND w.building_id = ?");
            args.add(buildingId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM eam_facility_work_order w"
                + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<WorkOrder> items = jdbc.query("""
                        SELECT w.id, w.order_no, w.order_type, w.title, w.description,
                               w.building_id, b.name AS building_name, w.floor_id, w.room_id,
                               w.location_text, w.priority, w.status, w.reporter_id,
                               w.reporter_name, w.assignee_id, w.assignee_name, w.vendor,
                               w.submitted_at, w.accepted_at, w.started_at, w.completed_at,
                               w.closed_at, w.cost, w.rating, w.resolution, w.cancel_reason,
                               w.remark, w.created_at, w.updated_at
                        FROM eam_facility_work_order w
                        LEFT JOIN eam_building b
                               ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                        """ + where + " ORDER BY w.submitted_at DESC LIMIT ? OFFSET ?",
                EamFacilityRepository.WORK_ORDER_MAPPER, pageArgs.toArray()).stream()
                .map(this::toWorkOrder).toList();
        return new WorkOrderPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public WorkOrder order(String orderId) {
        String tenantId = EamSupport.requireTenant();
        return toWorkOrder(require(tenantId, orderId));
    }

    /** 未闭环工单（待受理/已受理/处理中），供设施总览使用。 */
    public List<WorkOrder> openOrders(int limit) {
        String tenantId = EamSupport.requireTenant();
        return jdbc.query("""
                        SELECT w.id, w.order_no, w.order_type, w.title, w.description,
                               w.building_id, b.name AS building_name, w.floor_id, w.room_id,
                               w.location_text, w.priority, w.status, w.reporter_id,
                               w.reporter_name, w.assignee_id, w.assignee_name, w.vendor,
                               w.submitted_at, w.accepted_at, w.started_at, w.completed_at,
                               w.closed_at, w.cost, w.rating, w.resolution, w.cancel_reason,
                               w.remark, w.created_at, w.updated_at
                        FROM eam_facility_work_order w
                        LEFT JOIN eam_building b
                               ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                        WHERE w.tenant_id = ?
                          AND w.status IN ('SUBMITTED', 'ACCEPTED', 'IN_PROGRESS')
                        ORDER BY w.submitted_at DESC LIMIT ?
                        """, EamFacilityRepository.WORK_ORDER_MAPPER, tenantId, limit).stream()
                .map(this::toWorkOrder).toList();
    }

    /**
     * 开启相关数据。
     *
     * @return 相关数据
     */
    public int openCount() {
        String tenantId = EamSupport.requireTenant();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_facility_work_order
                WHERE tenant_id = ? AND status IN ('SUBMITTED', 'ACCEPTED', 'IN_PROGRESS')
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder create(WorkOrderRequest request) {
        String tenantId = EamSupport.requireTenant();
        String orderType = EamSupport.enumValue(request.orderType(), ORDER_TYPES, "工单类型", null);
        String title = EamSupport.requireText(request.title(), "工单标题");
        String description = EamSupport.requireText(request.description(), "问题描述");
        String id = EamSupport.id("wo");
        String orderNo = nextOrderNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO eam_facility_work_order (id, tenant_id, order_no, order_type, title,
                    description, building_id, floor_id, room_id, location_text, priority, status,
                    reporter_id, reporter_name, assignee_id, assignee_name, vendor, submitted_at,
                    accepted_at, started_at, completed_at, closed_at, cost, rating, resolution,
                    cancel_reason, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUBMITTED', ?, ?, NULL, NULL, ?, ?, NULL,
                    NULL, NULL, NULL, NULL, NULL, NULL, NULL, ?, ?, ?)
                """, id, tenantId, orderNo, orderType, title, description,
                EamSupport.trimToNull(request.buildingId()), EamSupport.trimToNull(request.floorId()),
                EamSupport.trimToNull(request.roomId()),
                EamFacilitySupport.optionalText(request.locationText(), 200, "位置说明"),
                EamSupport.enumValue(request.priority(), PRIORITIES, "优先级", "NORMAL"),
                EamSupport.trimToNull(request.reporterId()),
                EamFacilitySupport.optionalText(request.reporterName(), 64, "报修人"),
                EamFacilitySupport.optionalText(request.vendor(), 128, "服务商"),
                now, EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_CREATE", id,
                "新建" + EamFacilitySupport.workOrderTypeLabel(orderType) + "工单 " + orderNo);
        return order(id);
    }

    /**
     * 处理相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder accept(String orderId, AcceptRequest request) {
        String tenantId = EamSupport.requireTenant();
        WorkOrderRow row = require(tenantId, orderId);
        requireStatus(row, "SUBMITTED", "受理");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_facility_work_order SET status = 'ACCEPTED', accepted_at = ?,
                    assignee_id = COALESCE(?, assignee_id),
                    assignee_name = COALESCE(?, assignee_name),
                    vendor = COALESCE(?, vendor), updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, now,
                request == null ? null : EamSupport.trimToNull(request.assigneeId()),
                request == null ? null
                        : EamFacilitySupport.optionalText(request.assigneeName(), 64, "处理人"),
                request == null ? null
                        : EamFacilitySupport.optionalText(request.vendor(), 128, "服务商"),
                now, tenantId, orderId);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_ACCEPT", orderId, "受理工单 " + row.orderNo());
        return order(orderId);
    }

    /**
     * 启动相关数据，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder start(String orderId) {
        String tenantId = EamSupport.requireTenant();
        WorkOrderRow row = require(tenantId, orderId);
        requireStatus(row, "ACCEPTED", "开始处理");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_facility_work_order SET status = 'IN_PROGRESS', started_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACCEPTED'
                """, now, now, tenantId, orderId);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_START", orderId, "开始处理工单 " + row.orderNo());
        return order(orderId);
    }

    /**
     * 处理相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder complete(String orderId, CompleteRequest request) {
        String tenantId = EamSupport.requireTenant();
        WorkOrderRow row = require(tenantId, orderId);
        requireStatus(row, "IN_PROGRESS", "完工");
        String resolution = EamSupport.requireText(request == null ? null : request.resolution(),
                "处理结果");
        BigDecimal cost = request == null ? EamSupport.ZERO
                : EamFacilitySupport.decimal(request.cost(), 2);
        if (cost.signum() < 0) {
            throw ApiException.badRequest("处理费用不能为负数");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_facility_work_order SET status = 'COMPLETED', completed_at = ?,
                    resolution = ?, cost = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'IN_PROGRESS'
                """, now, resolution, cost, now, tenantId, orderId);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_COMPLETE", orderId,
                "工单完工 " + row.orderNo() + "，费用=" + cost);
        return order(orderId);
    }

    /**
     * 关闭相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder close(String orderId, CloseRequest request) {
        String tenantId = EamSupport.requireTenant();
        WorkOrderRow row = require(tenantId, orderId);
        requireStatus(row, "COMPLETED", "闭环");
        int rating = EamSupport.intValue(request == null ? null : request.rating(), 5, "满意度", 1,
                5);
        String remark = request == null ? null
                : EamFacilitySupport.optionalText(request.remark(), 500, "闭环说明");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_facility_work_order SET status = 'CLOSED', closed_at = ?, rating = ?,
                    remark = COALESCE(?, remark), updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'COMPLETED'
                """, now, rating, remark, now, tenantId, orderId);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_CLOSE", orderId,
                "工单闭环 " + row.orderNo() + "，满意度=" + rating);
        return order(orderId);
    }

    /**
     * 取消相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WorkOrder cancel(String orderId, CancelRequest request) {
        String tenantId = EamSupport.requireTenant();
        WorkOrderRow row = require(tenantId, orderId);
        if (!"SUBMITTED".equals(row.status()) && !"ACCEPTED".equals(row.status())) {
            throw EamSupport.conflict("当前状态不可取消："
                    + EamFacilitySupport.workOrderStatusLabel(row.status()));
        }
        String reason = request == null ? null
                : EamFacilitySupport.optionalText(request.reason(), 200, "取消原因");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_facility_work_order SET status = 'CANCELLED', cancel_reason = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, reason, now, tenantId, orderId);
        audit(tenantId, "EAM_FACILITY_WORK_ORDER_CANCEL", orderId, "取消工单 " + row.orderNo());
        return order(orderId);
    }

    // ---------------------------------------------------------------- 内部

    private void requireStatus(WorkOrderRow row, String expected, String action) {
        if (!expected.equals(row.status())) {
            throw EamSupport.conflict("工单 " + row.orderNo() + " 当前状态为 "
                    + EamFacilitySupport.workOrderStatusLabel(row.status()) + "，不可" + action);
        }
    }

    private String nextOrderNo(String tenantId) {
        int year = LocalDate.now().getYear();
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM eam_facility_work_order
                WHERE tenant_id = ? AND order_no LIKE ?
                """, Integer.class, tenantId, "WO-" + year + "-%");
        return String.format("WO-%d-%04d", year, (count == null ? 0 : count) + 1);
    }

    private WorkOrderRow require(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT w.id, w.order_no, w.order_type, w.title, w.description,
                               w.building_id, b.name AS building_name, w.floor_id, w.room_id,
                               w.location_text, w.priority, w.status, w.reporter_id,
                               w.reporter_name, w.assignee_id, w.assignee_name, w.vendor,
                               w.submitted_at, w.accepted_at, w.started_at, w.completed_at,
                               w.closed_at, w.cost, w.rating, w.resolution, w.cancel_reason,
                               w.remark, w.created_at, w.updated_at
                        FROM eam_facility_work_order w
                        LEFT JOIN eam_building b
                               ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                        WHERE w.tenant_id = ? AND w.id = ?
                        """, EamFacilityRepository.WORK_ORDER_MAPPER, tenantId, orderId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("工单不存在或不属于当前租户：" + orderId));
    }

    private WorkOrder toWorkOrder(WorkOrderRow row) {
        return new WorkOrder(row.id(), row.orderNo(), row.orderType(),
                EamFacilitySupport.workOrderTypeLabel(row.orderType()), row.title(),
                row.description(), row.buildingId(), row.buildingName(), row.floorId(),
                row.roomId(), row.locationText(), row.priority(),
                EamFacilitySupport.priorityLabel(row.priority()), row.status(),
                EamFacilitySupport.workOrderStatusLabel(row.status()), row.reporterId(),
                row.reporterName(), row.assigneeId(), row.assigneeName(), row.vendor(),
                EamSupport.iso(row.submittedAt()), EamSupport.iso(row.acceptedAt()),
                EamSupport.iso(row.startedAt()), EamSupport.iso(row.completedAt()),
                EamSupport.iso(row.closedAt()),
                row.cost() == null ? null : EamFacilitySupport.decimal(row.cost(), 2),
                row.rating(), row.resolution(), row.cancelReason(), row.remark(),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

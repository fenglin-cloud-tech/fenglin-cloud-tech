package com.fenglin.cloud.mom.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.mom.dao.MomRepository;
import com.fenglin.cloud.mom.dao.MomRepository.BomLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.BomRow;
import com.fenglin.cloud.mom.dao.MomRepository.MaterialRow;
import com.fenglin.cloud.mom.dao.MomRepository.MrpRunRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderLineRow;
import com.fenglin.cloud.mom.dao.MomRepository.OrderRow;
import com.fenglin.cloud.mom.dao.MomRepository.PlannedOrderRow;
import com.fenglin.cloud.mom.dto.MomDtos.MomActionRequest;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionOrder;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionOrderLine;
import com.fenglin.cloud.mom.dto.MomDtos.ProductionOrderRequest;
import com.fenglin.cloud.mom.event.MomTopics;

/**
 * MOM-01 生产工单：由计划订单或手工创建工单头/行，下达后供 MOM-02 车间执行与领料。
 *
 * <p>工单行包含产出品行与按生效 BOM 展开的组件行（仅主料，替代料在 BOM 侧维护）；
 * 下达通过 {@code fl.mom.workorder.released.v1} 通知下游，重复下达会被拒绝以保证事件幂等。</p>
 */
@Service
public class MomWorkOrderService {

    private final JdbcTemplate jdbc;
    private final MomSequence sequence;
    private final MomMasterDataService masterData;
    private final MomBomService bomService;
    private final MomMrpService mrpService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public MomWorkOrderService(JdbcTemplate jdbc, MomSequence sequence,
                               MomMasterDataService masterData, MomBomService bomService,
                               MomMrpService mrpService, DomainEventPublisher eventPublisher,
                               AuditClient auditClient) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.masterData = masterData;
        this.bomService = bomService;
        this.mrpService = mrpService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为检索关键字、状态、plantId 入参。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param plantId plantId 入参
     *
     * @return 相关数据
     */
    public List<ProductionOrder> orders(String keyword, String status, String plantId) {
        String tenantId = MomSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_no, material_id, material_code, "
                + "material_name, unit, plant_id, quantity, status, planned_start_date, planned_end_date, "
                + "source_type, source_ref, mps_id, mrp_run_id, planned_order_id, released_by, released_at, "
                + "closed_at, remark, created_at, updated_at FROM mom_production_order WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (plantId != null && !plantId.isBlank()) {
            sql.append(" AND plant_id = ?");
            args.add(plantId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(order_no) LIKE ? OR LOWER(material_code) LIKE ?"
                    + " OR LOWER(material_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), MomRepository.ORDER_MAPPER, args.toArray()).stream()
                .map(row -> toOrder(tenantId, row))
                .toList();
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public ProductionOrder order(String orderId) {
        String tenantId = MomSupport.requireTenant();
        return toOrder(tenantId, requireOrder(tenantId, orderId));
    }

    OrderRow requireOrder(String tenantId, String orderId) {
        List<OrderRow> rows = jdbc.query(
                "SELECT id, tenant_id, order_no, material_id, material_code, material_name, unit, plant_id, "
                        + "quantity, status, planned_start_date, planned_end_date, source_type, source_ref, mps_id, "
                        + "mrp_run_id, planned_order_id, released_by, released_at, closed_at, remark, created_at, "
                        + "updated_at FROM mom_production_order WHERE tenant_id = ? AND id = ?",
                MomRepository.ORDER_MAPPER, tenantId, orderId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("生产工单不存在：" + orderId);
        }
        return rows.get(0);
    }

    List<OrderLineRow> linesOf(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_id, line_no, line_type, material_id, material_code, "
                + "material_name, unit, required_qty, issued_qty, operation_seq, "
                + "remark FROM mom_production_order_line WHERE tenant_id = ?"
                + " AND order_id = ? ORDER BY line_no", MomRepository.ORDER_LINE_MAPPER, tenantId,
                orderId);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ProductionOrder create(ProductionOrderRequest request) {
        String tenantId = MomSupport.requireTenant();
        String id = MomSupport.id("po");
        String orderNo = sequence.next(tenantId, "WO");
        Timestamp now = MomSupport.now();

        String materialId;
        String plantId;
        BigDecimal quantity;
        LocalDate startDate;
        LocalDate endDate;
        String sourceType;
        String sourceRef = null;
        String mpsId = null;
        String mrpRunId = null;
        String plannedOrderId = null;

        if (request.plannedOrderId() != null && !request.plannedOrderId().isBlank()) {
            List<PlannedOrderRow> rows = jdbc.query("SELECT id, tenant_id, run_id, order_no, material_id, "
                    + "material_code, material_name, unit, order_type, quantity, start_date, due_date, status, "
                    + "source_type, source_ref, created_at FROM mom_planned_order"
                            + " WHERE tenant_id = ? AND id = ?", MomRepository.PLANNED_ORDER_MAPPER,
                    tenantId, request.plannedOrderId().trim());
            if (rows.isEmpty()) {
                throw ApiException.notFound("计划订单不存在：" + request.plannedOrderId());
            }
            PlannedOrderRow planned = rows.get(0);
            if ("CONVERTED".equals(planned.status())) {
                throw MomSupport.conflict("计划订单已转工单：" + planned.orderNo());
            }
            MrpRunRow run = mrpService.requireRun(tenantId, planned.runId());
            materialId = planned.materialId();
            plantId = run.plantId();
            quantity = planned.quantity();
            startDate = planned.startDate();
            endDate = planned.dueDate();
            sourceType = "MRP";
            sourceRef = run.id();
            mpsId = run.mpsId();
            mrpRunId = run.id();
            plannedOrderId = planned.id();
        } else {
            MaterialRow material = masterData.requireMaterial(tenantId,
                    MomSupport.requireText(request.materialId(), "工单物料"));
            var plant = masterData.requirePlant(tenantId,
                    MomSupport.requireText(request.plantId(), "生产工厂"));
            materialId = material.id();
            plantId = plant.id();
            quantity = MomSupport.positive(request.quantity(), "工单数量");
            startDate = MomSupport.date(request.plannedStartDate(), "计划开始日期", LocalDate.now());
            endDate = MomSupport.date(request.plannedEndDate(), "计划完成日期", startDate);
            sourceType = "MANUAL";
        }

        MaterialRow material = masterData.requireMaterial(tenantId, materialId);
        jdbc.update("""
                INSERT INTO mom_production_order (id, tenant_id, order_no, material_id,
                    material_code, material_name, unit, plant_id, quantity, status,
                    planned_start_date, planned_end_date, source_type, source_ref, mps_id,
                    mrp_run_id, planned_order_id, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, orderNo, material.id(), material.code(), material.name(),
                material.unit(), plantId, quantity, Date.valueOf(startDate), Date.valueOf(endDate),
                sourceType, sourceRef, mpsId, mrpRunId, plannedOrderId,
                MomSupport.trimToNull(request.remark()), now, now);
        jdbc.update("""
                INSERT INTO mom_production_order_line (id, tenant_id, order_id, line_no, line_type,
                    material_id, material_code, material_name, unit, required_qty, issued_qty,
                    operation_seq, remark)
                VALUES (?, ?, ?, 1, 'PRODUCT', ?, ?, ?, ?, ?, 0, NULL, ?)
                """, MomSupport.id("pol"), tenantId, id, material.id(), material.code(),
                material.name(), material.unit(), quantity, "产出品");
        explodeComponents(tenantId, id, material, quantity, startDate);
        if (plannedOrderId != null) {
            jdbc.update("UPDATE mom_planned_order SET status = 'CONVERTED'"
                    + " WHERE tenant_id = ? AND id = ?", tenantId, plannedOrderId);
        }
        audit(tenantId, "MOM_WORK_ORDER_CREATE", id, "创建生产工单 " + orderNo);
        return order(id);
    }

    private void explodeComponents(String tenantId, String orderId, MaterialRow material,
                                   BigDecimal quantity, LocalDate startDate) {
        BomRow bom = bomService.effectiveBom(tenantId, material.id(), startDate).orElse(null);
        if (bom == null) {
            return;
        }
        int lineNo = 2;
        for (BomLineRow line : bomService.linesOf(tenantId, bom.id())) {
            if (line.substituteRank() > 0) {
                continue;
            }
            BigDecimal required = MomBomService.explodeQuantity(quantity, bom.baseQty(),
                    line.quantity(), line.lossRate());
            jdbc.update("""
                    INSERT INTO mom_production_order_line (id, tenant_id, order_id, line_no,
                        line_type, material_id, material_code, material_name, unit, required_qty,
                        issued_qty, operation_seq, remark)
                    VALUES (?, ?, ?, ?, 'COMPONENT', ?, ?, ?, ?, ?, 0, NULL, ?)
                    """, MomSupport.id("pol"), tenantId, orderId, lineNo++, line.componentMaterialId(),
                    line.componentCode(), line.componentName(), line.unit(), required,
                    line.substituteGroup() == null ? null
                            : "替代组 " + line.substituteGroup());
        }
    }

    /**
     * 工单下达：草稿 → 已下达，并投递工单下达事件（供 MOM-02 执行）。
     */
    @Transactional
    public ProductionOrder release(String orderId) {
        String tenantId = MomSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"DRAFT".equals(row.status())) {
            throw MomSupport.conflict("只有草稿工单可以下达，当前状态：" + row.status());
        }
        List<OrderLineRow> lines = linesOf(tenantId, orderId);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("工单没有明细行，无法下达");
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_production_order SET status = 'RELEASED', released_by = ?,
                    released_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, MomSupport.operatorId(), now, now, tenantId, orderId);
        publishReleased(tenantId, row, lines, now);
        audit(tenantId, "MOM_WORK_ORDER_RELEASE", orderId, "下达生产工单 " + row.orderNo());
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
    public ProductionOrder cancel(String orderId, MomActionRequest request) {
        String tenantId = MomSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if ("COMPLETED".equals(row.status()) || "CLOSED".equals(row.status())
                || "CANCELLED".equals(row.status())) {
            throw MomSupport.conflict("当前状态不可取消：" + row.status());
        }
        Timestamp now = MomSupport.now();
        jdbc.update("""
                UPDATE mom_production_order SET status = 'CANCELLED', remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, request == null || request.reason() == null ? row.remark() : request.reason(),
                now, tenantId, orderId);
        audit(tenantId, "MOM_WORK_ORDER_CANCEL", orderId, "取消生产工单 " + row.orderNo());
        return order(orderId);
    }

    private void publishReleased(String tenantId, OrderRow row, List<OrderLineRow> lines,
                                 Timestamp now) {
        List<Map<String, Object>> components = new ArrayList<>();
        for (OrderLineRow line : lines) {
            if (!"COMPONENT".equals(line.lineType())) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("lineNo", line.lineNo());
            item.put("materialId", line.materialId());
            item.put("materialCode", line.materialCode());
            item.put("materialName", line.materialName());
            item.put("unit", line.unit());
            item.put("requiredQty", line.requiredQty());
            components.add(item);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", row.id());
        payload.put("orderNo", row.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("materialId", row.materialId());
        payload.put("materialCode", row.materialCode());
        payload.put("materialName", row.materialName());
        payload.put("unit", row.unit());
        payload.put("plantId", row.plantId());
        payload.put("quantity", row.quantity());
        payload.put("plannedStartDate", MomSupport.dateText(row.plannedStartDate()));
        payload.put("plannedEndDate", MomSupport.dateText(row.plannedEndDate()));
        payload.put("sourceType", row.sourceType());
        payload.put("sourceRef", row.sourceRef());
        payload.put("mpsId", row.mpsId());
        payload.put("mrpRunId", row.mrpRunId());
        payload.put("releasedBy", MomSupport.operatorId());
        payload.put("releasedAt", now.toInstant().toString());
        payload.put("components", components);
        eventPublisher.publish(MomTopics.WORK_ORDER_RELEASED, "WORK_ORDER_RELEASED", payload);
    }

    private ProductionOrder toOrder(String tenantId, OrderRow row) {
        List<ProductionOrderLine> lines = linesOf(tenantId, row.id()).stream()
                .map(line -> new ProductionOrderLine(line.id(), line.lineNo(), line.lineType(),
                        line.materialId(), line.materialCode(), line.materialName(), line.unit(),
                        line.requiredQty(), line.issuedQty(), line.operationSeq(), line.remark()))
                .toList();
        return new ProductionOrder(row.id(), row.orderNo(), row.materialId(), row.materialCode(),
                row.materialName(), row.unit(), row.plantId(), row.quantity(), row.status(),
                MomSupport.orderStatusLabel(row.status()), MomSupport.dateText(row.plannedStartDate()),
                MomSupport.dateText(row.plannedEndDate()), row.sourceType(), row.sourceRef(),
                row.mpsId(), row.mrpRunId(), row.plannedOrderId(), row.releasedBy(),
                MomSupport.iso(row.releasedAt()), row.remark(), MomSupport.iso(row.createdAt()), lines);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "mom_production_order",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

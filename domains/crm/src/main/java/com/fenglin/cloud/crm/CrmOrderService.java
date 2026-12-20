package com.fenglin.cloud.crm;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.CrmOrderDtos.AllocationLineInput;
import com.fenglin.cloud.crm.CrmOrderDtos.AllocationRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.InvoiceRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.Order;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderInvoice;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderLine;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderLineInput;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderPage;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderPayment;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderReturn;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderReturnLine;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderShipment;
import com.fenglin.cloud.crm.CrmOrderDtos.OrderShipmentLine;
import com.fenglin.cloud.crm.CrmOrderDtos.PaymentRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.ReceiveRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.ReturnLineInput;
import com.fenglin.cloud.crm.CrmOrderDtos.ReturnRequest;
import com.fenglin.cloud.crm.CrmOrderDtos.ShipLineInput;
import com.fenglin.cloud.crm.CrmOrderDtos.ShipRequest;
import com.fenglin.cloud.crm.CrmOrderRepository.InvoiceRow;
import com.fenglin.cloud.crm.CrmOrderRepository.OrderLineRow;
import com.fenglin.cloud.crm.CrmOrderRepository.OrderRow;
import com.fenglin.cloud.crm.CrmOrderRepository.PaymentRow;
import com.fenglin.cloud.crm.CrmOrderRepository.ReturnLineRow;
import com.fenglin.cloud.crm.CrmOrderRepository.ReturnRow;
import com.fenglin.cloud.crm.CrmOrderRepository.ShipmentLineRow;
import com.fenglin.cloud.crm.CrmOrderRepository.ShipmentRow;
import com.fenglin.cloud.crm.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.CrmRepository.ContractRow;
import com.fenglin.cloud.crm.CrmRepository.QuoteLineRow;
import com.fenglin.cloud.crm.CrmRepository.QuoteRow;
import com.fenglin.cloud.event.DomainEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 销售订单与履约：订单行、状态机、库存分配、发货签收、退货、回款与发票关联。
 *
 * <p>状态机：{@code DRAFT → CONFIRMED → ALLOCATED → SHIPPED → RECEIVED → CLOSED}，
 * 未发货前可 {@code CANCELLED}。确认发布 {@code fl.crm.order.confirmed.v1}，
 * 发货发布 {@code fl.crm.order.shipped.v1}，关闭发布 {@code fl.crm.order.closed.v1}；
 * 重复流转返回 409 且不重复投递事件。</p>
 *
 * <p>库存分配只记录本域分配量与仓库，不跨域写入 SCM；发票仅保存 FIN 发票号与金额引用。</p>
 */
@Service
public class CrmOrderService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmOrderService(JdbcTemplate jdbc, CrmAccountService accountService,
                           DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public OrderPage orders(String keyword, String status, String accountId, String paymentStatus,
                            String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(order_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        if (paymentStatus != null && !paymentStatus.isBlank()) {
            where.append(" AND payment_status = ?");
            args.add(paymentStatus.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_sales_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Order> items = jdbc.query("SELECT * FROM crm_sales_order" + where
                        + " ORDER BY order_no DESC LIMIT ? OFFSET ?",
                CrmOrderRepository.ORDER_MAPPER, pageArgs.toArray()).stream()
                .map(row -> toOrder(row, null, null, null, null, null)).toList();
        return new OrderPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    public Order detail(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        return toOrder(row, orderLines(tenantId, orderId), shipments(tenantId, orderId),
                returns(tenantId, orderId), payments(tenantId, orderId),
                invoices(tenantId, orderId));
    }

    // ---------------------------------------------------------------- 建档与修改

    @Transactional
    public Order create(OrderRequest request) {
        String tenantId = CrmSupport.requireTenant();
        String quoteId = CrmSupport.trimToNull(request.quoteId());
        String contractId = CrmSupport.trimToNull(request.contractId());
        AccountRow account;
        String sourceType;
        List<PreparedLine> preparedLines;
        BigDecimal subtotal;
        BigDecimal defaultDiscount;
        String defaultName;
        if (quoteId != null) {
            QuoteRow quote = requireApprovedQuote(tenantId, quoteId);
            account = accountService.requireAccount(tenantId, quote.accountId());
            sourceType = "QUOTE";
            preparedLines = prepareLinesFromQuote(tenantId, quote);
            subtotal = sumLines(preparedLines);
            defaultDiscount = CrmSupport.amount(quote.discountAmount());
            defaultName = quote.name() + " 销售订单";
        } else if (contractId != null) {
            ContractRow contract = requireOrderableContract(tenantId, contractId);
            account = accountService.requireAccount(tenantId, contract.accountId());
            sourceType = "CONTRACT";
            preparedLines = request.lines() == null || request.lines().isEmpty()
                    ? List.of(singleContractLine(contract)) : prepareLines(request.lines());
            subtotal = sumLines(preparedLines);
            defaultDiscount = CrmSupport.ZERO_AMOUNT;
            defaultName = contract.name() + " 销售订单";
        } else {
            if (request.accountId() == null || request.accountId().isBlank()) {
                throw ApiException.badRequest("手工订单必须指定客户");
            }
            account = accountService.requireAccount(tenantId, request.accountId());
            sourceType = "MANUAL";
            preparedLines = prepareLines(request.lines());
            subtotal = sumLines(preparedLines);
            defaultDiscount = CrmSupport.ZERO_AMOUNT;
            defaultName = account.name() + " 销售订单";
        }
        BigDecimal discount = discount(request.discountAmount() == null ? defaultDiscount
                : request.discountAmount(), subtotal);
        BigDecimal totalAmount = CrmSupport.amount(subtotal.subtract(discount));
        if (totalAmount.signum() <= 0) {
            throw ApiException.badRequest("订单金额必须大于 0");
        }
        String id = CrmSupport.id("so");
        String orderNo = nextNo(tenantId, "crm_sales_order", "order_no", "SO");
        String name = CrmSupport.trimToNull(request.name());
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_sales_order (id, tenant_id, order_no, name, source_type,
                        quote_id, contract_id, account_id, account_name, order_date, currency,
                        subtotal_amount, discount_amount, total_amount, status, payment_status,
                        paid_amount, invoiced_amount, invoice_status, confirmed_at, confirmed_by,
                        allocated_at, shipped_at, received_at, closed_at, cancel_reason, owner_id,
                        owner_name, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', 'UNPAID', 0.00, 0.00,
                        'NOT_INVOICED', NULL, NULL, NULL, NULL, NULL, NULL, NULL, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, orderNo, name == null ? defaultName : name, sourceType,
                    quoteId, contractId, account.id(), account.name(),
                    CrmSupport.date(request.orderDate(), "订单日期", LocalDate.now()),
                    CrmSupport.CURRENCY, subtotal, discount, totalAmount,
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("订单编号已存在：" + orderNo);
        }
        insertLines(tenantId, id, preparedLines, now);
        audit(tenantId, "CRM_ORDER_CREATE", id, "新建销售订单 " + orderNo + "，金额 " + totalAmount);
        return detail(id);
    }

    @Transactional
    public Order update(String orderId, OrderRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿订单可以修改，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        List<PreparedLine> preparedLines = request.lines() == null ? null
                : prepareLines(request.lines());
        BigDecimal subtotal = preparedLines == null ? row.subtotalAmount()
                : sumLines(preparedLines);
        BigDecimal discount = request.discountAmount() == null ? row.discountAmount()
                : discount(request.discountAmount(), subtotal);
        BigDecimal totalAmount = CrmSupport.amount(subtotal.subtract(discount));
        if (totalAmount.signum() <= 0) {
            throw ApiException.badRequest("订单金额必须大于 0");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_sales_order SET name = ?, order_date = ?, subtotal_amount = ?,
                    discount_amount = ?, total_amount = ?, owner_id = ?, owner_name = ?, remark = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """,
                request.name() == null || request.name().isBlank() ? row.name()
                        : request.name().trim(),
                request.orderDate() == null ? row.orderDate()
                        : CrmSupport.date(request.orderDate(), "订单日期", row.orderDate()),
                subtotal, discount, totalAmount,
                request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                now, tenantId, orderId);
        if (preparedLines != null) {
            jdbc.update("DELETE FROM crm_sales_order_line WHERE tenant_id = ? AND order_id = ?",
                    tenantId, orderId);
            insertLines(tenantId, orderId, preparedLines, now);
        }
        audit(tenantId, "CRM_ORDER_UPDATE", orderId, "修改销售订单 " + row.orderNo());
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 状态机

    /** 草稿 → 已确认；发布 {@code fl.crm.order.confirmed.v1}。 */
    @Transactional
    public Order confirm(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"DRAFT".equals(row.status())) {
            throw CrmSupport.conflict("只有草稿订单可以确认，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        if (orderLines(tenantId, orderId).isEmpty()) {
            throw ApiException.badRequest("订单至少包含一行明细");
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_sales_order SET status = 'CONFIRMED', confirmed_at = ?,
                    confirmed_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, now, CrmSupport.operatorId(), now, tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        OrderRow confirmed = requireOrder(tenantId, orderId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", confirmed.id());
        payload.put("orderNo", confirmed.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("accountId", confirmed.accountId());
        payload.put("accountName", confirmed.accountName());
        payload.put("sourceType", confirmed.sourceType());
        payload.put("quoteId", confirmed.quoteId());
        payload.put("contractId", confirmed.contractId());
        payload.put("totalAmount", CrmSupport.amount(confirmed.totalAmount()));
        payload.put("currency", confirmed.currency());
        payload.put("lineCount", orderLines(tenantId, orderId).size());
        payload.put("confirmedBy", confirmed.confirmedBy());
        payload.put("confirmedAt", CrmSupport.iso(confirmed.confirmedAt()));
        eventPublisher.publish(CrmTopics.ORDER_CONFIRMED, CrmTopics.ORDER_CONFIRMED, payload);
        audit(tenantId, "CRM_ORDER_CONFIRM", orderId, "确认销售订单 " + confirmed.orderNo());
        return detail(orderId);
    }

    /** 已确认 → 已分配：只记录本域分配量与仓库。 */
    @Transactional
    public Order allocate(String orderId, AllocationRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"CONFIRMED".equals(row.status())) {
            throw CrmSupport.conflict("只有已确认订单可以分配库存，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("库存分配请求不能为空");
        }
        String warehouseId = CrmSupport.requireText(request.warehouseId(), "仓库");
        String warehouseName = request.warehouseName() == null || request.warehouseName().isBlank()
                ? warehouseId : request.warehouseName().trim();
        List<OrderLineRow> lines = orderLines(tenantId, orderId);
        Timestamp now = Timestamp.from(Instant.now());
        if (request.lines() == null || request.lines().isEmpty()) {
            for (OrderLineRow line : lines) {
                BigDecimal quantity = CrmSupport.qty(line.quantity())
                        .subtract(CrmSupport.qty(line.allocatedQuantity()));
                if (quantity.signum() > 0) {
                    allocateLine(tenantId, line.id(), quantity, warehouseId, warehouseName);
                }
            }
        } else {
            for (AllocationLineInput input : request.lines()) {
                OrderLineRow line = requireLine(lines, input.orderLineId());
                BigDecimal quantity = CrmSupport.qty(input.quantity());
                if (quantity.signum() <= 0) {
                    throw ApiException.badRequest("分配数量必须大于 0");
                }
                BigDecimal available = CrmSupport.qty(line.quantity())
                        .subtract(CrmSupport.qty(line.allocatedQuantity()));
                if (quantity.compareTo(available) > 0) {
                    throw ApiException.badRequest("分配数量超过订单数量："
                            + line.productName());
                }
                allocateLine(tenantId, line.id(), quantity, warehouseId, warehouseName);
            }
        }
        jdbc.update("""
                UPDATE crm_sales_order SET status = 'ALLOCATED', allocated_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'CONFIRMED'
                """, now, now, tenantId, orderId);
        audit(tenantId, "CRM_ORDER_ALLOCATE", orderId,
                "销售订单 " + row.orderNo() + " 分配仓库 " + warehouseId);
        return detail(orderId);
    }

    /** 已分配 → 已发货；创建发货单并发布 {@code fl.crm.order.shipped.v1}。 */
    @Transactional
    public Order ship(String orderId, ShipRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"ALLOCATED".equals(row.status())) {
            throw CrmSupport.conflict("只有已分配订单可以发货，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        List<OrderLineRow> lines = orderLines(tenantId, orderId);
        if (lines.isEmpty()) {
            throw ApiException.badRequest("订单至少包含一行明细");
        }
        String warehouseId = request == null ? null : CrmSupport.trimToNull(request.warehouseId());
        if (warehouseId == null) {
            warehouseId = lines.stream().map(OrderLineRow::warehouseId)
                    .filter(id -> id != null && !id.isBlank()).findFirst()
                    .orElseThrow(() -> ApiException.badRequest("发货必须指定仓库"));
        }
        String warehouseName = request == null || request.warehouseName() == null
                || request.warehouseName().isBlank() ? warehouseId : request.warehouseName().trim();
        List<PreparedShipLine> prepared = new ArrayList<>();
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            for (OrderLineRow line : lines) {
                BigDecimal quantity = CrmSupport.qty(line.allocatedQuantity())
                        .subtract(CrmSupport.qty(line.shippedQuantity()));
                if (quantity.signum() > 0) {
                    prepared.add(new PreparedShipLine(line, quantity));
                }
            }
        } else {
            for (ShipLineInput input : request.lines()) {
                OrderLineRow line = requireLine(lines, input.orderLineId());
                BigDecimal quantity = CrmSupport.qty(input.quantity());
                if (quantity.signum() <= 0) {
                    throw ApiException.badRequest("发货数量必须大于 0");
                }
                BigDecimal available = CrmSupport.qty(line.allocatedQuantity())
                        .subtract(CrmSupport.qty(line.shippedQuantity()));
                if (quantity.compareTo(available) > 0) {
                    throw ApiException.badRequest("发货数量超过已分配数量：" + line.productName());
                }
                prepared.add(new PreparedShipLine(line, quantity));
            }
        }
        if (prepared.isEmpty()) {
            throw ApiException.badRequest("没有可发货的已分配数量");
        }
        Timestamp now = Timestamp.from(Instant.now());
        String shipmentId = CrmSupport.id("shp");
        String shipmentNo = nextNo(tenantId, "crm_order_shipment", "shipment_no", "SHP");
        jdbc.update("""
                INSERT INTO crm_order_shipment (id, tenant_id, shipment_no, order_id, status,
                    warehouse_id, warehouse_name, carrier, tracking_no, shipped_at, shipped_by,
                    received_at, received_by, receiver_name, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, 'SHIPPED', ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, ?, ?, ?)
                """, shipmentId, tenantId, shipmentNo, orderId, warehouseId, warehouseName,
                request == null ? null : CrmSupport.trimToNull(request.carrier()),
                request == null ? null : CrmSupport.trimToNull(request.trackingNo()),
                now, CrmSupport.operatorId(),
                request == null ? null : CrmSupport.trimToNull(request.remark()), now, now);
        for (PreparedShipLine line : prepared) {
            jdbc.update("""
                    INSERT INTO crm_order_shipment_line (id, tenant_id, shipment_id, order_line_id,
                        quantity, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, NULL, ?)
                    """, CrmSupport.id("shpl"), tenantId, shipmentId, line.line().id(),
                    line.quantity(), now);
            jdbc.update("""
                    UPDATE crm_sales_order_line SET shipped_quantity = shipped_quantity + ?
                    WHERE tenant_id = ? AND id = ?
                    """, line.quantity(), tenantId, line.line().id());
        }
        int updated = jdbc.update("""
                UPDATE crm_sales_order SET status = 'SHIPPED', shipped_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ALLOCATED'
                """, now, now, tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        OrderRow shipped = requireOrder(tenantId, orderId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", shipped.id());
        payload.put("orderNo", shipped.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("shipmentId", shipmentId);
        payload.put("shipmentNo", shipmentNo);
        payload.put("accountId", shipped.accountId());
        payload.put("warehouseId", warehouseId);
        payload.put("status", shipped.status());
        payload.put("shippedBy", CrmSupport.operatorId());
        payload.put("shippedAt", CrmSupport.iso(shipped.shippedAt()));
        eventPublisher.publish(CrmTopics.ORDER_SHIPPED, CrmTopics.ORDER_SHIPPED, payload);
        audit(tenantId, "CRM_ORDER_SHIP", orderId,
                "销售订单 " + shipped.orderNo() + " 发货 " + shipmentNo);
        return detail(orderId);
    }

    /** 已发货 → 已签收：回写发货单与订单行签收数量。 */
    @Transactional
    public Order receive(String orderId, ReceiveRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"SHIPPED".equals(row.status())) {
            throw CrmSupport.conflict("只有已发货订单可以签收，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        List<ShipmentRow> pending = shipments(tenantId, orderId).stream()
                .filter(shipment -> "SHIPPED".equals(shipment.status())).toList();
        if (pending.isEmpty()) {
            throw CrmSupport.conflict("订单没有待签收的发货单");
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (ShipmentRow shipment : pending) {
            jdbc.update("""
                    UPDATE crm_order_shipment SET status = 'RECEIVED', received_at = ?,
                        received_by = ?, receiver_name = ?, remark = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'SHIPPED'
                    """, now, CrmSupport.operatorId(),
                    request == null ? null : CrmSupport.trimToNull(request.receiverName()),
                    request == null ? null : CrmSupport.trimToNull(request.remark()), now,
                    tenantId, shipment.id());
            for (ShipmentLineRow line : shipmentLines(tenantId, shipment.id())) {
                jdbc.update("""
                        UPDATE crm_sales_order_line SET received_quantity = received_quantity + ?
                        WHERE tenant_id = ? AND id = ?
                        """, line.quantity(), tenantId, line.orderLineId());
            }
        }
        int updated = jdbc.update("""
                UPDATE crm_sales_order SET status = 'RECEIVED', received_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SHIPPED'
                """, now, now, tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_ORDER_RECEIVE", orderId, "销售订单 " + row.orderNo() + " 签收");
        return detail(orderId);
    }

    /** 已签收 → 已关闭；发布 {@code fl.crm.order.closed.v1}。 */
    @Transactional
    public Order close(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!"RECEIVED".equals(row.status())) {
            throw CrmSupport.conflict("只有已签收订单可以关闭，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_sales_order SET status = 'CLOSED', closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'RECEIVED'
                """, now, now, tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        OrderRow closed = requireOrder(tenantId, orderId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", closed.id());
        payload.put("orderNo", closed.orderNo());
        payload.put("tenantId", tenantId);
        payload.put("accountId", closed.accountId());
        payload.put("totalAmount", CrmSupport.amount(closed.totalAmount()));
        payload.put("paidAmount", CrmSupport.amount(closed.paidAmount()));
        payload.put("paymentStatus", closed.paymentStatus());
        payload.put("closedAt", CrmSupport.iso(closed.closedAt()));
        eventPublisher.publish(CrmTopics.ORDER_CLOSED, CrmTopics.ORDER_CLOSED, payload);
        audit(tenantId, "CRM_ORDER_CLOSE", orderId, "关闭销售订单 " + closed.orderNo());
        return detail(orderId);
    }

    /** 未发货前取消订单，必须填写原因。 */
    @Transactional
    public Order cancel(String orderId, String reason) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!List.of("DRAFT", "CONFIRMED", "ALLOCATED").contains(row.status())) {
            throw CrmSupport.conflict("当前状态不允许取消："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        String cancelReason = CrmSupport.requireText(reason, "取消原因");
        int updated = jdbc.update("""
                UPDATE crm_sales_order SET status = 'CANCELLED', cancel_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('DRAFT', 'CONFIRMED', 'ALLOCATED')
                """, cancelReason, Timestamp.from(Instant.now()), tenantId, orderId);
        if (updated == 0) {
            throw CrmSupport.conflict("订单状态已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_ORDER_CANCEL", orderId,
                "取消销售订单 " + row.orderNo() + "，原因：" + cancelReason);
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 退货

    /** 已签收或已关闭订单可登记退货，回写退货数量。 */
    @Transactional
    public Order registerReturn(String orderId, ReturnRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (!List.of("RECEIVED", "CLOSED").contains(row.status())) {
            throw CrmSupport.conflict("只有已签收或已关闭订单可以退货，当前状态："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        String reason = CrmSupport.requireText(request == null ? null : request.reason(),
                "退货原因");
        if (request == null || request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("退货至少包含一行明细");
        }
        List<OrderLineRow> lines = orderLines(tenantId, orderId);
        Timestamp now = Timestamp.from(Instant.now());
        String returnId = CrmSupport.id("ret");
        String returnNo = nextNo(tenantId, "crm_order_return", "return_no", "RTN");
        BigDecimal totalQuantity = CrmSupport.ZERO_QTY;
        BigDecimal totalAmount = CrmSupport.ZERO_AMOUNT;
        List<PreparedReturnLine> prepared = new ArrayList<>();
        for (ReturnLineInput input : request.lines()) {
            OrderLineRow line = requireLine(lines, input.orderLineId());
            BigDecimal quantity = CrmSupport.qty(input.quantity());
            if (quantity.signum() <= 0) {
                throw ApiException.badRequest("退货数量必须大于 0");
            }
            BigDecimal available = CrmSupport.qty(line.receivedQuantity())
                    .subtract(CrmSupport.qty(line.returnedQuantity()));
            if (quantity.compareTo(available) > 0) {
                throw ApiException.badRequest("退货数量超过已签收数量：" + line.productName());
            }
            BigDecimal amount = CrmSupport.money(quantity, line.unitPrice());
            prepared.add(new PreparedReturnLine(line, quantity, amount));
            totalQuantity = totalQuantity.add(quantity);
            totalAmount = totalAmount.add(amount);
        }
        jdbc.update("""
                INSERT INTO crm_order_return (id, tenant_id, return_no, order_id, shipment_id,
                    reason, status, quantity, amount, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?)
                """, returnId, tenantId, returnNo, orderId,
                request.shipmentId() == null ? null : CrmSupport.trimToNull(request.shipmentId()),
                reason, CrmSupport.qty(totalQuantity), CrmSupport.amount(totalAmount),
                CrmSupport.operatorId(), now, now);
        for (PreparedReturnLine line : prepared) {
            jdbc.update("""
                    INSERT INTO crm_order_return_line (id, tenant_id, return_id, order_line_id,
                        quantity, amount, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, NULL, ?)
                    """, CrmSupport.id("rl"), tenantId, returnId, line.line().id(),
                    line.quantity(), line.amount(), now);
            jdbc.update("""
                    UPDATE crm_sales_order_line SET returned_quantity = returned_quantity + ?
                    WHERE tenant_id = ? AND id = ?
                    """, line.quantity(), tenantId, line.line().id());
        }
        audit(tenantId, "CRM_ORDER_RETURN", orderId,
                "销售订单 " + row.orderNo() + " 退货 " + returnNo);
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 回款与发票

    /** 登记回款并更新回款状态（未回款/部分回款/已回款）。 */
    @Transactional
    public Order registerPayment(String orderId, PaymentRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (List.of("DRAFT", "CANCELLED").contains(row.status())) {
            throw CrmSupport.conflict("当前订单状态不允许登记回款："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        BigDecimal amount = CrmSupport.amount(request == null ? null : request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("回款金额必须大于 0");
        }
        BigDecimal paid = CrmSupport.amount(row.paidAmount()).add(amount);
        if (paid.compareTo(CrmSupport.amount(row.totalAmount())) > 0) {
            throw ApiException.badRequest("回款金额超过订单金额");
        }
        String paymentNo = request.paymentNo() == null || request.paymentNo().isBlank()
                ? nextNo(tenantId, "crm_order_payment", "payment_no", "PAY")
                : request.paymentNo().trim();
        Timestamp paidAt = request.paidAt() == null || request.paidAt().isBlank()
                ? Timestamp.from(Instant.now())
                : Timestamp.from(CrmSupport.instant(request.paidAt(), "回款时间", Instant.now()));
        String method = CrmSupport.enumValue(request.method(), CrmSupport.PAYMENT_METHODS,
                "回款方式", "BANK_TRANSFER");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_order_payment (id, tenant_id, order_id, payment_no, amount,
                        paid_at, method, remark, created_by, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("pay"), tenantId, orderId, paymentNo, amount, paidAt, method,
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("回款单号已存在：" + paymentNo);
        }
        BigDecimal total = CrmSupport.amount(row.totalAmount());
        String paymentStatus = paid.compareTo(total) >= 0 ? "PAID"
                : paid.signum() > 0 ? "PARTIALLY_PAID" : "UNPAID";
        jdbc.update("""
                UPDATE crm_sales_order SET paid_amount = ?, payment_status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, paid, paymentStatus, now, tenantId, orderId);
        audit(tenantId, "CRM_ORDER_PAYMENT", orderId,
                "销售订单 " + row.orderNo() + " 回款 " + amount + "，单号 " + paymentNo);
        return detail(orderId);
    }

    /** 关联来源 FIN 的发票，仅保存发票号与金额引用。 */
    @Transactional
    public Order linkInvoice(String orderId, InvoiceRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OrderRow row = requireOrder(tenantId, orderId);
        if (List.of("DRAFT", "CANCELLED").contains(row.status())) {
            throw CrmSupport.conflict("当前订单状态不允许关联发票："
                    + CrmSupport.orderStatusLabel(row.status()));
        }
        if (request == null) {
            throw ApiException.badRequest("发票关联请求不能为空");
        }
        String invoiceNo = CrmSupport.requireText(request.invoiceNo(), "发票号");
        BigDecimal amount = CrmSupport.amount(request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("发票金额必须大于 0");
        }
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_order_invoice (id, tenant_id, order_id, invoice_no,
                        invoice_date, amount, status, source_system, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'FIN', ?, ?)
                    """, CrmSupport.id("oinv"), tenantId, orderId, invoiceNo,
                    CrmSupport.date(request.invoiceDate(), "开票日期", null), amount,
                    CrmSupport.enumValue(request.status(), SetHolder.ORDER_INVOICE_STATUSES,
                            "发票状态", "ISSUED"),
                    CrmSupport.trimToNull(request.remark()), now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("发票号已关联：" + invoiceNo);
        }
        BigDecimal invoiced = invoices(tenantId, orderId).stream()
                .map(InvoiceRow::amount).reduce(CrmSupport.ZERO_AMOUNT, BigDecimal::add);
        invoiced = CrmSupport.amount(invoiced);
        BigDecimal total = CrmSupport.amount(row.totalAmount());
        String invoiceStatus = invoiced.compareTo(total) >= 0 ? "INVOICED"
                : invoiced.signum() > 0 ? "PARTIALLY_INVOICED" : "NOT_INVOICED";
        jdbc.update("""
                UPDATE crm_sales_order SET invoiced_amount = ?, invoice_status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, invoiced, invoiceStatus, now, tenantId, orderId);
        audit(tenantId, "CRM_ORDER_INVOICE", orderId,
                "销售订单 " + row.orderNo() + " 关联发票 " + invoiceNo);
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 内部方法

    OrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT * FROM crm_sales_order WHERE tenant_id = ? AND id = ?",
                        CrmOrderRepository.ORDER_MAPPER, tenantId, orderId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("销售订单不存在：" + orderId));
    }

    private List<OrderLineRow> orderLines(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT * FROM crm_sales_order_line
                        WHERE tenant_id = ? AND order_id = ? ORDER BY line_no
                        """, CrmOrderRepository.ORDER_LINE_MAPPER, tenantId, orderId);
    }

    private List<ShipmentRow> shipments(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT * FROM crm_order_shipment
                        WHERE tenant_id = ? AND order_id = ? ORDER BY shipment_no
                        """, CrmOrderRepository.SHIPMENT_MAPPER, tenantId, orderId);
    }

    private List<ShipmentLineRow> shipmentLines(String tenantId, String shipmentId) {
        return jdbc.query("""
                        SELECT sl.id, sl.order_line_id, ol.product_code, ol.product_name,
                               sl.quantity
                        FROM crm_order_shipment_line sl
                        JOIN crm_sales_order_line ol
                          ON ol.id = sl.order_line_id AND ol.tenant_id = sl.tenant_id
                        WHERE sl.tenant_id = ? AND sl.shipment_id = ? ORDER BY sl.id
                        """, CrmOrderRepository.SHIPMENT_LINE_MAPPER, tenantId, shipmentId);
    }

    private List<ReturnRow> returns(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT * FROM crm_order_return
                        WHERE tenant_id = ? AND order_id = ? ORDER BY return_no
                        """, CrmOrderRepository.RETURN_MAPPER, tenantId, orderId);
    }

    private List<ReturnLineRow> returnLines(String tenantId, String returnId) {
        return jdbc.query("""
                        SELECT rl.id, rl.order_line_id, ol.product_code, ol.product_name,
                               rl.quantity, rl.amount
                        FROM crm_order_return_line rl
                        JOIN crm_sales_order_line ol
                          ON ol.id = rl.order_line_id AND ol.tenant_id = rl.tenant_id
                        WHERE rl.tenant_id = ? AND rl.return_id = ? ORDER BY rl.id
                        """, CrmOrderRepository.RETURN_LINE_MAPPER, tenantId, returnId);
    }

    private List<PaymentRow> payments(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT * FROM crm_order_payment
                        WHERE tenant_id = ? AND order_id = ? ORDER BY paid_at, payment_no
                        """, CrmOrderRepository.PAYMENT_MAPPER, tenantId, orderId);
    }

    private List<InvoiceRow> invoices(String tenantId, String orderId) {
        return jdbc.query("""
                        SELECT * FROM crm_order_invoice
                        WHERE tenant_id = ? AND order_id = ? ORDER BY invoice_no
                        """, CrmOrderRepository.INVOICE_MAPPER, tenantId, orderId);
    }

    private QuoteRow requireApprovedQuote(String tenantId, String quoteId) {
        QuoteRow quote = jdbc.query("SELECT * FROM crm_quote WHERE tenant_id = ? AND id = ?",
                        CrmRepository.QUOTE_MAPPER, tenantId, quoteId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("报价单不存在：" + quoteId));
        if (!"APPROVED".equals(quote.status()) || !quote.latest()) {
            throw CrmSupport.conflict("只有最新且已审批的报价单可以转销售订单");
        }
        return quote;
    }

    private ContractRow requireOrderableContract(String tenantId, String contractId) {
        ContractRow contract = jdbc.query(
                        "SELECT * FROM crm_sales_contract WHERE tenant_id = ? AND id = ?",
                        CrmRepository.CONTRACT_MAPPER, tenantId, contractId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("销售合同不存在：" + contractId));
        if (!List.of("SIGNED", "PERFORMING", "COMPLETED").contains(contract.status())) {
            throw CrmSupport.conflict("只有已签署合同可以转销售订单，当前状态："
                    + CrmSupport.contractStatusLabel(contract.status()));
        }
        return contract;
    }

    private List<PreparedLine> prepareLinesFromQuote(String tenantId, QuoteRow quote) {
        List<QuoteLineRow> quoteLines = jdbc.query("""
                        SELECT * FROM crm_quote_line
                        WHERE tenant_id = ? AND quote_id = ? ORDER BY line_no
                        """, CrmRepository.QUOTE_LINE_MAPPER, tenantId, quote.id());
        List<PreparedLine> prepared = new ArrayList<>();
        int lineNo = 1;
        for (QuoteLineRow line : quoteLines) {
            prepared.add(new PreparedLine(lineNo++, line.productCode(), line.productName(),
                    line.spec(), line.unit(), CrmSupport.qty(line.quantity()), line.listPrice(),
                    line.unitPrice(), CrmSupport.amount(line.amount()), line.remark()));
        }
        if (prepared.isEmpty()) {
            prepared.add(new PreparedLine(1, "PRD-QUOTE-" + quote.quoteNo(),
                    quote.name(), null, "项", new BigDecimal("1.0000"),
                    CrmSupport.amount(quote.totalAmount()), CrmSupport.amount(quote.totalAmount()),
                    CrmSupport.amount(quote.totalAmount()), "由报价金额生成"));
        }
        return prepared;
    }

    private PreparedLine singleContractLine(ContractRow contract) {
        BigDecimal amount = CrmSupport.amount(contract.amount());
        return new PreparedLine(1, "PRD-CONTRACT-" + contract.contractNo(), contract.name(), null,
                "项", new BigDecimal("1.0000"), amount, amount, amount, "由合同金额生成");
    }

    private List<PreparedLine> prepareLines(List<OrderLineInput> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            throw ApiException.badRequest("订单至少包含一行明细");
        }
        List<PreparedLine> prepared = new ArrayList<>();
        int lineNo = 1;
        for (OrderLineInput input : inputs) {
            BigDecimal quantity = CrmSupport.qty(input.quantity());
            if (quantity.signum() <= 0) {
                throw ApiException.badRequest("订单数量必须大于 0");
            }
            BigDecimal unitPrice = CrmSupport.unitPrice(input.unitPrice(), "单价");
            prepared.add(new PreparedLine(lineNo++,
                    CrmSupport.requireText(input.productCode(), "产品编码"),
                    CrmSupport.requireText(input.productName(), "产品名称"),
                    CrmSupport.trimToNull(input.spec()),
                    input.unit() == null || input.unit().isBlank() ? "项" : input.unit().trim(),
                    quantity, CrmSupport.unitPrice(input.listPrice(), "标准价"), unitPrice,
                    CrmSupport.money(quantity, unitPrice), CrmSupport.trimToNull(input.remark())));
        }
        return prepared;
    }

    private BigDecimal sumLines(List<PreparedLine> lines) {
        BigDecimal total = CrmSupport.ZERO_AMOUNT;
        for (PreparedLine line : lines) {
            total = total.add(line.amount());
        }
        return CrmSupport.amount(total);
    }

    private BigDecimal discount(BigDecimal value, BigDecimal subtotal) {
        BigDecimal resolved = CrmSupport.amount(value);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest("折扣金额不能为负数");
        }
        if (resolved.compareTo(CrmSupport.amount(subtotal)) > 0) {
            throw ApiException.badRequest("折扣金额不能超过订单金额");
        }
        return resolved;
    }

    private void insertLines(String tenantId, String orderId, List<PreparedLine> lines,
                             Timestamp now) {
        for (PreparedLine line : lines) {
            jdbc.update("""
                    INSERT INTO crm_sales_order_line (id, tenant_id, order_id, line_no, product_code,
                        product_name, spec, unit, quantity, list_price, unit_price, amount,
                        allocated_quantity, warehouse_id, warehouse_name, shipped_quantity,
                        received_quantity, returned_quantity, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0.0000, NULL, NULL, 0.0000, 0.0000,
                        0.0000, ?, ?)
                    """, CrmSupport.id("sol"), tenantId, orderId, line.lineNo(), line.productCode(),
                    line.productName(), line.spec(), line.unit(), line.quantity(), line.listPrice(),
                    line.unitPrice(), line.amount(), line.remark(), now);
        }
    }

    private void allocateLine(String tenantId, String lineId, BigDecimal quantity,
                              String warehouseId, String warehouseName) {
        jdbc.update("""
                UPDATE crm_sales_order_line SET allocated_quantity = allocated_quantity + ?,
                    warehouse_id = ?, warehouse_name = ?
                WHERE tenant_id = ? AND id = ?
                """, quantity, warehouseId, warehouseName, tenantId, lineId);
    }

    private OrderLineRow requireLine(List<OrderLineRow> lines, String lineId) {
        String required = CrmSupport.requireText(lineId, "订单行");
        return lines.stream().filter(line -> line.id().equals(required)).findFirst()
                .orElseThrow(() -> ApiException.badRequest("订单行不存在：" + lineId));
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "CONFIRMED", "ALLOCATED", "SHIPPED", "RECEIVED",
                "CLOSED", "CANCELLED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM crm_sales_order WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private Order toOrder(OrderRow row, List<OrderLineRow> lineRows,
                          List<ShipmentRow> shipmentRows, List<ReturnRow> returnRows,
                          List<PaymentRow> paymentRows, List<InvoiceRow> invoiceRows) {
        String tenantId = CrmSupport.requireTenant();
        List<OrderLine> lines = lineRows == null ? null : lineRows.stream()
                .map(this::toLine).toList();
        List<OrderShipment> shipmentViews = shipmentRows == null ? null : shipmentRows.stream()
                .map(shipment -> toShipment(tenantId, shipment)).toList();
        List<OrderReturn> returnViews = returnRows == null ? null : returnRows.stream()
                .map(ret -> toReturn(tenantId, ret)).toList();
        List<OrderPayment> paymentViews = paymentRows == null ? null : paymentRows.stream()
                .map(this::toPayment).toList();
        List<OrderInvoice> invoiceViews = invoiceRows == null ? null : invoiceRows.stream()
                .map(this::toInvoice).toList();
        return new Order(row.id(), row.orderNo(), row.name(), row.sourceType(),
                CrmSupport.orderSourceLabel(row.sourceType()), row.quoteId(), row.contractId(),
                row.accountId(), row.accountName(), CrmSupport.dateText(row.orderDate()),
                row.currency(), CrmSupport.amount(row.subtotalAmount()),
                CrmSupport.amount(row.discountAmount()), CrmSupport.amount(row.totalAmount()),
                row.status(), CrmSupport.orderStatusLabel(row.status()), row.paymentStatus(),
                CrmSupport.paymentStatusLabel(row.paymentStatus()),
                CrmSupport.amount(row.paidAmount()), CrmSupport.amount(row.invoicedAmount()),
                row.invoiceStatus(), CrmSupport.invoiceStatusLabel(row.invoiceStatus()),
                row.ownerId(), row.ownerName(), CrmSupport.iso(row.confirmedAt()),
                row.confirmedBy(), CrmSupport.iso(row.allocatedAt()),
                CrmSupport.iso(row.shippedAt()), CrmSupport.iso(row.receivedAt()),
                CrmSupport.iso(row.closedAt()), row.cancelReason(), row.remark(), lines,
                shipmentViews, returnViews, paymentViews, invoiceViews,
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private OrderLine toLine(OrderLineRow row) {
        return new OrderLine(row.id(), row.lineNo(), row.productCode(), row.productName(),
                row.spec(), row.unit(), CrmSupport.qty(row.quantity()),
                CrmSupport.unitPriceValue(row.listPrice()), CrmSupport.unitPriceValue(row.unitPrice()),
                CrmSupport.amount(row.amount()), CrmSupport.qty(row.allocatedQuantity()),
                row.warehouseId(), row.warehouseName(), CrmSupport.qty(row.shippedQuantity()),
                CrmSupport.qty(row.receivedQuantity()), CrmSupport.qty(row.returnedQuantity()),
                row.remark());
    }

    private OrderShipment toShipment(String tenantId, ShipmentRow row) {
        List<OrderShipmentLine> lines = shipmentLines(tenantId, row.id()).stream()
                .map(line -> new OrderShipmentLine(line.id(), line.orderLineId(),
                        line.productCode(), line.productName(), CrmSupport.qty(line.quantity())))
                .toList();
        return new OrderShipment(row.id(), row.shipmentNo(), row.orderId(), row.status(),
                CrmSupport.shipmentStatusLabel(row.status()), row.warehouseId(),
                row.warehouseName(), row.carrier(), row.trackingNo(),
                CrmSupport.iso(row.shippedAt()), row.shippedBy(),
                CrmSupport.iso(row.receivedAt()), row.receivedBy(), row.receiverName(),
                row.remark(), lines);
    }

    private OrderReturn toReturn(String tenantId, ReturnRow row) {
        List<OrderReturnLine> lines = returnLines(tenantId, row.id()).stream()
                .map(line -> new OrderReturnLine(line.id(), line.orderLineId(),
                        line.productCode(), line.productName(), CrmSupport.qty(line.quantity()),
                        CrmSupport.amount(line.amount())))
                .toList();
        return new OrderReturn(row.id(), row.returnNo(), row.orderId(), row.shipmentId(),
                row.reason(), row.status(), CrmSupport.returnStatusLabel(row.status()),
                CrmSupport.qty(row.quantity()), CrmSupport.amount(row.amount()),
                CrmSupport.iso(row.createdAt()), lines);
    }

    private OrderPayment toPayment(PaymentRow row) {
        return new OrderPayment(row.id(), row.paymentNo(), CrmSupport.amount(row.amount()),
                CrmSupport.iso(row.paidAt()), row.method(), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private OrderInvoice toInvoice(InvoiceRow row) {
        return new OrderInvoice(row.id(), row.invoiceNo(), CrmSupport.dateText(row.invoiceDate()),
                CrmSupport.amount(row.amount()), row.status(), row.sourceSystem(), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_sales_order",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedLine(int lineNo, String productCode, String productName, String spec,
                                String unit, BigDecimal quantity, BigDecimal listPrice,
                                BigDecimal unitPrice, BigDecimal amount, String remark) {
    }

    private record PreparedShipLine(OrderLineRow line, BigDecimal quantity) {
    }

    private record PreparedReturnLine(OrderLineRow line, BigDecimal quantity, BigDecimal amount) {
    }

    /** 发票状态取值：ISSUED / VOID。 */
    private static final class SetHolder {
        private static final java.util.Set<String> ORDER_INVOICE_STATUSES =
                java.util.Set.of("ISSUED", "VOID");

        private SetHolder() {
        }
    }
}

package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.crm.dao.CrmRetailRepository;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.ChannelRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.FulfillmentLineRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.FulfillmentRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.OmniLineRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.OmniOrderRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.PickupRow;
import com.fenglin.cloud.crm.dao.CrmRetailRepository.SplitRow;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.Channel;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.ChannelRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.FulfillRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniFulfillment;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniFulfillmentLine;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniOrder;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniOrderLine;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniOrderRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniPickup;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniRouteRequest;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniSplit;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniSplitInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniSplitLineInput;
import com.fenglin.cloud.crm.dto.CrmRetailDtos.OmniSplitRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 全渠道订单中心：渠道接入、门店路由、拆单、锁库履约与自提核销。
 *
 * <p>外部订单以 {@code channel_code + external_order_no} 为幂等键，重复推送返回原单。
 * 路由/拆单时按门店可用库存条件 UPDATE 锁库，任一行不足整单回滚，避免线上线下的超卖。
 * 发货与自提核销把预留库存转为已售；全部行履约后订单置 FULFILLED 并只投递一次事件。</p>
 */
@Service
public class CrmRetailOmniService {

    private final JdbcTemplate jdbc;
    private final CrmRetailInventoryService inventoryService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmRetailOmniService(JdbcTemplate jdbc, CrmRetailInventoryService inventoryService,
                                DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.inventoryService = inventoryService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 渠道

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public List<Channel> channels() {
        String tenantId = CrmSupport.requireTenant();
        return jdbc.query("""
                SELECT id, tenant_id, channel_code, channel_name, channel_type, status, remark, created_at,
                       updated_at FROM crm_omni_channel WHERE tenant_id = ? ORDER BY channel_code
                """, CrmRetailRepository.CHANNEL_MAPPER, tenantId).stream()
                .map(this::toChannel).toList();
    }

    /**
     * 创建渠道，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 渠道
     */
    @Transactional
    public Channel createChannel(ChannelRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("渠道请求不能为空");
        }
        String channelCode = CrmSupport.requireText(request.channelCode(), "渠道编码");
        String name = CrmSupport.requireText(request.channelName(), "渠道名称");
        String type = CrmSupport.enumValue(request.channelType(),
                CrmRetailSupport.OMNI_CHANNEL_TYPES, "渠道类型", null);
        String status = CrmSupport.enumValue(request.status(), CrmRetailSupport.STORE_STATUSES,
                "渠道状态", "ACTIVE");
        Integer duplicate = jdbc.queryForObject("""
                SELECT COUNT(*) FROM crm_omni_channel WHERE tenant_id = ? AND channel_code = ?
                """, Integer.class, tenantId, channelCode);
        if (duplicate != null && duplicate > 0) {
            throw CrmSupport.conflict("渠道编码已存在：" + channelCode);
        }
        Timestamp now = Timestamp.from(Instant.now());
        String channelId = CrmSupport.id("ch");
        jdbc.update("""
                INSERT INTO crm_omni_channel (id, tenant_id, channel_code, channel_name,
                    channel_type, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, channelId, tenantId, channelCode, name, type, status,
                CrmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "CRM_OMNI_CHANNEL_CREATE", channelId, "新增全渠道 " + channelCode);
        return channels().stream().filter(row -> row.id().equals(channelId)).findFirst().orElseThrow();
    }

    // ---------------------------------------------------------------- 订单查询与接入

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<OmniOrder> orders(String keyword, String status) {
        String tenantId = CrmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, omni_no, external_order_no, channel_id, "
                + "channel_code, channel_type, store_id, status, member_id, member_name, receiver_name, "
                + "receiver_phone, receiver_address, subtotal_amount, discount_amount, total_amount, currency, "
                + "pickup_required, pickup_code, remark, created_by, created_at, "
                + "updated_at FROM crm_omni_order WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(omni_no) LIKE ? OR LOWER(external_order_no) LIKE ?"
                    + " OR LOWER(receiver_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(CrmSupport.enumValue(status, CrmRetailSupport.OMNI_STATUSES, "订单状态", null));
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), CrmRetailRepository.OMNI_ORDER_MAPPER, args.toArray())
                .stream().map(row -> detail(tenantId, row)).toList();
    }

    /**
     * 处理订单，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public OmniOrder order(String orderId) {
        String tenantId = CrmSupport.requireTenant();
        return detail(tenantId, requireOrder(tenantId, orderId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OmniOrder accept(OmniOrderRequest request) {
        String tenantId = CrmSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("全渠道订单请求不能为空");
        }
        String channelCode = CrmSupport.requireText(request.channelCode(), "渠道编码");
        String externalNo = CrmSupport.requireText(request.externalOrderNo(), "外部订单号");
        ChannelRow channel = requireChannel(tenantId, channelCode);
        if (!"ACTIVE".equals(channel.status())) {
            throw CrmSupport.conflict("渠道已停用，不能接入订单：" + channelCode);
        }
        List<OmniOrderRow> existing = jdbc.query("""
                SELECT id, tenant_id, omni_no, external_order_no, channel_id, channel_code, channel_type, store_id,
                       status, member_id, member_name, receiver_name, receiver_phone, receiver_address,
                       subtotal_amount, discount_amount, total_amount, currency, pickup_required, pickup_code,
                       remark, created_by, created_at,
                       updated_at FROM crm_omni_order WHERE tenant_id = ? AND channel_code = ?
                    AND external_order_no = ?
                """, CrmRetailRepository.OMNI_ORDER_MAPPER, tenantId, channelCode, externalNo);
        if (!existing.isEmpty()) {
            return detail(tenantId, existing.get(0));
        }
        if (request.lines() == null || request.lines().isEmpty()) {
            throw ApiException.badRequest("全渠道订单至少包含一行明细");
        }
        String preferredStore = CrmSupport.trimToNull(request.storeId());
        if (preferredStore != null) {
            requireStore(tenantId, preferredStore);
        }
        BigDecimal subtotal = BigDecimal.ZERO;
        for (OmniLineInput line : request.lines()) {
            CrmSupport.requireText(line.skuCode(), "SKU");
            subtotal = subtotal.add(CrmSupport.money(
                    CrmRetailSupport.positiveQty(line.quantity(), "数量"),
                    CrmSupport.unitPrice(line.unitPrice(), "单价")));
        }
        subtotal = CrmSupport.amount(subtotal);
        boolean pickupRequired = Boolean.TRUE.equals(request.pickupRequired());
        String pickupCode = pickupRequired ? nextPickupCode(tenantId) : null;
        Timestamp now = Timestamp.from(Instant.now());
        String orderId = CrmSupport.id("omni");
        String omniNo = CrmRetailSupport.nextNo(jdbc, tenantId, "crm_omni_order", "omni_no", "OM");
        jdbc.update("""
                INSERT INTO crm_omni_order (id, tenant_id, omni_no, external_order_no, channel_id,
                    channel_code, channel_type, store_id, status, member_id, member_name,
                    receiver_name, receiver_phone, receiver_address, subtotal_amount,
                    discount_amount, total_amount, currency, pickup_required, pickup_code, remark,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACCEPTED', ?, ?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?, ?,
                    ?, ?)
                """, orderId, tenantId, omniNo, externalNo, channel.id(), channel.channelCode(),
                channel.channelType(), preferredStore, CrmSupport.trimToNull(request.memberId()),
                CrmSupport.trimToNull(request.memberName()),
                CrmSupport.trimToNull(request.receiverName()),
                CrmSupport.trimToNull(request.receiverPhone()),
                CrmSupport.trimToNull(request.receiverAddress()), subtotal, subtotal,
                CrmSupport.CURRENCY, pickupRequired, pickupCode,
                CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        for (int i = 0; i < request.lines().size(); i++) {
            OmniLineInput line = request.lines().get(i);
            BigDecimal quantity = CrmRetailSupport.positiveQty(line.quantity(), "数量");
            BigDecimal unitPrice = CrmSupport.unitPrice(line.unitPrice(), "单价");
            jdbc.update("""
                    INSERT INTO crm_omni_order_line (id, tenant_id, omni_order_id, line_no,
                        sku_code, sku_name, quantity, unit_price, amount, fulfilled_quantity,
                        remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
                    """, CrmSupport.id("omnil"), tenantId, orderId, i + 1,
                    line.skuCode().trim(), CrmSupport.trimToNull(line.skuName()) == null
                            ? line.skuCode().trim() : line.skuName().trim(),
                    quantity, unitPrice, CrmSupport.money(quantity, unitPrice),
                    CrmSupport.trimToNull(line.remark()), now);
        }
        if (pickupRequired) {
            jdbc.update("""
                    INSERT INTO crm_omni_pickup (id, tenant_id, order_id, pickup_code, status,
                        verified_at, verified_by, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, 'PENDING', NULL, NULL, ?, ?, ?)
                    """, CrmSupport.id("pick"), tenantId, orderId, pickupCode,
                    CrmSupport.trimToNull(request.remark()), now, now);
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", orderId);
        payload.put("omniNo", omniNo);
        payload.put("tenantId", tenantId);
        payload.put("externalOrderNo", externalNo);
        payload.put("channelCode", channelCode);
        payload.put("channelType", channel.channelType());
        payload.put("totalAmount", subtotal);
        payload.put("currency", CrmSupport.CURRENCY);
        payload.put("pickupRequired", pickupRequired);
        payload.put("pickupCode", pickupCode);
        eventPublisher.publish(CrmTopics.OMNI_ORDER_ACCEPTED, CrmTopics.OMNI_ORDER_ACCEPTED,
                payload);
        audit(tenantId, "CRM_OMNI_ORDER_ACCEPT", orderId, "接入全渠道订单 " + omniNo);
        return detail(tenantId, requireOrder(tenantId, orderId));
    }

    // ---------------------------------------------------------------- 路由与拆单

    /**
     * 处理路由，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 路由
     */
    @Transactional
    public OmniOrder route(String orderId, OmniRouteRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OmniOrderRow order = requireOrder(tenantId, orderId);
        if (!"ACCEPTED".equals(order.status())) {
            throw CrmSupport.conflict("只有已接入订单可以路由，当前状态："
                    + CrmRetailSupport.omniStatusLabel(order.status()));
        }
        List<OmniLineRow> lines = lines(tenantId, order.id());
        String preferred = request == null ? null : CrmSupport.trimToNull(request.storeId());
        if (preferred == null && order.storeId() != null) {
            preferred = order.storeId();
        }
        String storeId = inventoryService.selectFulfillmentStore(tenantId, preferred,
                toInputs(lines));
        String storeName = requireStoreName(tenantId, storeId);
        reserveAll(tenantId, storeId, lines);
        Timestamp now = Timestamp.from(Instant.now());
        String splitId = createSplitFromOrderLines(tenantId, order.id(), storeId, storeName,
                lines, now);
        String fulfillmentId = createFulfillmentFromOrderLines(tenantId, order.id(), splitId,
                storeId, storeName, order.pickupRequired() ? "PICKUP" : "SHIP", lines, now);
        jdbc.update("""
                UPDATE crm_omni_order SET status = 'ROUTED', store_id = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACCEPTED'
                """, storeId, now, tenantId, order.id());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", order.id());
        payload.put("omniNo", order.omniNo());
        payload.put("tenantId", tenantId);
        payload.put("storeId", storeId);
        payload.put("splitId", splitId);
        payload.put("fulfillmentId", fulfillmentId);
        payload.put("splitCount", 1);
        eventPublisher.publish(CrmTopics.OMNI_ORDER_ROUTED, CrmTopics.OMNI_ORDER_ROUTED, payload);
        audit(tenantId, "CRM_OMNI_ORDER_ROUTE", order.id(),
                "全渠道订单 " + order.omniNo() + " 路由至门店 " + storeId);
        return detail(tenantId, requireOrder(tenantId, order.id()));
    }

    /**
     * 拆分相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OmniOrder split(String orderId, OmniSplitRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OmniOrderRow order = requireOrder(tenantId, orderId);
        if (!"ACCEPTED".equals(order.status())) {
            throw CrmSupport.conflict("只有已接入且未路由的订单可以拆单，当前状态："
                    + CrmRetailSupport.omniStatusLabel(order.status()));
        }
        if (request == null || request.splits() == null || request.splits().isEmpty()) {
            throw ApiException.badRequest("拆单至少包含一个履约分组");
        }
        List<OmniLineRow> orderLines = lines(tenantId, order.id());
        Map<String, BigDecimal> remaining = new LinkedHashMap<>();
        orderLines.forEach(line -> remaining.put(line.id(), CrmSupport.qty(line.quantity())
                .subtract(CrmSupport.qty(line.fulfilledQuantity()))));
        Set<String> stores = new LinkedHashSet<>();
        List<PreparedSplit> prepared = new ArrayList<>();
        for (OmniSplitInput input : request.splits()) {
            String storeId = CrmSupport.requireText(input.storeId(), "履约门店");
            if (!stores.add(storeId)) {
                throw ApiException.badRequest("同一门店不能重复拆单：" + storeId);
            }
            if (input.lines() == null || input.lines().isEmpty()) {
                throw ApiException.badRequest("拆单分组至少包含一行明细");
            }
            List<PreparedSplitLine> splitLines = new ArrayList<>();
            for (OmniSplitLineInput lineInput : input.lines()) {
                OmniLineRow line = orderLines.stream()
                        .filter(row -> row.id().equals(lineInput.orderLineId())).findFirst()
                        .orElseThrow(() -> ApiException.badRequest("订单行不存在："
                                + lineInput.orderLineId()));
                BigDecimal quantity = CrmRetailSupport.positiveQty(lineInput.quantity(), "拆单数量");
                BigDecimal available = remaining.get(line.id());
                if (quantity.compareTo(available) > 0) {
                    throw ApiException.badRequest("拆单数量超过订单行可履约数量：" + line.skuName());
                }
                remaining.put(line.id(), available.subtract(quantity));
                splitLines.add(new PreparedSplitLine(line, quantity));
            }
            prepared.add(new PreparedSplit(storeId, splitLines));
        }
        Timestamp now = Timestamp.from(Instant.now());
        List<String> splitIds = new ArrayList<>();
        List<String> fulfillmentIds = new ArrayList<>();
        for (PreparedSplit split : prepared) {
            String storeName = requireStoreName(tenantId, split.storeId());
            reservePrepared(tenantId, split.storeId(), split.lines());
            String splitId = createSplitForPrepared(tenantId, order.id(), split.storeId(), storeName,
                    split.lines(), now);
            String fulfillmentId = createFulfillmentForPrepared(tenantId, order.id(), splitId,
                    split.storeId(), storeName, order.pickupRequired() ? "PICKUP" : "SHIP",
                    split.lines(), now);
            splitIds.add(splitId);
            fulfillmentIds.add(fulfillmentId);
        }
        jdbc.update("""
                UPDATE crm_omni_order SET status = 'SPLIT', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'ACCEPTED'
                """, now, tenantId, order.id());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", order.id());
        payload.put("omniNo", order.omniNo());
        payload.put("tenantId", tenantId);
        payload.put("splitIds", splitIds);
        payload.put("fulfillmentIds", fulfillmentIds);
        payload.put("splitCount", splitIds.size());
        eventPublisher.publish(CrmTopics.OMNI_ORDER_ROUTED, CrmTopics.OMNI_ORDER_ROUTED, payload);
        audit(tenantId, "CRM_OMNI_ORDER_SPLIT", order.id(),
                "全渠道订单 " + order.omniNo() + " 拆为 " + splitIds.size() + " 个履约分组");
        return detail(tenantId, requireOrder(tenantId, order.id()));
    }

    // ---------------------------------------------------------------- 履约与自提

    /**
     * 处理相关数据，入参依次为fulfillmentId 入参、请求体。
     *
     * @param fulfillmentId fulfillmentId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public OmniOrder ship(String fulfillmentId, FulfillRequest request) {
        String tenantId = CrmSupport.requireTenant();
        FulfillmentRow fulfillment = requireFulfillment(tenantId, fulfillmentId);
        if ("PICKUP".equals(fulfillment.type())) {
            throw CrmSupport.conflict("自提履约请使用备货与核销接口");
        }
        if (!"RESERVED".equals(fulfillment.status())) {
            throw CrmSupport.conflict("履约单不是待发货状态，当前状态："
                    + CrmRetailSupport.fulfillmentStatusLabel(fulfillment.status()));
        }
        List<FulfillmentLineRow> lines = fulfillmentLines(tenantId, fulfillment.id());
        for (FulfillmentLineRow line : lines) {
            inventoryService.commitReservation(tenantId, fulfillment.storeId(), line.skuCode(),
                    line.quantity(), line.skuCode());
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_omni_fulfillment SET status = 'SHIPPED', carrier = ?, tracking_no = ?,
                    fulfilled_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, request == null ? null : CrmSupport.trimToNull(request.carrier()),
                request == null ? null : CrmSupport.trimToNull(request.trackingNo()), now, now,
                tenantId, fulfillment.id());
        addFulfilledQuantities(tenantId, lines);
        boolean completed = refreshOrder(tenantId, fulfillment.orderId(), now);
        audit(tenantId, "CRM_OMNI_FULFILLMENT_SHIP", fulfillment.id(),
                "履约单 " + fulfillment.fulfillmentNo() + " 发货");
        return detail(tenantId, requireOrder(tenantId, fulfillment.orderId()));
    }

    /**
     * 处理相关数据，入参依次为fulfillmentId 入参。
     *
     * @param fulfillmentId fulfillmentId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public OmniOrder readyPickup(String fulfillmentId) {
        String tenantId = CrmSupport.requireTenant();
        FulfillmentRow fulfillment = requireFulfillment(tenantId, fulfillmentId);
        if (!"PICKUP".equals(fulfillment.type())) {
            throw CrmSupport.conflict("只有自提履约单可以备货");
        }
        if (!"RESERVED".equals(fulfillment.status())) {
            throw CrmSupport.conflict("履约单不是待备货状态，当前状态："
                    + CrmRetailSupport.fulfillmentStatusLabel(fulfillment.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE crm_omni_fulfillment SET status = 'READY', updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, fulfillment.id());
        audit(tenantId, "CRM_OMNI_PICKUP_READY", fulfillment.id(),
                "自提履约单 " + fulfillment.fulfillmentNo() + " 已备货");
        return detail(tenantId, requireOrder(tenantId, fulfillment.orderId()));
    }

    /**
     * 核验相关数据，入参依次为编码。
     *
     * @param pickupCode 编码
     *
     * @return 相关数据
     */
    @Transactional
    public OmniOrder verifyPickup(String pickupCode) {
        String tenantId = CrmSupport.requireTenant();
        PickupRow pickup = requirePickup(tenantId, pickupCode);
        if ("VERIFIED".equals(pickup.status())) {
            return detail(tenantId, requireOrder(tenantId, pickup.orderId()));
        }
        OmniOrderRow order = requireOrder(tenantId, pickup.orderId());
        if ("CANCELLED".equals(order.status())) {
            throw CrmSupport.conflict("订单已取消，不能核销");
        }
        List<FulfillmentRow> fulfillments = jdbc.query("""
                SELECT id, tenant_id, order_id, split_id, fulfillment_no, store_id, store_name, type, status,
                       carrier, tracking_no, fulfilled_at, created_at,
                       updated_at FROM crm_omni_fulfillment WHERE tenant_id = ? AND order_id = ?
                    AND type = 'PICKUP' AND status IN ('RESERVED', 'READY')
                """, CrmRetailRepository.FULFILLMENT_MAPPER, tenantId, order.id());
        if (fulfillments.isEmpty()) {
            throw CrmSupport.conflict("自提订单尚未生成待核销的履约单");
        }
        Timestamp now = Timestamp.from(Instant.now());
        for (FulfillmentRow fulfillment : fulfillments) {
            List<FulfillmentLineRow> lines = fulfillmentLines(tenantId, fulfillment.id());
            for (FulfillmentLineRow line : lines) {
                inventoryService.commitReservation(tenantId, fulfillment.storeId(),
                        line.skuCode(), line.quantity(), line.skuCode());
            }
            jdbc.update("""
                    UPDATE crm_omni_fulfillment SET status = 'FULFILLED', fulfilled_at = ?,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, now, now, tenantId, fulfillment.id());
            addFulfilledQuantities(tenantId, lines);
        }
        jdbc.update("""
                UPDATE crm_omni_pickup SET status = 'VERIFIED', verified_at = ?, verified_by = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, now, CrmSupport.operatorId(), now, tenantId, pickup.id());
        boolean completed = refreshOrder(tenantId, order.id(), now);
        if (!completed) {
            jdbc.update("""
                    UPDATE crm_omni_order SET status = 'FULFILLING', updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, order.id());
        }
        audit(tenantId, "CRM_OMNI_PICKUP_VERIFY", pickup.id(),
                "自提核销 " + pickup.pickupCode());
        return detail(tenantId, requireOrder(tenantId, order.id()));
    }

    // ---------------------------------------------------------------- 内部工具

    private List<OmniLineInput> toInputs(List<OmniLineRow> lines) {
        return lines.stream().map(line -> new OmniLineInput(line.skuCode(), line.skuName(),
                line.quantity(), line.unitPrice(), line.remark())).toList();
    }

    private void reserveAll(String tenantId, String storeId, List<OmniLineRow> lines) {
        for (OmniLineRow line : lines) {
            inventoryService.reserve(tenantId, storeId, line.skuCode(), line.quantity(),
                    line.skuName());
        }
    }

    private void reservePrepared(String tenantId, String storeId, List<PreparedSplitLine> lines) {
        for (PreparedSplitLine line : lines) {
            inventoryService.reserve(tenantId, storeId, line.line().skuCode(), line.quantity(),
                    line.line().skuName());
        }
    }

    private String createSplitFromOrderLines(String tenantId, String orderId, String storeId,
                                             String storeName, List<OmniLineRow> lines,
                                             Timestamp now) {
        BigDecimal total = lines.stream().map(line -> CrmSupport.money(line.quantity(),
                line.unitPrice())).reduce(BigDecimal.ZERO, BigDecimal::add);
        String splitId = CrmSupport.id("osp");
        jdbc.update("""
                INSERT INTO crm_omni_split (id, tenant_id, order_id, split_no, store_id, store_name,
                    status, total_amount, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'RESERVED', ?, ?, ?)
                """, splitId, tenantId, orderId,
                CrmRetailSupport.nextNo(jdbc, tenantId, "crm_omni_split", "split_no", "SP"),
                storeId, storeName, CrmSupport.amount(total), now, now);
        return splitId;
    }

    private String createSplitForPrepared(String tenantId, String orderId, String storeId,
                                          String storeName, List<PreparedSplitLine> lines,
                                          Timestamp now) {
        BigDecimal total = lines.stream().map(line -> CrmSupport.money(line.quantity(),
                line.line().unitPrice())).reduce(BigDecimal.ZERO, BigDecimal::add);
        String splitId = CrmSupport.id("osp");
        jdbc.update("""
                INSERT INTO crm_omni_split (id, tenant_id, order_id, split_no, store_id, store_name,
                    status, total_amount, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'RESERVED', ?, ?, ?)
                """, splitId, tenantId, orderId,
                CrmRetailSupport.nextNo(jdbc, tenantId, "crm_omni_split", "split_no", "SP"),
                storeId, storeName, CrmSupport.amount(total), now, now);
        return splitId;
    }

    private String createFulfillmentFromOrderLines(String tenantId, String orderId, String splitId,
                                                   String storeId, String storeName, String type,
                                                   List<OmniLineRow> lines, Timestamp now) {
        String fulfillmentId = CrmSupport.id("of");
        jdbc.update("""
                INSERT INTO crm_omni_fulfillment (id, tenant_id, order_id, split_id,
                    fulfillment_no, store_id, store_name, type, status, carrier, tracking_no,
                    fulfilled_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RESERVED', NULL, NULL, NULL, ?, ?)
                """, fulfillmentId, tenantId, orderId, splitId,
                CrmRetailSupport.nextNo(jdbc, tenantId, "crm_omni_fulfillment", "fulfillment_no",
                        "FF"), storeId, storeName, type, now, now);
        for (OmniLineRow line : lines) {
            jdbc.update("""
                    INSERT INTO crm_omni_fulfillment_line (id, tenant_id, fulfillment_id,
                        order_line_id, sku_code, quantity, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("ofl"), tenantId, fulfillmentId, line.id(), line.skuCode(),
                    line.quantity(), now);
        }
        return fulfillmentId;
    }

    private String createFulfillmentForPrepared(String tenantId, String orderId, String splitId,
                                                String storeId, String storeName, String type,
                                                List<PreparedSplitLine> lines, Timestamp now) {
        String fulfillmentId = CrmSupport.id("of");
        jdbc.update("""
                INSERT INTO crm_omni_fulfillment (id, tenant_id, order_id, split_id,
                    fulfillment_no, store_id, store_name, type, status, carrier, tracking_no,
                    fulfilled_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RESERVED', NULL, NULL, NULL, ?, ?)
                """, fulfillmentId, tenantId, orderId, splitId,
                CrmRetailSupport.nextNo(jdbc, tenantId, "crm_omni_fulfillment", "fulfillment_no",
                        "FF"), storeId, storeName, type, now, now);
        for (PreparedSplitLine line : lines) {
            jdbc.update("""
                    INSERT INTO crm_omni_fulfillment_line (id, tenant_id, fulfillment_id,
                        order_line_id, sku_code, quantity, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, CrmSupport.id("ofl"), tenantId, fulfillmentId, line.line().id(),
                    line.line().skuCode(), line.quantity(), now);
        }
        return fulfillmentId;
    }

    private void addFulfilledQuantities(String tenantId, List<FulfillmentLineRow> lines) {
        for (FulfillmentLineRow line : lines) {
            jdbc.update("""
                    UPDATE crm_omni_order_line SET fulfilled_quantity = fulfilled_quantity + ?
                    WHERE tenant_id = ? AND id = ?
                    """, line.quantity(), tenantId, line.orderLineId());
        }
    }

    /** 刷新拆单与订单履约状态；当订单首次全量履约时投递事件。返回订单是否已全部履约。 */
    private boolean refreshOrder(String tenantId, String orderId, Timestamp now) {
        OmniOrderRow order = requireOrder(tenantId, orderId);
        List<OmniLineRow> lines = lines(tenantId, orderId);
        boolean allFulfilled = lines.stream().allMatch(line -> CrmSupport.qty(
                line.fulfilledQuantity()).compareTo(CrmSupport.qty(line.quantity())) >= 0);
        String status = allFulfilled ? "FULFILLED" : "FULFILLING";
        if (!status.equals(order.status())) {
            jdbc.update("""
                    UPDATE crm_omni_order SET status = ?, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, status, now, tenantId, orderId);
        }
        List<SplitRow> splits = jdbc.query("""
                SELECT id, tenant_id, order_id, split_no, store_id, store_name, status, total_amount, created_at,
                       updated_at FROM crm_omni_split WHERE tenant_id = ? AND order_id = ?
                """, CrmRetailRepository.SPLIT_MAPPER, tenantId, orderId);
        for (SplitRow split : splits) {
            Integer pending = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM crm_omni_fulfillment WHERE tenant_id = ? AND split_id = ?
                        AND status NOT IN ('SHIPPED', 'FULFILLED', 'CANCELLED')
                    """, Integer.class, tenantId, split.id());
            if (pending != null && pending == 0) {
                jdbc.update("""
                        UPDATE crm_omni_split SET status = 'FULFILLED', updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, tenantId, split.id());
            }
        }
        if (allFulfilled && !"FULFILLED".equals(order.status())) {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("orderId", order.id());
            payload.put("omniNo", order.omniNo());
            payload.put("tenantId", tenantId);
            payload.put("channelCode", order.channelCode());
            payload.put("totalAmount", CrmSupport.amount(order.totalAmount()));
            payload.put("currency", order.currency());
            payload.put("fulfilledAt", now.toInstant().toString());
            eventPublisher.publish(CrmTopics.OMNI_ORDER_FULFILLED,
                    CrmTopics.OMNI_ORDER_FULFILLED, payload);
        }
        return allFulfilled;
    }

    private OmniOrder detail(String tenantId, OmniOrderRow row) {
        List<OmniOrderLine> lines = lines(tenantId, row.id()).stream()
                .map(line -> new OmniOrderLine(line.id(), line.lineNo(), line.skuCode(),
                        line.skuName(), CrmSupport.qty(line.quantity()),
                        CrmSupport.qty(line.unitPrice()), CrmSupport.amount(line.amount()),
                        CrmSupport.qty(line.fulfilledQuantity()), line.remark()))
                .toList();
        List<SplitRow> splitRows = jdbc.query("""
                SELECT id, tenant_id, order_id, split_no, store_id, store_name, status, total_amount, created_at,
                       updated_at FROM crm_omni_split WHERE tenant_id = ? AND order_id = ?
                ORDER BY split_no
                """, CrmRetailRepository.SPLIT_MAPPER, tenantId, row.id());
        List<OmniSplit> splits = splitRows.stream().map(split -> new OmniSplit(split.id(),
                split.splitNo(), split.orderId(), split.storeId(), split.storeName(),
                split.status(), CrmRetailSupport.fulfillmentStatusLabel(split.status()),
                CrmSupport.amount(split.totalAmount()),
                fulfillments(tenantId, split.id()))).toList();
        PickupRow pickup = jdbc.query("""
                SELECT id, tenant_id, order_id, pickup_code, status, verified_at, verified_by, remark, created_at,
                       updated_at FROM crm_omni_pickup WHERE tenant_id = ? AND order_id = ?
                """, CrmRetailRepository.PICKUP_MAPPER, tenantId, row.id()).stream().findFirst()
                .orElse(null);
        return new OmniOrder(row.id(), row.omniNo(), row.externalOrderNo(), row.channelId(),
                row.channelCode(), row.channelType(),
                CrmRetailSupport.channelTypeLabel(row.channelType()), row.storeId(), row.status(),
                CrmRetailSupport.omniStatusLabel(row.status()), row.memberId(), row.memberName(),
                row.receiverName(), row.receiverPhone(), row.receiverAddress(),
                CrmSupport.amount(row.subtotalAmount()), CrmSupport.amount(row.discountAmount()),
                CrmSupport.amount(row.totalAmount()), row.currency(), row.pickupRequired(),
                row.pickupCode(), row.remark(), lines, splits,
                pickup == null ? null : new OmniPickup(pickup.id(), pickup.pickupCode(),
                        pickup.status(), CrmRetailSupport.pickupStatusLabel(pickup.status()),
                        CrmSupport.iso(pickup.verifiedAt()), pickup.verifiedBy(), pickup.remark()),
                CrmSupport.iso(row.createdAt()), CrmSupport.iso(row.updatedAt()));
    }

    private List<OmniFulfillment> fulfillments(String tenantId, String splitId) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, split_id, fulfillment_no, store_id, store_name, type, status,
                       carrier, tracking_no, fulfilled_at, created_at,
                       updated_at FROM crm_omni_fulfillment WHERE tenant_id = ? AND split_id = ?
                ORDER BY fulfillment_no
                """, CrmRetailRepository.FULFILLMENT_MAPPER, tenantId, splitId).stream()
                .map(row -> new OmniFulfillment(row.id(), row.fulfillmentNo(), row.orderId(),
                        row.splitId(), row.storeId(), row.storeName(), row.type(),
                        CrmRetailSupport.fulfillmentTypeLabel(row.type()), row.status(),
                        CrmRetailSupport.fulfillmentStatusLabel(row.status()), row.carrier(),
                        row.trackingNo(), CrmSupport.iso(row.fulfilledAt()),
                        fulfillmentLines(tenantId, row.id()).stream()
                                .map(line -> new OmniFulfillmentLine(line.id(), line.orderLineId(),
                                        line.skuCode(), CrmSupport.qty(line.quantity())))
                                .toList()))
                .toList();
    }

    private List<OmniLineRow> lines(String tenantId, String orderId) {
        return jdbc.query("""
                SELECT id, tenant_id, omni_order_id, line_no, sku_code, sku_name, quantity, unit_price, amount,
                       fulfilled_quantity, remark,
                       created_at FROM crm_omni_order_line WHERE tenant_id = ? AND omni_order_id = ?
                ORDER BY line_no
                """, CrmRetailRepository.OMNI_LINE_MAPPER, tenantId, orderId);
    }

    private List<FulfillmentLineRow> fulfillmentLines(String tenantId, String fulfillmentId) {
        return jdbc.query("""
                SELECT id, tenant_id, fulfillment_id, order_line_id, sku_code, quantity,
                       created_at FROM crm_omni_fulfillment_line WHERE tenant_id = ? AND fulfillment_id = ?
                ORDER BY id
                """, CrmRetailRepository.FULFILLMENT_LINE_MAPPER, tenantId, fulfillmentId);
    }

    private ChannelRow requireChannel(String tenantId, String channelCode) {
        return jdbc.query("""
                SELECT id, tenant_id, channel_code, channel_name, channel_type, status, remark, created_at,
                       updated_at FROM crm_omni_channel WHERE tenant_id = ? AND channel_code = ?
                """, CrmRetailRepository.CHANNEL_MAPPER, tenantId, channelCode).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("渠道不存在：" + channelCode));
    }

    private OmniOrderRow requireOrder(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, omni_no, external_order_no, channel_id, channel_code, channel_type, "
                + "store_id, status, member_id, member_name, receiver_name, receiver_phone, receiver_address, "
                + "subtotal_amount, discount_amount, total_amount, currency, pickup_required, pickup_code, remark, "
                + "created_by, created_at, updated_at FROM crm_omni_order WHERE tenant_id = ? AND id = ?",
                        CrmRetailRepository.OMNI_ORDER_MAPPER, tenantId, orderId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("全渠道订单不存在"));
    }

    private FulfillmentRow requireFulfillment(String tenantId, String fulfillmentId) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, split_id, fulfillment_no, store_id, store_name, type, status,
                       carrier, tracking_no, fulfilled_at, created_at,
                       updated_at FROM crm_omni_fulfillment WHERE tenant_id = ? AND id = ?
                """, CrmRetailRepository.FULFILLMENT_MAPPER, tenantId, fulfillmentId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("履约单不存在"));
    }

    private PickupRow requirePickup(String tenantId, String pickupCode) {
        return jdbc.query("""
                SELECT id, tenant_id, order_id, pickup_code, status, verified_at, verified_by, remark, created_at,
                       updated_at FROM crm_omni_pickup WHERE tenant_id = ? AND pickup_code = ?
                """, CrmRetailRepository.PICKUP_MAPPER, tenantId,
                CrmSupport.requireText(pickupCode, "自提码")).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("自提码不存在或已失效"));
    }

    private void requireStore(String tenantId, String storeId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_retail_store WHERE tenant_id = ? AND id = ?",
                Integer.class, tenantId, storeId);
        if (count == null || count == 0) {
            throw ApiException.notFound("门店不存在：" + storeId);
        }
    }

    private String requireStoreName(String tenantId, String storeId) {
        return jdbc.query("SELECT name FROM crm_retail_store WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString("name"), tenantId, storeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("门店不存在：" + storeId));
    }

    private String nextPickupCode(String tenantId) {
        for (int i = 0; i < 10; i++) {
            String code = CrmRetailSupport.shortCode("PK");
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM crm_omni_pickup WHERE tenant_id = ? AND pickup_code = ?
                    """, Integer.class, tenantId, code);
            if (count == null || count == 0) {
                return code;
            }
        }
        throw CrmSupport.conflict("自提码生成冲突，请重试");
    }

    private Channel toChannel(ChannelRow row) {
        return new Channel(row.id(), row.channelCode(), row.channelName(), row.channelType(),
                CrmRetailSupport.channelTypeLabel(row.channelType()), row.status(),
                CrmRetailSupport.storeStatusLabel(row.status()), row.remark(),
                CrmSupport.iso(row.createdAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_omni_order",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    private record PreparedSplitLine(OmniLineRow line, BigDecimal quantity) {
    }

    private record PreparedSplit(String storeId, List<PreparedSplitLine> lines) {
    }
}

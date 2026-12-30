package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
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
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;
import com.fenglin.cloud.scm.dao.ScmTmsRepository;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsOrderLineRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsOrderRow;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanLineInput;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAddress;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsConfirmRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrder;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderLine;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderLineInput;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOrderRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsSplitRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * SCM-V01a 运输订单：需求受理、提交、确认（生成/关联 SCM-04 计划）、变更、拆单、取消与状态镜像。
 *
 * <p>硬约束：本服务不创建运单。确认时通过 {@link ScmLogisticsService#createPlan} 在 SCM-04 生成
 * 运输计划；派车与运单由 SCM-V01b 驱动，`shipment_id` 仅作引用，订单状态为运单状态的受控镜像。</p>
 */
@Service
public class ScmTmsOrderService {

    static final Set<String> SOURCE_TYPES = Set.of("MANUAL", "CONTRACT", "CRM_ORDER", "EDI");
    static final Set<String> FREIGHT_MODES = Set.of("BY_WEIGHT", "BY_VOLUME", "BY_VOLUME_WEIGHT",
            "BY_KM", "BY_TRIP", "STAIR");
    static final Set<String> ORDER_STATUSES = Set.of("DRAFT", "SUBMITTED", "CONFIRMED",
            "DISPATCHED", "IN_TRANSIT", "DELIVERED", "CLOSED", "CANCELLED");

    private static final String DEFAULT_LEGAL_ENTITY = "le_default";

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ScmLogisticsService logisticsService;
    private final ScmFreightService freightService;

    public ScmTmsOrderService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                              AuditClient auditClient, ScmLogisticsService logisticsService,
                              ScmFreightService freightService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.logisticsService = logisticsService;
        this.freightService = freightService;
    }

    // ---------------------------------------------------------------- 查询

    public TmsOrderPage orders(String keyword, String status, String siteId, String customerId,
                               String sourceType, String deliveryFrom, String deliveryTo,
                               String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE deleted_at IS NULL AND tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(order_no) LIKE ? OR LOWER(customer_name) LIKE ?"
                    + " OR LOWER(source_ref) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (siteId != null && !siteId.isBlank()) {
            where.append(" AND site_id = ?");
            args.add(siteId.trim());
        }
        if (customerId != null && !customerId.isBlank()) {
            where.append(" AND customer_id = ?");
            args.add(customerId.trim());
        }
        if (sourceType != null && !sourceType.isBlank()) {
            where.append(" AND source_type = ?");
            args.add(sourceType.trim().toUpperCase());
        }
        if (deliveryFrom != null && !deliveryFrom.isBlank()) {
            where.append(" AND required_delivery_at >= ?");
            args.add(ScmTmsSupport.timestamp(deliveryFrom, "交期起", ScmTmsSupport.ERR_TIME_INVALID, null));
        }
        if (deliveryTo != null && !deliveryTo.isBlank()) {
            where.append(" AND required_delivery_at <= ?");
            args.add(ScmTmsSupport.timestamp(deliveryTo, "交期止", ScmTmsSupport.ERR_TIME_INVALID, null));
        }
        Set<String> scopes = ScmTmsSupport.sites();
        if (!scopes.isEmpty()) {
            where.append(" AND site_id IN (").append(placeholders(scopes.size())).append(")");
            args.addAll(scopes);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_order" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TmsOrder> items = jdbc.query("SELECT id, tenant_id, order_no, source_type, source_ref, "
                + "source_unique_key, external_ref, legal_entity_id, region_id, site_id, customer_id, customer_name, "
                + "contract_id, customer_contact_name, customer_contact_phone, origin_site_id, origin_address, "
                + "origin_city, origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id, dest_address, "
                + "dest_city, dest_lat, dest_lng, dest_contact, dest_phone, required_pickup_at, "
                + "required_delivery_at, is_timeout_accepted, is_temp_controlled, temp_min_c, temp_max_c, "
                + "freight_mode, freight_rule_id, carrier_id, carrier_name, lane_id, pod_required, total_quantity, "
                + "total_weight, total_volume, package_count, chargeable_weight, freight_estimate_amount, plan_id, "
                + "plan_no, shipment_id, shipment_no, parent_order_id, status, submitted_at, confirmed_at, "
                + "confirmed_by, dispatched_at, delivered_at, receiver, cancelled_at, cancel_reason, "
                + "credit_override_by, remark, version, created_at, created_by, updated_at, updated_by, deleted_at, "
                + "deleted_by FROM scm_tms_order" + where
                        + " ORDER BY created_at DESC, order_no DESC LIMIT ? OFFSET ?",
                ScmTmsRepository.ORDER_MAPPER, pageArgs.toArray()).stream().map(this::toOrder).toList();
        return new TmsOrderPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为订单标识。
     *
     * @param orderId 订单标识
     *
     * @return 明细
     */
    public TmsOrderDetail detail(String orderId) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow row = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(row.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        return new TmsOrderDetail(toOrder(row), lines(tenantId, orderId), shipmentOf(row));
    }

    /**
     * 订单详情携带 SCM-04 运单快照：派车回写后页面可直接展示车辆、司机、运单号与运单状态（DEF-10），
     * 未派车（无 shipmentId）时返回 null。
     */
    private ScmLogisticsDtos.Shipment shipmentOf(TmsOrderRow row) {
        return row.shipmentId() == null ? null
                : logisticsService.shipmentDetail(row.shipmentId()).shipment();
    }

    /** 复杂条件查询：批量单号、多状态、目的城市（PRD POST /search）。 */
    public List<TmsOrder> searchOrders(List<String> orderNos, List<String> statuses,
                                       List<String> cities, String customerId, Integer limit) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, order_no, source_type, source_ref, "
                + "source_unique_key, external_ref, legal_entity_id, region_id, site_id, customer_id, customer_name, "
                + "contract_id, customer_contact_name, customer_contact_phone, origin_site_id, origin_address, "
                + "origin_city, origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id, dest_address, "
                + "dest_city, dest_lat, dest_lng, dest_contact, dest_phone, required_pickup_at, "
                + "required_delivery_at, is_timeout_accepted, is_temp_controlled, temp_min_c, temp_max_c, "
                + "freight_mode, freight_rule_id, carrier_id, carrier_name, lane_id, pod_required, total_quantity, "
                + "total_weight, total_volume, package_count, chargeable_weight, freight_estimate_amount, plan_id, "
                + "plan_no, shipment_id, shipment_no, parent_order_id, status, submitted_at, confirmed_at, "
                + "confirmed_by, dispatched_at, delivered_at, receiver, cancelled_at, cancel_reason, "
                + "credit_override_by, remark, version, created_at, created_by, updated_at, updated_by, deleted_at, "
                + "deleted_by FROM scm_tms_order"
                + " WHERE deleted_at IS NULL AND tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (orderNos != null && !orderNos.isEmpty()) {
            sql.append(" AND order_no IN (").append(placeholders(orderNos.size())).append(")");
            args.addAll(orderNos);
        }
        if (statuses != null && !statuses.isEmpty()) {
            sql.append(" AND status IN (").append(placeholders(statuses.size())).append(")");
            statuses.stream().map(String::toUpperCase).forEach(args::add);
        }
        if (cities != null && !cities.isEmpty()) {
            sql.append(" AND dest_city IN (").append(placeholders(cities.size())).append(")");
            args.addAll(cities);
        }
        if (customerId != null && !customerId.isBlank()) {
            sql.append(" AND customer_id = ?");
            args.add(customerId.trim());
        }
        Set<String> scopes = ScmTmsSupport.sites();
        if (!scopes.isEmpty()) {
            sql.append(" AND site_id IN (").append(placeholders(scopes.size())).append(")");
            args.addAll(scopes);
        }
        int max = limit == null || limit < 1 || limit > 200 ? 50 : limit;
        args.add(max);
        sql.append(" ORDER BY created_at DESC LIMIT ?");
        return jdbc.query(sql.toString(), ScmTmsRepository.ORDER_MAPPER, args.toArray()).stream()
                .map(this::toOrder).toList();
    }

    // ---------------------------------------------------------------- 建单与提交

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsOrderDetail create(TmsOrderRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsAddress origin = request.origin();
        TmsAddress destination = request.destination();
        String siteId = ScmSupport.requireText(request.siteId(), "接单网点");
        ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireAddress(origin, "提货地址");
        requireAddress(destination, "送货地址");
        String sourceType = ScmSupport.enumValue(request.sourceType(), SOURCE_TYPES, "来源渠道",
                "MANUAL");
        String sourceRef = ScmSupport.trimToNull(request.sourceRef());
        String sourceKey = sourceRef == null ? null : sourceType + ":" + sourceRef;
        if (sourceKey != null) {
            List<TmsOrderRow> existing = jdbc.query("SELECT id, tenant_id, order_no, source_type, source_ref, "
                    + "source_unique_key, external_ref, legal_entity_id, region_id, site_id, customer_id, "
                    + "customer_name, contract_id, customer_contact_name, customer_contact_phone, origin_site_id, "
                    + "origin_address, origin_city, origin_lat, origin_lng, origin_contact, origin_phone, "
                    + "dest_site_id, dest_address, dest_city, dest_lat, dest_lng, dest_contact, dest_phone, "
                    + "required_pickup_at, required_delivery_at, is_timeout_accepted, is_temp_controlled, "
                    + "temp_min_c, temp_max_c, freight_mode, freight_rule_id, carrier_id, carrier_name, lane_id, "
                    + "pod_required, total_quantity, total_weight, total_volume, package_count, chargeable_weight, "
                    + "freight_estimate_amount, plan_id, plan_no, shipment_id, shipment_no, parent_order_id, status, "
                    + "submitted_at, confirmed_at, confirmed_by, dispatched_at, delivered_at, receiver, "
                    + "cancelled_at, cancel_reason, credit_override_by, remark, version, created_at, created_by, "
                    + "updated_at, updated_by, deleted_at, deleted_by FROM scm_tms_order"
                            + " WHERE tenant_id = ? AND source_unique_key = ?", ScmTmsRepository.ORDER_MAPPER,
                    tenantId, sourceKey);
            if (!existing.isEmpty()) {
                return detail(existing.get(0).id());
            }
        }
        Timestamp pickupAt = ScmTmsSupport.timestamp(request.requiredPickupAt(), "最早提货时间",
                ScmTmsSupport.ERR_TIME_INVALID, null);
        Timestamp deliveryAt = ScmTmsSupport.timestamp(request.requiredDeliveryAt(), "最迟到货时间",
                ScmTmsSupport.ERR_TIME_INVALID, null);
        if (pickupAt == null || deliveryAt == null) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TIME_INVALID, "提货时间与到货时间必填");
        }
        if (!deliveryAt.after(pickupAt)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TIME_INVALID, "最迟到货时间必须晚于最早提货时间");
        }
        boolean tempControlled = Boolean.TRUE.equals(request.isTempControlled());
        BigDecimal tempMin = request.tempMinC();
        BigDecimal tempMax = request.tempMaxC();
        if (tempControlled) {
            if (tempMin == null || tempMax == null) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID, "温控订单必须填写温度区间");
            }
            if (tempMin.compareTo(tempMax) >= 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID,
                        "温控区间非法：tempMinC 必须小于 tempMaxC");
            }
        }
        String freightMode = ScmSupport.enumValue(request.freightMode(), FREIGHT_MODES, "计费方式",
                "BY_WEIGHT");
        List<TmsOrderLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GOODS_INVALID, "运输订单至少需要一条货物明细");
        }
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalWeight = BigDecimal.ZERO;
        BigDecimal totalVolume = BigDecimal.ZERO;
        int packageCount = 0;
        List<TmsOrderLineInput> normalized = new ArrayList<>();
        for (TmsOrderLineInput input : inputs) {
            String materialCode = ScmSupport.requireText(input.materialCode(), "物料编码");
            BigDecimal quantity = ScmTmsSupport.decimal(input.quantity());
            if (quantity.signum() <= 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GOODS_INVALID,
                        "货物数量必须大于 0：" + materialCode);
            }
            int packages = input.packageCount() == null || input.packageCount() < 1
                    ? Math.max(1, quantity.setScale(0, RoundingMode.CEILING).intValue())
                    : input.packageCount();
            BigDecimal weight = input.weight() == null
                    ? ScmTmsSupport.decimal(input.unitWeight()).multiply(quantity)
                    : ScmTmsSupport.decimal(input.weight());
            BigDecimal volume = input.volume() == null
                    ? ScmTmsSupport.decimal(input.unitVolume()).multiply(quantity)
                    : ScmTmsSupport.decimal(input.volume());
            normalized.add(new TmsOrderLineInput(ScmSupport.trimToNull(input.sourceType()),
                    ScmSupport.trimToNull(input.sourceRef()), ScmSupport.trimToNull(input.materialId()),
                    materialCode, ScmSupport.requireText(input.materialName(), "货物名称"),
                    ScmSupport.requireText(input.unit(), "计量单位"), quantity,
                    ScmTmsSupport.decimal(input.unitWeight()),
                    ScmTmsSupport.decimal(input.unitVolume()), packages, weight, volume,
                    ScmSupport.trimToNull(input.goodsNote()), Boolean.TRUE.equals(input.tempRequired())));
            totalQuantity = totalQuantity.add(quantity);
            totalWeight = totalWeight.add(weight);
            totalVolume = totalVolume.add(volume);
            packageCount += packages;
        }
        if (totalWeight.signum() <= 0 && totalVolume.signum() <= 0) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GOODS_INVALID,
                    "货物重量与体积不能同时为 0，请补录计费重量");
        }
        String legalEntityId = ScmSupport.trimToNull(request.legalEntityId());
        if (legalEntityId == null) {
            legalEntityId = ScmTmsSupport.legalEntities().stream().findFirst()
                    .orElse(DEFAULT_LEGAL_ENTITY);
        }
        ScmTmsSupport.requireLegalEntity(legalEntityId);
        String customerId = ScmSupport.requireText(request.customerId(), "客户");
        String customerName = ScmSupport.trimToNull(request.customerName());
        if (customerName == null) {
            customerName = customerId;
        }
        String id = ScmSupport.id("tms");
        String orderNo = ScmTmsSupport.nextDocNo(jdbc, tenantId, "scm_tms_order", "order_no", "TMS");
        Timestamp now = ScmTmsSupport.now();
        String operator = ScmTmsSupport.operatorId();
        jdbc.update("""
                INSERT INTO scm_tms_order (id, tenant_id, order_no, source_type, source_ref,
                    source_unique_key, legal_entity_id, region_id, site_id, customer_id,
                    customer_name, contract_id, customer_contact_name, customer_contact_phone,
                    origin_site_id, origin_address, origin_city, origin_lat, origin_lng,
                    origin_contact, origin_phone, dest_site_id, dest_address, dest_city, dest_lat,
                    dest_lng, dest_contact, dest_phone, required_pickup_at, required_delivery_at,
                    is_timeout_accepted, is_temp_controlled, temp_min_c, temp_max_c, freight_mode,
                    carrier_id, pod_required, total_quantity, total_weight, total_volume,
                    package_count, status, remark, version, created_at, created_by, updated_at,
                    updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                    ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, 0, ?, ?, ?, ?)
                """, id, tenantId, orderNo, sourceType, sourceRef, sourceKey, legalEntityId,
                ScmSupport.trimToNull(request.regionId()), siteId, customerId, customerName,
                ScmSupport.trimToNull(request.contractId()),
                ScmSupport.trimToNull(request.customerContactName()),
                ScmSupport.trimToNull(request.customerContactPhone()),
                ScmSupport.trimToNull(origin.siteId()), origin.address(), origin.city(),
                origin.lat(), origin.lng(), ScmSupport.trimToNull(origin.contact()),
                ScmSupport.trimToNull(origin.phone()), ScmSupport.trimToNull(destination.siteId()),
                destination.address(), destination.city(), destination.lat(), destination.lng(),
                ScmSupport.trimToNull(destination.contact()),
                ScmSupport.trimToNull(destination.phone()), pickupAt, deliveryAt,
                Boolean.TRUE.equals(request.isTimeoutAccepted()), tempControlled, tempMin, tempMax,
                freightMode, ScmSupport.trimToNull(request.carrierId()),
                request.podRequired() == null || request.podRequired(),
                totalQuantity, totalWeight, totalVolume, packageCount,
                ScmSupport.trimToNull(request.remark()), now, operator, now, operator);
        int lineNo = 1;
        for (TmsOrderLineInput input : normalized) {
            jdbc.update("""
                    INSERT INTO scm_tms_order_line (id, tenant_id, order_id, line_no, source_type,
                        source_ref, material_id, material_code, material_name, unit, quantity,
                        unit_weight, unit_volume, package_count, weight, volume, goods_note,
                        temp_required, is_split_out, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, ?)
                    """, ScmSupport.id("tml"), tenantId, id, lineNo++, input.sourceType(),
                    input.sourceRef(), input.materialId(), input.materialCode(),
                    input.materialName(), input.unit(), input.quantity(), input.unitWeight(),
                    input.unitVolume(), input.packageCount(), input.weight(), input.volume(),
                    input.goodsNote(), input.tempRequired(), now);
        }
        quoteSilently(tenantId, id, customerId, legalEntityId, freightMode, totalWeight,
                totalVolume, tempControlled, siteId);
        audit(tenantId, "SCM_TMS_ORDER_CREATE", id, "新建运输订单 " + orderNo);
        indexWaybill(requireOrder(tenantId, id));
        return detail(id);
    }

    /**
     * 更新相关数据，入参依次为订单标识、请求体、版本号。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsOrderDetail update(String orderId, TmsOrderRequest request, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireVersion(order.version(), version, ScmTmsSupport.ERR_ORDER_VERSION);
        if ("CONFIRMED".equals(order.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_LOCKED_FIELD,
                    "已确认订单的运输需求不可直接修改，请先取消或由调度改派");
        }
        if (!"DRAFT".equals(order.status()) && !"SUBMITTED".equals(order.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                    "当前订单状态不允许编辑：" + order.status());
        }
        TmsAddress origin = request.origin();
        TmsAddress destination = request.destination();
        requireAddress(origin, "提货地址");
        requireAddress(destination, "送货地址");
        Timestamp pickupAt = ScmTmsSupport.timestamp(request.requiredPickupAt(), "最早提货时间",
                ScmTmsSupport.ERR_TIME_INVALID, order.requiredPickupAt());
        Timestamp deliveryAt = ScmTmsSupport.timestamp(request.requiredDeliveryAt(), "最迟到货时间",
                ScmTmsSupport.ERR_TIME_INVALID, order.requiredDeliveryAt());
        if (!deliveryAt.after(pickupAt)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TIME_INVALID, "最迟到货时间必须晚于最早提货时间");
        }
        boolean tempControlled = request.isTempControlled() == null
                ? order.isTempControlled() : request.isTempControlled();
        BigDecimal tempMin = request.tempMinC() == null ? order.tempMinC() : request.tempMinC();
        BigDecimal tempMax = request.tempMaxC() == null ? order.tempMaxC() : request.tempMaxC();
        if (tempControlled && (tempMin == null || tempMax == null || tempMin.compareTo(tempMax) >= 0)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID, "温控区间非法");
        }
        String freightMode = ScmSupport.enumValue(request.freightMode(), FREIGHT_MODES, "计费方式",
                order.freightMode());
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET customer_id = ?, customer_name = ?, contract_id = ?,
                    customer_contact_name = ?, customer_contact_phone = ?, origin_site_id = ?,
                    origin_address = ?, origin_city = ?, origin_lat = ?, origin_lng = ?,
                    origin_contact = ?, origin_phone = ?, dest_site_id = ?, dest_address = ?,
                    dest_city = ?, dest_lat = ?, dest_lng = ?, dest_contact = ?, dest_phone = ?,
                    required_pickup_at = ?, required_delivery_at = ?, is_timeout_accepted = ?,
                    is_temp_controlled = ?, temp_min_c = ?, temp_max_c = ?, freight_mode = ?,
                    carrier_id = ?, pod_required = ?, remark = ?, version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, ScmSupport.requireText(request.customerId(), "客户"),
                ScmSupport.trimToNull(request.customerName()) == null
                        ? order.customerName() : request.customerName(),
                request.contractId() == null ? order.contractId()
                        : ScmSupport.trimToNull(request.contractId()),
                ScmSupport.trimToNull(request.customerContactName()),
                ScmSupport.trimToNull(request.customerContactPhone()),
                ScmSupport.trimToNull(origin.siteId()), origin.address(), origin.city(),
                origin.lat(), origin.lng(), ScmSupport.trimToNull(origin.contact()),
                ScmSupport.trimToNull(origin.phone()), ScmSupport.trimToNull(destination.siteId()),
                destination.address(), destination.city(), destination.lat(), destination.lng(),
                ScmSupport.trimToNull(destination.contact()),
                ScmSupport.trimToNull(destination.phone()), pickupAt, deliveryAt,
                request.isTimeoutAccepted() == null ? order.isTimeoutAccepted()
                        : request.isTimeoutAccepted(), tempControlled, tempMin, tempMax, freightMode,
                request.carrierId() == null ? order.carrierId()
                        : ScmSupport.trimToNull(request.carrierId()),
                request.podRequired() == null ? order.podRequired() : request.podRequired(),
                request.remark() == null ? order.remark() : ScmSupport.trimToNull(request.remark()),
                now, ScmTmsSupport.operatorId(), tenantId, orderId, version);
        audit(tenantId, "SCM_TMS_ORDER_UPDATE", orderId, "更新运输订单 " + order.orderNo());
        indexWaybill(requireOrder(tenantId, orderId));
        return detail(orderId);
    }

    /**
     * 提交相关数据，入参依次为订单标识、版本号。
     *
     * @param orderId 订单标识
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsOrderDetail submit(String orderId, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireVersion(order.version(), version, ScmTmsSupport.ERR_ORDER_VERSION);
        if (!"DRAFT".equals(order.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                    "仅草稿订单可以提交，当前状态：" + order.status());
        }
        if (order.totalWeight().signum() <= 0 && order.totalVolume().signum() <= 0) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GOODS_INVALID,
                    "货物重量与体积不能同时为 0");
        }
        if (order.isTempControlled() && (order.tempMinC() == null || order.tempMaxC() == null)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID, "温控订单必须填写温度区间");
        }
        Timestamp now = ScmTmsSupport.now();
        if (!order.isTimeoutAccepted() && order.requiredDeliveryAt().before(now)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TIME_INVALID,
                    "要求到货时间已过，需显式确认超时接单");
        }
        jdbc.update("""
                UPDATE scm_tms_order SET status = 'SUBMITTED', submitted_at = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, now, now, ScmTmsSupport.operatorId(), tenantId, orderId, version);
        audit(tenantId, "SCM_TMS_ORDER_SUBMIT", orderId, "提交运输订单 " + order.orderNo());
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 确认与取消

    /**
     * 确认相关数据，入参依次为订单标识、请求体。
     *
     * @param orderId 订单标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsOrderDetail confirm(String orderId, TmsConfirmRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireVersion(order.version(), request == null ? null : request.version(),
                ScmTmsSupport.ERR_ORDER_VERSION);
        if ("CONFIRMED".equals(order.status()) && order.planId() != null) {
            return detail(orderId);
        }
        if (!"SUBMITTED".equals(order.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                    "仅已提交订单可以确认，当前状态：" + order.status());
        }
        String carrierId = ScmSupport.requireText(request == null ? null : request.carrierId(),
                "承运商");
        String laneId = ScmSupport.requireText(request == null ? null : request.laneId(), "承运线路");
        LocalDate planDate = ScmTmsSupport.date(request.planDate(), "计划发运日期",
                ScmTmsSupport.ERR_TIME_INVALID, LocalDate.now());
        LocalDate expectedArrival = ScmTmsSupport.date(request.expectedArrival(), "预计到达日期",
                ScmTmsSupport.ERR_TIME_INVALID,
                order.requiredDeliveryAt().toInstant().atZone(ZoneOffset.UTC)
                        .toLocalDate());
        List<TransportPlanLineInput> planLines = new ArrayList<>();
        for (TmsOrderLineRow line : lineRows(tenantId, orderId)) {
            planLines.add(new TransportPlanLineInput("TMS_ORDER", order.orderNo(), line.materialId(),
                    line.materialCode(), line.materialName(), line.unit(), line.quantity(),
                    line.weight(), line.volume()));
        }
        String originWarehouse = order.originSiteId() == null ? order.siteId() : order.originSiteId();
        String destinationWarehouse = order.destSiteId() == null ? order.destCity()
                : order.destSiteId();
        TransportPlanDetail plan;
        try {
            plan = logisticsService.createPlan(new TransportPlanRequest(carrierId, laneId,
                    originWarehouse, order.originAddress(), destinationWarehouse,
                    order.destAddress(), planDate.toString(), expectedArrival.toString(),
                    request.vehicleCapacity(), "TMS 订单 " + order.orderNo(), planLines));
        } catch (ApiException ex) {
            if ("FL100404".equals(ex.getCode())) {
                throw ScmTmsSupport.notFound(ScmTmsSupport.ERR_REF_NOT_FOUND,
                        "承运商或线路不存在：" + ex.getMessage());
            }
            if (ex.getStatus().is4xxClientError()) {
                throw ex;
            }
            throw ScmTmsSupport.unavailable(ScmTmsSupport.ERR_ORDER_DEPENDENCY,
                    "SCM-04 运输计划生成失败，请重试：" + ex.getMessage());
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET status = 'CONFIRMED', plan_id = ?, plan_no = ?,
                    carrier_id = ?, carrier_name = ?, lane_id = ?, confirmed_at = ?,
                    confirmed_by = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, plan.plan().id(), plan.plan().planNo(), plan.plan().carrierId(),
                plan.plan().carrierName(),
                laneId, now, ScmTmsSupport.operatorId(), now, ScmTmsSupport.operatorId(), tenantId,
                orderId, request.version());
        TmsOrderRow confirmed = requireOrder(tenantId, orderId);
        publishOrderConfirmed(tenantId, confirmed);
        audit(tenantId, "SCM_TMS_ORDER_CONFIRM", orderId,
                "确认运输订单 " + order.orderNo() + "，生成计划 " + plan.plan().planNo());
        return detail(orderId);
    }

    /**
     * 取消相关数据，入参依次为订单标识、变更原因、cancelPlan 入参、版本号。
     *
     * @param orderId 订单标识
     *
     * @param reason 变更原因
     *
     * @param cancelPlan cancelPlan 入参
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsOrderDetail cancel(String orderId, String reason, Boolean cancelPlan, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireVersion(order.version(), version, ScmTmsSupport.ERR_ORDER_VERSION);
        String status = order.status();
        if ("DISPATCHED".equals(status) || "IN_TRANSIT".equals(status)
                || "DELIVERED".equals(status) || "CLOSED".equals(status)) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                    "已派车及之后的订单不允许取消，请走运输异常与赔付");
        }
        if ("CANCELLED".equals(status)) {
            return detail(orderId);
        }
        boolean planCancelled = false;
        if ("CONFIRMED".equals(status) && order.planId() != null
                && (cancelPlan == null || cancelPlan)) {
            try {
                logisticsService.cancelPlan(order.planId(), reason);
                planCancelled = true;
            } catch (ApiException ex) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                        "运输计划已派车或取消失败：" + ex.getMessage());
            }
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET status = 'CANCELLED', cancelled_at = ?,
                    cancel_reason = ?, source_unique_key = NULL, version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, now, ScmSupport.requireText(reason, "取消原因"), now,
                ScmTmsSupport.operatorId(), tenantId, orderId, version);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", orderId);
        payload.put("orderNo", order.orderNo());
        payload.put("reason", reason);
        payload.put("planCancelled", planCancelled);
        payload.put("revision", order.version() + 1);
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.TMS_ORDER_CANCELLED, ScmTopics.TMS_ORDER_CANCELLED,
                payload);
        audit(tenantId, "SCM_TMS_ORDER_CANCEL", orderId, "取消运输订单 " + order.orderNo());
        return detail(orderId);
    }

    // ---------------------------------------------------------------- 拆单与镜像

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
    public TmsOrderDetail split(String orderId, TmsSplitRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        requireVersion(order.version(), request == null ? null : request.version(),
                ScmTmsSupport.ERR_ORDER_VERSION);
        if (!"DRAFT".equals(order.status()) && !"SUBMITTED".equals(order.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS,
                    "仅确认前订单可以拆单，当前状态：" + order.status());
        }
        Set<String> lineIds = new LinkedHashSet<>(ScmSupport.emptyIfNull(
                request == null ? null : request.lineIds()));
        if (lineIds.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_FIELD_INVALID, "请指定要拆出的订单行");
        }
        List<TmsOrderLineRow> all = lineRows(tenantId, orderId);
        List<TmsOrderLineRow> selected = new ArrayList<>();
        for (TmsOrderLineRow line : all) {
            if (lineIds.contains(line.id())) {
                if (line.isSplitOut()) {
                    throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_LOCKED_FIELD,
                            "订单行已拆出，不可重复拆分：" + line.id());
                }
                selected.add(line);
            }
        }
        if (selected.isEmpty()) {
            throw ScmTmsSupport.notFound(ScmTmsSupport.ERR_ORDER_NOT_FOUND, "未找到可拆分的订单行");
        }
        String splitReason = ScmSupport.requireText(
                request == null ? null : request.splitReason(), "拆单原因");
        String childId = ScmSupport.id("tms");
        String childNo = ScmTmsSupport.nextDocNo(jdbc, tenantId, "scm_tms_order", "order_no", "TMS");
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                INSERT INTO scm_tms_order (id, tenant_id, order_no, source_type, source_ref,
                    legal_entity_id, region_id, site_id, customer_id, customer_name, contract_id,
                    customer_contact_name, customer_contact_phone, origin_site_id, origin_address,
                    origin_city, origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id,
                    dest_address, dest_city, dest_lat, dest_lng, dest_contact, dest_phone,
                    required_pickup_at, required_delivery_at, is_timeout_accepted,
                    is_temp_controlled, temp_min_c, temp_max_c, freight_mode, carrier_id,
                    pod_required, total_quantity, total_weight, total_volume, package_count,
                    parent_order_id, status, remark, version, created_at, created_by, updated_at,
                    updated_by)
                SELECT ?, tenant_id, ?, 'MANUAL', NULL, legal_entity_id, region_id, site_id,
                    customer_id, customer_name, contract_id, customer_contact_name,
                    customer_contact_phone, origin_site_id, origin_address, origin_city, origin_lat,
                    origin_lng, origin_contact, origin_phone, dest_site_id, dest_address, dest_city,
                    dest_lat, dest_lng, dest_contact, dest_phone, required_pickup_at,
                    required_delivery_at, is_timeout_accepted, is_temp_controlled, temp_min_c,
                    temp_max_c, freight_mode, carrier_id, pod_required, 0, 0, 0, 0, ?, 'DRAFT', ?,
                    0, ?, ?, ?, ?
                FROM scm_tms_order WHERE tenant_id = ? AND id = ?
                """, childId, childNo, orderId, splitReason, now, ScmTmsSupport.operatorId(), now,
                ScmTmsSupport.operatorId(), tenantId, orderId);
        int lineNo = 1;
        BigDecimal weight = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        BigDecimal quantity = BigDecimal.ZERO;
        int packages = 0;
        for (TmsOrderLineRow line : selected) {
            jdbc.update("""
                    INSERT INTO scm_tms_order_line (id, tenant_id, order_id, line_no, source_type,
                        source_ref, material_id, material_code, material_name, unit, quantity,
                        unit_weight, unit_volume, package_count, weight, volume, goods_note,
                        temp_required, is_split_out, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, ?)
                    """, ScmSupport.id("tml"), tenantId, childId, lineNo++, line.sourceType(),
                    line.sourceRef(), line.materialId(), line.materialCode(), line.materialName(),
                    line.unit(), line.quantity(), line.unitWeight(), line.unitVolume(),
                    line.packageCount(), line.weight(), line.volume(), line.goodsNote(),
                    line.tempRequired(), now);
            jdbc.update("UPDATE scm_tms_order_line SET is_split_out = TRUE"
                    + " WHERE tenant_id = ? AND id = ?", tenantId, line.id());
            weight = weight.add(line.weight());
            volume = volume.add(line.volume());
            quantity = quantity.add(line.quantity());
            packages += line.packageCount();
        }
        jdbc.update("""
                UPDATE scm_tms_order SET total_quantity = ?, total_weight = ?, total_volume = ?,
                    package_count = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, quantity, weight, volume, packages, now, ScmTmsSupport.operatorId(), tenantId,
                childId);
        jdbc.update("""
                UPDATE scm_tms_order SET total_quantity = total_quantity - ?,
                    total_weight = total_weight - ?, total_volume = total_volume - ?,
                    package_count = package_count - ?, version = version + 1, updated_at = ?,
                    updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, quantity, weight, volume, packages, now, ScmTmsSupport.operatorId(), tenantId,
                orderId);
        audit(tenantId, "SCM_TMS_ORDER_SPLIT", orderId,
                "拆单生成 " + childNo + "，原因：" + splitReason);
        return detail(childId);
    }

    /** 运单状态回查修复：以 SCM-04 运单为 SoR，纠正订单镜像（运维工具）。 */
    @Transactional
    public TmsOrderDetail resync(String orderId) {
        String tenantId = ScmSupport.requireTenant();
        TmsOrderRow order = requireOrder(tenantId, orderId);
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_ORDER_FORBIDDEN);
        if (order.shipmentId() == null) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ORDER_STATUS, "订单尚未生成运单，无法回查");
        }
        var detail = logisticsService.shipmentDetail(order.shipmentId());
        String shipmentStatus = detail.shipment().status();
        String target = switch (shipmentStatus) {
            case "CREATED" -> "DISPATCHED";
            case "IN_TRANSIT" -> "IN_TRANSIT";
            case "DELIVERED" -> "DELIVERED";
            case "CANCELLED" -> "CANCELLED";
            default -> order.status();
        };
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET status = ?, delivered_at = ?, receiver = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND status <> ?
                """, target,
                detail.shipment().deliveredAt() == null ? order.deliveredAt()
                        : ScmTmsSupport.timestamp(detail.shipment().deliveredAt(), "签收时间",
                        ScmTmsSupport.ERR_TIME_INVALID, order.deliveredAt()),
                detail.shipment().receiver() == null ? order.receiver()
                        : detail.shipment().receiver(),
                now, ScmTmsSupport.operatorId(), tenantId, orderId, target);
        audit(tenantId, "SCM_TMS_ORDER_RESYNC", orderId,
                "按运单 " + detail.shipment().shipmentNo() + " 回查订单镜像为 " + target);
        return detail(orderId);
    }

    /** 由 SCM-V01b 派车成功后回写订单镜像（同进程事务内调用）。 */
    @Transactional
    public void markDispatched(String tenantId, String orderId, String planId, String shipmentId,
                               String shipmentNo) {
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET status = 'DISPATCHED', plan_id = ?,
                    shipment_id = ?, shipment_no = ?, dispatched_at = ?, version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND status = 'CONFIRMED'
                """, planId, shipmentId, shipmentNo, now, now, ScmTmsSupport.operatorId(), tenantId,
                orderId);
    }

    /** 出车后订单置在途（由 trip.started 驱动，同进程同步镜像）。 */
    @Transactional
    public void markInTransit(String tenantId, String orderId) {
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_order SET status = 'IN_TRANSIT', version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DISPATCHED'
                """, now, ScmTmsSupport.operatorId(), tenantId, orderId);
    }

    /** 签收后订单置已签收（由 fl.scm.shipment.delivered.v1 驱动，业务幂等键 shipmentId）。 */
    @Transactional
    public boolean markDelivered(String tenantId, String shipmentId, Timestamp deliveredAt,
                                 String receiver) {
        Timestamp now = ScmTmsSupport.now();
        int updated = jdbc.update("""
                UPDATE scm_tms_order SET status = 'DELIVERED', delivered_at = ?, receiver = ?,
                    version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND shipment_id = ? AND status IN ('DISPATCHED', 'IN_TRANSIT')
                """, deliveredAt == null ? now : deliveredAt, receiver, now,
                ScmTmsSupport.operatorId(), tenantId, shipmentId);
        return updated > 0;
    }

    /** 对账确认后关单。 */
    @Transactional
    public void markClosedByShipments(String tenantId, List<String> shipmentIds) {
        for (String shipmentId : shipmentIds) {
            jdbc.update("""
                    UPDATE scm_tms_order SET status = 'CLOSED', version = version + 1,
                        updated_at = ?, updated_by = ?
                    WHERE tenant_id = ? AND shipment_id = ? AND status = 'DELIVERED'
                    """, ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId, shipmentId);
        }
    }

    /**
     * 处理订单，入参依次为租户标识、订单标识。
     *
     * @param tenantId 租户标识
     *
     * @param orderId 订单标识
     *
     * @return 订单
     */
    public TmsOrderRow requireOrder(String tenantId, String orderId) {
        String resolved = ScmSupport.requireText(orderId, "运输订单");
        return jdbc.query("SELECT id, tenant_id, order_no, source_type, source_ref, source_unique_key, external_ref, "
                + "legal_entity_id, region_id, site_id, customer_id, customer_name, contract_id, "
                + "customer_contact_name, customer_contact_phone, origin_site_id, origin_address, origin_city, "
                + "origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id, dest_address, dest_city, "
                + "dest_lat, dest_lng, dest_contact, dest_phone, required_pickup_at, required_delivery_at, "
                + "is_timeout_accepted, is_temp_controlled, temp_min_c, temp_max_c, freight_mode, freight_rule_id, "
                + "carrier_id, carrier_name, lane_id, pod_required, total_quantity, total_weight, total_volume, "
                + "package_count, chargeable_weight, freight_estimate_amount, plan_id, plan_no, shipment_id, "
                + "shipment_no, parent_order_id, status, submitted_at, confirmed_at, confirmed_by, dispatched_at, "
                + "delivered_at, receiver, cancelled_at, cancel_reason, credit_override_by, remark, version, "
                + "created_at, created_by, updated_at, updated_by, deleted_at, "
                + "deleted_by FROM scm_tms_order WHERE tenant_id = ? AND id = ?"
                                + " AND deleted_at IS NULL", ScmTmsRepository.ORDER_MAPPER,
                        tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_ORDER_NOT_FOUND,
                        "运输订单不存在：" + orderId));
    }

    /**
     * 处理行，入参依次为租户标识、订单标识。
     *
     * @param tenantId 租户标识
     *
     * @param orderId 订单标识
     *
     * @return 行
     */
    public List<TmsOrderLineRow> lineRows(String tenantId, String orderId) {
        return jdbc.query("SELECT id, tenant_id, order_id, line_no, source_type, source_ref, material_id, "
                + "material_code, material_name, unit, quantity, unit_weight, unit_volume, package_count, weight, "
                + "volume, goods_note, temp_required, is_split_out, "
                + "created_at FROM scm_tms_order_line WHERE tenant_id = ? AND order_id = ?"
                + " ORDER BY line_no", ScmTmsRepository.ORDER_LINE_MAPPER, tenantId, orderId);
    }

    // ---------------------------------------------------------------- 内部

    private void quoteSilently(String tenantId, String orderId, String customerId,
                               String legalEntityId, String freightMode, BigDecimal weight,
                               BigDecimal volume, boolean tempControlled, String siteId) {
        if ("BY_KM".equals(freightMode) || "STAIR".equals(freightMode)) {
            return;
        }
        try {
            ScmFreightService.FreightQuote quote = freightService.quote("CUSTOMER", customerId,
                    legalEntityId, freightMode, weight, volume, BigDecimal.ZERO, 0, 0,
                    tempControlled, LocalDate.now(), siteId);
            if (quote == null) {
                return;
            }
            jdbc.update("""
                    UPDATE scm_tms_order SET freight_rule_id = ?, chargeable_weight = ?,
                        freight_estimate_amount = ?
                    WHERE tenant_id = ? AND id = ?
                    """, quote.ruleId(), quote.chargeableWeightKg(), quote.totalAmount(), tenantId,
                    orderId);
        } catch (RuntimeException ignored) {
            // SCM-V03 规则未就绪时降级：建单不受影响（PRD SCM-V01a §11.1）。
        }
    }

    private void publishOrderConfirmed(String tenantId, TmsOrderRow order) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("orderId", order.id());
        payload.put("orderNo", order.orderNo());
        payload.put("sourceType", order.sourceType());
        payload.put("customerId", order.customerId());
        payload.put("siteId", order.siteId());
        payload.put("planId", order.planId());
        payload.put("planNo", order.planNo());
        payload.put("carrierId", order.carrierId());
        payload.put("laneId", order.laneId());
        payload.put("requiredDeliveryAt", ScmSupport.iso(order.requiredDeliveryAt()));
        payload.put("isTempControlled", order.isTempControlled());
        payload.put("freightMode", order.freightMode());
        payload.put("totalWeight", ScmSupport.qty(order.totalWeight()));
        payload.put("totalVolume", ScmSupport.qty(order.totalVolume()));
        payload.put("revision", order.version());
        payload.put("effectiveAt", ScmSupport.iso(order.confirmedAt()));
        eventPublisher.publish(ScmTopics.TMS_ORDER_CONFIRMED, ScmTopics.TMS_ORDER_CONFIRMED,
                payload);
    }

    private TmsOrder toOrder(TmsOrderRow row) {
        return new TmsOrder(row.id(), row.orderNo(), row.sourceType(), row.sourceRef(),
                row.legalEntityId(), row.regionId(), row.siteId(), row.customerId(),
                row.customerName(), row.contractId(), row.customerContactName(),
                row.customerContactPhone(), row.originAddress(), row.originCity(),
                row.destAddress(), row.destCity(), ScmSupport.iso(row.requiredPickupAt()),
                ScmSupport.iso(row.requiredDeliveryAt()), row.isTimeoutAccepted(),
                row.isTempControlled(), row.tempMinC(), row.tempMaxC(), row.freightMode(),
                row.freightRuleId(), row.carrierId(), row.carrierName(), row.laneId(),
                row.podRequired(), ScmSupport.qty(row.totalQuantity()),
                ScmSupport.qty(row.totalWeight()), ScmSupport.qty(row.totalVolume()),
                row.packageCount(), ScmSupport.qty(row.chargeableWeight()),
                ScmTmsSupport.amount(row.freightEstimateAmount()), row.planId(), row.planNo(),
                row.shipmentId(), row.shipmentNo(), row.parentOrderId(), row.status(),
                statusLabel(row.status()), ScmSupport.iso(row.submittedAt()),
                ScmSupport.iso(row.confirmedAt()), ScmSupport.iso(row.dispatchedAt()),
                ScmSupport.iso(row.deliveredAt()), row.receiver(), ScmSupport.iso(row.cancelledAt()),
                row.cancelReason(), row.remark(), row.version(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private List<TmsOrderLine> lines(String tenantId, String orderId) {
        return lineRows(tenantId, orderId).stream().map(row -> new TmsOrderLine(row.id(),
                row.lineNo(), row.sourceType(), row.sourceRef(), row.materialId(),
                row.materialCode(), row.materialName(), row.unit(), ScmSupport.qty(row.quantity()),
                ScmSupport.qty(row.unitWeight()), ScmSupport.qty(row.unitVolume()),
                row.packageCount(), ScmSupport.qty(row.weight()), ScmSupport.qty(row.volume()),
                row.goodsNote(), row.tempRequired(), row.isSplitOut())).toList();
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        ORDER_STATUSES.stream().sorted().forEach(status -> counts.put(status, 0));
        jdbc.query("SELECT status, COUNT(*) total FROM scm_tms_order"
                + " WHERE tenant_id = ? AND deleted_at IS NULL GROUP BY status", rs -> {
            counts.put(rs.getString("status"), rs.getInt("total"));
        }, tenantId);
        return counts;
    }

    private static void requireAddress(TmsAddress address, String field) {
        if (address == null || ScmSupport.trimToNull(address.address()) == null) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_ADDRESS,
                    field + " 缺少详细地址，请选择网点或填写地址");
        }
        if (ScmSupport.trimToNull(address.city()) == null) {
            // 网点主数据缺城市时前端无法带出城市：提示到具体字段，避免「无法解析坐标」误导
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_ADDRESS,
                    field + " 缺少城市，请选择已维护城市的网点或手动填写城市");
        }
        if (address.lat() == null || address.lng() == null) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_ADDRESS,
                    field + " 缺少经纬度坐标，请选择网点或在地图选点");
        }
    }

    private static void requireVersion(int current, Integer provided, String code) {
        if (provided == null || provided != current) {
            throw ScmTmsSupport.conflict(code, "订单已被他人更新，请刷新后重试");
        }
    }

    private static String placeholders(int count) {
        return String.join(",", Collections.nCopies(count, "?"));
    }

    private static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "SUBMITTED" -> "已提交";
            case "CONFIRMED" -> "已确认";
            case "DISPATCHED" -> "已派车";
            case "IN_TRANSIT" -> "在途";
            case "DELIVERED" -> "已签收";
            case "CLOSED" -> "已结账";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, ScmTmsSupport.operatorId(),
                ScmTmsSupport.operatorName(), TenantContext.clientId(),
                action, "scm_tms", objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    /**
     * 启动回填/管理端重建：按租户重放全部运单索引投影，补齐历史上未投递到搜索中台的运单。
     * 逐租户设置上下文后发布，事件仍走 Outbox → 搜索服务 /internal/events，索引侧按 docId+version 幂等。
     */
    public int reindexAll() {
        List<String> tenants = jdbc.queryForList(
                "SELECT DISTINCT tenant_id FROM scm_tms_order WHERE deleted_at IS NULL",
                String.class);
        int count = 0;
        for (String tenant : tenants) {
            TenantContext.set("search-backfill", tenant,
                    "search-backfill", "搜索索引回填", Set.of("PLATFORM_ADMIN"),
                    Set.of(), "fl-biz-scm");
            try {
                for (ScmTmsRepository.TmsOrderRow row : jdbc.query(
                        "SELECT id, tenant_id, order_no, source_type, source_ref, source_unique_key, external_ref, "
                                + "legal_entity_id, region_id, site_id, customer_id, customer_name, contract_id, "
                                + "customer_contact_name, customer_contact_phone, origin_site_id, origin_address, "
                                + "origin_city, origin_lat, origin_lng, origin_contact, origin_phone, dest_site_id, "
                                + "dest_address, dest_city, dest_lat, dest_lng, dest_contact, dest_phone, "
                                + "required_pickup_at, required_delivery_at, is_timeout_accepted, "
                                + "is_temp_controlled, temp_min_c, temp_max_c, freight_mode, freight_rule_id, "
                                + "carrier_id, carrier_name, lane_id, pod_required, total_quantity, total_weight, "
                                + "total_volume, package_count, chargeable_weight, freight_estimate_amount, plan_id, "
                                + "plan_no, shipment_id, shipment_no, parent_order_id, status, submitted_at, "
                                + "confirmed_at, confirmed_by, dispatched_at, delivered_at, receiver, cancelled_at, "
                                + "cancel_reason, credit_override_by, remark, version, created_at, created_by, "
                                + "updated_at, updated_by, deleted_at, "
                                + "deleted_by FROM scm_tms_order WHERE tenant_id = ? AND deleted_at IS NULL",
                        ScmTmsRepository.ORDER_MAPPER, tenant)) {
                    indexWaybill(row);
                    count++;
                }
            } finally {
                TenantContext.clear();
            }
        }
        return count;
    }

    /**
     * 统一搜索索引投影（scm 运单）：运单号/客户/起讫城市可检索，权限点 scm:tms:order:read，
     * 单元 SCM-TMS-01；金额仅投预估运费，用于价格区间过滤。
     */
    private void indexWaybill(TmsOrderRow order) {
        String route = (order.originCity() == null ? "-" : order.originCity()) + "→"
                + (order.destCity() == null ? "-" : order.destCity());
        String summary = (order.customerName() == null ? order.customerId() : order.customerName())
                + " · " + route;
        Map<String, Object> doc = SearchIndexEvents.document("scm.waybill", order.id(),
                order.orderNo(), summary, "SCM-TMS-01", "scm:tms:order:read");
        SearchIndexEvents.with(doc, "body", "网点 " + order.siteId() + " 线路 " + route
                + " 状态 " + order.status());
        SearchIndexEvents.with(doc, "ownerId", order.createdBy());
        SearchIndexEvents.with(doc, "orgId", order.siteId());
        SearchIndexEvents.with(doc, "orgPath", order.siteId() == null ? null : "/" + order.siteId());
        SearchIndexEvents.with(doc, "status", order.status());
        SearchIndexEvents.with(doc, "amount", order.freightEstimateAmount());
        SearchIndexEvents.with(doc, "currency", "CNY");
        SearchIndexEvents.with(doc, "keywords", SearchIndexEvents.keywords(order.orderNo(),
                order.customerName(), order.originCity(), order.destCity()));
        SearchIndexEvents.with(doc, "url", "/apps/tms?tab=orders&id=" + order.id());
        doc.put("version", order.version() + 1);
        doc.put("updatedAt", Instant.now().toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }
}

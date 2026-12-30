package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.CarrierRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.ExceptionRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.LaneRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.PlanLineRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.PlanRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.SettlementLineRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.SettlementRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.ShipmentLineRow;
import com.fenglin.cloud.scm.dao.ScmLogisticsRepository.ShipmentRow;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Carrier;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierLane;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierLaneRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.CarrierRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightReconcileRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlement;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementLine;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementLineInput;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.FreightSettlementRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Shipment;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDeliverRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDepartRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentLine;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentPage;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentTrack;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentTrackRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportClaimRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportException;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportExceptionRequest;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlan;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanLine;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanLineInput;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanPage;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportPlanRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * 物流与运输（SCM-04）：承运商与线路、运输计划与配载、运单与状态、轨迹节点、
 * 运费计算与结算对账、运输异常与赔付。
 *
 * <p>状态机：运输计划 {@code PLANNED → DISPATCHED → COMPLETED}（未派车可 {@code CANCELLED}）；
 * 运单 {@code CREATED → IN_TRANSIT → DELIVERED}；
 * 结算单 {@code DRAFT → RECONCILED → CONFIRMED}（差异未消为 {@code DISPUTED}）；
 * 异常 {@code OPEN → CLAIMED → CLOSED}。</p>
 *
 * <p>运费口径：线路起步价 + 计费重量 × 公斤价 + 里程 × 公里价，不低于线路最低收费；
 * 应付金额 = 运费 − 已核定赔付。签收通过发布 {@code fl.scm.shipment.delivered.v1}，
 * 经事务性 Outbox 投递，重复签收返回 409 且不重复投递。</p>
 */
@Service
public class ScmLogisticsService {

    private static final Set<String> CARRIER_TYPES =
            Set.of("TRUCK", "RAIL", "AIR", "SEA", "EXPRESS", "MULTIMODAL");
    private static final Set<String> SERVICE_LEVELS = Set.of("STANDARD", "EXPRESS", "ECONOMY");
    private static final Set<String> SETTLEMENT_CYCLES =
            Set.of("MONTHLY", "SEMI_MONTHLY", "WEEKLY", "ON_DEMAND");
    private static final Set<String> CARRIER_STATUSES = Set.of("ACTIVE", "SUSPENDED");
    private static final Set<String> TRANSPORT_MODES =
            Set.of("TRUCK", "RAIL", "AIR", "SEA", "MULTIMODAL");
    private static final Set<String> PLAN_STATUSES =
            Set.of("DRAFT", "PLANNED", "DISPATCHED", "COMPLETED", "CANCELLED");
    private static final Set<String> SHIPMENT_STATUSES =
            Set.of("CREATED", "IN_TRANSIT", "DELIVERED", "EXCEPTION", "CANCELLED");
    private static final Set<String> TRACK_NODE_TYPES =
            Set.of("PICKUP", "DEPART", "TRANSIT", "ARRIVE", "DELIVERED", "EXCEPTION");
    private static final Set<String> SETTLEMENT_STATUSES =
            Set.of("DRAFT", "RECONCILED", "CONFIRMED", "DISPUTED");
    private static final Set<String> EXCEPTION_TYPES =
            Set.of("DELAY", "DAMAGE", "LOSS", "SHORTAGE", "ACCIDENT");
    private static final Set<String> SEVERITIES = Set.of("LOW", "MEDIUM", "HIGH");
    private static final Set<String> EXCEPTION_STATUSES =
            Set.of("OPEN", "PROCESSING", "CLAIMED", "CLOSED");
    private static final Set<String> CLAIM_DECISIONS = Set.of("APPROVED", "REJECTED");

    /** 对账容差：系统运费与承运商申报差异在该阈值内视为一致。 */
    private static final BigDecimal RECONCILE_TOLERANCE = new BigDecimal("0.01");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ObjectProvider<ScmTmsOrderService> tmsOrderService;

    public ScmLogisticsService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                               AuditClient auditClient,
                               ObjectProvider<ScmTmsOrderService>
                                       tmsOrderService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.tmsOrderService = tmsOrderService;
    }

    // ---------------------------------------------------------------- 承运商与线路

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Carrier> carriers(String keyword, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT c.*, (SELECT COUNT(*) FROM scm_carrier_lane l
                             WHERE l.tenant_id = c.tenant_id AND l.carrier_id = c.id) AS lane_count
                FROM scm_carrier c WHERE c.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(c.code) LIKE ? OR LOWER(c.name) LIKE ?"
                    + " OR LOWER(c.contact_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND c.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY c.code");
        return jdbc.query(sql.toString(), ScmLogisticsRepository.CARRIER_MAPPER, args.toArray())
                .stream().map(this::toCarrier).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Carrier createCarrier(CarrierRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String name = ScmSupport.requireText(request.name(), "承运商名称");
        String code = ScmSupport.trimToNull(request.code());
        String carrierType = ScmSupport.enumValue(request.carrierType(), CARRIER_TYPES,
                "承运商类型", "TRUCK");
        String serviceLevel = ScmSupport.enumValue(request.serviceLevel(), SERVICE_LEVELS,
                "服务等级", "STANDARD");
        String cycle = ScmSupport.enumValue(request.settlementCycle(), SETTLEMENT_CYCLES,
                "结算周期", "MONTHLY");
        String status = ScmSupport.enumValue(request.status(), CARRIER_STATUSES, "承运商状态",
                "ACTIVE");
        String id = ScmSupport.id("car");
        String resolvedCode = code == null ? nextNo(tenantId, "scm_carrier", "code", "CAR") : code;
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_carrier (id, tenant_id, code, name, carrier_type, service_level,
                    contact_name, contact_phone, settlement_cycle, currency, status, remark,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, resolvedCode, name, carrierType, serviceLevel,
                ScmSupport.trimToNull(request.contactName()),
                ScmSupport.trimToNull(request.contactPhone()), cycle, ScmSupport.CURRENCY, status,
                ScmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "SCM_LOGISTICS_CARRIER_CREATE", id, "新增承运商 " + resolvedCode);
        return carrier(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为carrierId 入参、请求体。
     *
     * @param carrierId carrierId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Carrier updateCarrier(String carrierId, CarrierRequest request) {
        String tenantId = ScmSupport.requireTenant();
        CarrierRow existing = requireCarrier(tenantId, carrierId);
        String name = ScmSupport.requireText(request.name(), "承运商名称");
        String carrierType = ScmSupport.enumValue(request.carrierType(), CARRIER_TYPES,
                "承运商类型", existing.carrierType());
        String serviceLevel = ScmSupport.enumValue(request.serviceLevel(), SERVICE_LEVELS,
                "服务等级", existing.serviceLevel());
        String cycle = ScmSupport.enumValue(request.settlementCycle(), SETTLEMENT_CYCLES,
                "结算周期", existing.settlementCycle());
        String status = ScmSupport.enumValue(request.status(), CARRIER_STATUSES, "承运商状态",
                existing.status());
        jdbc.update("""
                UPDATE scm_carrier SET name = ?, carrier_type = ?, service_level = ?,
                    contact_name = ?, contact_phone = ?, settlement_cycle = ?, status = ?,
                    remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, carrierType, serviceLevel, ScmSupport.trimToNull(request.contactName()),
                ScmSupport.trimToNull(request.contactPhone()), cycle, status,
                ScmSupport.trimToNull(request.remark()), Timestamp.from(Instant.now()), tenantId,
                carrierId);
        audit(tenantId, "SCM_LOGISTICS_CARRIER_UPDATE", carrierId, "更新承运商 " + existing.code());
        return carrier(tenantId, carrierId);
    }

    /**
     * 处理相关数据，入参依次为carrierId 入参。
     *
     * @param carrierId carrierId 入参
     *
     * @return 相关数据
     */
    public List<CarrierLane> lanes(String carrierId) {
        String tenantId = ScmSupport.requireTenant();
        requireCarrier(tenantId, carrierId);
        return jdbc.query("SELECT id, tenant_id, carrier_id, lane_code, origin_city, destination_city, "
                + "transport_mode, distance_km, transit_hours, base_freight, price_per_kg, price_per_km, min_charge, "
                + "status, created_at, updated_at FROM scm_carrier_lane WHERE tenant_id = ? AND carrier_id = ?"
                        + " ORDER BY lane_code", ScmLogisticsRepository.LANE_MAPPER, tenantId,
                carrierId).stream().map(this::toLane).toList();
    }

    /** TMS 主数据聚合用：本租户全部线路（跨承运商），供建单时按线路选价。 */
    public List<CarrierLane> allLanes() {
        String tenantId = ScmSupport.requireTenant();
        return jdbc.query("SELECT id, tenant_id, carrier_id, lane_code, origin_city, destination_city, "
                + "transport_mode, distance_km, transit_hours, base_freight, price_per_kg, price_per_km, min_charge, "
                + "status, created_at, updated_at FROM scm_carrier_lane WHERE tenant_id = ? ORDER BY lane_code",
                        ScmLogisticsRepository.LANE_MAPPER, tenantId).stream()
                .map(this::toLane).toList();
    }

    /**
     * 创建相关数据，入参依次为carrierId 入参、请求体。
     *
     * @param carrierId carrierId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public CarrierLane createLane(String carrierId, CarrierLaneRequest request) {
        String tenantId = ScmSupport.requireTenant();
        CarrierRow carrier = requireCarrier(tenantId, carrierId);
        if (!"ACTIVE".equals(carrier.status())) {
            throw ScmSupport.conflict("承运商已暂停服务，不能新增线路");
        }
        String laneCode = ScmSupport.requireText(request.laneCode(), "线路编码");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_carrier_lane"
                + " WHERE tenant_id = ? AND carrier_id = ? AND lane_code = ?", Integer.class,
                tenantId, carrierId, laneCode);
        if (exists != null && exists > 0) {
            throw ScmSupport.conflict("线路编码已存在：" + laneCode);
        }
        String origin = ScmSupport.requireText(request.originCity(), "起运地");
        String destination = ScmSupport.requireText(request.destinationCity(), "目的地");
        String mode = ScmSupport.enumValue(request.transportMode(), TRANSPORT_MODES, "运输方式",
                "TRUCK");
        String status = ScmSupport.enumValue(request.status(), CARRIER_STATUSES, "线路状态",
                "ACTIVE");
        String id = ScmSupport.id("lane");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_carrier_lane (id, tenant_id, carrier_id, lane_code, origin_city,
                    destination_city, transport_mode, distance_km, transit_hours, base_freight,
                    price_per_kg, price_per_km, min_charge, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, carrierId, laneCode, origin, destination, mode,
                nonNegative(request.distanceKm(), "运输里程"),
                nonNegative(request.transitHours(), "在途时长"),
                nonNegative(request.baseFreight(), "起步价"),
                nonNegative(request.pricePerKg(), "公斤价"),
                nonNegative(request.pricePerKm(), "公里价"),
                nonNegative(request.minCharge(), "最低收费"), status, now, now);
        audit(tenantId, "SCM_LOGISTICS_LANE_CREATE", id, "新增承运线路 " + laneCode);
        return toLane(requireLane(tenantId, carrierId, id));
    }

    // ---------------------------------------------------------------- 运输计划与配载

    public TransportPlanPage plans(String keyword, String status, String carrierId, String page,
                                   String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(plan_no) LIKE ? OR LOWER(carrier_name) LIKE ?"
                    + " OR LOWER(lane_code) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (carrierId != null && !carrierId.isBlank()) {
            where.append(" AND carrier_id = ?");
            args.add(carrierId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_transport_plan" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TransportPlan> items = jdbc.query("SELECT id, tenant_id, plan_no, carrier_id, carrier_name, lane_id, "
                + "lane_code, origin_warehouse_id, origin_name, destination_warehouse_id, destination_name, "
                + "plan_date, expected_arrival, transport_mode, status, total_quantity, total_weight, total_volume, "
                + "vehicle_capacity, load_rate, estimated_freight, remark, created_by, dispatched_at, created_at, "
                + "updated_at FROM scm_transport_plan" + where
                        + " ORDER BY plan_date DESC, plan_no DESC LIMIT ? OFFSET ?",
                ScmLogisticsRepository.PLAN_MAPPER, pageArgs.toArray()).stream()
                .map(this::toPlan).toList();
        return new TransportPlanPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId, "scm_transport_plan", PLAN_STATUSES));
    }

    /**
     * 处理明细，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 明细
     */
    public TransportPlanDetail planDetail(String planId) {
        String tenantId = ScmSupport.requireTenant();
        PlanRow row = requirePlan(tenantId, planId);
        Optional<ShipmentRow> shipment = jdbc.query("SELECT id, tenant_id, shipment_no, plan_id, plan_no, "
                + "carrier_id, carrier_name, lane_id, lane_code, origin_name, destination_name, transport_mode, "
                + "status, ship_date, expected_arrival, departed_at, delivered_at, receiver, driver, vehicle_no, "
                + "total_quantity, total_weight, total_volume, freight_amount, deduction_amount, payable_amount, "
                + "settlement_id, settled, remark, created_at, updated_at FROM scm_shipment"
                                + " WHERE tenant_id = ? AND plan_id = ? ORDER BY created_at DESC LIMIT 1",
                        ScmLogisticsRepository.SHIPMENT_MAPPER, tenantId, planId).stream()
                .findFirst();
        return new TransportPlanDetail(toPlan(row), planLines(tenantId, planId),
                shipment.map(this::toShipment).orElse(null));
    }

    /**
     * 新建运输计划：校验收货线路与配载明细，按线路计价规则预计算运费与配载率。
     * 未指定车辆载重上限时按实际计费重量 100% 配载。
     */
    @Transactional
    public TransportPlanDetail createPlan(TransportPlanRequest request) {
        String tenantId = ScmSupport.requireTenant();
        CarrierRow carrier = requireCarrier(tenantId, request.carrierId());
        if (!"ACTIVE".equals(carrier.status())) {
            throw ScmSupport.conflict("承运商已暂停服务，不能新建运输计划");
        }
        LaneRow lane = requireLane(tenantId, carrier.id(), request.laneId());
        if (!"ACTIVE".equals(lane.status())) {
            throw ScmSupport.conflict("承运线路已停用，不能新建运输计划");
        }
        String originWarehouseId = ScmSupport.requireText(request.originWarehouseId(), "起运仓库");
        String destinationWarehouseId = ScmSupport.requireText(request.destinationWarehouseId(),
                "目的仓库");
        String originName = warehouseName(tenantId, originWarehouseId);
        String destinationName = warehouseName(tenantId, destinationWarehouseId);
        LocalDate planDate = ScmSupport.date(request.planDate(), "计划发运日期",
                LocalDate.now());
        LocalDate expectedArrival = ScmSupport.date(request.expectedArrival(), "预计到达日期",
                planDate.plusDays(Math.max(1,
                        (int) Math.ceil(lane.transitHours().doubleValue() / 24))));
        List<TransportPlanLineInput> inputs = ScmSupport.emptyIfNull(request.lines());
        if (inputs.isEmpty()) {
            throw ApiException.badRequest("运输计划至少需要一条配载明细");
        }
        BigDecimal totalQuantity = BigDecimal.ZERO;
        BigDecimal totalWeight = BigDecimal.ZERO;
        BigDecimal totalVolume = BigDecimal.ZERO;
        List<TransportPlanLineInput> normalized = new ArrayList<>();
        for (TransportPlanLineInput input : inputs) {
            String materialCode = ScmSupport.requireText(input.materialCode(), "物料编码");
            BigDecimal quantity = ScmSupport.qty(input.quantity());
            if (quantity.signum() <= 0) {
                throw ApiException.badRequest("配载数量必须大于 0：" + materialCode);
            }
            String sourceType = ScmSupport.enumValue(input.sourceType(),
                    Set.of("SALES_ORDER", "TRANSFER", "PURCHASE_RETURN", "TMS_ORDER"),
                    "来源类型", "TRANSFER");
            normalized.add(new TransportPlanLineInput(sourceType,
                    ScmSupport.trimToNull(input.sourceRef()), ScmSupport.trimToNull(input.materialId()),
                    materialCode, ScmSupport.requireText(input.materialName(), "物料名称"),
                    ScmSupport.requireText(input.unit(), "计量单位"), quantity,
                    ScmSupport.qty(input.weight()), ScmSupport.qty(input.volume())));
            totalQuantity = totalQuantity.add(quantity);
            totalWeight = totalWeight.add(ScmSupport.qty(input.weight()));
            totalVolume = totalVolume.add(ScmSupport.qty(input.volume()));
        }
        BigDecimal capacity = request.vehicleCapacity() == null
                || request.vehicleCapacity().signum() <= 0 ? totalWeight : ScmSupport.qty(
                request.vehicleCapacity());
        BigDecimal loadRate = capacity.signum() <= 0 ? BigDecimal.ZERO
                : ScmSupport.amount(totalWeight.multiply(new BigDecimal("100"))
                        .divide(capacity, 4, RoundingMode.HALF_UP));
        BigDecimal freight = laneFreight(lane, totalWeight);
        String id = ScmSupport.id("tp");
        String planNo = nextNo(tenantId, "scm_transport_plan", "plan_no", "TP");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_transport_plan (id, tenant_id, plan_no, carrier_id, carrier_name,
                    lane_id, lane_code, origin_warehouse_id, origin_name, destination_warehouse_id,
                    destination_name, plan_date, expected_arrival, transport_mode, status,
                    total_quantity, total_weight, total_volume, vehicle_capacity, load_rate,
                    estimated_freight, remark, created_by, dispatched_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?, ?, ?, ?, ?, ?, ?, ?,
                    NULL, ?, ?)
                """, id, tenantId, planNo, carrier.id(), carrier.name(), lane.id(), lane.laneCode(),
                originWarehouseId, originName, destinationWarehouseId, destinationName, planDate,
                expectedArrival, lane.transportMode(), totalQuantity, totalWeight, totalVolume,
                capacity, loadRate, freight, ScmSupport.trimToNull(request.remark()),
                ScmSupport.operatorName(), now, now);
        int lineNo = 1;
        for (TransportPlanLineInput input : normalized) {
            jdbc.update("""
                    INSERT INTO scm_transport_plan_line (id, tenant_id, plan_id, line_no,
                        source_type, source_ref, material_id, material_code, material_name, unit,
                        quantity, weight, volume, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("tpl"), tenantId, id, lineNo++, input.sourceType(),
                    input.sourceRef(), input.materialId(), input.materialCode(),
                    input.materialName(), input.unit(), input.quantity(), input.weight(),
                    input.volume(), now);
        }
        audit(tenantId, "SCM_LOGISTICS_PLAN_CREATE", id, "新建运输计划 " + planNo);
        return planDetail(id);
    }

    /**
     * 派车：由运输计划生成运单（含配载明细与首个轨迹节点），计划置为已派车。
     */
    @Transactional
    public Shipment dispatchPlan(String planId) {
        String tenantId = ScmSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"PLANNED".equals(plan.status()) && !"DRAFT".equals(plan.status())) {
            throw ScmSupport.conflict("仅待派车的运输计划可以生成运单，当前状态：" + plan.status());
        }
        LaneRow lane = requireLane(tenantId, plan.carrierId(), plan.laneId());
        BigDecimal freight = laneFreight(lane, plan.totalWeight());
        String shipmentId = ScmSupport.id("shp");
        String shipmentNo = nextNo(tenantId, "scm_shipment", "shipment_no", "SHP");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_shipment (id, tenant_id, shipment_no, plan_id, plan_no, carrier_id,
                    carrier_name, lane_id, lane_code, origin_name, destination_name, transport_mode,
                    status, ship_date, expected_arrival, departed_at, delivered_at, receiver,
                    driver, vehicle_no, total_quantity, total_weight, total_volume, freight_amount,
                    deduction_amount, payable_amount, settlement_id, settled, remark, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'CREATED', ?, ?, NULL, NULL, NULL,
                    NULL, NULL, ?, ?, ?, ?, 0.00, ?, NULL, FALSE, ?, ?, ?)
                """, shipmentId, tenantId, shipmentNo, plan.id(), plan.planNo(), plan.carrierId(),
                plan.carrierName(), plan.laneId(), plan.laneCode(), plan.originName(),
                plan.destinationName(), plan.transportMode(), plan.planDate(), plan.expectedArrival(),
                plan.totalQuantity(), plan.totalWeight(), plan.totalVolume(), freight, freight,
                ScmSupport.trimToNull(plan.remark()), now, now);
        for (PlanLineRow line : planLineRows(tenantId, planId)) {
            jdbc.update("""
                    INSERT INTO scm_shipment_line (id, tenant_id, shipment_id, line_no, source_type,
                        source_ref, material_id, material_code, material_name, unit, quantity,
                        weight, volume, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("shl"), tenantId, shipmentId, line.lineNo(), line.sourceType(),
                    line.sourceRef(), line.materialId(), line.materialCode(), line.materialName(),
                    line.unit(), line.quantity(), line.weight(), line.volume(), now);
        }
        insertTrack(tenantId, shipmentId, "PICKUP", plan.originName(),
                "运输计划派车，运单已生成", now);
        jdbc.update("""
                UPDATE scm_transport_plan SET status = 'DISPATCHED', dispatched_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, planId);
        audit(tenantId, "SCM_LOGISTICS_PLAN_DISPATCH", planId, "运输计划派车生成运单 " + shipmentNo);
        return toShipment(requireShipment(tenantId, shipmentId));
    }

    /**
     * 取消相关数据，入参依次为planId 入参、变更原因。
     *
     * @param planId planId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public TransportPlan cancelPlan(String planId, String reason) {
        String tenantId = ScmSupport.requireTenant();
        PlanRow plan = requirePlan(tenantId, planId);
        if (!"PLANNED".equals(plan.status()) && !"DRAFT".equals(plan.status())) {
            throw ScmSupport.conflict("仅未派车的运输计划可以取消，当前状态：" + plan.status());
        }
        jdbc.update("""
                UPDATE scm_transport_plan SET status = 'CANCELLED', remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmSupport.trimToNull(reason) == null ? plan.remark() : reason,
                Timestamp.from(Instant.now()), tenantId, planId);
        audit(tenantId, "SCM_LOGISTICS_PLAN_CANCEL", planId, "取消运输计划 " + plan.planNo());
        return toPlan(requirePlan(tenantId, planId));
    }

    // ---------------------------------------------------------------- 运单与轨迹

    public ShipmentPage shipments(String keyword, String status, String carrierId, String page,
                                  String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(shipment_no) LIKE ? OR LOWER(carrier_name) LIKE ?"
                    + " OR LOWER(destination_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (carrierId != null && !carrierId.isBlank()) {
            where.append(" AND carrier_id = ?");
            args.add(carrierId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_shipment" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Shipment> items = jdbc.query("SELECT id, tenant_id, shipment_no, plan_id, plan_no, carrier_id, "
                + "carrier_name, lane_id, lane_code, origin_name, destination_name, transport_mode, status, "
                + "ship_date, expected_arrival, departed_at, delivered_at, receiver, driver, vehicle_no, "
                + "total_quantity, total_weight, total_volume, freight_amount, deduction_amount, payable_amount, "
                + "settlement_id, settled, remark, created_at, updated_at FROM scm_shipment" + where
                        + " ORDER BY ship_date DESC, shipment_no DESC LIMIT ? OFFSET ?",
                ScmLogisticsRepository.SHIPMENT_MAPPER, pageArgs.toArray()).stream()
                .map(this::toShipment).toList();
        return new ShipmentPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId, "scm_shipment", SHIPMENT_STATUSES));
    }

    /**
     * 处理明细，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 明细
     */
    public ShipmentDetail shipmentDetail(String shipmentId) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow row = requireShipment(tenantId, shipmentId);
        return new ShipmentDetail(toShipment(row), shipmentLines(tenantId, shipmentId),
                tracks(tenantId, shipmentId), exceptions(null, shipmentId, null));
    }

    /**
     * 新增相关数据，入参依次为shipmentId 入参、请求体。
     *
     * @param shipmentId shipmentId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ShipmentTrack addTrack(String shipmentId, ShipmentTrackRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        if ("CANCELLED".equals(shipment.status())) {
            throw ScmSupport.conflict("运单已取消，不能追加轨迹");
        }
        String nodeType = ScmSupport.enumValue(request.nodeType(), TRACK_NODE_TYPES, "轨迹节点类型",
                "TRANSIT");
        Timestamp nodeTime = request.nodeTime() == null || request.nodeTime().isBlank()
                ? Timestamp.from(Instant.now()) : parseTimestamp(request.nodeTime(), "轨迹时间");
        String id = insertTrack(tenantId, shipmentId, nodeType,
                ScmSupport.trimToNull(request.location()),
                ScmSupport.trimToNull(request.description()), nodeTime);
        return tracks(tenantId, shipmentId).stream().filter(item -> item.id().equals(id))
                .findFirst().orElseThrow(() -> ApiException.notFound("轨迹节点不存在"));
    }

    /**
     * 处理相关数据，入参依次为shipmentId 入参、请求体。
     *
     * @param shipmentId shipmentId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Shipment depart(String shipmentId, ShipmentDepartRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        if (!"CREATED".equals(shipment.status())) {
            throw ScmSupport.conflict("仅待发运运单可以发车，当前状态：" + shipment.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        String driver = ScmSupport.trimToNull(request == null ? null : request.driver());
        String vehicleNo = ScmSupport.trimToNull(request == null ? null : request.vehicleNo());
        jdbc.update("""
                UPDATE scm_shipment SET status = 'IN_TRANSIT', departed_at = ?, driver = ?,
                    vehicle_no = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, driver == null ? shipment.driver() : driver,
                vehicleNo == null ? shipment.vehicleNo() : vehicleNo, now, tenantId, shipmentId);
        insertTrack(tenantId, shipmentId, "DEPART",
                ScmSupport.trimToNull(request == null ? null : request.location()),
                ScmSupport.trimToNull(request == null ? null : request.description()) == null
                        ? "车辆发车，运单进入在途" : request.description(), now);
        audit(tenantId, "SCM_LOGISTICS_SHIPMENT_DEPART", shipmentId,
                "运单发车 " + shipment.shipmentNo());
        return toShipment(requireShipment(tenantId, shipmentId));
    }

    /**
     * 签收：运单置为已签收，按线路重算运费并扣减已核定赔付，发布一次签收事件。
     */
    @Transactional
    public Shipment deliver(String shipmentId, ShipmentDeliverRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        if (!"CREATED".equals(shipment.status()) && !"IN_TRANSIT".equals(shipment.status())) {
            throw ScmSupport.conflict("仅待发运或运输中的运单可以签收，当前状态：" + shipment.status());
        }
        String receiver = ScmSupport.requireText(request == null ? null : request.receiver(), "签收人");
        Timestamp deliveredAt = request == null || request.deliveredAt() == null
                || request.deliveredAt().isBlank() ? Timestamp.from(Instant.now())
                : parseTimestamp(request.deliveredAt(), "签收时间");
        LaneRow lane = requireLane(tenantId, shipment.carrierId(), shipment.laneId());
        BigDecimal freight = laneFreight(lane, shipment.totalWeight());
        BigDecimal deduction = approvedCompensation(tenantId, shipmentId);
        BigDecimal payable = freight.subtract(deduction);
        if (payable.signum() < 0) {
            payable = BigDecimal.ZERO;
        }
        jdbc.update("""
                UPDATE scm_shipment SET status = 'DELIVERED', delivered_at = ?, receiver = ?,
                    freight_amount = ?, deduction_amount = ?, payable_amount = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, deliveredAt, receiver, freight, deduction, ScmSupport.amount(payable),
                Timestamp.from(Instant.now()), tenantId, shipmentId);
        insertTrack(tenantId, shipmentId, "DELIVERED",
                ScmSupport.trimToNull(request == null ? null : request.location()),
                ScmSupport.trimToNull(request == null ? null : request.description()) == null
                        ? "客户签收" : request.description(), deliveredAt);
        ShipmentRow delivered = requireShipment(tenantId, shipmentId);
        publishDelivered(tenantId, delivered);
        ScmTmsOrderService tmsOrder = tmsOrderService.getIfAvailable();
        if (tmsOrder != null) {
            tmsOrder.markDelivered(tenantId, shipmentId, deliveredAt, receiver);
        }
        audit(tenantId, "SCM_LOGISTICS_SHIPMENT_DELIVER", shipmentId,
                "运单签收 " + delivered.shipmentNo() + "，签收人 " + receiver);
        return toShipment(delivered);
    }

    /**
     * 运费计算：按线路计价规则与计费重量重算运费，并同步应付金额。
     */
    @Transactional
    public Shipment calculateFreight(String shipmentId) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        LaneRow lane = requireLane(tenantId, shipment.carrierId(), shipment.laneId());
        BigDecimal freight = laneFreight(lane, shipment.totalWeight());
        BigDecimal deduction = approvedCompensation(tenantId, shipmentId);
        BigDecimal payable = freight.subtract(deduction).max(BigDecimal.ZERO);
        jdbc.update("""
                UPDATE scm_shipment SET freight_amount = ?, deduction_amount = ?,
                    payable_amount = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, freight, deduction, ScmSupport.amount(payable),
                Timestamp.from(Instant.now()), tenantId, shipmentId);
        return toShipment(requireShipment(tenantId, shipmentId));
    }

    /**
     * 宿主契约增量（SCM-V01b §11.3）：派车后回写运单车辆/司机快照。
     * 不 ALTER 内核表，只更新既有 {@code driver}/{@code vehicle_no} 列；运单状态仍由本域状态机驱动。
     */
    @Transactional
    public Shipment assignShipment(String shipmentId, String driver, String vehicleNo) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        if ("CANCELLED".equals(shipment.status()) || "DELIVERED".equals(shipment.status())) {
            throw ScmSupport.conflict("运单已取消或已签收，不能回写车辆与司机");
        }
        String resolvedDriver = ScmSupport.trimToNull(driver);
        String resolvedVehicle = ScmSupport.trimToNull(vehicleNo);
        jdbc.update("""
                UPDATE scm_shipment SET driver = ?, vehicle_no = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, resolvedDriver == null ? shipment.driver() : resolvedDriver,
                resolvedVehicle == null ? shipment.vehicleNo() : resolvedVehicle,
                Timestamp.from(Instant.now()), tenantId, shipmentId);
        audit(tenantId, "SCM_LOGISTICS_SHIPMENT_ASSIGN", shipmentId,
                "运单回写车辆 " + resolvedVehicle + "、司机 " + resolvedDriver);
        return toShipment(requireShipment(tenantId, shipmentId));
    }

    // ---------------------------------------------------------------- 运费结算与对账

    /**
     * 处理相关数据，入参依次为状态、carrierId 入参、periodNo 入参。
     *
     * @param status 状态
     *
     * @param carrierId carrierId 入参
     *
     * @param periodNo periodNo 入参
     *
     * @return 相关数据
     */
    public List<FreightSettlement> settlements(String status, String carrierId, String periodNo) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, settlement_no, carrier_id, carrier_name, "
                + "period_no, status, currency, shipment_count, matched_count, mismatch_count, total_freight, "
                + "total_deduction, payable_amount, variance_amount, prepared_by, prepared_at, reconciled_at, "
                + "confirmed_at, remark, created_at, updated_at FROM scm_freight_settlement"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (carrierId != null && !carrierId.isBlank()) {
            sql.append(" AND carrier_id = ?");
            args.add(carrierId.trim());
        }
        if (periodNo != null && !periodNo.isBlank()) {
            sql.append(" AND period_no = ?");
            args.add(periodNo.trim());
        }
        sql.append(" ORDER BY period_no DESC, settlement_no DESC");
        return jdbc.query(sql.toString(), ScmLogisticsRepository.SETTLEMENT_MAPPER, args.toArray())
                .stream().map(this::toSettlement).toList();
    }

    /**
     * 处理明细，入参依次为settlementId 入参。
     *
     * @param settlementId settlementId 入参
     *
     * @return 明细
     */
    public FreightSettlementDetail settlementDetail(String settlementId) {
        String tenantId = ScmSupport.requireTenant();
        SettlementRow row = requireSettlement(tenantId, settlementId);
        return new FreightSettlementDetail(toSettlement(row), settlementLines(tenantId, settlementId));
    }

    /**
     * 生成账期结算单：汇总该承运商本账期已签收且未结算的运单，
     * 按“运费 − 核定赔付”计算应付，承运商申报金额默认取系统核定值。
     */
    @Transactional
    public FreightSettlementDetail createSettlement(FreightSettlementRequest request) {
        String tenantId = ScmSupport.requireTenant();
        CarrierRow carrier = requireCarrier(tenantId, request.carrierId());
        YearMonth period = parsePeriod(request.periodNo());
        String periodNo = period.toString();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_freight_settlement"
                        + " WHERE tenant_id = ? AND carrier_id = ? AND period_no = ?", Integer.class,
                tenantId, carrier.id(), periodNo);
        if (exists != null && exists > 0) {
            throw ScmSupport.conflict("该承运商账期已存在结算单：" + periodNo);
        }
        LocalDate start = period.atDay(1);
        LocalDate end = period.plusMonths(1).atDay(1);
        List<ShipmentRow> candidates = jdbc.query("""
                        SELECT id, tenant_id, shipment_no, plan_id, plan_no, carrier_id, carrier_name, lane_id,
                               lane_code, origin_name, destination_name, transport_mode, status, ship_date,
                               expected_arrival, departed_at, delivered_at, receiver, driver, vehicle_no,
                               total_quantity, total_weight, total_volume, freight_amount, deduction_amount,
                               payable_amount, settlement_id, settled, remark, created_at,
                               updated_at FROM scm_shipment
                        WHERE tenant_id = ? AND carrier_id = ? AND status = 'DELIVERED'
                          AND settled = FALSE AND ship_date >= ? AND ship_date < ?
                        ORDER BY ship_date, shipment_no
                        """, ScmLogisticsRepository.SHIPMENT_MAPPER, tenantId, carrier.id(),
                Date.valueOf(start), Date.valueOf(end));
        if (candidates.isEmpty()) {
            throw ApiException.badRequest("该承运商账期无待结算运单：" + periodNo);
        }
        String id = ScmSupport.id("fs");
        String settlementNo = nextNo(tenantId, "scm_freight_settlement", "settlement_no", "FS");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal totalFreight = BigDecimal.ZERO;
        BigDecimal totalDeduction = BigDecimal.ZERO;
        BigDecimal payable = BigDecimal.ZERO;
        jdbc.update("""
                INSERT INTO scm_freight_settlement (id, tenant_id, settlement_no, carrier_id,
                    carrier_name, period_no, status, currency, shipment_count, matched_count,
                    mismatch_count, total_freight, total_deduction, payable_amount,
                    variance_amount, prepared_by, prepared_at, reconciled_at, confirmed_at,
                    remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, 0, 0, 0.00, 0.00, 0.00, 0.00, ?, ?,
                    NULL, NULL, ?, ?, ?)
                """, id, tenantId, settlementNo, carrier.id(), carrier.name(), periodNo,
                ScmSupport.CURRENCY, candidates.size(), ScmSupport.operatorName(), now,
                ScmSupport.trimToNull(request.remark()), now, now);
        int matched = 0;
        for (ShipmentRow shipment : candidates) {
            BigDecimal freight = ScmSupport.amount(shipment.freightAmount());
            BigDecimal deduction = approvedCompensation(tenantId, shipment.id());
            BigDecimal linePayable = freight.subtract(deduction).max(BigDecimal.ZERO);
            jdbc.update("""
                    INSERT INTO scm_freight_settlement_line (id, tenant_id, settlement_id,
                        shipment_id, shipment_no, ship_date, freight_amount, deduction_amount,
                        carrier_amount, variance_amount, matched, remark, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 0.00, TRUE, ?, ?)
                    """, ScmSupport.id("fsl"), tenantId, id, shipment.id(), shipment.shipmentNo(),
                    Date.valueOf(shipment.shipDate()), freight, deduction, linePayable,
                    "承运商申报金额待对账", now);
            jdbc.update("UPDATE scm_shipment SET settlement_id = ?, updated_at = ?"
                            + " WHERE tenant_id = ? AND id = ?", id, now, tenantId, shipment.id());
            totalFreight = totalFreight.add(freight);
            totalDeduction = totalDeduction.add(deduction);
            payable = payable.add(linePayable);
            matched++;
        }
        updateSettlementTotals(tenantId, id, totalFreight, totalDeduction, payable,
                BigDecimal.ZERO, matched, 0, "DRAFT", now, null, null);
        audit(tenantId, "SCM_LOGISTICS_SETTLEMENT_CREATE", id,
                "生成运费结算单 " + settlementNo + "，运单 " + candidates.size() + " 张");
        return new FreightSettlementDetail(toSettlement(requireSettlement(tenantId, id)),
                settlementLines(tenantId, id));
    }

    /**
     * 结算对账：承运商申报金额与系统核定金额比对，差异超出容差置为争议待处理。
     */
    @Transactional
    public FreightSettlementDetail reconcile(String settlementId, FreightReconcileRequest request) {
        String tenantId = ScmSupport.requireTenant();
        SettlementRow settlement = requireSettlement(tenantId, settlementId);
        if (!"DRAFT".equals(settlement.status()) && !"DISPUTED".equals(settlement.status())) {
            throw ScmSupport.conflict("仅草稿或争议结算单可以对账，当前状态：" + settlement.status());
        }
        Map<String, FreightSettlementLineInput> declared = new LinkedHashMap<>();
        if (request != null) {
            for (FreightSettlementLineInput input : ScmSupport.emptyIfNull(request.lines())) {
                if (input.shipmentId() != null) {
                    declared.put(input.shipmentId(), input);
                }
            }
        }
        Timestamp now = Timestamp.from(Instant.now());
        List<SettlementLineRow> lines = settlementLineRows(tenantId, settlementId);
        BigDecimal totalFreight = BigDecimal.ZERO;
        BigDecimal totalDeduction = BigDecimal.ZERO;
        BigDecimal payable = BigDecimal.ZERO;
        BigDecimal varianceTotal = BigDecimal.ZERO;
        int matched = 0;
        for (SettlementLineRow line : lines) {
            FreightSettlementLineInput input = declared.get(line.shipmentId());
            BigDecimal carrierAmount = input == null || input.carrierAmount() == null
                    ? line.carrierAmount() : ScmSupport.amount(input.carrierAmount());
            BigDecimal net = line.freightAmount().subtract(line.deductionAmount());
            BigDecimal variance = ScmSupport.amount(carrierAmount.subtract(net));
            boolean lineMatched = variance.abs().compareTo(RECONCILE_TOLERANCE) <= 0;
            jdbc.update("""
                    UPDATE scm_freight_settlement_line SET carrier_amount = ?, variance_amount = ?,
                        matched = ?, remark = ? WHERE tenant_id = ? AND id = ?
                    """, carrierAmount, variance, lineMatched,
                    input == null || input.remark() == null ? line.remark() : input.remark(),
                    tenantId, line.id());
            totalFreight = totalFreight.add(line.freightAmount());
            totalDeduction = totalDeduction.add(line.deductionAmount());
            payable = payable.add(net);
            if (lineMatched) {
                matched++;
            } else {
                varianceTotal = varianceTotal.add(variance);
            }
        }
        int mismatch = lines.size() - matched;
        String status = mismatch == 0 ? "RECONCILED" : "DISPUTED";
        updateSettlementTotals(tenantId, settlementId, totalFreight, totalDeduction, payable,
                varianceTotal, matched, mismatch, status, settlement.createdAt(), now,
                settlement.confirmedAt());
        audit(tenantId, "SCM_LOGISTICS_SETTLEMENT_RECONCILE", settlementId,
                "运费对账完成，一致 " + matched + " 张，差异 " + mismatch + " 张");
        return new FreightSettlementDetail(toSettlement(requireSettlement(tenantId, settlementId)),
                settlementLines(tenantId, settlementId));
    }

    /**
     * 结算确认：对账一致后锁定应付金额，并标记运单已结算。
     */
    @Transactional
    public FreightSettlementDetail confirmSettlement(String settlementId) {
        String tenantId = ScmSupport.requireTenant();
        SettlementRow settlement = requireSettlement(tenantId, settlementId);
        if ("CONFIRMED".equals(settlement.status())) {
            throw ScmSupport.conflict("结算单已确认，不能重复提交");
        }
        if (!"RECONCILED".equals(settlement.status())) {
            throw ScmSupport.conflict("结算单尚未对账一致，不能确认，当前状态：" + settlement.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_freight_settlement SET status = 'CONFIRMED', confirmed_at = ?,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, settlementId);
        jdbc.update("""
                UPDATE scm_shipment SET settled = TRUE, updated_at = ?
                WHERE tenant_id = ? AND settlement_id = ?
                """, now, tenantId, settlementId);
        audit(tenantId, "SCM_LOGISTICS_SETTLEMENT_CONFIRM", settlementId,
                "运费结算确认 " + settlement.settlementNo() + "，应付 " + settlement.payableAmount());
        return new FreightSettlementDetail(toSettlement(requireSettlement(tenantId, settlementId)),
                settlementLines(tenantId, settlementId));
    }

    // ---------------------------------------------------------------- 运输异常与赔付

    /**
     * 处理相关数据，入参依次为状态、shipmentId 入参、类型。
     *
     * @param status 状态
     *
     * @param shipmentId shipmentId 入参
     *
     * @param type 类型
     *
     * @return 相关数据
     */
    public List<TransportException> exceptions(String status, String shipmentId, String type) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT e.*, (SELECT s.carrier_name FROM scm_shipment s"
                + " WHERE s.tenant_id = e.tenant_id AND s.id = e.shipment_id) AS carrier_name"
                + " FROM scm_transport_exception e WHERE e.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            sql.append(" AND e.status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (shipmentId != null && !shipmentId.isBlank()) {
            sql.append(" AND e.shipment_id = ?");
            args.add(shipmentId.trim());
        }
        if (type != null && !type.isBlank()) {
            sql.append(" AND e.exception_type = ?");
            args.add(type.trim().toUpperCase());
        }
        sql.append(" ORDER BY e.occurred_at DESC, e.exception_no DESC");
        return jdbc.query(sql.toString(), ScmLogisticsRepository.EXCEPTION_MAPPER, args.toArray())
                .stream().map(this::toException).toList();
    }

    /**
     * 处理异常，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 异常
     */
    @Transactional
    public TransportException raiseException(TransportExceptionRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentRow shipment = requireShipment(tenantId, request.shipmentId());
        String type = ScmSupport.enumValue(request.exceptionType(), EXCEPTION_TYPES, "异常类型",
                "DELAY");
        String severity = ScmSupport.enumValue(request.severity(), SEVERITIES, "异常等级",
                "MEDIUM");
        Timestamp occurredAt = request.occurredAt() == null || request.occurredAt().isBlank()
                ? Timestamp.from(Instant.now()) : parseTimestamp(request.occurredAt(), "发生时间");
        BigDecimal claimAmount = ScmSupport.amount(request.claimAmount());
        String id = ScmSupport.id("tex");
        String exceptionNo = nextNo(tenantId, "scm_transport_exception", "exception_no", "EX");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO scm_transport_exception (id, tenant_id, exception_no, shipment_id,
                    shipment_no, carrier_id, exception_type, severity, status, occurred_at,
                    description, claim_amount, compensation_amount, claim_status, claimed_at,
                    closed_at, handler, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, 0.00, 'NONE', NULL, NULL, ?, ?, ?)
                """, id, tenantId, exceptionNo, shipment.id(), shipment.shipmentNo(),
                shipment.carrierId(), type, severity, occurredAt,
                ScmSupport.trimToNull(request.description()), claimAmount,
                ScmSupport.operatorName(), now, now);
        audit(tenantId, "SCM_LOGISTICS_EXCEPTION_RAISE", id, "运单异常 " + exceptionNo);
        return toException(requireException(tenantId, id));
    }

    /**
     * 赔付核定：按承运商责任核定赔付金额，同步运单应付金额（运费 − 赔付）。
     */
    @Transactional
    public TransportException claim(String exceptionId, TransportClaimRequest request) {
        String tenantId = ScmSupport.requireTenant();
        ExceptionRow exception = requireException(tenantId, exceptionId);
        if ("CLOSED".equals(exception.status())) {
            throw ScmSupport.conflict("异常已关闭，不能再次核定赔付");
        }
        String decision = ScmSupport.enumValue(request == null ? null : request.decision(),
                CLAIM_DECISIONS, "赔付结论", "APPROVED");
        Timestamp now = Timestamp.from(Instant.now());
        BigDecimal compensation = "APPROVED".equals(decision)
                ? ScmSupport.amount(request == null ? null : request.compensationAmount())
                : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        if (compensation.compareTo(ScmSupport.amount(exception.claimAmount())) > 0) {
            throw ApiException.badRequest("核定赔付金额不能大于申请赔付金额");
        }
        jdbc.update("""
                UPDATE scm_transport_exception SET status = ?, claim_status = ?,
                    compensation_amount = ?, claimed_at = ?, handler = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, "APPROVED".equals(decision) ? "CLAIMED" : "PROCESSING", decision, compensation,
                now, ScmSupport.operatorName(), now, tenantId, exceptionId);
        refreshShipmentPayable(tenantId, exception.shipmentId());
        audit(tenantId, "SCM_LOGISTICS_EXCEPTION_CLAIM", exceptionId,
                "异常赔付核定 " + exception.exceptionNo() + "，" + decision + " " + compensation);
        return toException(requireException(tenantId, exceptionId));
    }

    /**
     * 关闭异常，入参依次为异常。
     *
     * @param exceptionId 异常
     *
     * @return 异常
     */
    @Transactional
    public TransportException closeException(String exceptionId) {
        String tenantId = ScmSupport.requireTenant();
        ExceptionRow exception = requireException(tenantId, exceptionId);
        if ("CLOSED".equals(exception.status())) {
            throw ScmSupport.conflict("异常已关闭，不能重复关闭");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE scm_transport_exception SET status = 'CLOSED', closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, now, tenantId, exceptionId);
        audit(tenantId, "SCM_LOGISTICS_EXCEPTION_CLOSE", exceptionId,
                "异常关闭 " + exception.exceptionNo());
        return toException(requireException(tenantId, exceptionId));
    }

    // ---------------------------------------------------------------- 内部计算与查询

    /**
     * 线路运费 = max(最低收费, 起步价 + 计费重量 × 公斤价 + 里程 × 公里价)。
     */
    BigDecimal laneFreight(LaneRow lane, BigDecimal weight) {
        BigDecimal byWeight = ScmSupport.qty(weight).multiply(lane.pricePerKg());
        BigDecimal byDistance = lane.distanceKm().multiply(lane.pricePerKm());
        BigDecimal total = lane.baseFreight().add(byWeight).add(byDistance);
        return ScmSupport.amount(total.max(lane.minCharge()));
    }

    private void refreshShipmentPayable(String tenantId, String shipmentId) {
        ShipmentRow shipment = requireShipment(tenantId, shipmentId);
        BigDecimal deduction = approvedCompensation(tenantId, shipmentId);
        BigDecimal payable = shipment.freightAmount().subtract(deduction).max(BigDecimal.ZERO);
        jdbc.update("""
                UPDATE scm_shipment SET deduction_amount = ?, payable_amount = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmSupport.amount(deduction), ScmSupport.amount(payable),
                Timestamp.from(Instant.now()), tenantId, shipmentId);
    }

    private BigDecimal approvedCompensation(String tenantId, String shipmentId) {
        BigDecimal sum = jdbc.queryForObject("""
                SELECT COALESCE(SUM(compensation_amount), 0) FROM scm_transport_exception
                WHERE tenant_id = ? AND shipment_id = ? AND claim_status = 'APPROVED'
                """, BigDecimal.class, tenantId, shipmentId);
        return ScmSupport.amount(sum);
    }

    private void publishDelivered(String tenantId, ShipmentRow shipment) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("shipmentId", shipment.id());
        payload.put("shipmentNo", shipment.shipmentNo());
        payload.put("tenantId", tenantId);
        payload.put("planId", shipment.planId());
        payload.put("planNo", shipment.planNo());
        payload.put("carrierId", shipment.carrierId());
        payload.put("carrierName", shipment.carrierName());
        payload.put("originName", shipment.originName());
        payload.put("destinationName", shipment.destinationName());
        payload.put("transportMode", shipment.transportMode());
        payload.put("shipDate", ScmSupport.dateText(shipment.shipDate()));
        payload.put("deliveredAt", ScmSupport.iso(shipment.deliveredAt()));
        payload.put("receiver", shipment.receiver());
        payload.put("onTime", shipment.expectedArrival() == null || shipment.deliveredAt() == null
                || !shipment.deliveredAt().toLocalDateTime().toLocalDate()
                .isAfter(shipment.expectedArrival()));
        payload.put("totalQuantity", ScmSupport.qty(shipment.totalQuantity()));
        payload.put("totalWeight", ScmSupport.qty(shipment.totalWeight()));
        payload.put("freightAmount", ScmSupport.amount(shipment.freightAmount()));
        payload.put("payableAmount", ScmSupport.amount(shipment.payableAmount()));
        List<Map<String, Object>> lines = new ArrayList<>();
        for (ShipmentLineRow line : shipmentLineRows(tenantId, shipment.id())) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("materialId", line.materialId());
            item.put("materialCode", line.materialCode());
            item.put("materialName", line.materialName());
            item.put("unit", line.unit());
            item.put("quantity", ScmSupport.qty(line.quantity()));
            item.put("weight", ScmSupport.qty(line.weight()));
            lines.add(item);
        }
        payload.put("lines", lines);
        eventPublisher.publish(ScmTopics.SHIPMENT_DELIVERED, ScmTopics.SHIPMENT_DELIVERED, payload);
    }

    private void updateSettlementTotals(String tenantId, String settlementId, BigDecimal freight,
                                        BigDecimal deduction, BigDecimal payable,
                                        BigDecimal variance, int matched, int mismatch,
                                        String status, Timestamp preparedAt,
                                        Timestamp reconciledAt, Timestamp confirmedAt) {
        jdbc.update("""
                UPDATE scm_freight_settlement SET total_freight = ?, total_deduction = ?,
                    payable_amount = ?, variance_amount = ?, matched_count = ?, mismatch_count = ?,
                    status = ?, prepared_at = ?, reconciled_at = ?, confirmed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmSupport.amount(freight), ScmSupport.amount(deduction),
                ScmSupport.amount(payable), ScmSupport.amount(variance), matched, mismatch, status,
                preparedAt, reconciledAt, confirmedAt, Timestamp.from(Instant.now()), tenantId,
                settlementId);
    }

    private String insertTrack(String tenantId, String shipmentId, String nodeType, String location,
                               String description, Timestamp nodeTime) {
        String id = ScmSupport.id("trk");
        jdbc.update("""
                INSERT INTO scm_shipment_track (id, tenant_id, shipment_id, node_type, location,
                    description, operator, node_time, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, shipmentId, nodeType, location, description,
                ScmSupport.operatorName(), nodeTime, Timestamp.from(Instant.now()));
        return id;
    }

    private List<PlanLineRow> planLineRows(String tenantId, String planId) {
        return jdbc.query("SELECT id, tenant_id, plan_id, line_no, source_type, source_ref, material_id, "
                + "material_code, material_name, unit, quantity, weight, volume, "
                + "created_at FROM scm_transport_plan_line WHERE tenant_id = ? AND plan_id = ?"
                + " ORDER BY line_no", ScmLogisticsRepository.PLAN_LINE_MAPPER, tenantId, planId);
    }

    private List<TransportPlanLine> planLines(String tenantId, String planId) {
        return planLineRows(tenantId, planId).stream().map(row -> new TransportPlanLine(row.id(),
                row.lineNo(), row.sourceType(), row.sourceRef(), row.materialId(),
                row.materialCode(), row.materialName(), row.unit(), ScmSupport.qty(row.quantity()),
                ScmSupport.qty(row.weight()), ScmSupport.qty(row.volume()))).toList();
    }

    private List<ShipmentLineRow> shipmentLineRows(String tenantId, String shipmentId) {
        return jdbc.query("SELECT id, tenant_id, shipment_id, line_no, source_type, source_ref, material_id, "
                + "material_code, material_name, unit, quantity, weight, volume, "
                + "created_at FROM scm_shipment_line WHERE tenant_id = ? AND shipment_id = ?"
                + " ORDER BY line_no", ScmLogisticsRepository.SHIPMENT_LINE_MAPPER, tenantId,
                shipmentId);
    }

    private List<ShipmentLine> shipmentLines(String tenantId, String shipmentId) {
        return shipmentLineRows(tenantId, shipmentId).stream().map(row -> new ShipmentLine(row.id(),
                row.lineNo(), row.sourceType(), row.sourceRef(), row.materialId(),
                row.materialCode(), row.materialName(), row.unit(), ScmSupport.qty(row.quantity()),
                ScmSupport.qty(row.weight()), ScmSupport.qty(row.volume()))).toList();
    }

    private List<ShipmentTrack> tracks(String tenantId, String shipmentId) {
        return jdbc.query("SELECT id, tenant_id, shipment_id, node_type, location, description, operator, node_time, "
                + "created_at FROM scm_shipment_track WHERE tenant_id = ? AND shipment_id = ?"
                                + " ORDER BY node_time, id", ScmLogisticsRepository.TRACK_MAPPER,
                        tenantId, shipmentId).stream().map(row -> new ShipmentTrack(row.id(),
                        row.nodeType(), trackNodeLabel(row.nodeType()), row.location(),
                        row.description(), row.operator(), ScmSupport.iso(row.nodeTime()))).toList();
    }

    private List<SettlementLineRow> settlementLineRows(String tenantId, String settlementId) {
        return jdbc.query("SELECT id, tenant_id, settlement_id, shipment_id, shipment_no, ship_date, freight_amount, "
                + "deduction_amount, carrier_amount, variance_amount, matched, remark, "
                + "created_at FROM scm_freight_settlement_line WHERE tenant_id = ?"
                + " AND settlement_id = ? ORDER BY shipment_no",
                ScmLogisticsRepository.SETTLEMENT_LINE_MAPPER, tenantId, settlementId);
    }

    private List<FreightSettlementLine> settlementLines(String tenantId, String settlementId) {
        return settlementLineRows(tenantId, settlementId).stream()
                .map(row -> new FreightSettlementLine(row.id(), row.shipmentId(),
                        row.shipmentNo(), ScmSupport.dateText(row.shipDate()),
                        ScmSupport.amount(row.freightAmount()),
                        ScmSupport.amount(row.deductionAmount()),
                        ScmSupport.amount(row.carrierAmount()),
                        ScmSupport.amount(row.varianceAmount()), row.matched(),
                        row.remark())).toList();
    }

    private Carrier carrier(String tenantId, String carrierId) {
        return toCarrier(requireCarrier(tenantId, carrierId));
    }

    private CarrierRow requireCarrier(String tenantId, String carrierId) {
        String resolved = ScmSupport.requireText(carrierId, "承运商");
        return jdbc.query("SELECT c.*, (SELECT COUNT(*) FROM scm_carrier_lane l"
                        + " WHERE l.tenant_id = c.tenant_id AND l.carrier_id = c.id) AS lane_count"
                        + " FROM scm_carrier c WHERE c.tenant_id = ? AND c.id = ?",
                ScmLogisticsRepository.CARRIER_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("承运商不存在：" + carrierId));
    }

    private LaneRow requireLane(String tenantId, String carrierId, String laneId) {
        String resolved = ScmSupport.requireText(laneId, "承运线路");
        return jdbc.query("SELECT id, tenant_id, carrier_id, lane_code, origin_city, destination_city, "
                + "transport_mode, distance_km, transit_hours, base_freight, price_per_kg, price_per_km, min_charge, "
                + "status, created_at, updated_at FROM scm_carrier_lane WHERE tenant_id = ? AND carrier_id = ?"
                                + " AND id = ?", ScmLogisticsRepository.LANE_MAPPER, tenantId,
                        carrierId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("承运线路不存在：" + laneId));
    }

    private PlanRow requirePlan(String tenantId, String planId) {
        String resolved = ScmSupport.requireText(planId, "运输计划");
        return jdbc.query("SELECT id, tenant_id, plan_no, carrier_id, carrier_name, lane_id, lane_code, "
                + "origin_warehouse_id, origin_name, destination_warehouse_id, destination_name, plan_date, "
                + "expected_arrival, transport_mode, status, total_quantity, total_weight, total_volume, "
                + "vehicle_capacity, load_rate, estimated_freight, remark, created_by, dispatched_at, created_at, "
                + "updated_at FROM scm_transport_plan WHERE tenant_id = ? AND id = ?",
                        ScmLogisticsRepository.PLAN_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("运输计划不存在：" + planId));
    }

    private ShipmentRow requireShipment(String tenantId, String shipmentId) {
        String resolved = ScmSupport.requireText(shipmentId, "运单");
        return jdbc.query("SELECT id, tenant_id, shipment_no, plan_id, plan_no, carrier_id, carrier_name, lane_id, "
                + "lane_code, origin_name, destination_name, transport_mode, status, ship_date, expected_arrival, "
                + "departed_at, delivered_at, receiver, driver, vehicle_no, total_quantity, total_weight, "
                + "total_volume, freight_amount, deduction_amount, payable_amount, settlement_id, settled, remark, "
                + "created_at, updated_at FROM scm_shipment WHERE tenant_id = ? AND id = ?",
                        ScmLogisticsRepository.SHIPMENT_MAPPER, tenantId, resolved).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("运单不存在：" + shipmentId));
    }

    private SettlementRow requireSettlement(String tenantId, String settlementId) {
        String resolved = ScmSupport.requireText(settlementId, "运费结算单");
        return jdbc.query("SELECT id, tenant_id, settlement_no, carrier_id, carrier_name, period_no, status, "
                + "currency, shipment_count, matched_count, mismatch_count, total_freight, total_deduction, "
                + "payable_amount, variance_amount, prepared_by, prepared_at, reconciled_at, confirmed_at, remark, "
                + "created_at, updated_at FROM scm_freight_settlement WHERE tenant_id = ? AND id = ?",
                        ScmLogisticsRepository.SETTLEMENT_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("运费结算单不存在：" + settlementId));
    }

    private ExceptionRow requireException(String tenantId, String exceptionId) {
        String resolved = ScmSupport.requireText(exceptionId, "运输异常");
        return jdbc.query("SELECT e.*, (SELECT s.carrier_name FROM scm_shipment s"
                                + " WHERE s.tenant_id = e.tenant_id AND s.id = e.shipment_id)"
                                + " AS carrier_name FROM scm_transport_exception e"
                                + " WHERE e.tenant_id = ? AND e.id = ?",
                        ScmLogisticsRepository.EXCEPTION_MAPPER, tenantId, resolved).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("运输异常不存在：" + exceptionId));
    }

    private String warehouseName(String tenantId, String warehouseId) {
        return jdbc.query("SELECT name FROM scm_warehouse WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, warehouseId).stream().findFirst()
                .orElseGet(() -> warehouseId);
    }

    private Map<String, Integer> statusCounts(String tenantId, String table, Set<String> statuses) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        List<String> ordered = new ArrayList<>(statuses);
        ordered.sort(String::compareTo);
        for (String status : ordered) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM " + table + " WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private String nextNo(String tenantId, String table, String column, String prefix) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String period = YearMonth.now().toString().replace("-", "");
        String candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsNo(tenantId, table, column, candidate) && guard++ < 500) {
            sequence++;
            candidate = prefix + "-" + period + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsNo(String tenantId, String table, String column, String value) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class, tenantId, value);
        return count != null && count > 0;
    }

    private static YearMonth parsePeriod(String value) {
        String text = ScmSupport.requireText(value, "账期");
        try {
            return YearMonth.parse(text);
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("账期必须为 yyyy-MM 格式：" + value);
        }
    }

    private static Timestamp parseTimestamp(String value, String field) {
        try {
            return Timestamp.from(Instant.parse(value.trim()));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 时间：" + value);
        }
    }

    private static BigDecimal nonNegative(BigDecimal value, String field) {
        if (value != null && value.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return ScmSupport.qty(value);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "scm_logistics",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }

    // ---------------------------------------------------------------- DTO 转换与标签

    private Carrier toCarrier(CarrierRow row) {
        return new Carrier(row.id(), row.code(), row.name(), row.carrierType(),
                carrierTypeLabel(row.carrierType()), row.serviceLevel(),
                serviceLevelLabel(row.serviceLevel()), row.contactName(), row.contactPhone(),
                row.settlementCycle(), row.currency(), row.status(), carrierStatusLabel(row.status()),
                row.remark(), row.laneCount(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private CarrierLane toLane(LaneRow row) {
        return new CarrierLane(row.id(), row.carrierId(), row.laneCode(), row.originCity(),
                row.destinationCity(), row.transportMode(),
                ScmSupport.qty(row.distanceKm()), ScmSupport.qty(row.transitHours()),
                ScmSupport.amount(row.baseFreight()), ScmSupport.price(row.pricePerKg()),
                ScmSupport.price(row.pricePerKm()), ScmSupport.amount(row.minCharge()),
                row.status(), ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private TransportPlan toPlan(PlanRow row) {
        return new TransportPlan(row.id(), row.planNo(), row.carrierId(), row.carrierName(),
                row.laneId(), row.laneCode(), row.originWarehouseId(), row.originName(),
                row.destinationWarehouseId(), row.destinationName(),
                ScmSupport.dateText(row.planDate()), ScmSupport.dateText(row.expectedArrival()),
                row.transportMode(), row.status(), planStatusLabel(row.status()),
                ScmSupport.qty(row.totalQuantity()), ScmSupport.qty(row.totalWeight()),
                ScmSupport.qty(row.totalVolume()), ScmSupport.qty(row.vehicleCapacity()),
                ScmSupport.amount(row.loadRate()), ScmSupport.amount(row.estimatedFreight()),
                row.remark(), row.createdBy(), ScmSupport.iso(row.dispatchedAt()),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private Shipment toShipment(ShipmentRow row) {
        boolean onTime = row.expectedArrival() == null || row.deliveredAt() == null
                || !row.deliveredAt().toLocalDateTime().toLocalDate().isAfter(row.expectedArrival());
        return new Shipment(row.id(), row.shipmentNo(), row.planId(), row.planNo(), row.carrierId(),
                row.carrierName(), row.laneId(), row.laneCode(), row.originName(),
                row.destinationName(), row.transportMode(), row.status(),
                shipmentStatusLabel(row.status()), ScmSupport.dateText(row.shipDate()),
                ScmSupport.dateText(row.expectedArrival()), ScmSupport.iso(row.departedAt()),
                ScmSupport.iso(row.deliveredAt()), row.receiver(), row.driver(), row.vehicleNo(),
                ScmSupport.qty(row.totalQuantity()), ScmSupport.qty(row.totalWeight()),
                ScmSupport.qty(row.totalVolume()), ScmSupport.amount(row.freightAmount()),
                ScmSupport.amount(row.deductionAmount()), ScmSupport.amount(row.payableAmount()),
                row.settlementId(), row.settled(), onTime, row.remark(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private FreightSettlement toSettlement(SettlementRow row) {
        return new FreightSettlement(row.id(), row.settlementNo(), row.carrierId(),
                row.carrierName(), row.periodNo(), row.status(),
                settlementStatusLabel(row.status()), row.currency(), row.shipmentCount(),
                row.matchedCount(), row.mismatchCount(), ScmSupport.amount(row.totalFreight()),
                ScmSupport.amount(row.totalDeduction()), ScmSupport.amount(row.payableAmount()),
                ScmSupport.amount(row.varianceAmount()), row.preparedBy(),
                ScmSupport.iso(row.preparedAt()), ScmSupport.iso(row.reconciledAt()),
                ScmSupport.iso(row.confirmedAt()), row.remark(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private TransportException toException(ExceptionRow row) {
        return new TransportException(row.id(), row.exceptionNo(), row.shipmentId(),
                row.shipmentNo(), row.carrierId(), row.carrierName(), row.exceptionType(),
                exceptionTypeLabel(row.exceptionType()), row.severity(), row.status(),
                exceptionStatusLabel(row.status()), ScmSupport.iso(row.occurredAt()),
                row.description(), ScmSupport.amount(row.claimAmount()),
                ScmSupport.amount(row.compensationAmount()), row.claimStatus(),
                ScmSupport.iso(row.claimedAt()), ScmSupport.iso(row.closedAt()), row.handler(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private static String carrierTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "TRUCK" -> "公路运输";
            case "RAIL" -> "铁路运输";
            case "AIR" -> "航空运输";
            case "SEA" -> "水路运输";
            case "EXPRESS" -> "快递城配";
            case "MULTIMODAL" -> "多式联运";
            default -> type;
        };
    }

    private static String serviceLevelLabel(String level) {
        return switch (level == null ? "" : level) {
            case "STANDARD" -> "标准时效";
            case "EXPRESS" -> "加急时效";
            case "ECONOMY" -> "经济时效";
            default -> level;
        };
    }

    private static String carrierStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "合作中";
            case "SUSPENDED" -> "已暂停";
            default -> status;
        };
    }

    private static String planStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "PLANNED" -> "待派车";
            case "DISPATCHED" -> "已派车";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String shipmentStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "CREATED" -> "待发运";
            case "IN_TRANSIT" -> "运输中";
            case "DELIVERED" -> "已签收";
            case "EXCEPTION" -> "运输异常";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private static String settlementStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "待对账";
            case "RECONCILED" -> "已对账";
            case "CONFIRMED" -> "已结算";
            case "DISPUTED" -> "对账争议";
            default -> status;
        };
    }

    private static String exceptionTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "DELAY" -> "运输延误";
            case "DAMAGE" -> "货物破损";
            case "LOSS" -> "货物丢失";
            case "SHORTAGE" -> "数量短少";
            case "ACCIDENT" -> "交通事故";
            default -> type;
        };
    }

    private static String exceptionStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处理";
            case "PROCESSING" -> "处理中";
            case "CLAIMED" -> "已核定赔付";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    private static String trackNodeLabel(String nodeType) {
        return switch (nodeType == null ? "" : nodeType) {
            case "PICKUP" -> "装车提货";
            case "DEPART" -> "离开始发地";
            case "TRANSIT" -> "在途中转";
            case "ARRIVE" -> "到达目的地";
            case "DELIVERED" -> "客户签收";
            case "EXCEPTION" -> "异常节点";
            default -> nodeType;
        };
    }
}

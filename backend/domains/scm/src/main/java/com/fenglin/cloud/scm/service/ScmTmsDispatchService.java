package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.scm.dao.ScmTmsRepository;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsDispatchLineRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsDispatchRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsOrderRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsRouteRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsRouteStopRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsShiftRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsVehicleRow;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Shipment;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAdjustRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAssignRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsCandidate;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsCandidateStop;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsCompleteRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatch;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchLine;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDispatchRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDriverShift;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsDriverShiftRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOptimizeRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsOptimizeResult;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsReassignRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsRejectedCandidate;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsRoute;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsRouteStop;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsSegment;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsStartRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsVehicle;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsVehicleRequest;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * SCM-V01b 调度、派车与司机排班：调度池候选、派车/改派、车辆与班次、出车与完结算。
 *
 * <p>派车时调用 SCM-04 {@code dispatchPlan} 生成运单（运单唯一 SoR），再通过宿主增量
 * {@code PATCH /api/scm/shipments/{id}/assignment} 等价方法回写车辆/司机快照。
 * 车辆与司机按 30 分钟时段写入 {@code scm_tms_occupancy}，由数据库唯一键兜底并发抢车。</p>
 */
@Service
public class ScmTmsDispatchService {

    static final Set<String> VEHICLE_TYPES = Set.of("VAN", "BOX_TRUCK", "FLATBED", "REFRIGERATED",
            "CONTAINER");
    static final Set<String> VEHICLE_STATUSES = Set.of("AVAILABLE", "IN_USE", "MAINTENANCE",
            "RETIRED");
    static final Set<String> SHIFT_TYPES = Set.of("DAY", "NIGHT", "LONG_HAUL");
    static final Set<String> SHIFT_STATUSES = Set.of("PLANNED", "ACTIVE", "CLOSED", "CANCELLED");
    static final Set<String> DISPATCH_STATUSES = Set.of("DRAFT", "ASSIGNED", "IN_PROGRESS",
            "COMPLETED", "CANCELLED");
    static final Set<String> ROUTE_MODES = Set.of("SINGLE", "MULTI_STOP");

    private static final int SLOT_MINUTES = 30;
    private static final BigDecimal HUNDRED = new BigDecimal("100");
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final Logger log =
            LoggerFactory.getLogger(ScmTmsDispatchService.class);

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ScmLogisticsService logisticsService;
    private final ScmTmsOrderService orderService;
    /** 司机准驾车型强校验开关：默认宽松（未登记放行），私有化可开强校验。 */
    private final boolean driverLicenseStrict;

    public ScmTmsDispatchService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                 AuditClient auditClient, ScmLogisticsService logisticsService,
                                 ScmTmsOrderService orderService,
                                 @Value(
                                         "${fl.scm.tms.driver-license-strict:false}")
                                 boolean driverLicenseStrict) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.logisticsService = logisticsService;
        this.orderService = orderService;
        this.driverLicenseStrict = driverLicenseStrict;
    }

    // ---------------------------------------------------------------- 车辆

    /**
     * 处理相关数据，入参依次为检索关键字、siteId 入参、状态。
     *
     * @param keyword 检索关键字
     *
     * @param siteId siteId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<TmsVehicle> vehicles(String keyword, String siteId, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, vehicle_no, asset_id, vehicle_type, "
                + "is_refrigerated, temp_min_c, temp_max_c, rated_weight_kg, rated_volume_m3, max_load_rate, "
                + "owner_type, carrier_id, device_id, site_id, status, next_maintenance_at, created_at, updated_at, "
                + "version FROM scm_tms_vehicle WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(vehicle_no) LIKE ? OR LOWER(device_id) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (siteId != null && !siteId.isBlank()) {
            ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
            sql.append(" AND site_id = ?");
            args.add(siteId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY vehicle_no");
        return jdbc.query(sql.toString(), ScmTmsRepository.VEHICLE_MAPPER, args.toArray()).stream()
                .map(this::toVehicle).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsVehicle createVehicle(TmsVehicleRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String siteId = ScmSupport.requireText(request.siteId(), "归属网点");
        ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        String vehicleNo = ScmSupport.requireText(request.vehicleNo(), "车牌号");
        boolean refrigerated = Boolean.TRUE.equals(request.isRefrigerated());
        if (refrigerated && (request.tempMinC() == null || request.tempMaxC() == null
                || request.tempMinC().compareTo(request.tempMaxC()) >= 0)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM,
                    "冷藏车必须登记有效温区（min < max）");
        }
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_vehicle"
                + " WHERE tenant_id = ? AND vehicle_no = ?", Integer.class, tenantId, vehicleNo);
        if (exists != null && exists > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_PARAM, "车牌号已登记：" + vehicleNo);
        }
        String id = ScmSupport.id("veh");
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                INSERT INTO scm_tms_vehicle (id, tenant_id, vehicle_no, asset_id, vehicle_type,
                    is_refrigerated, temp_min_c, temp_max_c, rated_weight_kg, rated_volume_m3,
                    max_load_rate, owner_type, carrier_id, device_id, site_id, status,
                    next_maintenance_at, created_at, updated_at, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0)
                """, id, tenantId, vehicleNo, ScmSupport.trimToNull(request.assetId()),
                ScmSupport.enumValue(request.vehicleType(), VEHICLE_TYPES, "车型", "BOX_TRUCK"),
                Boolean.TRUE.equals(request.isRefrigerated()), request.tempMinC(),
                request.tempMaxC(), ScmTmsSupport.decimal(request.ratedWeightKg()),
                ScmTmsSupport.decimal(request.ratedVolumeM3()),
                request.maxLoadRate() == null ? new BigDecimal("95.00")
                        : request.maxLoadRate().setScale(2, RoundingMode.HALF_UP),
                ScmSupport.enumValue(request.ownerType(), Set.of("SELF", "OUTSOURCED"), "车辆归属",
                        "SELF"), ScmSupport.trimToNull(request.carrierId()),
                ScmSupport.trimToNull(request.deviceId()), siteId,
                ScmSupport.enumValue(request.status(), VEHICLE_STATUSES, "车辆状态", "AVAILABLE"),
                ScmTmsSupport.date(request.nextMaintenanceAt(), "下次维保日期",
                        ScmTmsSupport.ERR_DISPATCH_PARAM, null), now, now);
        audit(tenantId, "SCM_TMS_VEHICLE_CREATE", id, "登记车辆 " + vehicleNo);
        return toVehicle(requireVehicle(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为vehicleId 入参、请求体、版本号。
     *
     * @param vehicleId vehicleId 入参
     *
     * @param request 请求体
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsVehicle updateVehicle(String vehicleId, TmsVehicleRequest request, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsVehicleRow existing = requireVehicle(tenantId, vehicleId);
        ScmTmsSupport.requireSite(existing.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        int current = request.version() == null ? version == null ? existing.version()
                : version : request.version();
        if (current != existing.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "车辆信息已被他人更新，请刷新后重试");
        }
        jdbc.update("""
                UPDATE scm_tms_vehicle SET vehicle_type = ?, is_refrigerated = ?, temp_min_c = ?,
                    temp_max_c = ?, rated_weight_kg = ?, rated_volume_m3 = ?, max_load_rate = ?,
                    device_id = ?, status = ?, next_maintenance_at = ?, updated_at = ?,
                    version = version + 1
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, ScmSupport.enumValue(request.vehicleType(), VEHICLE_TYPES, "车型",
                        existing.vehicleType()),
                request.isRefrigerated() == null ? existing.isRefrigerated() : request.isRefrigerated(),
                request.tempMinC() == null ? existing.tempMinC() : request.tempMinC(),
                request.tempMaxC() == null ? existing.tempMaxC() : request.tempMaxC(),
                request.ratedWeightKg() == null ? existing.ratedWeightKg()
                        : ScmTmsSupport.decimal(request.ratedWeightKg()),
                request.ratedVolumeM3() == null ? existing.ratedVolumeM3()
                        : ScmTmsSupport.decimal(request.ratedVolumeM3()),
                request.maxLoadRate() == null ? existing.maxLoadRate() : request.maxLoadRate(),
                request.deviceId() == null ? existing.deviceId()
                        : ScmSupport.trimToNull(request.deviceId()),
                ScmSupport.enumValue(request.status(), VEHICLE_STATUSES, "车辆状态", existing.status()),
                request.nextMaintenanceAt() == null ? existing.nextMaintenanceAt()
                        : ScmTmsSupport.date(request.nextMaintenanceAt(), "下次维保日期",
                        ScmTmsSupport.ERR_DISPATCH_PARAM, existing.nextMaintenanceAt()),
                ScmTmsSupport.now(), tenantId, vehicleId, current);
        audit(tenantId, "SCM_TMS_VEHICLE_UPDATE", vehicleId, "更新车辆 " + existing.vehicleNo());
        return toVehicle(requireVehicle(tenantId, vehicleId));
    }

    // ---------------------------------------------------------------- 司机班次

    /**
     * 处理相关数据，入参依次为driverId 入参、shiftDate 入参。
     *
     * @param driverId driverId 入参
     *
     * @param shiftDate shiftDate 入参
     *
     * @return 相关数据
     */
    public List<TmsDriverShift> shifts(String driverId, String shiftDate) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, driver_id, driver_name, shift_date, start_at, "
                + "end_at, shift_type, vehicle_id, driver_license_type, qualification_valid_to, max_driving_minutes, "
                + "max_continuous_minutes, status, created_at, updated_at, version FROM scm_tms_driver_shift"
                + " WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (driverId != null && !driverId.isBlank()) {
            sql.append(" AND driver_id = ?");
            args.add(driverId.trim());
        }
        if (shiftDate != null && !shiftDate.isBlank()) {
            sql.append(" AND shift_date = ?");
            args.add(Date.valueOf(ScmTmsSupport.date(shiftDate, "班次日期",
                    ScmTmsSupport.ERR_SHIFT_INVALID, LocalDate.now())));
        }
        sql.append(" ORDER BY shift_date DESC, start_at");
        return jdbc.query(sql.toString(), ScmTmsRepository.SHIFT_MAPPER, args.toArray()).stream()
                .map(this::toShift).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDriverShift createShift(TmsDriverShiftRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String driverId = ScmSupport.requireText(request.driverId(), "司机");
        LocalDate shiftDate = ScmTmsSupport.date(request.shiftDate(), "班次日期",
                ScmTmsSupport.ERR_SHIFT_INVALID, LocalDate.now());
        Timestamp startAt = ScmTmsSupport.timestamp(request.startAt(), "班次开始时间",
                ScmTmsSupport.ERR_SHIFT_INVALID, null);
        Timestamp endAt = ScmTmsSupport.timestamp(request.endAt(), "班次结束时间",
                ScmTmsSupport.ERR_SHIFT_INVALID, null);
        if (startAt == null || endAt == null || !endAt.after(startAt)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_SHIFT_INVALID,
                    "班次时段非法：结束时间必须晚于开始时间");
        }
        Integer overlap = jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_tms_driver_shift
                WHERE tenant_id = ? AND driver_id = ? AND shift_date = ?
                  AND status <> 'CANCELLED' AND start_at < ? AND end_at > ?
                """, Integer.class, tenantId, driverId, Date.valueOf(shiftDate), endAt,
                startAt);
        if (overlap != null && overlap > 0) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_SHIFT_INVALID,
                    "同一司机同日班次时段重叠，请调整后再保存");
        }
        String id = ScmSupport.id("dsf");
        Timestamp now = ScmTmsSupport.now();
        // 班次表单未必填写准驾资质：缺省从司机主数据带出，避免班次行留空导致派车被拦（DEF-05）
        DriverLicense license = driverLicense(tenantId, driverId);
        String licenseType = ScmSupport.trimToNull(request.driverLicenseType());
        if (licenseType == null) {
            licenseType = license.licenseClass();
        }
        LocalDate licenseValidTo = ScmTmsSupport.date(request.qualificationValidTo(),
                "从业资格有效期", ScmTmsSupport.ERR_SHIFT_INVALID, null);
        if (licenseValidTo == null) {
            licenseValidTo = license.licenseValidTo();
        }
        jdbc.update("""
                INSERT INTO scm_tms_driver_shift (id, tenant_id, driver_id, driver_name,
                    shift_date, start_at, end_at, shift_type, vehicle_id, driver_license_type,
                    qualification_valid_to, max_driving_minutes, max_continuous_minutes, status,
                    created_at, updated_at, version)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', ?, ?, 0)
                """, id, tenantId, driverId,
                // 表单未带司机姓名时按主数据回查，避免班次与运单回写出现司机 ID（DEF-10）
                ScmSupport.trimToNull(request.driverName()) == null
                        ? driverNameOf(tenantId, driverId) : request.driverName(),
                Date.valueOf(shiftDate), startAt, endAt,
                ScmSupport.enumValue(request.shiftType(), SHIFT_TYPES, "班次类型", "DAY"),
                ScmSupport.trimToNull(request.vehicleId()),
                licenseType,
                licenseValidTo == null ? null : Date.valueOf(licenseValidTo),
                request.maxDrivingMinutes() == null ? 480 : request.maxDrivingMinutes(),
                request.maxContinuousMinutes() == null ? 240 : request.maxContinuousMinutes(),
                now, now);
        audit(tenantId, "SCM_TMS_SHIFT_CREATE", id, "新增司机班次 " + driverId + "@" + shiftDate);
        return toShift(requireShift(tenantId, id));
    }

    /**
     * 关闭相关数据，入参依次为shiftId 入参、版本号。
     *
     * @param shiftId shiftId 入参
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDriverShift closeShift(String shiftId, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsShiftRow shift = requireShift(tenantId, shiftId);
        if ("CLOSED".equals(shift.status()) || "CANCELLED".equals(shift.status())) {
            return toShift(shift);
        }
        int current = version == null ? shift.version() : version;
        if (current != shift.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "司机班次已被他人更新，请刷新后重试");
        }
        jdbc.update("""
                UPDATE scm_tms_driver_shift SET status = 'CLOSED', version = version + 1,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, ScmTmsSupport.now(), tenantId, shiftId, current);
        return toShift(requireShift(tenantId, shiftId));
    }

    // ---------------------------------------------------------------- 调度单

    public TmsDispatchPage dispatches(String dispatchDate, String siteId, String vehicleId,
                                      String driverId, String status, String page, String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (dispatchDate != null && !dispatchDate.isBlank()) {
            where.append(" AND dispatch_date = ?");
            args.add(Date.valueOf(ScmTmsSupport.date(dispatchDate, "调度日期",
                    ScmTmsSupport.ERR_DISPATCH_PARAM, LocalDate.now())));
        }
        if (siteId != null && !siteId.isBlank()) {
            ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
            where.append(" AND site_id = ?");
            args.add(siteId.trim());
        }
        if (vehicleId != null && !vehicleId.isBlank()) {
            where.append(" AND vehicle_id = ?");
            args.add(vehicleId.trim());
        }
        if (driverId != null && !driverId.isBlank()) {
            where.append(" AND driver_id = ?");
            args.add(driverId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Set<String> scopes = ScmTmsSupport.sites();
        if (!scopes.isEmpty()) {
            where.append(" AND site_id IN (")
                    .append(String.join(",", Collections.nCopies(scopes.size(), "?")))
                    .append(")");
            args.addAll(scopes);
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_dispatch" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TmsDispatch> items = jdbc.query("SELECT id, tenant_id, dispatch_no, legal_entity_id, region_id, "
                + "site_id, fleet_id, dispatch_date, route_mode, vehicle_id, vehicle_no, driver_id, driver_name, "
                + "driver_shift_id, carrier_id, is_outsourced, window_start, window_end, planned_distance_km, "
                + "actual_distance_km, planned_minutes, driving_minutes, idle_minutes, waiting_minutes, load_weight, "
                + "load_volume, load_rate, trip_started_at, trip_completed_at, start_odometer_km, end_odometer_km, "
                + "status, reassign_count, reassign_log, adjust_log, override_by, override_reason, cancelled_at, "
                + "cancel_reason, remark, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_tms_dispatch" + where
                        + " ORDER BY dispatch_date DESC, dispatch_no DESC LIMIT ? OFFSET ?",
                ScmTmsRepository.DISPATCH_MAPPER, pageArgs.toArray()).stream()
                .map(this::toDispatch).toList();
        return new TmsDispatchPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理明细，入参依次为dispatchId 入参。
     *
     * @param dispatchId dispatchId 入参
     *
     * @return 明细
     */
    public TmsDispatchDetail detail(String dispatchId) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow row = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(row.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        ScmTmsSupport.requireDriverSelf(row.driverId());
        return buildDetail(tenantId, row);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail createDispatch(TmsDispatchRequest request) {
        String tenantId = ScmSupport.requireTenant();
        List<String> orderIds = ScmSupport.emptyIfNull(request.orderIds());
        if (orderIds.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM, "调度单至少需要一张运输订单");
        }
        String routeMode = ScmSupport.enumValue(request.routeMode(), ROUTE_MODES, "路线模式",
                orderIds.size() > 1 ? "MULTI_STOP" : "SINGLE");
        if ("SINGLE".equals(routeMode) && orderIds.size() > 1) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM,
                    "单点路线只能包含一张订单，多单请使用 MULTI_STOP");
        }
        List<TmsOrderRow> orders = new ArrayList<>();
        String siteId = null;
        BigDecimal loadWeight = BigDecimal.ZERO;
        BigDecimal loadVolume = BigDecimal.ZERO;
        Timestamp windowStart = null;
        Timestamp windowEnd = null;
        for (String orderId : orderIds) {
            TmsOrderRow order = orderService.requireOrder(tenantId, orderId);
            ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
            if (!"CONFIRMED".equals(order.status()) || order.shipmentId() != null) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                        "订单不满足派车条件（需已确认且未派车）：" + order.orderNo());
            }
            Integer live = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_dispatch_line"
                    + " WHERE tenant_id = ? AND order_id = ? AND active_order_key IS NOT NULL",
                    Integer.class, tenantId, orderId);
            if (live != null && live > 0) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                        "订单已在其他调度单中，不可重复派车：" + order.orderNo());
            }
            if (siteId == null) {
                siteId = order.siteId();
            } else if (!siteId.equals(order.siteId())) {
                throw ScmTmsSupport.forbidden(ScmTmsSupport.ERR_DISPATCH_FORBIDDEN,
                        "跨网点订单不得合拼到同一调度单");
            }
            loadWeight = loadWeight.add(order.totalWeight());
            loadVolume = loadVolume.add(order.totalVolume());
            Timestamp pickup = order.requiredPickupAt();
            Timestamp delivery = order.requiredDeliveryAt();
            windowStart = windowStart == null || pickup.before(windowStart) ? pickup : windowStart;
            windowEnd = windowEnd == null || delivery.after(windowEnd) ? delivery : windowEnd;
            orders.add(order);
        }
        Timestamp requestedStart = ScmTmsSupport.timestamp(request.windowStart(), "占用开始时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, windowStart);
        Timestamp requestedEnd = ScmTmsSupport.timestamp(request.windowEnd(), "占用结束时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, windowEnd);
        if (!requestedEnd.after(requestedStart)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM,
                    "占用时段非法：结束时间必须晚于开始时间");
        }
        LocalDate dispatchDate = ScmTmsSupport.date(request.dispatchDate(), "调度日期",
                ScmTmsSupport.ERR_DISPATCH_PARAM, LocalDate.now());
        String id = ScmSupport.id("dsp");
        String dispatchNo = ScmTmsSupport.nextDocNo(jdbc, tenantId, "scm_tms_dispatch",
                "dispatch_no", "DSP");
        Timestamp now = ScmTmsSupport.now();
        String legalEntityId = orders.get(0).legalEntityId();
        BigDecimal loadRate = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        jdbc.update("""
                INSERT INTO scm_tms_dispatch (id, tenant_id, dispatch_no, legal_entity_id, region_id,
                    site_id, dispatch_date, route_mode, vehicle_id, driver_id, is_outsourced,
                    window_start, window_end, load_weight, load_volume, load_rate, status,
                    reassign_count, remark, version, created_at, created_by, updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, FALSE, ?, ?, ?, ?, ?, 'DRAFT', 0, ?, 0, ?,
                    ?, ?, ?)
                """, id, tenantId, dispatchNo, legalEntityId, orders.get(0).regionId(), siteId,
                Date.valueOf(dispatchDate), routeMode,
                ScmSupport.trimToNull(request.vehicleId()), ScmSupport.trimToNull(request.driverId()),
                requestedStart, requestedEnd, loadWeight, loadVolume, loadRate,
                ScmSupport.trimToNull(request.remark()), now, ScmTmsSupport.operatorId(), now,
                ScmTmsSupport.operatorId());
        List<TmsRouteStopRow> stops = new ArrayList<>();
        BigDecimal plannedDistance = BigDecimal.ZERO;
        Map<String, Integer> pickupSeq = new LinkedHashMap<>();
        int seq = 1;
        for (TmsOrderRow order : orders) {
            pickupSeq.put(order.id(), seq);
            stops.add(insertStop(tenantId, id, seq++, "PICKUP", order.id(), order.originAddress(),
                    order.originCity(), order.originLat(), order.originLng(), order.requiredPickupAt()));
        }
        Map<String, Integer> deliverySeq = new LinkedHashMap<>();
        for (TmsOrderRow order : orders) {
            deliverySeq.put(order.id(), seq);
            stops.add(insertStop(tenantId, id, seq++, "DELIVERY", order.id(), order.destAddress(),
                    order.destCity(), order.destLat(), order.destLng(), order.requiredDeliveryAt()));
            plannedDistance = plannedDistance.add(BigDecimal.valueOf(ScmTmsSupport.distanceKm(
                    order.originLat().doubleValue(), order.originLng().doubleValue(),
                    order.destLat().doubleValue(), order.destLng().doubleValue())));
        }
        plannedDistance = plannedDistance.setScale(2, RoundingMode.HALF_UP);
        int plannedMinutes = Math.max(30,
                plannedDistance.multiply(new BigDecimal("1.2")).setScale(0, RoundingMode.HALF_UP)
                        .intValue());
        String routeId = ScmSupport.id("rte");
        jdbc.update("""
                INSERT INTO scm_tms_route (id, tenant_id, dispatch_id, route_mode,
                    total_distance_km, total_duration_min, optimize_strategy, optimized_at,
                    threshold_deviation_km, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'MANUAL', ?, 5.0, ?, ?)
                """, routeId, tenantId, id, routeMode, plannedDistance, plannedMinutes, now, now,
                now);
        jdbc.update("UPDATE scm_tms_route_stop SET route_id = ? WHERE tenant_id = ? AND route_id = ?",
                routeId, tenantId, id);
        int lineNo = 1;
        for (TmsOrderRow order : orders) {
            jdbc.update("""
                    INSERT INTO scm_tms_dispatch_line (id, tenant_id, dispatch_id, order_id, order_no,
                        active_order_key, line_no, plan_id, pickup_seq, delivery_seq, weight, volume,
                        package_count, status, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                    """, ScmSupport.id("dsl"), tenantId, id, order.id(), order.orderNo(),
                    order.id(), lineNo++, order.planId(), pickupSeq.get(order.id()),
                    deliverySeq.get(order.id()),
                    order.totalWeight(), order.totalVolume(), order.packageCount(), now);
        }
        jdbc.update("""
                INSERT INTO scm_tms_segment (id, tenant_id, dispatch_id, seq, segment_type,
                    transport_mode, carrier_id, vehicle_id, driver_id, from_stop_seq, to_stop_seq,
                    distance_km, status, created_at, updated_at)
                VALUES (?, ?, ?, 1, 'LINEHAUL', 'TRUCK', ?, ?, ?, 1, ?, ?, 'PLANNED', ?, ?)
                """, ScmSupport.id("seg"), tenantId, id, orders.get(0).carrierId(),
                ScmSupport.trimToNull(request.vehicleId()), ScmSupport.trimToNull(request.driverId()),
                stops.size(), plannedDistance, now, now);
        jdbc.update("""
                UPDATE scm_tms_dispatch SET planned_distance_km = ?, planned_minutes = ?
                WHERE tenant_id = ? AND id = ?
                """, plannedDistance, plannedMinutes, tenantId, id);
        audit(tenantId, "SCM_TMS_DISPATCH_CREATE", id, "新建调度单 " + dispatchNo);
        return buildDetail(tenantId, requireDispatch(tenantId, id));
    }

    private TmsRouteStopRow insertStop(String tenantId, String dispatchId, int seq, String stopType,
                                       String orderId, String address, String city, BigDecimal lat,
                                       BigDecimal lng, Timestamp plannedAt) {
        String id = ScmSupport.id("stp");
        jdbc.update("""
                INSERT INTO scm_tms_route_stop (id, tenant_id, route_id, seq, stop_type, order_id,
                    address, city, lat, lng, planned_arrive_at, planned_leave_at, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, dispatchId, seq, stopType, orderId, address, city, lat, lng,
                plannedAt, plannedAt, ScmTmsSupport.now(), ScmTmsSupport.now());
        return new TmsRouteStopRow(id, dispatchId, seq, stopType, orderId, address, city, lat, lng,
                plannedAt, plannedAt, null, null, null);
    }

    // ---------------------------------------------------------------- 候选

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public TmsOptimizeResult optimize(TmsOptimizeRequest request) {
        String tenantId = ScmSupport.requireTenant();
        List<String> orderIds = ScmSupport.emptyIfNull(request.orderIds());
        if (orderIds.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_ROUTE_INVALID, "请选择需要调度的订单");
        }
        String siteId = ScmSupport.trimToNull(request.siteId());
        List<TmsOrderRow> orders = new ArrayList<>();
        BigDecimal weight = BigDecimal.ZERO;
        BigDecimal volume = BigDecimal.ZERO;
        boolean temp = false;
        List<TmsCandidateStop> stopSequence = new ArrayList<>();
        int stopSeq = 1;
        for (String orderId : orderIds) {
            TmsOrderRow order = orderService.requireOrder(tenantId, orderId);
            ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
            if (order.originLat() == null || order.originLng() == null || order.destLat() == null
                    || order.destLng() == null) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_ROUTE_INVALID,
                        "订单站点坐标缺失，无法生成候选：" + order.orderNo());
            }
            if (siteId == null) {
                siteId = order.siteId();
            }
            orders.add(order);
            weight = weight.add(order.totalWeight());
            volume = volume.add(order.totalVolume());
            temp = temp || order.isTempControlled();
            stopSequence.add(new TmsCandidateStop(stopSeq++, "PICKUP", order.id(), order.originCity()));
        }
        for (TmsOrderRow order : orders) {
            stopSequence.add(new TmsCandidateStop(stopSeq++, "DELIVERY", order.id(), order.destCity()));
        }
        LocalDate planDate = ScmTmsSupport.date(request.planDate(), "计划日期",
                ScmTmsSupport.ERR_DISPATCH_PARAM, LocalDate.now());
        List<TmsVehicleRow> vehicles = jdbc.query("SELECT id, tenant_id, vehicle_no, asset_id, vehicle_type, "
                + "is_refrigerated, temp_min_c, temp_max_c, rated_weight_kg, rated_volume_m3, max_load_rate, "
                + "owner_type, carrier_id, device_id, site_id, status, next_maintenance_at, created_at, updated_at, "
                + "version FROM scm_tms_vehicle"
                        + " WHERE tenant_id = ? AND site_id = ? ORDER BY vehicle_no",
                ScmTmsRepository.VEHICLE_MAPPER, tenantId, siteId);
        List<TmsCandidate> candidates = new ArrayList<>();
        List<TmsRejectedCandidate> rejected = new ArrayList<>();
        int maxCandidates = request.maxCandidates() == null ? 3
                : Math.max(1, Math.min(10, request.maxCandidates()));
        for (TmsVehicleRow vehicle : vehicles) {
            if (!"AVAILABLE".equals(vehicle.status())) {
                rejected.add(new TmsRejectedCandidate(vehicle.id(), vehicle.vehicleNo(),
                        "VEHICLE_UNAVAILABLE", "车辆状态为 " + vehicle.status()));
                continue;
            }
            if (temp && !vehicle.isRefrigerated()) {
                rejected.add(new TmsRejectedCandidate(vehicle.id(), vehicle.vehicleNo(),
                        "TEMP_NOT_SUPPORTED", "温控订单需要冷藏车"));
                continue;
            }
            BigDecimal maxWeight = vehicle.ratedWeightKg()
                    .multiply(vehicle.maxLoadRate()).divide(HUNDRED, 4, RoundingMode.HALF_UP);
            if (weight.compareTo(maxWeight) > 0 || volume.compareTo(vehicle.ratedVolumeM3()) > 0) {
                rejected.add(new TmsRejectedCandidate(vehicle.id(), vehicle.vehicleNo(),
                        "CAPACITY_EXCEEDED", "额定载重 " + maxWeight + "kg < 需求 " + weight + "kg"));
                continue;
            }
            List<TmsShiftRow> shifts = jdbc.query("SELECT id, tenant_id, driver_id, driver_name, shift_date, "
                    + "start_at, end_at, shift_type, vehicle_id, driver_license_type, qualification_valid_to, "
                    + "max_driving_minutes, max_continuous_minutes, status, created_at, updated_at, "
                    + "version FROM scm_tms_driver_shift"
                            + " WHERE tenant_id = ? AND shift_date = ?"
                            + " AND status IN ('PLANNED', 'ACTIVE') ORDER BY start_at",
                    ScmTmsRepository.SHIFT_MAPPER, tenantId, Date.valueOf(planDate));
            TmsShiftRow chosen = null;
            for (TmsShiftRow shift : shifts) {
                if (shift.qualificationValidTo() != null
                        && shift.qualificationValidTo().isBefore(planDate)) {
                    continue;
                }
                if (shift.vehicleId() != null && !shift.vehicleId().equals(vehicle.id())) {
                    continue;
                }
                Integer busy = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM scm_tms_dispatch WHERE tenant_id = ? AND driver_id = ?
                          AND status IN ('ASSIGNED', 'IN_PROGRESS') AND dispatch_date = ?
                        """, Integer.class, tenantId, shift.driverId(), Date.valueOf(planDate));
                if (busy == null || busy == 0) {
                    chosen = shift;
                    break;
                }
            }
            if (chosen == null) {
                rejected.add(new TmsRejectedCandidate(vehicle.id(), vehicle.vehicleNo(),
                        "NO_DRIVER_SHIFT", "无可用司机班次或班次已封闭"));
                continue;
            }
            BigDecimal plannedDistance = BigDecimal.ZERO;
            for (TmsOrderRow order : orders) {
                plannedDistance = plannedDistance.add(BigDecimal.valueOf(ScmTmsSupport.distanceKm(
                        order.originLat().doubleValue(), order.originLng().doubleValue(),
                        order.destLat().doubleValue(), order.destLng().doubleValue())));
            }
            plannedDistance = plannedDistance.setScale(2, RoundingMode.HALF_UP);
            int plannedMinutes = Math.max(30,
                    plannedDistance.multiply(new BigDecimal("1.2")).setScale(0, RoundingMode.HALF_UP)
                            .intValue());
            BigDecimal loadRate = weight.multiply(HUNDRED)
                    .divide(vehicle.ratedWeightKg(), 2, RoundingMode.HALF_UP);
            BigDecimal score = new BigDecimal("60")
                    .add(loadRate.min(HUNDRED).multiply(new BigDecimal("0.3")))
                    .add(chosen.qualificationValidTo() == null ? BigDecimal.ZERO
                            : new BigDecimal("10"))
                    .setScale(2, RoundingMode.HALF_UP);
            List<String> warnings = new ArrayList<>();
            if (plannedMinutes > chosen.maxDrivingMinutes()) {
                warnings.add("WARN_TIME_LIMIT");
            }
            BigDecimal estimatedCost = plannedDistance.multiply(new BigDecimal("2.50"))
                    .setScale(2, RoundingMode.HALF_UP);
            candidates.add(new TmsCandidate(vehicle.id(), vehicle.vehicleNo(), vehicle.vehicleType(),
                    chosen.driverId(), chosen.driverName(), chosen.id(), score, plannedDistance,
                    plannedMinutes, estimatedCost, loadRate, warnings, stopSequence));
        }
        candidates.sort((a, b) -> b.score().compareTo(a.score()));
        List<TmsCandidate> top = candidates.size() > maxCandidates
                ? candidates.subList(0, maxCandidates) : candidates;
        return new TmsOptimizeResult(List.copyOf(top), rejected, 600);
    }

    // ---------------------------------------------------------------- 派车 / 改派

    /**
     * 处理相关数据，入参依次为dispatchId 入参、请求体。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail assign(String dispatchId, TmsAssignRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        if ("ASSIGNED".equals(dispatch.status()) && dispatch.tripStartedAt() == null) {
            return buildDetail(tenantId, dispatch);
        }
        if (!"DRAFT".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅草稿调度单可以派车，当前状态：" + dispatch.status());
        }
        int version = request.version() == null ? dispatch.version() : request.version();
        if (version != dispatch.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "调度单已被他人更新，请刷新后重试");
        }
        String vehicleId = ScmSupport.requireText(request.vehicleId(), "车辆");
        String driverId = ScmSupport.requireText(request.driverId(), "司机");
        ScmTmsSupport.requireDriverSelf(driverId);
        TmsVehicleRow vehicle = requireVehicle(tenantId, vehicleId);
        if ("IN_USE".equals(vehicle.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_OCCUPIED,
                    "车辆在目标时段已被占用，请更换车辆");
        }
        if (!"AVAILABLE".equals(vehicle.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_CAPACITY,
                    "车辆不可用，当前状态：" + vehicle.status());
        }
        List<TmsOrderRow> orders = dispatchOrders(tenantId, dispatchId);
        boolean temp = orders.stream().anyMatch(TmsOrderRow::isTempControlled);
        if (temp && !vehicle.isRefrigerated()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_CAPACITY, "温控订单必须使用冷藏车");
        }
        BigDecimal maxWeight = vehicle.ratedWeightKg().multiply(vehicle.maxLoadRate())
                .divide(HUNDRED, 4, RoundingMode.HALF_UP);
        if (dispatch.loadWeight().compareTo(maxWeight) > 0
                || dispatch.loadVolume().compareTo(vehicle.ratedVolumeM3()) > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_CAPACITY,
                    "车辆载重/容积不足：需求 " + dispatch.loadWeight() + "kg，额定上限 " + maxWeight + "kg");
        }
        Timestamp windowStart = ScmTmsSupport.timestamp(request.windowStart(), "占用开始时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, dispatch.windowStart());
        Timestamp windowEnd = ScmTmsSupport.timestamp(request.windowEnd(), "占用结束时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, dispatch.windowEnd());
        if (!windowEnd.after(windowStart)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM, "占用时段非法");
        }
        TmsShiftRow shift = resolveShift(tenantId, request.driverShiftId(), driverId, windowStart,
                windowEnd, Boolean.TRUE.equals(request.override()));
        assertQualified(shift, windowStart);
        assertNoConflict(tenantId, dispatchId, vehicleId, driverId, windowStart, windowEnd);
        occupy(tenantId, dispatchId, "VEHICLE", vehicleId, windowStart, windowEnd);
        occupy(tenantId, dispatchId, "DRIVER", driverId, windowStart, windowEnd);
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_dispatch SET vehicle_id = ?, vehicle_no = ?, driver_id = ?,
                    driver_name = ?, driver_shift_id = ?, carrier_id = ?, is_outsourced = ?,
                    window_start = ?, window_end = ?, status = 'ASSIGNED', version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, vehicleId, vehicle.vehicleNo(), driverId, shift.driverName(), shift.id(),
                vehicle.carrierId(), "OUTSOURCED".equals(vehicle.ownerType()), windowStart,
                windowEnd, now, ScmTmsSupport.operatorId(), tenantId, dispatchId, version);
        List<Map<String, Object>> shipments = new ArrayList<>();
        for (TmsDispatchLineRow line : dispatchLines(tenantId, dispatchId)) {
            if (line.planId() == null) {
                throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_DISPATCH_DEPENDENCY,
                        "调度明细缺少运输计划引用：" + line.orderNo());
            }
            Shipment shipment = ensureShipment(line.planId());
            logisticsService.assignShipment(shipment.id(), shift.driverName(),
                    vehicle.vehicleNo());
            jdbc.update("""
                    UPDATE scm_tms_dispatch_line SET shipment_id = ?, shipment_no = ?, status = 'LOADED'
                    WHERE tenant_id = ? AND id = ?
                    """, shipment.id(), shipment.shipmentNo(), tenantId, line.id());
            orderService.markDispatched(tenantId, line.orderId(), line.planId(), shipment.id(),
                    shipment.shipmentNo());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("orderId", line.orderId());
            item.put("shipmentId", shipment.id());
            item.put("shipmentNo", shipment.shipmentNo());
            shipments.add(item);
        }
        jdbc.update("UPDATE scm_tms_vehicle SET status = 'IN_USE', updated_at = ?,"
                + " version = version + 1 WHERE tenant_id = ? AND id = ?", now, tenantId, vehicleId);
        if ("PLANNED".equals(shift.status())) {
            jdbc.update("UPDATE scm_tms_driver_shift SET status = 'ACTIVE', updated_at = ?,"
                    + " version = version + 1 WHERE tenant_id = ? AND id = ?", now, tenantId,
                    shift.id());
        }
        TmsDispatchRow assigned = requireDispatch(tenantId, dispatchId);
        publishDispatchConfirmed(tenantId, assigned, shipments, shift);
        audit(tenantId, "SCM_TMS_DISPATCH_ASSIGN", dispatchId,
                "派车 " + assigned.dispatchNo() + "，车辆 " + vehicle.vehicleNo());
        return buildDetail(tenantId, assigned);
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参、请求体。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail reassign(String dispatchId, TmsReassignRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        if (!"ASSIGNED".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅已派车未出车的调度单可以改派，当前状态：" + dispatch.status());
        }
        if (dispatch.tripStartedAt() != null) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "已出车调度单不可改派，请走运输异常并新建调度单");
        }
        int version = request.version() == null ? dispatch.version() : request.version();
        if (version != dispatch.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "调度单已被他人更新，请刷新后重试");
        }
        String newVehicleId = ScmSupport.trimToNull(request.newVehicleId());
        String newDriverId = ScmSupport.trimToNull(request.newDriverId());
        if (newVehicleId == null && newDriverId == null) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_DISPATCH_PARAM,
                    "改派必须至少变更车辆或司机");
        }
        String vehicleId = newVehicleId == null ? dispatch.vehicleId() : newVehicleId;
        String driverId = newDriverId == null ? dispatch.driverId() : newDriverId;
        TmsVehicleRow vehicle = requireVehicle(tenantId, vehicleId);
        TmsShiftRow shift = resolveShift(tenantId, null, driverId, dispatch.windowStart(),
                dispatch.windowEnd(), true);
        assertQualified(shift, dispatch.windowStart());
        assertNoConflict(tenantId, dispatchId, vehicleId, driverId, dispatch.windowStart(),
                dispatch.windowEnd());
        release(tenantId, dispatchId);
        occupy(tenantId, dispatchId, "VEHICLE", vehicleId, dispatch.windowStart(),
                dispatch.windowEnd());
        occupy(tenantId, dispatchId, "DRIVER", driverId, dispatch.windowStart(),
                dispatch.windowEnd());
        String reason = ScmSupport.requireText(request.reason(), "改派原因");
        Timestamp now = ScmTmsSupport.now();
        String log = appendLog(dispatch.reassignLog(), Map.of("fromVehicleId",
                String.valueOf(dispatch.vehicleId()), "fromDriverId", String.valueOf(dispatch.driverId()),
                "toVehicleId", vehicleId, "toDriverId", driverId, "reason", reason,
                "at", ScmSupport.iso(now) == null ? "" : ScmSupport.iso(now)));
        jdbc.update("""
                UPDATE scm_tms_dispatch SET vehicle_id = ?, vehicle_no = ?, driver_id = ?,
                    driver_name = ?, driver_shift_id = ?, carrier_id = ?, is_outsourced = ?,
                    reassign_count = reassign_count + 1, reassign_log = ?, version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, vehicleId, vehicle.vehicleNo(), driverId, shift.driverName(), shift.id(),
                vehicle.carrierId(), "OUTSOURCED".equals(vehicle.ownerType()), log, now,
                ScmTmsSupport.operatorId(), tenantId, dispatchId, version);
        for (TmsDispatchLineRow line : dispatchLines(tenantId, dispatchId)) {
            if (line.shipmentId() != null) {
                logisticsService.assignShipment(line.shipmentId(), shift.driverName(),
                        vehicle.vehicleNo());
            }
        }
        TmsDispatchRow updated = requireDispatch(tenantId, dispatchId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dispatchId", dispatchId);
        payload.put("dispatchNo", updated.dispatchNo());
        payload.put("fromVehicleId", dispatch.vehicleId());
        payload.put("fromDriverId", dispatch.driverId());
        payload.put("toVehicleId", vehicleId);
        payload.put("toDriverId", driverId);
        payload.put("reason", reason);
        payload.put("reassignCount", updated.reassignCount());
        payload.put("revision", updated.version());
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.TMS_DISPATCH_REASSIGNED, ScmTopics.TMS_DISPATCH_REASSIGNED,
                payload);
        audit(tenantId, "SCM_TMS_DISPATCH_REASSIGN", dispatchId, "改派原因：" + reason);
        return buildDetail(tenantId, updated);
    }

    // ---------------------------------------------------------------- 出车 / 完结 / 更正 / 取消

    /**
     * 启动相关数据，入参依次为dispatchId 入参、请求体。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail start(String dispatchId, TmsStartRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        ScmTmsSupport.requireDriverSelf(dispatch.driverId());
        if (!"ASSIGNED".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅已派车调度单可以出车，当前状态：" + dispatch.status());
        }
        int version = request.version() == null ? dispatch.version() : request.version();
        if (version != dispatch.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "调度单已被他人更新，请刷新后重试");
        }
        Timestamp startedAt = ScmTmsSupport.timestamp(request.startedAt(), "出车时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, ScmTmsSupport.now());
        List<String> shipmentIds = new ArrayList<>();
        for (TmsDispatchLineRow line : dispatchLines(tenantId, dispatchId)) {
            if (line.shipmentId() == null) {
                continue;
            }
            try {
                logisticsService.depart(line.shipmentId(),
                        new ScmLogisticsDtos.ShipmentDepartRequest(dispatch.driverName(),
                                dispatch.vehicleNo(), null, "TMS 调度出车"));
            } catch (ApiException ex) {
                throw ScmTmsSupport.unavailable(ScmTmsSupport.ERR_DISPATCH_DEPENDENCY,
                        "SCM-04 发车失败，请重试：" + ex.getMessage());
            }
            orderService.markInTransit(tenantId, line.orderId());
            shipmentIds.add(line.shipmentId());
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_dispatch SET status = 'IN_PROGRESS', trip_started_at = ?,
                    start_odometer_km = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, startedAt, request.startOdometerKm(), now, ScmTmsSupport.operatorId(), tenantId,
                dispatchId, version);
        jdbc.update("UPDATE scm_tms_dispatch_line SET status = 'LOADED'"
                + " WHERE tenant_id = ? AND dispatch_id = ?", tenantId, dispatchId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dispatchId", dispatchId);
        payload.put("shipmentIds", shipmentIds);
        payload.put("driverId", dispatch.driverId());
        payload.put("vehicleNo", dispatch.vehicleNo());
        payload.put("startedAt", ScmSupport.iso(startedAt));
        payload.put("startOdometerKm", request.startOdometerKm());
        payload.put("revision", dispatch.version() + 1);
        payload.put("effectiveAt", ScmSupport.iso(startedAt));
        eventPublisher.publish(ScmTopics.TMS_TRIP_STARTED, ScmTopics.TMS_TRIP_STARTED, payload);
        audit(tenantId, "SCM_TMS_TRIP_START", dispatchId, "出车 " + dispatch.dispatchNo());
        return buildDetail(tenantId, requireDispatch(tenantId, dispatchId));
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参、请求体。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail complete(String dispatchId, TmsCompleteRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        ScmTmsSupport.requireDriverSelf(dispatch.driverId());
        if (!"IN_PROGRESS".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅在途调度单可以完结，当前状态：" + dispatch.status());
        }
        int version = request.version() == null ? dispatch.version() : request.version();
        if (version != dispatch.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "调度单已被他人更新，请刷新后重试");
        }
        Timestamp completedAt = ScmTmsSupport.timestamp(request.completedAt(), "完结时间",
                ScmTmsSupport.ERR_DISPATCH_PARAM, ScmTmsSupport.now());
        List<String> shipmentIds = dispatchLines(tenantId, dispatchId).stream()
                .map(TmsDispatchLineRow::shipmentId).filter(Objects::nonNull).toList();
        BigDecimal distance = trackDistance(tenantId, shipmentIds);
        if (distance == null || distance.signum() <= 0) {
            distance = dispatch.plannedDistanceKm() == null ? BigDecimal.ZERO
                    : dispatch.plannedDistanceKm();
        }
        distance = distance.setScale(2, RoundingMode.HALF_UP);
        int waiting = request.waitingMinutes() == null ? 0 : Math.max(0, request.waitingMinutes());
        int idle = request.idleMinutes() == null ? 0 : Math.max(0, request.idleMinutes());
        int total = ScmTmsSupport.minutesBetween(dispatch.tripStartedAt(), completedAt);
        int driving = Math.max(0, total - waiting - idle);
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_dispatch SET status = 'COMPLETED', trip_completed_at = ?,
                    end_odometer_km = ?, actual_distance_km = ?, driving_minutes = ?,
                    idle_minutes = ?, waiting_minutes = ?, version = version + 1, updated_at = ?,
                    updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, completedAt, request.endOdometerKm(), distance, driving, idle, waiting, now,
                ScmTmsSupport.operatorId(), tenantId, dispatchId, version);
        release(tenantId, dispatchId);
        if (dispatch.vehicleId() != null) {
            jdbc.update("UPDATE scm_tms_vehicle SET status = 'AVAILABLE', updated_at = ?,"
                            + " version = version + 1 WHERE tenant_id = ? AND id = ?"
                            + " AND status = 'IN_USE'", now, tenantId, dispatch.vehicleId());
        }
        for (TmsDispatchLineRow line : dispatchLines(tenantId, dispatchId)) {
            String status = line.shipmentId() == null ? "LOADED"
                    : shipmentStatus(tenantId, line.shipmentId());
            jdbc.update("UPDATE scm_tms_dispatch_line SET status = ? WHERE tenant_id = ? AND id = ?",
                    "DELIVERED".equals(status) ? "DELIVERED" : "LOADED", tenantId, line.id());
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dispatchId", dispatchId);
        payload.put("shipmentIds", shipmentIds);
        payload.put("actualDistanceKm", distance);
        payload.put("drivingMinutes", driving);
        payload.put("idleMinutes", idle);
        payload.put("waitingMinutes", waiting);
        payload.put("completedAt", ScmSupport.iso(completedAt));
        payload.put("revision", dispatch.version() + 1);
        payload.put("effectiveAt", ScmSupport.iso(completedAt));
        eventPublisher.publish(ScmTopics.TMS_TRIP_COMPLETED, ScmTopics.TMS_TRIP_COMPLETED, payload);
        audit(tenantId, "SCM_TMS_TRIP_COMPLETE", dispatchId, "完结 " + dispatch.dispatchNo()
                + "，里程 " + distance + "km");
        return buildDetail(tenantId, requireDispatch(tenantId, dispatchId));
    }

    /**
     * 处理相关数据，入参依次为dispatchId 入参、请求体。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatchDetail adjust(String dispatchId, TmsAdjustRequest request) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        if (!"COMPLETED".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅已完结调度单可以更正趟次事实");
        }
        String reason = ScmSupport.requireText(request.reason(), "更正原因");
        BigDecimal distance = request.actualDistanceKm() == null ? dispatch.actualDistanceKm()
                : ScmTmsSupport.nonNegative(request.actualDistanceKm(), "实际里程",
                ScmTmsSupport.ERR_DISPATCH_PARAM);
        int driving = request.drivingMinutes() == null ? dispatch.drivingMinutes() == null ? 0
                : dispatch.drivingMinutes() : Math.max(0, request.drivingMinutes());
        String log = appendLog(dispatch.adjustLog(), Map.of("reason", reason,
                "oldDistanceKm", String.valueOf(dispatch.actualDistanceKm()),
                "newDistanceKm", String.valueOf(distance), "at",
                String.valueOf(ScmTmsSupport.now())));
        jdbc.update("""
                UPDATE scm_tms_dispatch SET actual_distance_km = ?, driving_minutes = ?,
                    adjust_log = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, distance, driving, log, ScmTmsSupport.now(), ScmTmsSupport.operatorId(),
                tenantId, dispatchId);
        audit(tenantId, "SCM_TMS_TRIP_ADJUST", dispatchId, "趟次更正：" + reason);
        return buildDetail(tenantId, requireDispatch(tenantId, dispatchId));
    }

    /**
     * 取消相关数据，入参依次为dispatchId 入参、变更原因、版本号。
     *
     * @param dispatchId dispatchId 入参
     *
     * @param reason 变更原因
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsDispatch cancel(String dispatchId, String reason, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsDispatchRow dispatch = requireDispatch(tenantId, dispatchId);
        ScmTmsSupport.requireSite(dispatch.siteId(), ScmTmsSupport.ERR_DISPATCH_FORBIDDEN);
        if (!"DRAFT".equals(dispatch.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_STATUS,
                    "仅草稿调度单可以取消；已派车需先完成或走运输异常");
        }
        int current = version == null ? dispatch.version() : version;
        if (current != dispatch.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_DISPATCH_VERSION,
                    "调度单已被他人更新，请刷新后重试");
        }
        Timestamp now = ScmTmsSupport.now();
        String resolvedReason = ScmSupport.requireText(reason, "取消原因");
        jdbc.update("""
                UPDATE scm_tms_dispatch SET status = 'CANCELLED', cancelled_at = ?,
                    cancel_reason = ?, version = version + 1, updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, now, resolvedReason, now, ScmTmsSupport.operatorId(), tenantId, dispatchId);
        jdbc.update("UPDATE scm_tms_dispatch_line SET active_order_key = NULL"
                + " WHERE tenant_id = ? AND dispatch_id = ?", tenantId, dispatchId);
        release(tenantId, dispatchId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dispatchId", dispatchId);
        payload.put("orderIds", dispatchLines(tenantId, dispatchId).stream()
                .map(TmsDispatchLineRow::orderId).toList());
        payload.put("reason", resolvedReason);
        payload.put("revision", dispatch.version() + 1);
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.TMS_DISPATCH_CANCELLED, ScmTopics.TMS_DISPATCH_CANCELLED,
                payload);
        audit(tenantId, "SCM_TMS_DISPATCH_CANCEL", dispatchId, "取消调度单：" + resolvedReason);
        return toDispatch(requireDispatch(tenantId, dispatchId));
    }

    // ---------------------------------------------------------------- 内部

    private Shipment ensureShipment(String planId) {
        var detail = logisticsService.planDetail(planId);
        if (detail.shipment() != null) {
            return detail.shipment();
        }
        try {
            return logisticsService.dispatchPlan(planId);
        } catch (ApiException ex) {
            throw ScmTmsSupport.unavailable(ScmTmsSupport.ERR_DISPATCH_DEPENDENCY,
                    "SCM-04 派车生成运单失败，请重试：" + ex.getMessage());
        }
    }

    private TmsShiftRow resolveShift(String tenantId, String shiftId, String driverId,
                                     Timestamp windowStart, Timestamp windowEnd,
                                     boolean override) {
        TmsShiftRow shift;
        if (shiftId != null && !shiftId.isBlank()) {
            shift = requireShift(tenantId, shiftId);
            if (!driverId.equals(shift.driverId())) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_SHIFT_INVALID, "班次与司机不匹配");
            }
        } else {
            List<TmsShiftRow> shifts = jdbc.query("SELECT id, tenant_id, driver_id, driver_name, shift_date, "
                    + "start_at, end_at, shift_type, vehicle_id, driver_license_type, qualification_valid_to, "
                    + "max_driving_minutes, max_continuous_minutes, status, created_at, updated_at, "
                    + "version FROM scm_tms_driver_shift"
                            + " WHERE tenant_id = ? AND driver_id = ? AND status IN ('PLANNED', 'ACTIVE')"
                            + " AND start_at < ? AND end_at > ? ORDER BY start_at",
                    ScmTmsRepository.SHIFT_MAPPER, tenantId, driverId, windowEnd, windowStart);
            shift = shifts.stream()
                    .filter(item -> !item.startAt().after(windowStart)
                            && !item.endAt().before(windowEnd))
                    .findFirst().orElse(shifts.isEmpty() ? null : shifts.get(0));
        }
        if (shift == null) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_SHIFT_REQUIRED,
                    "司机无有效班次，请先建班次或申请 override");
        }
        if ("CLOSED".equals(shift.status()) || "CANCELLED".equals(shift.status())) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_SHIFT_REQUIRED,
                    "司机班次已封闭，需重新排班");
        }
        boolean covers = !shift.startAt().after(windowStart) && !shift.endAt().before(windowEnd);
        if (!covers && !override) {
            throw ScmTmsSupport.unprocessable(ScmTmsSupport.ERR_SHIFT_REQUIRED,
                    "派车时段超出司机班次，需车队主管 override");
        }
        return shift;
    }

    /** 司机主数据里的准驾资质（license_class / license_valid_to，回退到既有列）。 */
    private record DriverLicense(String licenseClass, LocalDate licenseValidTo) {
    }

    private DriverLicense driverLicense(String tenantId, String driverId) {
        List<DriverLicense> rows = jdbc.query("""
                SELECT COALESCE(license_class, driver_license_type) AS license_class,
                       COALESCE(license_valid_to, qualification_valid_to) AS license_valid_to
                  FROM scm_tms_driver WHERE tenant_id = ? AND id = ?
                """, (rs, index) -> new DriverLicense(rs.getString("license_class"),
                        rs.getDate("license_valid_to") == null ? null
                                : rs.getDate("license_valid_to").toLocalDate()), tenantId, driverId);
        return rows.isEmpty() ? new DriverLicense(null, null) : rows.get(0);
    }

    /** 司机姓名回查：班次与运单回写展示用，主数据缺失时退回司机 ID（DEF-10）。 */
    private String driverNameOf(String tenantId, String driverId) {
        List<String> names = jdbc.queryForList("SELECT name FROM scm_tms_driver"
                + " WHERE tenant_id = ? AND id = ?", String.class, tenantId, driverId);
        return names.isEmpty() || names.get(0) == null ? driverId : names.get(0);
    }

    /**
     * 派车资质校验（DEF-05）：
     * <ul>
     *   <li>从业资格已过期：一律拦截（真实过期风险）；</li>
     *   <li>班次/司机均未登记准驾车型：默认宽松放行并记告警，
     *       租户开启 {@code fl.scm.tms.driver-license-strict} 后改为拦截；</li>
     *   <li>班次登记了准驾车型但司机档案登记了不同车型：拦截并说明差异。</li>
     * </ul>
     */
    private void assertQualified(TmsShiftRow shift, Timestamp windowStart) {
        String tenantId = ScmSupport.requireTenant();
        LocalDate day = windowStart.toInstant().atZone(ZoneOffset.UTC).toLocalDate();
        if (shift.qualificationValidTo() != null && shift.qualificationValidTo().isBefore(day)) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_QUALIFICATION,
                    "司机从业资格证已于 " + shift.qualificationValidTo() + " 过期，请更新资格有效期后再派车");
        }
        String shiftLicense = shift.driverLicenseType();
        DriverLicense driver = driverLicense(tenantId, shift.driverId());
        if (shiftLicense == null || shiftLicense.isBlank()) {
            if (driver.licenseClass() != null && !driver.licenseClass().isBlank()) {
                // 班次未登记但司机档案有：按司机档案放行，只记提示
                log.warn("派车资质以司机档案为准：司机 {} 班次未登记准驾车型，档案为 {}",
                        shift.driverId(), driver.licenseClass());
                return;
            }
            if (driverLicenseStrict) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_QUALIFICATION,
                        "司机准驾车型未登记：请在司机主数据补 license_class（如 A1/A2/B1/B2/C1）"
                                + "或在班次填写准驾车型后重试");
            }
            log.warn("派车宽松放行：司机 {} 未登记准驾车型，租户 {} 未开启强校验",
                    shift.driverId(), tenantId);
            return;
        }
        if (driver.licenseClass() != null && !driver.licenseClass().isBlank()
                && !driver.licenseClass().equalsIgnoreCase(shiftLicense)) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_QUALIFICATION,
                    "准驾车型不匹配：班次登记 " + shiftLicense + "，司机档案为 "
                            + driver.licenseClass() + "，请核对后在司机主数据或班次修正");
        }
    }

    private void assertNoConflict(String tenantId, String dispatchId, String vehicleId,
                                  String driverId, Timestamp start, Timestamp end) {
        Integer vehicleBusy = jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_tms_dispatch WHERE tenant_id = ? AND id <> ?
                  AND vehicle_id = ? AND status IN ('ASSIGNED', 'IN_PROGRESS')
                  AND window_start < ? AND window_end > ?
                """, Integer.class, tenantId, dispatchId, vehicleId, end, start);
        if (vehicleBusy != null && vehicleBusy > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_OCCUPIED,
                    "车辆在目标时段已被占用，请更换车辆");
        }
        Integer driverBusy = jdbc.queryForObject("""
                SELECT COUNT(*) FROM scm_tms_dispatch WHERE tenant_id = ? AND id <> ?
                  AND driver_id = ? AND status IN ('ASSIGNED', 'IN_PROGRESS')
                  AND window_start < ? AND window_end > ?
                """, Integer.class, tenantId, dispatchId, driverId, end, start);
        if (driverBusy != null && driverBusy > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_OCCUPIED,
                    "司机在目标时段已被占用，请更换司机");
        }
    }

    private void occupy(String tenantId, String dispatchId, String resourceType,
                        String resourceId, Timestamp start, Timestamp end) {
        Timestamp cursor = bucket(start);
        Timestamp now = ScmTmsSupport.now();
        while (cursor.before(end)) {
            Timestamp slotEnd = new Timestamp(cursor.getTime() + SLOT_MINUTES * 60_000L);
            if (slotEnd.after(end) && !cursor.equals(bucket(start))) {
                break;
            }
            try {
                jdbc.update("""
                        INSERT INTO scm_tms_occupancy (id, tenant_id, resource_type, resource_id,
                            slot_start, dispatch_id, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?)
                        """, ScmSupport.id("occ"), tenantId, resourceType, resourceId, cursor,
                        dispatchId, now);
            } catch (DuplicateKeyException ex) {
                throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_OCCUPIED,
                        "车辆或司机在目标时段已被占用（并发派车）");
            }
            cursor = slotEnd;
        }
    }

    private static Timestamp bucket(Timestamp timestamp) {
        long millis = timestamp.getTime();
        long bucketMillis = SLOT_MINUTES * 60_000L;
        return new Timestamp(millis - Math.floorMod(millis, bucketMillis));
    }

    private void release(String tenantId, String dispatchId) {
        jdbc.update("DELETE FROM scm_tms_occupancy WHERE tenant_id = ? AND dispatch_id = ?",
                tenantId, dispatchId);
    }

    private String shipmentStatus(String tenantId, String shipmentId) {
        return jdbc.query("SELECT status FROM scm_shipment WHERE tenant_id = ? AND id = ?",
                (rs, i) -> rs.getString(1), tenantId, shipmentId).stream().findFirst()
                .orElse("CREATED");
    }

    private BigDecimal trackDistance(String tenantId, List<String> shipmentIds) {
        BigDecimal total = BigDecimal.ZERO;
        for (String shipmentId : shipmentIds) {
            List<ScmTmsRepository.TmsPositionRow> points = jdbc.query("SELECT id, tenant_id, shipment_id, "
                    + "dispatch_id, vehicle_id, vehicle_no, device_id, seq_no, source, event_time, received_at, lat, "
                    + "lng, speed_kph, direction, mileage_km, acc_on, is_backfill, is_post_delivery, "
                    + "idempotency_key, raw, created_at FROM scm_tms_position"
                            + " WHERE tenant_id = ? AND shipment_id = ? ORDER BY event_time",
                    ScmTmsRepository.POSITION_MAPPER, tenantId, shipmentId);
            for (int i = 1; i < points.size(); i++) {
                total = total.add(BigDecimal.valueOf(ScmTmsSupport.distanceKm(
                        points.get(i - 1).lat().doubleValue(), points.get(i - 1).lng().doubleValue(),
                        points.get(i).lat().doubleValue(), points.get(i).lng().doubleValue())));
            }
        }
        return total;
    }

    private TmsDispatchDetail buildDetail(String tenantId, TmsDispatchRow row) {
        TmsRouteRow route = jdbc.query("SELECT id, tenant_id, dispatch_id, route_mode, total_distance_km, "
                + "total_duration_min, optimize_strategy, optimize_score, optimized_at, threshold_deviation_km, "
                + "created_at, updated_at FROM scm_tms_route"
                        + " WHERE tenant_id = ? AND dispatch_id = ?", ScmTmsRepository.ROUTE_MAPPER,
                tenantId, row.id()).stream().findFirst().orElse(null);
        List<TmsRouteStop> stops = jdbc.query("SELECT id, tenant_id, route_id, seq, stop_type, order_id, address, "
                + "city, lat, lng, planned_arrive_at, planned_leave_at, actual_arrive_at, actual_leave_at, "
                + "geofence_id, created_at, updated_at FROM scm_tms_route_stop"
                                + " WHERE tenant_id = ? AND route_id = ? ORDER BY seq",
                        ScmTmsRepository.ROUTE_STOP_MAPPER, tenantId,
                        route == null ? row.id() : route.id()).stream()
                .map(stop -> new TmsRouteStop(stop.id(), stop.seq(), stop.stopType(), stop.orderId(),
                        stop.address(), stop.city(), stop.lat(), stop.lng(),
                        ScmSupport.iso(stop.plannedArriveAt()), ScmSupport.iso(stop.plannedLeaveAt()),
                        ScmSupport.iso(stop.actualArriveAt()), ScmSupport.iso(stop.actualLeaveAt())))
                .toList();
        List<TmsSegment> segments = jdbc.query("SELECT id, tenant_id, dispatch_id, seq, segment_type, "
                + "transport_mode, carrier_id, vehicle_id, driver_id, from_stop_seq, to_stop_seq, distance_km, "
                + "status, created_at, updated_at FROM scm_tms_segment"
                                + " WHERE tenant_id = ? AND dispatch_id = ? ORDER BY seq",
                        ScmTmsRepository.SEGMENT_MAPPER, tenantId, row.id()).stream()
                .map(segment -> new TmsSegment(segment.id(), segment.seq(), segment.segmentType(),
                        segment.transportMode(), segment.carrierId(), segment.vehicleId(),
                        segment.driverId(), segment.fromStopSeq(), segment.toStopSeq(),
                        segment.distanceKm(), segment.status())).toList();
        List<TmsDispatchLine> lines = dispatchLines(tenantId, row.id()).stream()
                .map(line -> new TmsDispatchLine(line.id(), line.orderId(), line.orderNo(),
                        line.lineNo(), line.planId(), line.shipmentId(), line.shipmentNo(),
                        line.pickupSeq(), line.deliverySeq(), ScmSupport.qty(line.weight()),
                        ScmSupport.qty(line.volume()), line.packageCount(), line.status(),
                        // 指派后 shipment_id/shipment_no 与车辆/司机快照同事务回写，
                        // 二者齐备即视为已同步 SCM-04 运单（DEF-10）
                        line.shipmentId() != null && line.shipmentNo() != null)).toList();
        TmsRoute routeDto = route == null ? null : new TmsRoute(route.id(), route.dispatchId(),
                route.routeMode(), ScmSupport.qty(route.totalDistanceKm()),
                route.totalDurationMin(), route.optimizeStrategy(), route.optimizeScore(),
                route.thresholdDeviationKm());
        return new TmsDispatchDetail(toDispatch(row), lines, routeDto, stops, segments);
    }

    private List<TmsDispatchLineRow> dispatchLines(String tenantId, String dispatchId) {
        return jdbc.query("SELECT id, tenant_id, dispatch_id, order_id, order_no, active_order_key, line_no, "
                + "plan_id, shipment_id, shipment_no, pickup_seq, delivery_seq, weight, volume, package_count, "
                + "status, created_at FROM scm_tms_dispatch_line"
                        + " WHERE tenant_id = ? AND dispatch_id = ? ORDER BY line_no",
                ScmTmsRepository.DISPATCH_LINE_MAPPER, tenantId, dispatchId);
    }

    private List<TmsOrderRow> dispatchOrders(String tenantId, String dispatchId) {
        return dispatchLines(tenantId, dispatchId).stream()
                .map(line -> orderService.requireOrder(tenantId, line.orderId())).toList();
    }

    TmsDispatchRow requireDispatch(String tenantId, String dispatchId) {
        String resolved = ScmSupport.requireText(dispatchId, "调度单");
        return jdbc.query("SELECT id, tenant_id, dispatch_no, legal_entity_id, region_id, site_id, fleet_id, "
                + "dispatch_date, route_mode, vehicle_id, vehicle_no, driver_id, driver_name, driver_shift_id, "
                + "carrier_id, is_outsourced, window_start, window_end, planned_distance_km, actual_distance_km, "
                + "planned_minutes, driving_minutes, idle_minutes, waiting_minutes, load_weight, load_volume, "
                + "load_rate, trip_started_at, trip_completed_at, start_odometer_km, end_odometer_km, status, "
                + "reassign_count, reassign_log, adjust_log, override_by, override_reason, cancelled_at, "
                + "cancel_reason, remark, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_tms_dispatch WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.DISPATCH_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_DISPATCH_NOT_FOUND,
                        "调度单不存在：" + dispatchId));
    }

    TmsVehicleRow requireVehicle(String tenantId, String vehicleId) {
        String resolved = ScmSupport.requireText(vehicleId, "车辆");
        return jdbc.query("SELECT id, tenant_id, vehicle_no, asset_id, vehicle_type, is_refrigerated, temp_min_c, "
                + "temp_max_c, rated_weight_kg, rated_volume_m3, max_load_rate, owner_type, carrier_id, device_id, "
                + "site_id, status, next_maintenance_at, created_at, updated_at, "
                + "version FROM scm_tms_vehicle WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.VEHICLE_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_DISPATCH_NOT_FOUND,
                        "车辆不存在：" + vehicleId));
    }

    private TmsShiftRow requireShift(String tenantId, String shiftId) {
        String resolved = ScmSupport.requireText(shiftId, "司机班次");
        return jdbc.query("SELECT id, tenant_id, driver_id, driver_name, shift_date, start_at, end_at, shift_type, "
                + "vehicle_id, driver_license_type, qualification_valid_to, max_driving_minutes, "
                + "max_continuous_minutes, status, created_at, updated_at, "
                + "version FROM scm_tms_driver_shift WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.SHIFT_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_DISPATCH_NOT_FOUND,
                        "司机班次不存在：" + shiftId));
    }

    private TmsVehicle toVehicle(TmsVehicleRow row) {
        return new TmsVehicle(row.id(), row.vehicleNo(), row.assetId(), row.vehicleType(),
                row.isRefrigerated(), row.tempMinC(), row.tempMaxC(),
                ScmSupport.qty(row.ratedWeightKg()), ScmSupport.qty(row.ratedVolumeM3()),
                row.maxLoadRate(), row.ownerType(), row.carrierId(), row.deviceId(), row.siteId(),
                row.status(), ScmSupport.dateText(row.nextMaintenanceAt()), row.version(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private TmsDriverShift toShift(TmsShiftRow row) {
        return new TmsDriverShift(row.id(), row.driverId(), row.driverName(),
                ScmSupport.dateText(row.shiftDate()), ScmSupport.iso(row.startAt()),
                ScmSupport.iso(row.endAt()), row.shiftType(), row.vehicleId(),
                row.driverLicenseType(), ScmSupport.dateText(row.qualificationValidTo()),
                row.maxDrivingMinutes(), row.maxContinuousMinutes(), row.status(), row.version(),
                ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private TmsDispatch toDispatch(TmsDispatchRow row) {
        return new TmsDispatch(row.id(), row.dispatchNo(), row.legalEntityId(), row.regionId(),
                row.siteId(), row.fleetId(), ScmSupport.dateText(row.dispatchDate()),
                row.routeMode(), row.vehicleId(), row.vehicleNo(), row.driverId(),
                row.driverName(), row.driverShiftId(), row.carrierId(), row.isOutsourced(),
                ScmSupport.iso(row.windowStart()), ScmSupport.iso(row.windowEnd()),
                ScmSupport.qty(row.plannedDistanceKm()), ScmSupport.qty(row.actualDistanceKm()),
                row.plannedMinutes(), row.drivingMinutes(), row.idleMinutes(), row.waitingMinutes(),
                ScmSupport.qty(row.loadWeight()), ScmSupport.qty(row.loadVolume()),
                row.loadRate(), ScmSupport.iso(row.tripStartedAt()),
                ScmSupport.iso(row.tripCompletedAt()), row.status(), statusLabel(row.status()),
                row.reassignCount(), row.overrideBy(), row.overrideReason(),
                ScmSupport.iso(row.cancelledAt()), row.cancelReason(), row.remark(),
                row.version(), ScmSupport.iso(row.createdAt()), ScmSupport.iso(row.updatedAt()));
    }

    private void publishDispatchConfirmed(String tenantId, TmsDispatchRow dispatch,
                                          List<Map<String, Object>> shipments, TmsShiftRow shift) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("dispatchId", dispatch.id());
        payload.put("dispatchNo", dispatch.dispatchNo());
        payload.put("siteId", dispatch.siteId());
        payload.put("vehicleId", dispatch.vehicleId());
        payload.put("vehicleNo", dispatch.vehicleNo());
        payload.put("driverId", dispatch.driverId());
        payload.put("driverName", dispatch.driverName());
        payload.put("carrierId", dispatch.carrierId());
        payload.put("isOutsourced", dispatch.isOutsourced());
        payload.put("windowStart", ScmSupport.iso(dispatch.windowStart()));
        payload.put("windowEnd", ScmSupport.iso(dispatch.windowEnd()));
        payload.put("shipments", shipments);
        payload.put("plannedDistanceKm", ScmSupport.qty(dispatch.plannedDistanceKm()));
        payload.put("assignmentSynced", true);
        payload.put("warnings", dispatch.plannedMinutes() != null
                && dispatch.plannedMinutes() > shift.maxDrivingMinutes()
                ? List.of("WARN_TIME_LIMIT") : List.of());
        payload.put("revision", dispatch.version());
        payload.put("effectiveAt", ScmSupport.iso(dispatch.windowStart()));
        eventPublisher.publish(ScmTopics.TMS_DISPATCH_CONFIRMED, ScmTopics.TMS_DISPATCH_CONFIRMED,
                payload);
    }

    private static String appendLog(String existing, Map<String, Object> entry) {
        try {
            List<Object> log = new ArrayList<>();
            if (existing != null && !existing.isBlank()) {
                log.addAll(MAPPER.readValue(existing, List.class));
            }
            log.add(entry);
            return MAPPER.writeValueAsString(log);
        } catch (JsonProcessingException ex) {
            return existing;
        }
    }

    private static String statusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "DRAFT" -> "草稿";
            case "ASSIGNED" -> "已派车";
            case "IN_PROGRESS" -> "已出车";
            case "COMPLETED" -> "已完结";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, ScmTmsSupport.operatorId(),
                ScmTmsSupport.operatorName(), TenantContext.clientId(), action, "scm_tms", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

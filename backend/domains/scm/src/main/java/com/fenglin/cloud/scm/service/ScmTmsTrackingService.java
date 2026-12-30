package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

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
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsAlertRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsGeofenceRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsOrderRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsPositionRow;
import com.fenglin.cloud.scm.dao.ScmTmsRepository.TmsTemperatureRow;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.ShipmentDetail;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.TransportExceptionRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAlert;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsAlertPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsExcursionWindow;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsGeofence;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsGeofenceRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsGpsLostWindow;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryPoint;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryPointResult;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTelemetryResult;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTemperaturePoint;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTemperatureResponse;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTrackNode;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTrackPoint;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTrackResponse;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.TmsTrackSummary;
import com.fenglin.cloud.scm.event.ScmTopics;

/**
 * SCM-V02 GPS 轨迹、电子围栏与温控：遥测入站、轨迹查询、围栏判定、告警与温度曲线留证。
 *
 * <p>幂等：设备源 {@code deviceId+seqNo}、App 源 {@code shipmentId+eventTime+source}、
 * 手工源 {@code shipmentId+eventTime+operatorId}，重复点返回 {@code accepted=false} 不写库。
 * 轨迹节点仍写 SCM-04 {@code scm_shipment_track}（本模块只调用宿主接口，不复制节点表）。</p>
 */
@Service
public class ScmTmsTrackingService {

    static final Set<String> SOURCES = Set.of("JT808", "DRIVER_APP", "MANUAL");
    static final Set<String> FENCE_TYPES = Set.of("CIRCLE", "POLYGON");
    static final Set<String> PURPOSES = Set.of("PICKUP", "DELIVERY", "WAREHOUSE", "RESTRICTED",
            "CUSTOM");
    static final Set<String> ALERT_STATUSES = Set.of("OPEN", "ACKED", "CLOSED");

    private static final int MAX_BATCH = 500;
    private static final int BACKFILL_HOURS = 72;
    private static final int MAX_POINTS_PER_QUERY = 2000;
    private static final int GE_OF_DEVIATION_THRESHOLD_KM = 5;
    private static final int GPS_LOST_MINUTES = 10;
    private static final int TEMP_SAMPLE_MINUTES = 10;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final ScmLogisticsService logisticsService;

    public ScmTmsTrackingService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                 AuditClient auditClient, ScmLogisticsService logisticsService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.logisticsService = logisticsService;
    }

    // ---------------------------------------------------------------- 遥测入站

    /**
     * 处理采集，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 采集
     */
    @Transactional
    public TmsTelemetryResult ingest(TmsTelemetryRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String source = ScmSupport.enumValue(request.source(), SOURCES, "定位来源", "JT808");
        String deviceId = ScmSupport.trimToNull(request.deviceId());
        if ("JT808".equals(source) && deviceId == null) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID,
                    "设备源遥测必须提供 deviceId");
        }
        List<TmsTelemetryPoint> points = ScmSupport.emptyIfNull(request.points());
        if (points.isEmpty()) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID, "遥测批次不能为空");
        }
        if (points.size() > MAX_BATCH) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID,
                    "单批遥测点不得超过 " + MAX_BATCH + " 个");
        }
        Timestamp now = ScmTmsSupport.now();
        Timestamp earliest = new Timestamp(now.getTime() - BACKFILL_HOURS * 3_600_000L);
        Timestamp latest = new Timestamp(now.getTime() + 300_000L);
        for (TmsTelemetryPoint point : points) {
            if (point.lat() == null || point.lng() == null) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID,
                        "定位点缺少经纬度");
            }
            if (point.lat().abs().compareTo(new BigDecimal("90")) > 0
                    || point.lng().abs().compareTo(new BigDecimal("180")) > 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID,
                        "定位点坐标越界：lat=" + point.lat() + ", lng=" + point.lng());
            }
            if (point.eventTime() == null || point.eventTime().isBlank()) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_INVALID,
                        "定位点缺少 eventTime");
            }
            Timestamp eventTime = ScmTmsSupport.timestamp(point.eventTime(), "定位时间",
                    ScmTmsSupport.ERR_TELEMETRY_TIME, null);
            if (eventTime.after(latest) || eventTime.before(earliest)) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_TELEMETRY_TIME,
                        "定位时间超出补传窗口（72h）或超前 5 分钟：" + point.eventTime());
            }
        }
        String bindingShipment = deviceId == null ? null : boundShipment(tenantId, deviceId, now);
        Map<String, String> shipmentStatus = new LinkedHashMap<>();
        List<TmsTelemetryPointResult> results = new ArrayList<>();
        int accepted = 0;
        int duplicated = 0;
        int rejected = 0;
        Long lastSeqNo = null;
        boolean gapDetected = false;
        Map<String, List<String>> touchedShipments = new LinkedHashMap<>();
        List<TmsTelemetryPoint> ordered = new ArrayList<>(points);
        ordered.sort((a, b) -> a.eventTime().compareTo(b.eventTime()));
        for (TmsTelemetryPoint point : ordered) {
            String shipmentId = ScmSupport.trimToNull(point.shipmentId());
            if (shipmentId == null) {
                shipmentId = bindingShipment;
            }
            Long seqNo = point.seqNo();
            if (seqNo != null) {
                if (lastSeqNo != null && seqNo > lastSeqNo + 1) {
                    gapDetected = true;
                }
                lastSeqNo = seqNo;
            }
            String key = idempotencyKey(source, deviceId, shipmentId, point);
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_position"
                    + " WHERE tenant_id = ? AND idempotency_key = ?", Integer.class, tenantId, key);
            if (exists != null && exists > 0) {
                duplicated++;
                results.add(new TmsTelemetryPointResult(seqNo, false, shipmentId, List.of(), false,
                        "DUPLICATE"));
                continue;
            }
            Timestamp eventTime = ScmTmsSupport.timestamp(point.eventTime(), "定位时间",
                    ScmTmsSupport.ERR_TELEMETRY_TIME, now);
            boolean backfill = eventTime.before(new Timestamp(now.getTime() - 300_000L));
            String status = shipmentId == null ? null
                    : shipmentStatus.computeIfAbsent(shipmentId, id -> shipmentStatus(tenantId, id));
            boolean postDelivery = "DELIVERED".equals(status);
            String positionId = ScmSupport.id("pos");
            String dispatchId = shipmentId == null ? null : dispatchIdOfShipment(tenantId, shipmentId);
            String vehicleId = shipmentId == null ? null : vehicleIdOfShipment(tenantId, shipmentId);
            String vehicleNo = shipmentId == null ? null : vehicleNoOfShipment(tenantId, shipmentId);
            try {
                jdbc.update("""
                        INSERT INTO scm_tms_position (id, tenant_id, shipment_id, dispatch_id,
                            vehicle_id, vehicle_no, device_id, seq_no, source, event_time, received_at,
                            lat, lng, speed_kph, direction, mileage_km, acc_on, is_backfill,
                            is_post_delivery, idempotency_key, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """, positionId, tenantId, shipmentId, dispatchId, vehicleId, vehicleNo,
                        deviceId, seqNo, source, eventTime, now, point.lat(), point.lng(),
                        point.speedKph(), point.direction(), point.mileageKm(), point.accOn(),
                        backfill, postDelivery, key, now);
            } catch (DuplicateKeyException ex) {
                duplicated++;
                results.add(new TmsTelemetryPointResult(seqNo, false, shipmentId, List.of(), backfill,
                        "DUPLICATE"));
                continue;
            }
            accepted++;
            List<String> alertIds = new ArrayList<>();
            if (shipmentId != null && !postDelivery) {
                TmsOrderRow order = orderOfShipment(tenantId, shipmentId);
                if (point.temperatureC() != null && order != null && order.isTempControlled()) {
                    alertIds.addAll(recordTemperature(tenantId, shipmentId, deviceId, positionId,
                            eventTime, point, order, now));
                }
                if (!"CREATED".equals(status)) {
                    alertIds.addAll(evaluateGeofences(tenantId, shipmentId, dispatchId, order,
                            point, eventTime, now));
                    alertIds.addAll(evaluateDeviation(tenantId, shipmentId, dispatchId, point,
                            eventTime, now));
                }
                if (prevPosition(tenantId, shipmentId, eventTime) != null) {
                    alertIds.addAll(evaluateGpsLost(tenantId, shipmentId, dispatchId, eventTime, now));
                }
                touchedShipments.computeIfAbsent(shipmentId, id -> new ArrayList<>());
            }
            results.add(new TmsTelemetryPointResult(seqNo, true, shipmentId, alertIds, backfill, null));
        }
        for (Map.Entry<String, List<String>> entry : touchedShipments.entrySet()) {
            publishTrackUpdated(tenantId, entry.getKey(), now);
        }
        audit(tenantId, "SCM_TMS_TELEMETRY_INGEST", request.batchId(),
                "遥测入站 accepted=" + accepted + ", duplicated=" + duplicated);
        return new TmsTelemetryResult(accepted, duplicated, rejected, results, gapDetected, lastSeqNo);
    }

    // ---------------------------------------------------------------- 轨迹查询

    /**
     * 处理相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    public TmsTrackResponse track(String shipmentId) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentDetail detail = shipmentDetail(tenantId, shipmentId);
        TmsOrderRow order = orderOfShipment(tenantId, shipmentId);
        if (order != null) {
            ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        }
        List<TmsPositionRow> positions = jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, "
                + "vehicle_no, device_id, seq_no, source, event_time, received_at, lat, lng, speed_kph, direction, "
                + "mileage_km, acc_on, is_backfill, is_post_delivery, idempotency_key, raw, "
                + "created_at FROM scm_tms_position"
                        + " WHERE tenant_id = ? AND shipment_id = ? ORDER BY event_time",
                ScmTmsRepository.POSITION_MAPPER, tenantId, shipmentId);
        List<TmsTrackPoint> points = new ArrayList<>();
        Timestamp bucket = null;
        for (TmsPositionRow position : positions) {
            Timestamp eventTime = position.eventTime();
            Timestamp currentBucket = new Timestamp(eventTime.getTime()
                    - Math.floorMod(eventTime.getTime(), 300_000L));
            if (bucket != null && bucket.equals(currentBucket)) {
                continue;
            }
            if (points.size() >= MAX_POINTS_PER_QUERY) {
                break;
            }
            bucket = currentBucket;
            points.add(new TmsTrackPoint(ScmSupport.iso(eventTime), position.lat(), position.lng(),
                    position.speedKph(), position.isBackfill()));
        }
        boolean truncated = positions.size() > points.size() && points.size() >= MAX_POINTS_PER_QUERY;
        List<TmsTrackNode> nodes = detail.tracks().stream()
                .map(track -> new TmsTrackNode(track.nodeType(), track.nodeTypeLabel(),
                        track.location(), track.description(), track.operator(), track.nodeTime()))
                .toList();
        TmsTrackSummary summary = summarize(tenantId, shipmentId, positions);
        return new TmsTrackResponse(detail.shipment().id(), detail.shipment().shipmentNo(),
                detail.shipment().vehicleNo(), nodes, points, summary, truncated,
                truncated ? "/api/scm/tms/shipments/" + shipmentId + "/track?detail=true" : null);
    }

    /**
     * 处理相关数据，入参依次为shipmentId 入参。
     *
     * @param shipmentId shipmentId 入参
     *
     * @return 相关数据
     */
    public TmsTemperatureResponse temperatures(String shipmentId) {
        String tenantId = ScmSupport.requireTenant();
        ShipmentDetail detail = shipmentDetail(tenantId, shipmentId);
        TmsOrderRow order = orderOfShipment(tenantId, shipmentId);
        if (order != null) {
            ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        }
        List<TmsTemperatureRow> rows = jdbc.query("SELECT id, tenant_id, shipment_id, device_id, position_id, "
                + "event_time, temperature_c, humidity_pct, temp_min_c, temp_max_c, is_excursion, is_sampled, "
                + "created_at FROM scm_tms_temperature"
                        + " WHERE tenant_id = ? AND shipment_id = ? ORDER BY event_time",
                ScmTmsRepository.TEMPERATURE_MAPPER, tenantId, shipmentId);
        BigDecimal min = null;
        BigDecimal max = null;
        BigDecimal sum = BigDecimal.ZERO;
        int excursions = 0;
        List<TmsExcursionWindow> windows = new ArrayList<>();
        Timestamp windowStart = null;
        Timestamp windowEnd = null;
        BigDecimal windowMin = null;
        BigDecimal windowMax = null;
        for (TmsTemperatureRow row : rows) {
            BigDecimal value = row.temperatureC();
            min = min == null || value.compareTo(min) < 0 ? value : min;
            max = max == null || value.compareTo(max) > 0 ? value : max;
            sum = sum.add(value);
            if (row.isExcursion()) {
                excursions++;
                if (windowStart == null) {
                    windowStart = row.eventTime();
                    windowMin = value;
                    windowMax = value;
                }
                windowEnd = row.eventTime();
                windowMin = value.compareTo(windowMin) < 0 ? value : windowMin;
                windowMax = value.compareTo(windowMax) > 0 ? value : windowMax;
            } else if (windowStart != null) {
                windows.add(new TmsExcursionWindow(ScmSupport.iso(windowStart),
                        ScmSupport.iso(windowEnd), windowMin, windowMax));
                windowStart = null;
            }
        }
        if (windowStart != null) {
            windows.add(new TmsExcursionWindow(ScmSupport.iso(windowStart), ScmSupport.iso(windowEnd),
                    windowMin, windowMax));
        }
        BigDecimal avg = rows.isEmpty() ? null
                : sum.divide(new BigDecimal(rows.size()), 2, RoundingMode.HALF_UP);
        List<TmsTemperaturePoint> points = rows.stream().map(row -> new TmsTemperaturePoint(
                ScmSupport.iso(row.eventTime()), row.temperatureC(), row.humidityPct(),
                row.isExcursion(), row.isSampled())).toList();
        return new TmsTemperatureResponse(detail.shipment().id(), detail.shipment().shipmentNo(),
                min, max, avg, excursions, windows, points);
    }

    /** 温度曲线导出（CSV 留证），导出行为写审计（含 requestId）。 */
    public String exportTemperatures(String shipmentId) {
        TmsTemperatureResponse response = temperatures(shipmentId);
        String tenantId = ScmSupport.requireTenant();
        StringBuilder csv = new StringBuilder("运单号,时间,温度(℃),湿度(%),是否越界\n");
        for (TmsTemperaturePoint point : response.points()) {
            csv.append(response.shipmentNo()).append(',').append(point.eventTime()).append(',')
                    .append(point.temperatureC()).append(',')
                    .append(point.humidityPct() == null ? "" : point.humidityPct()).append(',')
                    .append(point.isExcursion() ? "是" : "否").append('\n');
        }
        audit(tenantId, "SCM_TMS_TEMPERATURE_EXPORT", shipmentId,
                "导出温度曲线 " + response.points().size() + " 点");
        return csv.toString();
    }

    // ---------------------------------------------------------------- 围栏

    /**
     * 处理相关数据，入参依次为siteId 入参、purpose 入参、状态。
     *
     * @param siteId siteId 入参
     *
     * @param purpose purpose 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<TmsGeofence> geofences(String siteId, String purpose, String status) {
        String tenantId = ScmSupport.requireTenant();
        StringBuilder sql = new StringBuilder("SELECT id, tenant_id, code, name, site_id, fence_type, purpose, "
                + "center_lat, center_lng, radius_m, polygon, priority, alert_on_enter, alert_on_exit, "
                + "debounce_minutes, status, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_tms_geofence WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (siteId != null && !siteId.isBlank()) {
            ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_TRACK_FORBIDDEN);
            sql.append(" AND site_id = ?");
            args.add(siteId.trim());
        }
        if (purpose != null && !purpose.isBlank()) {
            sql.append(" AND purpose = ?");
            args.add(purpose.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY priority DESC, code");
        return jdbc.query(sql.toString(), ScmTmsRepository.GEOFENCE_MAPPER, args.toArray()).stream()
                .map(this::toGeofence).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TmsGeofence createGeofence(TmsGeofenceRequest request) {
        String tenantId = ScmSupport.requireTenant();
        String siteId = ScmSupport.requireText(request.siteId(), "归属网点");
        ScmTmsSupport.requireSite(siteId, ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        String code = ScmSupport.requireText(request.code(), "围栏编码");
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_geofence"
                + " WHERE tenant_id = ? AND code = ?", Integer.class, tenantId, code);
        if (exists != null && exists > 0) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_GEOFENCE_GEOMETRY, "围栏编码已存在：" + code);
        }
        String fenceType = ScmSupport.enumValue(request.fenceType(), FENCE_TYPES, "围栏类型",
                "CIRCLE");
        String polygon = null;
        if ("CIRCLE".equals(fenceType)) {
            if (request.centerLat() == null || request.centerLng() == null
                    || request.radiusM() == null || request.radiusM() <= 0) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GEOFENCE_GEOMETRY,
                        "圆形围栏必须提供圆心与正半径");
            }
        } else {
            polygon = validatePolygon(request.polygon());
        }
        String id = ScmSupport.id("gf");
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                INSERT INTO scm_tms_geofence (id, tenant_id, code, name, site_id, fence_type,
                    purpose, center_lat, center_lng, radius_m, polygon, priority, alert_on_enter,
                    alert_on_exit, debounce_minutes, status, version, created_at, created_by,
                    updated_at, updated_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', 0, ?, ?, ?, ?)
                """, id, tenantId, code, ScmSupport.requireText(request.name(), "围栏名称"), siteId,
                fenceType, ScmSupport.enumValue(request.purpose(), PURPOSES, "围栏用途", "CUSTOM"),
                request.centerLat(), request.centerLng(), request.radiusM(), polygon,
                request.priority() == null ? 100 : request.priority(),
                request.alertOnEnter() == null || request.alertOnEnter(),
                request.alertOnExit() == null || request.alertOnExit(),
                request.debounceMinutes() == null ? 5 : Math.max(1, request.debounceMinutes()),
                now, ScmTmsSupport.operatorId(), now, ScmTmsSupport.operatorId());
        audit(tenantId, "SCM_TMS_GEOFENCE_CREATE", id, "新建围栏 " + code);
        return toGeofence(requireGeofence(tenantId, id));
    }

    @Transactional
    public TmsGeofence updateGeofence(String geofenceId, TmsGeofenceRequest request,
                                      Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsGeofenceRow existing = requireGeofence(tenantId, geofenceId);
        ScmTmsSupport.requireSite(existing.siteId(), ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        int current = version == null ? existing.version() : version;
        if (current != existing.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_GEOFENCE_VERSION,
                    "围栏已被他人修改，请刷新后重试");
        }
        String fenceType = ScmSupport.enumValue(request.fenceType(), FENCE_TYPES, "围栏类型",
                existing.fenceType());
        String polygon = existing.polygon();
        if ("POLYGON".equals(fenceType) && request.polygon() != null) {
            polygon = validatePolygon(request.polygon());
        }
        jdbc.update("""
                UPDATE scm_tms_geofence SET name = ?, fence_type = ?, purpose = ?, center_lat = ?,
                    center_lng = ?, radius_m = ?, polygon = ?, priority = ?, alert_on_enter = ?,
                    alert_on_exit = ?, debounce_minutes = ?, version = version + 1, updated_at = ?,
                    updated_by = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, request.name() == null ? existing.name()
                        : ScmSupport.requireText(request.name(), "围栏名称"), fenceType,
                ScmSupport.enumValue(request.purpose(), PURPOSES, "围栏用途", existing.purpose()),
                request.centerLat() == null ? existing.centerLat() : request.centerLat(),
                request.centerLng() == null ? existing.centerLng() : request.centerLng(),
                request.radiusM() == null ? existing.radiusM() : request.radiusM(), polygon,
                request.priority() == null ? existing.priority() : request.priority(),
                request.alertOnEnter() == null ? existing.alertOnEnter() : request.alertOnEnter(),
                request.alertOnExit() == null ? existing.alertOnExit() : request.alertOnExit(),
                request.debounceMinutes() == null ? existing.debounceMinutes()
                        : Math.max(1, request.debounceMinutes()),
                ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId, geofenceId, current);
        audit(tenantId, "SCM_TMS_GEOFENCE_UPDATE", geofenceId, "更新围栏 " + existing.code());
        return toGeofence(requireGeofence(tenantId, geofenceId));
    }

    /**
     * 停用相关数据，入参依次为geofenceId 入参、版本号。
     *
     * @param geofenceId geofenceId 入参
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    @Transactional
    public TmsGeofence disableGeofence(String geofenceId, Integer version) {
        String tenantId = ScmSupport.requireTenant();
        TmsGeofenceRow existing = requireGeofence(tenantId, geofenceId);
        ScmTmsSupport.requireSite(existing.siteId(), ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        int current = version == null ? existing.version() : version;
        if (current != existing.version()) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_GEOFENCE_VERSION,
                    "围栏已被他人修改，请刷新后重试");
        }
        jdbc.update("""
                UPDATE scm_tms_geofence SET status = 'DISABLED', version = version + 1,
                    updated_at = ?, updated_by = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmTmsSupport.now(), ScmTmsSupport.operatorId(), tenantId, geofenceId);
        return toGeofence(requireGeofence(tenantId, geofenceId));
    }

    // ---------------------------------------------------------------- 告警

    public TmsAlertPage alerts(String alertType, String status, String shipmentId, String page,
                               String size) {
        String tenantId = ScmSupport.requireTenant();
        int currentPage = ScmSupport.page(page);
        int pageSize = ScmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (alertType != null && !alertType.isBlank()) {
            where.append(" AND alert_type = ?");
            args.add(alertType.trim().toUpperCase());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (shipmentId != null && !shipmentId.isBlank()) {
            where.append(" AND shipment_id = ?");
            args.add(shipmentId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_alert" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<TmsAlert> items = jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, driver_id, "
                + "alert_type, severity, geofence_id, occurred_at, lat, lng, threshold_value, actual_value, status, "
                + "acked_by, acked_at, exception_id, closed_at, dedup_key, remark, version, created_at, "
                + "updated_at FROM scm_tms_alert" + where
                        + " ORDER BY occurred_at DESC LIMIT ? OFFSET ?",
                ScmTmsRepository.ALERT_MAPPER, pageArgs.toArray()).stream().map(this::toAlert)
                .toList();
        return new TmsAlertPage(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为alertId 入参、备注。
     *
     * @param alertId alertId 入参
     *
     * @param remark 备注
     *
     * @return 相关数据
     */
    @Transactional
    public TmsAlert ackAlert(String alertId, String remark) {
        String tenantId = ScmSupport.requireTenant();
        TmsAlertRow alert = requireAlert(tenantId, alertId);
        requireShipmentSite(tenantId, alert.shipmentId());
        if ("CLOSED".equals(alert.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ALERT_ARCHIVED, "已关闭告警不可回退");
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_alert SET status = 'ACKED', acked_by = ?, acked_at = ?,
                    remark = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ScmTmsSupport.operatorId(), now,
                remark == null ? alert.remark() : remark, now, tenantId, alertId);
        return toAlert(requireAlert(tenantId, alertId));
    }

    /**
     * 关闭相关数据，入参依次为alertId 入参、备注。
     *
     * @param alertId alertId 入参
     *
     * @param remark 备注
     *
     * @return 相关数据
     */
    @Transactional
    public TmsAlert closeAlert(String alertId, String remark) {
        String tenantId = ScmSupport.requireTenant();
        TmsAlertRow alert = requireAlert(tenantId, alertId);
        requireShipmentSite(tenantId, alert.shipmentId());
        if ("CLOSED".equals(alert.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ALERT_ARCHIVED, "已关闭告警不可重复关闭");
        }
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_alert SET status = 'CLOSED', closed_at = ?, remark = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, remark == null ? alert.remark() : remark, now, tenantId, alertId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("alertId", alertId);
        payload.put("alertType", alert.alertType());
        payload.put("shipmentId", alert.shipmentId());
        payload.put("closedBy", ScmTmsSupport.operatorId());
        payload.put("closedAt", ScmSupport.iso(now));
        payload.put("revision", alert.version() + 1);
        payload.put("effectiveAt", ScmSupport.iso(now));
        eventPublisher.publish(ScmTopics.TMS_ALERT_CLOSED, ScmTopics.TMS_ALERT_CLOSED, payload);
        return toAlert(requireAlert(tenantId, alertId));
    }

    /**
     * 处理相关数据，入参依次为alertId 入参、备注、claimAmount 入参。
     *
     * @param alertId alertId 入参
     *
     * @param remark 备注
     *
     * @param claimAmount claimAmount 入参
     *
     * @return 相关数据
     */
    @Transactional
    public TmsAlert escalateAlert(String alertId, String remark, BigDecimal claimAmount) {
        String tenantId = ScmSupport.requireTenant();
        TmsAlertRow alert = requireAlert(tenantId, alertId);
        requireShipmentSite(tenantId, alert.shipmentId());
        if ("CLOSED".equals(alert.status())) {
            throw ScmTmsSupport.conflict(ScmTmsSupport.ERR_ALERT_ARCHIVED, "已关闭告警不可升级");
        }
        String exceptionType = switch (alert.alertType()) {
            case "TEMP_EXCURSION" -> "DAMAGE";
            case "GEOFENCE_RESTRICTED" -> "ACCIDENT";
            default -> "DELAY";
        };
        String description = remark == null ? "TMS 告警升级：" + alert.alertType() : remark;
        var exception = logisticsService.raiseException(new TransportExceptionRequest(
                alert.shipmentId(), exceptionType, alert.severity(),
                ScmSupport.iso(alert.occurredAt()), description, claimAmount));
        Timestamp now = ScmTmsSupport.now();
        jdbc.update("""
                UPDATE scm_tms_alert SET status = 'CLOSED', exception_id = ?, closed_at = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, exception.id(), now, now, tenantId, alertId);
        return toAlert(requireAlert(tenantId, alertId));
    }

    // ---------------------------------------------------------------- 判定

    private List<String> recordTemperature(String tenantId, String shipmentId, String deviceId,
                                           String positionId, Timestamp eventTime,
                                           TmsTelemetryPoint point, TmsOrderRow order,
                                           Timestamp now) {
        BigDecimal value = point.temperatureC();
        boolean excursion = value.compareTo(order.tempMinC()) < 0
                || value.compareTo(order.tempMaxC()) > 0;
        Timestamp lastSample = jdbc.query("SELECT MAX(event_time) FROM scm_tms_temperature"
                        + " WHERE tenant_id = ? AND shipment_id = ? AND is_excursion = FALSE",
                (rs, i) -> rs.getTimestamp(1), tenantId, shipmentId).stream()
                .filter(Objects::nonNull).findFirst().orElse(null);
        boolean sampled = lastSample == null
                || eventTime.getTime() - lastSample.getTime() >= TEMP_SAMPLE_MINUTES * 60_000L;
        try {
            jdbc.update("""
                    INSERT INTO scm_tms_temperature (id, tenant_id, shipment_id, device_id,
                        position_id, event_time, temperature_c, humidity_pct, temp_min_c,
                        temp_max_c, is_excursion, is_sampled, created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, ScmSupport.id("tmp"), tenantId, shipmentId, deviceId, positionId,
                    eventTime, value, point.humidityPct(), order.tempMinC(), order.tempMaxC(),
                    excursion, sampled, now);
        } catch (DuplicateKeyException ignored) {
            return List.of();
        }
        if (!excursion) {
            return List.of();
        }
        List<TmsTemperatureRow> recent = jdbc.query("SELECT id, tenant_id, shipment_id, device_id, position_id, "
                + "event_time, temperature_c, humidity_pct, temp_min_c, temp_max_c, is_excursion, is_sampled, "
                + "created_at FROM scm_tms_temperature"
                        + " WHERE tenant_id = ? AND shipment_id = ? ORDER BY event_time DESC LIMIT 3",
                ScmTmsRepository.TEMPERATURE_MAPPER, tenantId, shipmentId);
        boolean sustained = recent.size() >= 3 && recent.stream().allMatch(TmsTemperatureRow::isExcursion);
        if (!sustained) {
            return List.of();
        }
        Integer open = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_alert WHERE tenant_id = ?"
                + " AND shipment_id = ? AND alert_type = 'TEMP_EXCURSION' AND status <> 'CLOSED'",
                Integer.class, tenantId, shipmentId);
        if (open != null && open > 0) {
            return List.of();
        }
        String alertId = createAlert(tenantId, shipmentId, null, null, null, "TEMP_EXCURSION",
                "HIGH", null, eventTime, point.lat(), point.lng(), order.tempMaxC(),
                value.max(order.tempMaxC()), "温度连续 3 点越界");
        if (alertId == null) {
            return List.of();
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("alertId", alertId);
        payload.put("shipmentId", shipmentId);
        payload.put("tempMinC", order.tempMinC());
        payload.put("tempMaxC", order.tempMaxC());
        payload.put("excursionMinC", value);
        payload.put("excursionMaxC", value);
        payload.put("startedAt", ScmSupport.iso(eventTime));
        payload.put("durationMinutes", 0);
        payload.put("revision", 1);
        payload.put("effectiveAt", ScmSupport.iso(eventTime));
        eventPublisher.publish(ScmTopics.TMS_TEMPERATURE_EXCURSION,
                ScmTopics.TMS_TEMPERATURE_EXCURSION, payload);
        return List.of(alertId);
    }

    private List<String> evaluateGeofences(String tenantId, String shipmentId, String dispatchId,
                                           TmsOrderRow order, TmsTelemetryPoint point,
                                           Timestamp eventTime, Timestamp now) {
        if (order == null) {
            return List.of();
        }
        List<TmsGeofenceRow> fences = jdbc.query("SELECT id, tenant_id, code, name, site_id, fence_type, purpose, "
                + "center_lat, center_lng, radius_m, polygon, priority, alert_on_enter, alert_on_exit, "
                + "debounce_minutes, status, version, created_at, created_by, updated_at, "
                + "updated_by FROM scm_tms_geofence"
                        + " WHERE tenant_id = ? AND site_id = ? AND status = 'ACTIVE'"
                        + " ORDER BY priority DESC", ScmTmsRepository.GEOFENCE_MAPPER, tenantId,
                order.siteId());
        TmsPositionRow previous = prevPosition(tenantId, shipmentId, eventTime);
        List<String> alertIds = new ArrayList<>();
        double lat = point.lat().doubleValue();
        double lng = point.lng().doubleValue();
        for (TmsGeofenceRow fence : fences) {
            boolean inside = contains(fence, lat, lng);
            boolean wasInside = previous != null && contains(fence, previous.lat().doubleValue(),
                    previous.lng().doubleValue());
            if (inside == wasInside) {
                continue;
            }
            String alertType;
            if (inside) {
                alertType = "RESTRICTED".equals(fence.purpose())
                        ? "GEOFENCE_RESTRICTED" : "GEOFENCE_ENTER";
            } else {
                if ("RESTRICTED".equals(fence.purpose())) {
                    continue;
                }
                alertType = "GEOFENCE_EXIT";
            }
            if (inside && !fence.alertOnEnter()) {
                continue;
            }
            if (!inside && !fence.alertOnExit()) {
                continue;
            }
            long debounceMillis = Math.max(1, fence.debounceMinutes()) * 60_000L;
            Timestamp windowStart = new Timestamp(eventTime.getTime()
                    - Math.floorMod(eventTime.getTime(), debounceMillis));
            String dedup = shipmentId + ":" + alertType + ":" + fence.id() + ":" + windowStart.getTime();
            String alertId = createAlert(tenantId, shipmentId, dispatchId, null, null, alertType,
                    "RESTRICTED".equals(fence.purpose()) ? "HIGH" : "LOW", fence.id(), eventTime,
                    point.lat(), point.lng(), null, null, "围栏 " + fence.code(), dedup);
            if (alertId == null) {
                continue;
            }
            alertIds.add(alertId);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("alertId", alertId);
            payload.put("alertType", alertType.replace("GEOFENCE_", ""));
            payload.put("geofenceId", fence.id());
            payload.put("geofenceCode", fence.code());
            payload.put("shipmentId", shipmentId);
            payload.put("occurredAt", ScmSupport.iso(eventTime));
            payload.put("lat", point.lat());
            payload.put("lng", point.lng());
            payload.put("revision", 1);
            payload.put("effectiveAt", ScmSupport.iso(eventTime));
            eventPublisher.publish(ScmTopics.TMS_GEOFENCE_ALERT, ScmTopics.TMS_GEOFENCE_ALERT,
                    payload);
            if (inside && !"RESTRICTED".equals(fence.purpose())) {
                backfillRouteStop(tenantId, dispatchId, eventTime, fence.purpose());
            }
        }
        return alertIds;
    }

    private List<String> evaluateDeviation(String tenantId, String shipmentId, String dispatchId,
                                           TmsTelemetryPoint point, Timestamp eventTime,
                                           Timestamp now) {
        List<double[]> path = routePath(tenantId, dispatchId);
        if (path.size() < 2) {
            return List.of();
        }
        double distance = ScmTmsSupport.distanceToPolylineKm(point.lat().doubleValue(),
                point.lng().doubleValue(), path);
        if (distance <= GE_OF_DEVIATION_THRESHOLD_KM) {
            return List.of();
        }
        List<TmsPositionRow> recent = jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, "
                + "vehicle_no, device_id, seq_no, source, event_time, received_at, lat, lng, speed_kph, direction, "
                + "mileage_km, acc_on, is_backfill, is_post_delivery, idempotency_key, raw, "
                + "created_at FROM scm_tms_position"
                        + " WHERE tenant_id = ? AND shipment_id = ? ORDER BY event_time DESC LIMIT 3",
                ScmTmsRepository.POSITION_MAPPER, tenantId, shipmentId);
        boolean continuous = recent.size() >= 3 && recent.stream().allMatch(item ->
                ScmTmsSupport.distanceToPolylineKm(item.lat().doubleValue(),
                        item.lng().doubleValue(), path) > GE_OF_DEVIATION_THRESHOLD_KM);
        if (!continuous) {
            return List.of();
        }
        Integer open = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_alert WHERE tenant_id = ?"
                        + " AND shipment_id = ? AND alert_type = 'DEVIATION' AND status <> 'CLOSED'",
                Integer.class, tenantId, shipmentId);
        if (open != null && open > 0) {
            return List.of();
        }
        String alertId = createAlert(tenantId, shipmentId, dispatchId, null, null, "DEVIATION",
                "MEDIUM", null, eventTime, point.lat(), point.lng(),
                new BigDecimal(GE_OF_DEVIATION_THRESHOLD_KM),
                BigDecimal.valueOf(distance).setScale(4, RoundingMode.HALF_UP), "连续 3 点偏离规划路线");
        return alertId == null ? List.of() : List.of(alertId);
    }

    private List<String> evaluateGpsLost(String tenantId, String shipmentId, String dispatchId,
                                         Timestamp eventTime, Timestamp now) {
        TmsPositionRow previous = prevPosition(tenantId, shipmentId, eventTime);
        if (previous == null) {
            return List.of();
        }
        long gapMinutes = (eventTime.getTime() - previous.eventTime().getTime()) / 60_000L;
        if (gapMinutes <= GPS_LOST_MINUTES) {
            return List.of();
        }
        Integer open = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_alert WHERE tenant_id = ?"
                        + " AND shipment_id = ? AND alert_type = 'GPS_LOST' AND status <> 'CLOSED'",
                Integer.class, tenantId, shipmentId);
        if (open != null && open > 0) {
            return List.of();
        }
        String alertId = createAlert(tenantId, shipmentId, dispatchId, null, null, "GPS_LOST",
                "MEDIUM", null, previous.eventTime(), previous.lat(), previous.lng(),
                new BigDecimal(GPS_LOST_MINUTES), BigDecimal.valueOf(gapMinutes), "GPS 断连 " + gapMinutes + " 分钟");
        return alertId == null ? List.of() : List.of(alertId);
    }

    private String createAlert(String tenantId, String shipmentId, String dispatchId,
                               String vehicleId, String driverId, String alertType, String severity,
                               String geofenceId, Timestamp occurredAt, BigDecimal lat,
                               BigDecimal lng, BigDecimal threshold, BigDecimal actual,
                               String remark) {
        return createAlert(tenantId, shipmentId, dispatchId, vehicleId, driverId, alertType,
                severity, geofenceId, occurredAt, lat, lng, threshold, actual, remark,
                shipmentId + ":" + alertType + ":" + occurredAt.getTime());
    }

    private String createAlert(String tenantId, String shipmentId, String dispatchId,
                               String vehicleId, String driverId, String alertType, String severity,
                               String geofenceId, Timestamp occurredAt, BigDecimal lat,
                               BigDecimal lng, BigDecimal threshold, BigDecimal actual,
                               String remark, String dedupKey) {
        String id = ScmSupport.id("alt");
        Timestamp now = ScmTmsSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO scm_tms_alert (id, tenant_id, shipment_id, dispatch_id, vehicle_id,
                        driver_id, alert_type, severity, geofence_id, occurred_at, lat, lng,
                        threshold_value, actual_value, status, dedup_key, remark, version,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, 0, ?, ?)
                    """, id, tenantId, shipmentId, dispatchId, vehicleId, driverId, alertType,
                    severity, geofenceId, occurredAt, lat, lng, threshold, actual, dedupKey, remark,
                    now, now);
            return id;
        } catch (DuplicateKeyException ex) {
            return null;
        }
    }

    private void backfillRouteStop(String tenantId, String dispatchId, Timestamp eventTime,
                                   String purpose) {
        if (dispatchId == null) {
            return;
        }
        String stopType = "PICKUP".equals(purpose) || "DELIVERY".equals(purpose) ? purpose : null;
        jdbc.update("""
                UPDATE scm_tms_route_stop SET actual_arrive_at = ?, actual_leave_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = (
                    SELECT s.id FROM scm_tms_route_stop s
                    JOIN scm_tms_route r ON r.tenant_id = s.tenant_id AND r.dispatch_id = ?
                    WHERE s.tenant_id = ? AND s.route_id = r.id AND s.actual_arrive_at IS NULL
                      AND (? IS NULL OR s.stop_type = ?)
                    ORDER BY s.seq LIMIT 1)
                """, eventTime, eventTime, ScmTmsSupport.now(), tenantId, dispatchId, tenantId,
                stopType, stopType);
    }

    // ---------------------------------------------------------------- 内部查询

    private TmsTrackSummary summarize(String tenantId, String shipmentId,
                                      List<TmsPositionRow> positions) {
        BigDecimal distance = BigDecimal.ZERO;
        BigDecimal maxSpeed = BigDecimal.ZERO;
        List<TmsGpsLostWindow> lost = new ArrayList<>();
        Timestamp lostStart = null;
        int stopCount = 0;
        int stopMinutes = 0;
        Timestamp stopStart = null;
        boolean inStop = false;
        for (int i = 0; i < positions.size(); i++) {
            TmsPositionRow current = positions.get(i);
            if (current.speedKph() != null
                    && current.speedKph().compareTo(maxSpeed) > 0) {
                maxSpeed = current.speedKph();
            }
            if (i > 0) {
                TmsPositionRow previous = positions.get(i - 1);
                distance = distance.add(BigDecimal.valueOf(ScmTmsSupport.distanceKm(
                        previous.lat().doubleValue(), previous.lng().doubleValue(),
                        current.lat().doubleValue(), current.lng().doubleValue())));
                long gap = (current.eventTime().getTime() - previous.eventTime().getTime()) / 60_000L;
                if (gap > GPS_LOST_MINUTES) {
                    lost.add(new TmsGpsLostWindow(ScmSupport.iso(previous.eventTime()),
                            ScmSupport.iso(current.eventTime())));
                }
                boolean slow = current.speedKph() != null
                        && current.speedKph().compareTo(new BigDecimal("5")) < 0;
                if (slow && !inStop) {
                    inStop = true;
                    stopStart = current.eventTime();
                } else if (!slow && inStop) {
                    inStop = false;
                    stopCount++;
                    stopMinutes += ScmTmsSupport.minutesBetween(stopStart, current.eventTime());
                }
            }
        }
        if (inStop) {
            stopCount++;
            stopMinutes += ScmTmsSupport.minutesBetween(stopStart,
                    positions.get(positions.size() - 1).eventTime());
        }
        Integer excursions = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_temperature"
                        + " WHERE tenant_id = ? AND shipment_id = ? AND is_excursion = TRUE",
                Integer.class, tenantId, shipmentId);
        int duration = positions.size() < 2 ? 0
                : ScmTmsSupport.minutesBetween(positions.get(0).eventTime(),
                positions.get(positions.size() - 1).eventTime());
        return new TmsTrackSummary(distance.setScale(2, RoundingMode.HALF_UP), duration,
                maxSpeed, stopCount, stopMinutes, lost, excursions == null ? 0 : excursions);
    }

    private TmsPositionRow prevPosition(String tenantId, String shipmentId, Timestamp eventTime) {
        return jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, vehicle_no, device_id, "
                + "seq_no, source, event_time, received_at, lat, lng, speed_kph, direction, mileage_km, acc_on, "
                + "is_backfill, is_post_delivery, idempotency_key, raw, "
                + "created_at FROM scm_tms_position WHERE tenant_id = ? AND shipment_id = ?"
                        + " AND event_time < ? ORDER BY event_time DESC LIMIT 1",
                ScmTmsRepository.POSITION_MAPPER, tenantId, shipmentId, eventTime).stream()
                .findFirst().orElse(null);
    }

    private List<double[]> routePath(String tenantId, String dispatchId) {
        if (dispatchId == null) {
            return List.of();
        }
        return jdbc.query("""
                        SELECT s.lat, s.lng FROM scm_tms_route_stop s
                        JOIN scm_tms_route r ON r.tenant_id = s.tenant_id AND r.id = s.route_id
                        WHERE s.tenant_id = ? AND r.dispatch_id = ? ORDER BY s.seq
                        """, (rs, i) -> new double[]{rs.getDouble("lat"), rs.getDouble("lng")},
                tenantId, dispatchId);
    }

    private boolean contains(TmsGeofenceRow fence, double lat, double lng) {
        if ("CIRCLE".equals(fence.fenceType())) {
            return fence.centerLat() != null && fence.centerLng() != null
                    && fence.radiusM() != null && ScmTmsSupport.inCircle(lat, lng,
                    fence.centerLat().doubleValue(), fence.centerLng().doubleValue(),
                    fence.radiusM());
        }
        return fence.polygon() != null
                && ScmTmsSupport.inPolygon(lat, lng, ScmTmsSupport.polygon(fence.polygon()));
    }

    private String boundShipment(String tenantId, String deviceId, Timestamp now) {
        return jdbc.query("""
                        SELECT dl.shipment_id FROM scm_tms_vehicle v
                        JOIN scm_tms_dispatch d ON d.tenant_id = v.tenant_id AND d.vehicle_id = v.id
                        JOIN scm_tms_dispatch_line dl ON dl.tenant_id = d.tenant_id
                            AND dl.dispatch_id = d.id
                        WHERE v.tenant_id = ? AND v.device_id = ?
                          AND d.status IN ('ASSIGNED', 'IN_PROGRESS')
                          AND d.window_start <= ? AND d.window_end >= ?
                        ORDER BY d.window_start DESC LIMIT 1
                        """, (rs, i) -> rs.getString(1), tenantId, deviceId, now,
                new Timestamp(now.getTime() - 2 * 3_600_000L)).stream().findFirst().orElse(null);
    }

    private TmsOrderRow orderOfShipment(String tenantId, String shipmentId) {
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
                + "deleted_by FROM scm_tms_order WHERE tenant_id = ? AND shipment_id = ?"
                        + " AND deleted_at IS NULL ORDER BY created_at LIMIT 1",
                ScmTmsRepository.ORDER_MAPPER, tenantId, shipmentId).stream().findFirst()
                .orElse(null);
    }

    private String dispatchIdOfShipment(String tenantId, String shipmentId) {
        return jdbc.query("SELECT dispatch_id FROM scm_tms_dispatch_line"
                        + " WHERE tenant_id = ? AND shipment_id = ?", (rs, i) -> rs.getString(1),
                tenantId, shipmentId).stream().findFirst().orElse(null);
    }

    private String vehicleIdOfShipment(String tenantId, String shipmentId) {
        String dispatchId = dispatchIdOfShipment(tenantId, shipmentId);
        return dispatchId == null ? null : jdbc.query("SELECT vehicle_id FROM scm_tms_dispatch"
                        + " WHERE tenant_id = ? AND id = ?", (rs, i) -> rs.getString(1), tenantId,
                dispatchId).stream().findFirst().orElse(null);
    }

    private String vehicleNoOfShipment(String tenantId, String shipmentId) {
        String dispatchId = dispatchIdOfShipment(tenantId, shipmentId);
        return dispatchId == null ? null : jdbc.query("SELECT vehicle_no FROM scm_tms_dispatch"
                        + " WHERE tenant_id = ? AND id = ?", (rs, i) -> rs.getString(1), tenantId,
                dispatchId).stream().findFirst().orElse(null);
    }

    private String shipmentStatus(String tenantId, String shipmentId) {
        return jdbc.query("SELECT status FROM scm_shipment WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> rs.getString(1), tenantId, shipmentId).stream().findFirst()
                .orElse("CREATED");
    }

    private ShipmentDetail shipmentDetail(String tenantId, String shipmentId) {
        try {
            return logisticsService.shipmentDetail(shipmentId);
        } catch (ApiException ex) {
            throw ScmTmsSupport.notFound(ScmTmsSupport.ERR_TRACK_NOT_FOUND,
                    "运单不存在：" + shipmentId);
        }
    }

    private void requireShipmentSite(String tenantId, String shipmentId) {
        TmsOrderRow order = orderOfShipment(tenantId, shipmentId);
        if (order == null) {
            return;
        }
        ScmTmsSupport.requireSite(order.siteId(), ScmTmsSupport.ERR_TRACK_FORBIDDEN);
        ScmTmsSupport.requireDriverSelf(jdbc.query("SELECT driver_id FROM scm_tms_dispatch d"
                        + " JOIN scm_tms_dispatch_line dl ON dl.tenant_id = d.tenant_id"
                        + " AND dl.dispatch_id = d.id WHERE d.tenant_id = ? AND dl.shipment_id = ?",
                (rs, i) -> rs.getString(1), tenantId, shipmentId).stream().findFirst().orElse(null));
    }

    TmsGeofenceRow requireGeofence(String tenantId, String geofenceId) {
        String resolved = ScmSupport.requireText(geofenceId, "围栏");
        return jdbc.query("SELECT id, tenant_id, code, name, site_id, fence_type, purpose, center_lat, center_lng, "
                + "radius_m, polygon, priority, alert_on_enter, alert_on_exit, debounce_minutes, status, version, "
                + "created_at, created_by, updated_at, "
                + "updated_by FROM scm_tms_geofence WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.GEOFENCE_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_TRACK_NOT_FOUND,
                        "围栏不存在：" + geofenceId));
    }

    private TmsAlertRow requireAlert(String tenantId, String alertId) {
        String resolved = ScmSupport.requireText(alertId, "告警");
        return jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, driver_id, alert_type, "
                + "severity, geofence_id, occurred_at, lat, lng, threshold_value, actual_value, status, acked_by, "
                + "acked_at, exception_id, closed_at, dedup_key, remark, version, created_at, "
                + "updated_at FROM scm_tms_alert WHERE tenant_id = ? AND id = ?",
                        ScmTmsRepository.ALERT_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ScmTmsSupport.notFound(ScmTmsSupport.ERR_TRACK_NOT_FOUND,
                        "告警不存在：" + alertId));
    }

    private String validatePolygon(List<List<BigDecimal>> polygon) {
        if (polygon == null || polygon.size() < 3 || polygon.size() > 50) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GEOFENCE_GEOMETRY,
                    "多边形围栏顶点数必须为 3-50");
        }
        List<double[]> points = new ArrayList<>();
        for (List<BigDecimal> vertex : polygon) {
            if (vertex == null || vertex.size() < 2 || vertex.get(0) == null
                    || vertex.get(1) == null) {
                throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GEOFENCE_GEOMETRY,
                        "多边形围栏顶点必须为 [纬度, 经度]");
            }
            points.add(new double[]{vertex.get(0).doubleValue(), vertex.get(1).doubleValue()});
        }
        if (ScmTmsSupport.polygonSelfIntersects(points)) {
            throw ScmTmsSupport.badRequest(ScmTmsSupport.ERR_GEOFENCE_GEOMETRY,
                    "多边形围栏存在自交，请重绘");
        }
        return ScmTmsSupport.json(points);
    }

    private String idempotencyKey(String source, String deviceId, String shipmentId,
                                  TmsTelemetryPoint point) {
        return switch (source) {
            case "JT808" -> deviceId + ":" + point.seqNo();
            case "DRIVER_APP" -> shipmentId + ":" + point.eventTime() + ":DRIVER_APP";
            default -> shipmentId + ":" + point.eventTime() + ":" + ScmTmsSupport.operatorId();
        };
    }

    private void publishTrackUpdated(String tenantId, String shipmentId, Timestamp now) {
        TmsPositionRow last = jdbc.query("SELECT id, tenant_id, shipment_id, dispatch_id, vehicle_id, vehicle_no, "
                + "device_id, seq_no, source, event_time, received_at, lat, lng, speed_kph, direction, mileage_km, "
                + "acc_on, is_backfill, is_post_delivery, idempotency_key, raw, "
                + "created_at FROM scm_tms_position WHERE tenant_id = ?"
                        + " AND shipment_id = ? ORDER BY event_time DESC LIMIT 1",
                ScmTmsRepository.POSITION_MAPPER, tenantId, shipmentId).stream().findFirst()
                .orElse(null);
        if (last == null) {
            return;
        }
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM scm_tms_position"
                + " WHERE tenant_id = ? AND shipment_id = ?", Integer.class, tenantId, shipmentId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("shipmentId", shipmentId);
        payload.put("dispatchId", last.dispatchId());
        payload.put("vehicleNo", last.vehicleNo());
        payload.put("lastEventTime", ScmSupport.iso(last.eventTime()));
        payload.put("lastLat", last.lat());
        payload.put("lastLng", last.lng());
        payload.put("gpsLost", false);
        payload.put("revision", count == null ? 1 : count);
        payload.put("effectiveAt", ScmSupport.iso(last.eventTime()));
        eventPublisher.publish(ScmTopics.TMS_TRACK_UPDATED, ScmTopics.TMS_TRACK_UPDATED, payload);
    }

    private TmsGeofence toGeofence(TmsGeofenceRow row) {
        List<List<BigDecimal>> polygon = null;
        if (row.polygon() != null) {
            polygon = ScmTmsSupport.polygon(row.polygon()).stream()
                    .map(point -> List.of(BigDecimal.valueOf(point[0]).setScale(6, RoundingMode.HALF_UP),
                            BigDecimal.valueOf(point[1]).setScale(6, RoundingMode.HALF_UP)))
                    .toList();
        }
        BigDecimal area = null;
        if ("CIRCLE".equals(row.fenceType()) && row.radiusM() != null) {
            area = BigDecimal.valueOf(Math.PI * row.radiusM() * row.radiusM())
                    .setScale(2, RoundingMode.HALF_UP);
        }
        return new TmsGeofence(row.id(), row.code(), row.name(), row.siteId(), row.fenceType(),
                row.purpose(), row.centerLat(), row.centerLng(), row.radiusM(), polygon,
                row.priority(), row.alertOnEnter(), row.alertOnExit(), row.debounceMinutes(),
                row.status(), area, row.version(), ScmSupport.iso(row.createdAt()),
                ScmSupport.iso(row.updatedAt()));
    }

    private TmsAlert toAlert(TmsAlertRow row) {
        return new TmsAlert(row.id(), row.shipmentId(), row.dispatchId(), row.vehicleId(),
                row.driverId(), row.alertType(), alertTypeLabel(row.alertType()), row.severity(),
                row.geofenceId(), ScmSupport.iso(row.occurredAt()), row.lat(), row.lng(),
                row.thresholdValue(), row.actualValue(), row.status(), alertStatusLabel(row.status()),
                row.ackedBy(), ScmSupport.iso(row.ackedAt()), row.exceptionId(),
                ScmSupport.iso(row.closedAt()), row.remark(), ScmSupport.iso(row.createdAt()));
    }

    private static String alertTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "GEOFENCE_ENTER" -> "围栏进入";
            case "GEOFENCE_EXIT" -> "围栏离开";
            case "GEOFENCE_RESTRICTED" -> "禁行区闯入";
            case "DEVIATION" -> "路线偏航";
            case "DWELL_OVER" -> "停留超时";
            case "GPS_LOST" -> "GPS 断连";
            case "TEMP_EXCURSION" -> "温度越界";
            case "DRIVING_LIMIT" -> "驾驶超时";
            default -> type;
        };
    }

    private static String alertStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "OPEN" -> "待处理";
            case "ACKED" -> "已确认";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, ScmTmsSupport.operatorId(),
                ScmTmsSupport.operatorName(), TenantContext.clientId(), action, "scm_tms", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

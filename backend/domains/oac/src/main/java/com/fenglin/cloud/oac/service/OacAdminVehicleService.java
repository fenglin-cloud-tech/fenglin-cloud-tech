package com.fenglin.cloud.oac.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.DriverRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.TripRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.VehicleRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Driver;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DriverSaveRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.RejectRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripDispatchRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.TripReturnRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.Vehicle;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VehicleSaveRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.VehicleTrip;

/**
 * 行政用车：车辆与司机台账、用车申请审批、派车与归还（里程核算）。
 * 审批通过发布 fl.oac.admin.request.approved.v1，重复审批被状态机拒绝。
 */
@Service
public class OacAdminVehicleService {

    private static final String TRIP_COLUMNS = """
            id, request_no, applicant_id, applicant_name, department_id, purpose, origin,
            destination, passenger_count, start_time, end_time, status, approver_id,
            approver_name, approved_at, reject_reason, vehicle_id, vehicle_plate, driver_id,
            driver_name, start_mileage, end_mileage, distance, dispatched_at, returned_at,
            created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final OacAudit audit;

    public OacAdminVehicleService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                                  OacAudit audit) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 车辆与司机

    /**
     * 处理相关数据，入参依次为状态、检索关键字。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Vehicle> vehicles(String status, String keyword) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_VEHICLE_STATUSES, "status",
                    null));
        }
        OacAdminSupport.appendLike(where, args, keyword, "plate_no", "model");
        return jdbc.query("SELECT id, plate_no, model, seats, status, remark, updated_at"
                        + " FROM oac_admin_vehicle" + where + " ORDER BY plate_no",
                OacAdminRepository.VEHICLE_MAPPER, args.toArray()).stream()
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
    public Vehicle createVehicle(VehicleSaveRequest request) {
        String tenantId = OacSupport.requireTenant();
        String plateNo = OacSupport.requireText(request.plateNo(), "车牌号", 32).toUpperCase();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_vehicle"
                + " WHERE tenant_id = ? AND plate_no = ?", Integer.class, tenantId, plateNo);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("车牌号已存在：" + plateNo);
        }
        String id = OacSupport.id("veh");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_vehicle (id, tenant_id, plate_no, model, seats, status,
                    remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, plateNo, OacSupport.optionalText(request.model(), 64, "车型"),
                OacSupport.intValue(request.seats(), 5, "seats", 2, 60),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_VEHICLE_STATUSES,
                        "status", "AVAILABLE"),
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit.record("OAC_ADMIN_VEHICLE_CREATE", "oac_admin_vehicle", id,
                "新建车辆：" + plateNo);
        return vehicles(null, null).stream().filter(vehicle -> vehicle.id().equals(id))
                .findFirst().orElseThrow(() -> ApiException.conflict("车辆创建失败，请重试"));
    }

    /**
     * 处理相关数据，入参依次为状态、检索关键字。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Driver> drivers(String status, String keyword) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_DRIVER_STATUSES, "status",
                    null));
        }
        OacAdminSupport.appendLike(where, args, keyword, "name", "phone", "license_no");
        return jdbc.query("SELECT id, name, phone, license_no, license_type, status, updated_at"
                        + " FROM oac_admin_driver" + where + " ORDER BY name",
                OacAdminRepository.DRIVER_MAPPER, args.toArray()).stream()
                .map(this::toDriver).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Driver createDriver(DriverSaveRequest request) {
        String tenantId = OacSupport.requireTenant();
        String licenseNo = OacSupport.requireText(request.licenseNo(), "驾驶证号", 64).toUpperCase();
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_driver"
                + " WHERE tenant_id = ? AND license_no = ?", Integer.class, tenantId, licenseNo);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("驾驶证号已存在：" + licenseNo);
        }
        String id = OacSupport.id("drv");
        String driverName = OacSupport.requireText(request.name(), "司机姓名", 64);
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_driver (id, tenant_id, name, phone, license_no, license_type,
                    status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, driverName,
                OacSupport.optionalText(request.phone(), 32, "联系电话"), licenseNo,
                OacSupport.optionalText(request.licenseType(), 16, "准驾车型"),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_DRIVER_STATUSES, "status",
                        "AVAILABLE"), now, now);
        audit.record("OAC_ADMIN_DRIVER_CREATE", "oac_admin_driver", id,
                "新建司机：" + driverName);
        return drivers(null, null).stream().filter(driver -> driver.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("司机创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 用车申请

    public AdminPage<VehicleTrip> trips(String status, String applicantId, String keyword,
                                        String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_VEHICLE_REQUEST_STATUSES,
                    "status", null));
        }
        if (OacSupport.trimToNull(applicantId) != null) {
            where.append(" AND applicant_id = ?");
            args.add(applicantId.trim());
        }
        OacAdminSupport.appendLike(where, args, keyword, "request_no", "purpose", "destination");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_vehicle_request"
                + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<VehicleTrip> items = jdbc.query("SELECT " + TRIP_COLUMNS
                        + " FROM oac_admin_vehicle_request" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                OacAdminRepository.TRIP_MAPPER, pageArgs.toArray()).stream()
                .map(this::toTrip).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_vehicle_request", tenantId));
    }

    /**
     * 处理相关数据，入参依次为tripId 入参。
     *
     * @param tripId tripId 入参
     *
     * @return 相关数据
     */
    public VehicleTrip trip(String tripId) {
        return toTrip(requireTrip(OacSupport.requireTenant(), tripId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip createTrip(TripRequest request) {
        String tenantId = OacSupport.requireTenant();
        LocalDateTime start = OacSupport.dateTime(request.startTime(), "startTime");
        LocalDateTime end = OacSupport.dateTime(request.endTime(), "endTime");
        if (!end.isAfter(start)) {
            throw ApiException.badRequest("结束时间必须晚于开始时间");
        }
        int passengers = OacAdminSupport.requirePositive(request.passengerCount(),
                "passengerCount", 60);
        String id = OacSupport.id("vr");
        String requestNo = OacSupport.docNo("VR");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_vehicle_request (id, tenant_id, request_no, applicant_id,
                    applicant_name, department_id, purpose, origin, destination, passenger_count,
                    start_time, end_time, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?, ?)
                """, id, tenantId, requestNo, OacSupport.operatorId(),
                OacSupport.operatorName(),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                OacSupport.requireText(request.purpose(), "用车事由", 500),
                OacSupport.optionalText(request.origin(), 200, "出发地"),
                OacSupport.requireText(request.destination(), "目的地", 200), passengers,
                Timestamp.valueOf(start), Timestamp.valueOf(end), now, now);
        audit.record("OAC_ADMIN_TRIP_CREATE", "oac_admin_vehicle_request", id,
                "提交用车申请：" + requestNo + "，目的地 " + request.destination().trim());
        return trip(id);
    }

    /**
     * 审批通过相关数据，入参依次为tripId 入参。
     *
     * @param tripId tripId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip approveTrip(String tripId) {
        String tenantId = OacSupport.requireTenant();
        TripRow current = requireTrip(tenantId, tripId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批用车申请可以审批，当前状态："
                    + OacSupport.adminVehicleRequestStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_vehicle_request
                   SET status = 'APPROVED', approver_id = ?, approver_name = ?, approved_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, now, tenantId, tripId);
        OacAdminSupport.requireUpdated(rows, "用车申请已被处理，请刷新后重试");
        TripRow approved = requireTrip(tenantId, tripId);
        OacAdminSupport.publishApproved(eventPublisher, "VEHICLE", approved.id(),
                approved.requestNo(), approved.purpose(), approved.applicantId(),
                approved.applicantName(), OacSupport.operatorId(), OacSupport.operatorName(),
                null, now, tenantId);
        audit.record("OAC_ADMIN_TRIP_APPROVE", "oac_admin_vehicle_request", tripId,
                "批准用车申请：" + approved.requestNo());
        return toTrip(approved);
    }

    /**
     * 驳回相关数据，入参依次为tripId 入参、请求体。
     *
     * @param tripId tripId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip rejectTrip(String tripId, RejectRequest request) {
        String tenantId = OacSupport.requireTenant();
        TripRow current = requireTrip(tenantId, tripId);
        if (!"PENDING".equals(current.status())) {
            throw OacSupport.conflict("只有待审批用车申请可以驳回，当前状态："
                    + OacSupport.adminVehicleRequestStatusLabel(current.status()));
        }
        String reason = OacSupport.requireText(request == null ? null : request.reason(),
                "驳回原因", 500);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_vehicle_request
                   SET status = 'REJECTED', approver_id = ?, approver_name = ?, approved_at = ?,
                       reject_reason = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, OacSupport.operatorId(), OacSupport.operatorName(), now, reason, now,
                tenantId, tripId);
        OacAdminSupport.requireUpdated(rows, "用车申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_TRIP_REJECT", "oac_admin_vehicle_request", tripId,
                "驳回用车申请：" + current.requestNo());
        return trip(tripId);
    }

    /**
     * 处理相关数据，入参依次为tripId 入参、请求体。
     *
     * @param tripId tripId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip dispatchTrip(String tripId, TripDispatchRequest request) {
        String tenantId = OacSupport.requireTenant();
        TripRow current = requireTrip(tenantId, tripId);
        if (!"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("只有已批准用车申请可以派车，当前状态："
                    + OacSupport.adminVehicleRequestStatusLabel(current.status()));
        }
        VehicleRow vehicle = requireVehicle(tenantId, request.vehicleId());
        if (!"AVAILABLE".equals(vehicle.status())) {
            throw OacSupport.conflict("车辆当前不可派：" + vehicle.plateNo());
        }
        DriverRow driver = requireDriver(tenantId, request.driverId());
        if (!"AVAILABLE".equals(driver.status())) {
            throw OacSupport.conflict("司机当前不可派：" + driver.name());
        }
        BigDecimal startMileage = request.startMileage() == null ? BigDecimal.ZERO
                : request.startMileage();
        if (startMileage.signum() < 0) {
            throw ApiException.badRequest("startMileage 不能为负数");
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_vehicle_request
                   SET status = 'DISPATCHED', vehicle_id = ?, vehicle_plate = ?, driver_id = ?,
                       driver_name = ?, start_mileage = ?, dispatched_at = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                """, vehicle.id(), vehicle.plateNo(), driver.id(), driver.name(), startMileage,
                now, now, tenantId, tripId);
        OacAdminSupport.requireUpdated(rows, "用车申请已被处理，请刷新后重试");
        jdbc.update("UPDATE oac_admin_vehicle SET status = 'IN_USE', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, vehicle.id());
        jdbc.update("UPDATE oac_admin_driver SET status = 'ON_TRIP', updated_at = ?"
                + " WHERE tenant_id = ? AND id = ?", now, tenantId, driver.id());
        audit.record("OAC_ADMIN_TRIP_DISPATCH", "oac_admin_vehicle_request", tripId,
                "派车：" + current.requestNo() + "，车辆 " + vehicle.plateNo() + "，司机 "
                        + driver.name());
        return trip(tripId);
    }

    /**
     * 处理相关数据，入参依次为tripId 入参、请求体。
     *
     * @param tripId tripId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip returnTrip(String tripId, TripReturnRequest request) {
        String tenantId = OacSupport.requireTenant();
        TripRow current = requireTrip(tenantId, tripId);
        if (!"DISPATCHED".equals(current.status())) {
            throw OacSupport.conflict("只有已派车用车申请可以归还，当前状态："
                    + OacSupport.adminVehicleRequestStatusLabel(current.status()));
        }
        BigDecimal endMileage = OacSupport.decimal(request == null ? null : request.endMileage(),
                "endMileage", 0, 9_999_999);
        BigDecimal startMileage = current.startMileage() == null ? BigDecimal.ZERO
                : current.startMileage();
        if (endMileage.compareTo(startMileage) < 0) {
            throw ApiException.badRequest("endMileage 不能小于 startMileage");
        }
        BigDecimal distance = endMileage.subtract(startMileage);
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_vehicle_request
                   SET status = 'RETURNED', end_mileage = ?, distance = ?, returned_at = ?,
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'DISPATCHED'
                """, endMileage, distance, now, now, tenantId, tripId);
        OacAdminSupport.requireUpdated(rows, "用车申请已被处理，请刷新后重试");
        if (current.vehicleId() != null) {
            jdbc.update("UPDATE oac_admin_vehicle SET status = 'AVAILABLE', updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", now, tenantId, current.vehicleId());
        }
        if (current.driverId() != null) {
            jdbc.update("UPDATE oac_admin_driver SET status = 'AVAILABLE', updated_at = ?"
                    + " WHERE tenant_id = ? AND id = ?", now, tenantId, current.driverId());
        }
        audit.record("OAC_ADMIN_TRIP_RETURN", "oac_admin_vehicle_request", tripId,
                "用车归还：" + current.requestNo() + "，里程 " + distance + " 公里");
        return trip(tripId);
    }

    /**
     * 取消相关数据，入参依次为tripId 入参。
     *
     * @param tripId tripId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public VehicleTrip cancelTrip(String tripId) {
        String tenantId = OacSupport.requireTenant();
        TripRow current = requireTrip(tenantId, tripId);
        if (!"PENDING".equals(current.status()) && !"APPROVED".equals(current.status())) {
            throw OacSupport.conflict("当前状态不可取消用车申请："
                    + OacSupport.adminVehicleRequestStatusLabel(current.status()));
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_vehicle_request
                   SET status = 'CANCELLED', updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status IN ('PENDING', 'APPROVED')
                """, now, tenantId, tripId);
        OacAdminSupport.requireUpdated(rows, "用车申请已被处理，请刷新后重试");
        audit.record("OAC_ADMIN_TRIP_CANCEL", "oac_admin_vehicle_request", tripId,
                "取消用车申请：" + current.requestNo());
        return trip(tripId);
    }

    // ---------------------------------------------------------------- 内部方法

    private TripRow requireTrip(String tenantId, String tripId) {
        return jdbc.query("SELECT " + TRIP_COLUMNS + " FROM oac_admin_vehicle_request"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.TRIP_MAPPER, tenantId, tripId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("用车申请不存在：" + tripId));
    }

    private VehicleRow requireVehicle(String tenantId, String vehicleId) {
        String resolved = OacSupport.requireText(vehicleId, "vehicleId");
        return jdbc.query("SELECT id, plate_no, model, seats, status, remark, updated_at"
                                + " FROM oac_admin_vehicle WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.VEHICLE_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("车辆不存在：" + resolved));
    }

    private DriverRow requireDriver(String tenantId, String driverId) {
        String resolved = OacSupport.requireText(driverId, "driverId");
        return jdbc.query("SELECT id, name, phone, license_no, license_type, status, updated_at"
                                + " FROM oac_admin_driver WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.DRIVER_MAPPER, tenantId, resolved).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("司机不存在：" + resolved));
    }

    private Vehicle toVehicle(VehicleRow row) {
        return new Vehicle(row.id(), row.plateNo(), row.model(), row.seats(), row.status(),
                OacSupport.adminVehicleStatusLabel(row.status()), row.remark(), row.updatedAt());
    }

    private Driver toDriver(DriverRow row) {
        return new Driver(row.id(), row.name(), row.phone(), row.licenseNo(), row.licenseType(),
                row.status(), OacSupport.adminDriverStatusLabel(row.status()), row.updatedAt());
    }

    private VehicleTrip toTrip(TripRow row) {
        return new VehicleTrip(row.id(), row.requestNo(), row.applicantId(), row.applicantName(),
                row.departmentId(), row.purpose(), row.origin(), row.destination(),
                row.passengerCount(), row.startTime(), row.endTime(), row.status(),
                OacSupport.adminVehicleRequestStatusLabel(row.status()), row.approverId(),
                row.approverName(), row.approvedAt(), row.rejectReason(), row.vehicleId(),
                row.vehiclePlate(), row.driverId(), row.driverName(), row.startMileage(),
                row.endMileage(), row.distance(), row.dispatchedAt(), row.returnedAt(),
                row.createdAt(), row.updatedAt());
    }
}

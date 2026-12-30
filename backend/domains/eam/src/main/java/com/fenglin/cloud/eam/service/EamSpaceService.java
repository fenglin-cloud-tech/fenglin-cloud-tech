package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eam.dao.EamFacilityRepository;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.BuildingRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.FloorRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.RoomRow;
import com.fenglin.cloud.eam.dao.EamFacilityRepository.WorkstationRow;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.AssignRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Building;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BuildingDetail;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.BuildingRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Floor;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.FloorRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Occupancy;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.OccupancyItem;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Room;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.RoomRequest;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.Workstation;
import com.fenglin.cloud.eam.dto.EamFacilityDtos.WorkstationRequest;

/**
 * 设施与空间：楼宇、楼层、房间台账与平面层级，工位分配与占用率。
 *
 * <p>层级固定为「楼宇 → 楼层 → 房间」，工位挂在楼层（可选房间）下；
 * 工位状态机为 {@code VACANT}（空置）↔ {@code OCCUPIED}（在用），
 * {@code RESERVED}（预留）与 {@code MAINTENANCE}（维护中）不可直接分配。</p>
 */
@Service
public class EamSpaceService {

    private static final Set<String> ROOM_TYPES = Set.of("OFFICE", "MEETING", "PANTRY", "SERVER",
            "STORAGE");
    private static final Set<String> SEAT_TYPES = Set.of("FIXED", "FLEX", "HOT_DESK");
    private static final Set<String> SEAT_STATUSES = Set.of("VACANT", "OCCUPIED", "RESERVED",
            "MAINTENANCE");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");

    private final JdbcTemplate jdbc;
    private final AuditClient auditClient;

    public EamSpaceService(JdbcTemplate jdbc, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 楼宇

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Building> buildings(String keyword, String status) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT b.id, b.code, b.name, b.address, b.manager, b.area_sqm, b.status,
                       b.remark,
                       (SELECT COUNT(*) FROM eam_floor f
                         WHERE f.tenant_id = b.tenant_id AND f.building_id = b.id) AS floor_count,
                       (SELECT COUNT(*) FROM eam_room r
                         WHERE r.tenant_id = b.tenant_id AND r.building_id = b.id) AS room_count,
                       (SELECT COUNT(*) FROM eam_workstation w
                         WHERE w.tenant_id = b.tenant_id AND w.building_id = b.id) AS seat_total,
                       (SELECT COUNT(*) FROM eam_workstation w
                         WHERE w.tenant_id = b.tenant_id AND w.building_id = b.id
                           AND w.status = 'OCCUPIED') AS seat_occupied,
                       b.created_at, b.updated_at
                FROM eam_building b WHERE b.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(b.code) LIKE ? OR LOWER(b.name) LIKE ?"
                    + " OR LOWER(b.address) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND b.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY b.code");
        return jdbc.query(sql.toString(), EamFacilityRepository.BUILDING_MAPPER, args.toArray())
                .stream().map(this::toBuilding).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Building createBuilding(BuildingRequest request) {
        String tenantId = EamSupport.requireTenant();
        String code = EamSupport.requireText(request.code(), "楼宇编码");
        String name = EamSupport.requireText(request.name(), "楼宇名称");
        BigDecimal area = request.areaSqm() == null ? BigDecimal.ZERO
                : EamFacilitySupport.decimal(request.areaSqm(), 2);
        if (area.signum() < 0) {
            throw ApiException.badRequest("建筑面积不能为负数");
        }
        String id = EamSupport.id("bld");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_building (id, tenant_id, code, name, address, manager, area_sqm,
                        status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, code, name,
                    EamFacilitySupport.optionalText(request.address(), 200, "地址"),
                    EamFacilitySupport.optionalText(request.manager(), 64, "负责人"), area,
                    EamSupport.enumValue(request.status(), STATUSES, "状态", "ACTIVE"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("楼宇编码已存在：" + code);
        }
        audit(tenantId, "EAM_FACILITY_BUILDING_CREATE", id, "新增楼宇 " + code + " " + name);
        return requireBuildingView(tenantId, id);
    }

    /**
     * 处理明细，入参依次为buildingId 入参。
     *
     * @param buildingId buildingId 入参
     *
     * @return 明细
     */
    public BuildingDetail buildingDetail(String buildingId) {
        String tenantId = EamSupport.requireTenant();
        Building building = requireBuildingView(tenantId, buildingId);
        List<Floor> floors = floors(tenantId, buildingId, null);
        List<Room> rooms = rooms(tenantId, buildingId, null, null, null);
        return new BuildingDetail(building, floors, rooms);
    }

    // ---------------------------------------------------------------- 楼层

    /**
     * 处理相关数据，入参依次为buildingId 入参、检索关键字。
     *
     * @param buildingId buildingId 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Floor> floors(String buildingId, String keyword) {
        String tenantId = EamSupport.requireTenant();
        return floors(tenantId, buildingId, keyword);
    }

    private List<Floor> floors(String tenantId, String buildingId, String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT f.id, f.building_id, b.name AS building_name, f.code, f.name, f.floor_no,
                       f.area_sqm, f.status, f.remark,
                       (SELECT COUNT(*) FROM eam_room r
                         WHERE r.tenant_id = f.tenant_id AND r.floor_id = f.id) AS room_count,
                       (SELECT COUNT(*) FROM eam_workstation w
                         WHERE w.tenant_id = f.tenant_id AND w.floor_id = f.id) AS seat_total,
                       (SELECT COUNT(*) FROM eam_workstation w
                         WHERE w.tenant_id = f.tenant_id AND w.floor_id = f.id
                           AND w.status = 'OCCUPIED') AS seat_occupied,
                       f.created_at, f.updated_at
                FROM eam_floor f
                JOIN eam_building b ON b.id = f.building_id AND b.tenant_id = f.tenant_id
                WHERE f.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND f.building_id = ?");
            args.add(buildingId.trim());
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(f.code) LIKE ? OR LOWER(f.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY f.building_id, f.floor_no");
        return jdbc.query(sql.toString(), EamFacilityRepository.FLOOR_MAPPER, args.toArray())
                .stream().map(this::toFloor).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Floor createFloor(FloorRequest request) {
        String tenantId = EamSupport.requireTenant();
        String buildingId = EamSupport.requireText(request.buildingId(), "所属楼宇");
        requireBuilding(tenantId, buildingId);
        String code = EamSupport.requireText(request.code(), "楼层编码");
        String name = EamSupport.requireText(request.name(), "楼层名称");
        int floorNo = EamSupport.intValue(request.floorNo(), 1, "楼层序号", -5, 200);
        BigDecimal area = request.areaSqm() == null ? BigDecimal.ZERO
                : EamFacilitySupport.decimal(request.areaSqm(), 2);
        if (area.signum() < 0) {
            throw ApiException.badRequest("楼层面积不能为负数");
        }
        String id = EamSupport.id("flr");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_floor (id, tenant_id, building_id, code, name, floor_no,
                        area_sqm, status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, buildingId, code, name, floorNo, area,
                    EamSupport.enumValue(request.status(), STATUSES, "状态", "ACTIVE"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("楼层编码在楼宇内已存在：" + code);
        }
        audit(tenantId, "EAM_FACILITY_FLOOR_CREATE", id, "新增楼层 " + code + " " + name);
        return requireFloorView(tenantId, id);
    }

    // ---------------------------------------------------------------- 房间

    /**
     * 处理相关数据，入参依次为buildingId 入参、floorId 入参、roomType 入参、检索关键字。
     *
     * @param buildingId buildingId 入参
     *
     * @param floorId floorId 入参
     *
     * @param roomType roomType 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<Room> rooms(String buildingId, String floorId, String roomType, String keyword) {
        String tenantId = EamSupport.requireTenant();
        return rooms(tenantId, buildingId, floorId, roomType, keyword);
    }

    private List<Room> rooms(String tenantId, String buildingId, String floorId, String roomType,
                             String keyword) {
        StringBuilder sql = new StringBuilder("""
                SELECT r.id, r.building_id, b.name AS building_name, r.floor_id,
                       f.name AS floor_name, r.code, r.name, r.room_type, r.area_sqm, r.capacity,
                       r.status, r.remark, r.created_at, r.updated_at
                FROM eam_room r
                JOIN eam_building b ON b.id = r.building_id AND b.tenant_id = r.tenant_id
                JOIN eam_floor f ON f.id = r.floor_id AND f.tenant_id = r.tenant_id
                WHERE r.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND r.building_id = ?");
            args.add(buildingId.trim());
        }
        if (floorId != null && !floorId.isBlank()) {
            sql.append(" AND r.floor_id = ?");
            args.add(floorId.trim());
        }
        if (roomType != null && !roomType.isBlank()) {
            sql.append(" AND r.room_type = ?");
            args.add(EamSupport.enumValue(roomType, ROOM_TYPES, "房间类型", null));
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(r.code) LIKE ? OR LOWER(r.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY r.code");
        return jdbc.query(sql.toString(), EamFacilityRepository.ROOM_MAPPER, args.toArray())
                .stream().map(this::toRoom).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Room createRoom(RoomRequest request) {
        String tenantId = EamSupport.requireTenant();
        String buildingId = EamSupport.requireText(request.buildingId(), "所属楼宇");
        String floorId = EamSupport.requireText(request.floorId(), "所属楼层");
        FloorRow floor = requireFloor(tenantId, floorId);
        if (!buildingId.equals(floor.buildingId())) {
            throw ApiException.badRequest("楼层不属于所选楼宇");
        }
        String code = EamSupport.requireText(request.code(), "房间编码");
        String name = EamSupport.requireText(request.name(), "房间名称");
        String roomType = EamSupport.enumValue(request.roomType(), ROOM_TYPES, "房间类型", "OFFICE");
        int capacity = EamSupport.intValue(request.capacity(), 1, "容纳人数", 1, 5000);
        BigDecimal area = request.areaSqm() == null ? BigDecimal.ZERO
                : EamFacilitySupport.decimal(request.areaSqm(), 2);
        if (area.signum() < 0) {
            throw ApiException.badRequest("房间面积不能为负数");
        }
        String id = EamSupport.id("room");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_room (id, tenant_id, building_id, floor_id, code, name,
                        room_type, area_sqm, capacity, status, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, buildingId, floorId, code, name, roomType, area, capacity,
                    EamSupport.enumValue(request.status(), STATUSES, "状态", "ACTIVE"),
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("房间编码已存在：" + code);
        }
        audit(tenantId, "EAM_FACILITY_ROOM_CREATE", id, "新增房间 " + code + " " + name);
        return requireRoomView(tenantId, id);
    }

    // ---------------------------------------------------------------- 工位

    public List<Workstation> workstations(String buildingId, String floorId, String status,
                                          String keyword) {
        String tenantId = EamSupport.requireTenant();
        StringBuilder sql = new StringBuilder("""
                SELECT w.id, w.building_id, b.name AS building_name, w.floor_id,
                       f.name AS floor_name, w.room_id, w.code, w.zone_name, w.seat_type, w.status,
                       w.occupant_id, w.occupant_name, w.department_id, w.department_name,
                       w.assigned_at, w.remark, w.created_at, w.updated_at
                FROM eam_workstation w
                JOIN eam_building b ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                JOIN eam_floor f ON f.id = w.floor_id AND f.tenant_id = w.tenant_id
                WHERE w.tenant_id = ?
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (buildingId != null && !buildingId.isBlank()) {
            sql.append(" AND w.building_id = ?");
            args.add(buildingId.trim());
        }
        if (floorId != null && !floorId.isBlank()) {
            sql.append(" AND w.floor_id = ?");
            args.add(floorId.trim());
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND w.status = ?");
            args.add(EamSupport.enumValue(status, SEAT_STATUSES, "工位状态", null));
        }
        if (keyword != null && !keyword.isBlank()) {
            sql.append(" AND (LOWER(w.code) LIKE ? OR LOWER(w.occupant_name) LIKE ?"
                    + " OR LOWER(w.zone_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        sql.append(" ORDER BY w.code");
        return jdbc.query(sql.toString(), EamFacilityRepository.WORKSTATION_MAPPER, args.toArray())
                .stream().map(this::toWorkstation).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Workstation createWorkstation(WorkstationRequest request) {
        String tenantId = EamSupport.requireTenant();
        String floorId = EamSupport.requireText(request.floorId(), "所属楼层");
        FloorRow floor = requireFloor(tenantId, floorId);
        String buildingId = request.buildingId() == null || request.buildingId().isBlank()
                ? floor.buildingId() : request.buildingId().trim();
        if (!buildingId.equals(floor.buildingId())) {
            throw ApiException.badRequest("楼层不属于所选楼宇");
        }
        String roomId = EamSupport.trimToNull(request.roomId());
        if (roomId != null) {
            RoomRow room = requireRoom(tenantId, roomId);
            if (!floorId.equals(room.floorId())) {
                throw ApiException.badRequest("房间不属于所选楼层");
            }
        }
        String code = EamSupport.requireText(request.code(), "工位编码");
        String status = EamSupport.enumValue(request.status(), SEAT_STATUSES, "工位状态", "VACANT");
        if ("OCCUPIED".equals(status)) {
            throw ApiException.badRequest("新建工位不能直接为在用状态，请通过工位分配完成");
        }
        String id = EamSupport.id("ws");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO eam_workstation (id, tenant_id, building_id, floor_id, room_id,
                        code, zone_name, seat_type, status, occupant_id, occupant_name,
                        department_id, department_name, assigned_at, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, NULL, NULL, ?, ?, ?)
                    """, id, tenantId, buildingId, floorId, roomId, code,
                    EamFacilitySupport.optionalText(request.zoneName(), 64, "区域"),
                    EamSupport.enumValue(request.seatType(), SEAT_TYPES, "工位类型", "FIXED"),
                    status,
                    EamFacilitySupport.optionalText(request.remark(), 500, "备注"), now, now);
        } catch (DuplicateKeyException ex) {
            throw EamSupport.conflict("工位编码已存在：" + code);
        }
        audit(tenantId, "EAM_FACILITY_WORKSTATION_CREATE", id, "新增工位 " + code);
        return requireWorkstationView(tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为workstationId 入参、请求体。
     *
     * @param workstationId workstationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Workstation assign(String workstationId, AssignRequest request) {
        String tenantId = EamSupport.requireTenant();
        WorkstationRow row = requireWorkstation(tenantId, workstationId);
        if ("OCCUPIED".equals(row.status())) {
            throw EamSupport.conflict("工位 " + row.code() + " 已被 " + row.occupantName() + " 占用");
        }
        if (!"VACANT".equals(row.status())) {
            throw EamSupport.conflict("工位 " + row.code() + " 当前状态为 "
                    + EamFacilitySupport.seatStatusLabel(row.status()) + "，不可分配");
        }
        String occupantId = EamSupport.requireText(request.occupantId(), "使用人工号");
        String occupantName = EamSupport.requireText(request.occupantName(), "使用人姓名");
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE eam_workstation SET status = 'OCCUPIED', occupant_id = ?, occupant_name = ?,
                    department_id = ?, department_name = ?, assigned_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'VACANT'
                """, occupantId, occupantName,
                EamFacilitySupport.optionalText(request.departmentId(), 32, "部门编码"),
                EamFacilitySupport.optionalText(request.departmentName(), 64, "部门名称"),
                now, now, tenantId, workstationId);
        if (updated == 0) {
            throw EamSupport.conflict("工位已被其他请求占用，请刷新后重试");
        }
        audit(tenantId, "EAM_FACILITY_WORKSTATION_ASSIGN", workstationId,
                "工位 " + row.code() + " 分配给 " + occupantName);
        return requireWorkstationView(tenantId, workstationId);
    }

    /**
     * 处理相关数据，入参依次为workstationId 入参。
     *
     * @param workstationId workstationId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Workstation release(String workstationId) {
        String tenantId = EamSupport.requireTenant();
        WorkstationRow row = requireWorkstation(tenantId, workstationId);
        if (!"OCCUPIED".equals(row.status())) {
            throw EamSupport.conflict("工位 " + row.code() + " 未处于在用状态，无需释放");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                UPDATE eam_workstation SET status = 'VACANT', occupant_id = NULL,
                    occupant_name = NULL, department_id = NULL, department_name = NULL,
                    assigned_at = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, workstationId);
        audit(tenantId, "EAM_FACILITY_WORKSTATION_RELEASE", workstationId,
                "释放工位 " + row.code() + (row.occupantName() == null
                        ? "" : "（原使用人 " + row.occupantName() + "）"));
        return requireWorkstationView(tenantId, workstationId);
    }

    // ---------------------------------------------------------------- 占用率

    /**
     * 处理相关数据，入参依次为buildingId 入参。
     *
     * @param buildingId buildingId 入参
     *
     * @return 相关数据
     */
    public Occupancy occupancy(String buildingId) {
        String tenantId = EamSupport.requireTenant();
        String filter = buildingId == null || buildingId.isBlank()
                ? "" : " AND building_id = ?";
        Object[] args = filter.isEmpty() ? new Object[]{tenantId}
                : new Object[]{tenantId, buildingId.trim()};
        Map<String, Object> totals = jdbc.queryForMap("""
                SELECT COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN status = 'OCCUPIED' THEN 1 ELSE 0 END), 0) AS occupied,
                       COALESCE(SUM(CASE WHEN status = 'VACANT' THEN 1 ELSE 0 END), 0) AS vacant,
                       COALESCE(SUM(CASE WHEN status = 'RESERVED' THEN 1 ELSE 0 END), 0) AS reserved,
                       COALESCE(SUM(CASE WHEN status = 'MAINTENANCE' THEN 1 ELSE 0 END), 0)
                           AS maintenance
                FROM eam_workstation WHERE tenant_id = ?
                """ + filter, args);
        int totalSeats = number(totals.get("total"));
        int occupiedSeats = number(totals.get("occupied"));
        int vacantSeats = number(totals.get("vacant"));
        int reservedSeats = number(totals.get("reserved"));
        int maintenanceSeats = number(totals.get("maintenance"));
        String groupFilter = filter.replace("building_id", "w.building_id");
        List<OccupancyItem> byBuilding = jdbc.query("""
                SELECT w.building_id, b.name AS building_name, COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN w.status = 'OCCUPIED' THEN 1 ELSE 0 END), 0)
                           AS occupied,
                       COALESCE(SUM(CASE WHEN w.status = 'VACANT' THEN 1 ELSE 0 END), 0) AS vacant,
                       COALESCE(SUM(CASE WHEN w.status = 'MAINTENANCE' THEN 1 ELSE 0 END), 0)
                           AS maintenance
                FROM eam_workstation w
                JOIN eam_building b ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                WHERE w.tenant_id = ?
                """ + groupFilter + " GROUP BY w.building_id, b.name ORDER BY b.name",
                (rs, index) -> new OccupancyItem(rs.getString("building_id"),
                        rs.getString("building_name"), null, null, rs.getInt("total"),
                        rs.getInt("occupied"), rs.getInt("vacant"), rs.getInt("maintenance"),
                        EamFacilitySupport.ratio(rs.getInt("occupied"), rs.getInt("total"))),
                args);
        List<OccupancyItem> byFloor = jdbc.query("""
                SELECT w.building_id, b.name AS building_name, w.floor_id,
                       f.name AS floor_name, COUNT(*) AS total,
                       COALESCE(SUM(CASE WHEN w.status = 'OCCUPIED' THEN 1 ELSE 0 END), 0)
                           AS occupied,
                       COALESCE(SUM(CASE WHEN w.status = 'VACANT' THEN 1 ELSE 0 END), 0) AS vacant,
                       COALESCE(SUM(CASE WHEN w.status = 'MAINTENANCE' THEN 1 ELSE 0 END), 0)
                           AS maintenance
                FROM eam_workstation w
                JOIN eam_building b ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                JOIN eam_floor f ON f.id = w.floor_id AND f.tenant_id = w.tenant_id
                WHERE w.tenant_id = ?
                """ + groupFilter + " GROUP BY w.building_id, b.name, w.floor_id, f.name, f.floor_no"
                + " ORDER BY b.name, f.floor_no",
                (rs, index) -> new OccupancyItem(rs.getString("building_id"),
                        rs.getString("building_name"), rs.getString("floor_id"),
                        rs.getString("floor_name"), rs.getInt("total"), rs.getInt("occupied"),
                        rs.getInt("vacant"), rs.getInt("maintenance"),
                        EamFacilitySupport.ratio(rs.getInt("occupied"), rs.getInt("total"))),
                args);
        return new Occupancy(totalSeats, occupiedSeats, vacantSeats, reservedSeats,
                maintenanceSeats, EamFacilitySupport.ratio(occupiedSeats, totalSeats),
                byBuilding, byFloor);
    }

    private static int number(Object value) {
        return value == null ? 0 : ((Number) value).intValue();
    }

    // ---------------------------------------------------------------- 内部

    Building requireBuildingView(String tenantId, String buildingId) {
        return loadBuilding(tenantId, buildingId);
    }

    private Building loadBuilding(String tenantId, String buildingId) {
        return jdbc.query("""
                        SELECT b.id, b.code, b.name, b.address, b.manager, b.area_sqm, b.status,
                               b.remark,
                               (SELECT COUNT(*) FROM eam_floor f
                                 WHERE f.tenant_id = b.tenant_id
                                   AND f.building_id = b.id) AS floor_count,
                               (SELECT COUNT(*) FROM eam_room r
                                 WHERE r.tenant_id = b.tenant_id
                                   AND r.building_id = b.id) AS room_count,
                               (SELECT COUNT(*) FROM eam_workstation w
                                 WHERE w.tenant_id = b.tenant_id
                                   AND w.building_id = b.id) AS seat_total,
                               (SELECT COUNT(*) FROM eam_workstation w
                                 WHERE w.tenant_id = b.tenant_id
                                   AND w.building_id = b.id
                                   AND w.status = 'OCCUPIED') AS seat_occupied,
                               b.created_at, b.updated_at
                        FROM eam_building b WHERE b.tenant_id = ? AND b.id = ?
                        """, EamFacilityRepository.BUILDING_MAPPER, tenantId, buildingId)
                .stream().findFirst().map(this::toBuilding)
                .orElseThrow(() -> ApiException.notFound("楼宇不存在或不属于当前租户：" + buildingId));
    }

    BuildingRow requireBuilding(String tenantId, String buildingId) {
        return jdbc.query("""
                        SELECT b.id, b.code, b.name, b.address, b.manager, b.area_sqm, b.status,
                               b.remark, 0 AS floor_count, 0 AS room_count, 0 AS seat_total,
                               0 AS seat_occupied, b.created_at, b.updated_at
                        FROM eam_building b WHERE b.tenant_id = ? AND b.id = ?
                        """, EamFacilityRepository.BUILDING_MAPPER, tenantId, buildingId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("楼宇不存在或不属于当前租户：" + buildingId));
    }

    FloorRow requireFloor(String tenantId, String floorId) {
        return jdbc.query("""
                        SELECT f.id, f.building_id, b.name AS building_name, f.code, f.name,
                               f.floor_no, f.area_sqm, f.status, f.remark, 0 AS room_count,
                               0 AS seat_total, 0 AS seat_occupied, f.created_at, f.updated_at
                        FROM eam_floor f
                        JOIN eam_building b ON b.id = f.building_id AND b.tenant_id = f.tenant_id
                        WHERE f.tenant_id = ? AND f.id = ?
                        """, EamFacilityRepository.FLOOR_MAPPER, tenantId, floorId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("楼层不存在或不属于当前租户：" + floorId));
    }

    RoomRow requireRoom(String tenantId, String roomId) {
        return jdbc.query("""
                        SELECT r.id, r.building_id, b.name AS building_name, r.floor_id,
                               f.name AS floor_name, r.code, r.name, r.room_type, r.area_sqm,
                               r.capacity, r.status, r.remark, r.created_at, r.updated_at
                        FROM eam_room r
                        JOIN eam_building b ON b.id = r.building_id AND b.tenant_id = r.tenant_id
                        JOIN eam_floor f ON f.id = r.floor_id AND f.tenant_id = r.tenant_id
                        WHERE r.tenant_id = ? AND r.id = ?
                        """, EamFacilityRepository.ROOM_MAPPER, tenantId, roomId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("房间不存在或不属于当前租户：" + roomId));
    }

    WorkstationRow requireWorkstation(String tenantId, String workstationId) {
        return jdbc.query("""
                        SELECT w.id, w.building_id, b.name AS building_name, w.floor_id,
                               f.name AS floor_name, w.room_id, w.code, w.zone_name, w.seat_type,
                               w.status, w.occupant_id, w.occupant_name, w.department_id,
                               w.department_name, w.assigned_at, w.remark, w.created_at,
                               w.updated_at
                        FROM eam_workstation w
                        JOIN eam_building b ON b.id = w.building_id AND b.tenant_id = w.tenant_id
                        JOIN eam_floor f ON f.id = w.floor_id AND f.tenant_id = w.tenant_id
                        WHERE w.tenant_id = ? AND w.id = ?
                        """, EamFacilityRepository.WORKSTATION_MAPPER, tenantId, workstationId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound(
                        "工位不存在或不属于当前租户：" + workstationId));
    }

    private Workstation requireWorkstationView(String tenantId, String workstationId) {
        return toWorkstation(requireWorkstation(tenantId, workstationId));
    }

    private Floor requireFloorView(String tenantId, String floorId) {
        return toFloor(requireFloor(tenantId, floorId));
    }

    private Room requireRoomView(String tenantId, String roomId) {
        return toRoom(requireRoom(tenantId, roomId));
    }

    // ---------------------------------------------------------------- 转换

    Building toBuilding(BuildingRow row) {
        return new Building(row.id(), row.code(), row.name(), row.address(), row.manager(),
                EamFacilitySupport.decimal(row.areaSqm(), 2), row.status(), row.remark(),
                row.floorCount(), row.roomCount(), row.seatTotal(), row.seatOccupied(),
                EamFacilitySupport.ratio(row.seatOccupied(), row.seatTotal()),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    Floor toFloor(FloorRow row) {
        return new Floor(row.id(), row.buildingId(), row.buildingName(), row.code(), row.name(),
                row.floorNo(), EamFacilitySupport.decimal(row.areaSqm(), 2), row.status(),
                row.remark(), row.roomCount(), row.seatTotal(), row.seatOccupied(),
                EamFacilitySupport.ratio(row.seatOccupied(), row.seatTotal()),
                EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    Room toRoom(RoomRow row) {
        return new Room(row.id(), row.buildingId(), row.buildingName(), row.floorId(),
                row.floorName(), row.code(), row.name(), row.roomType(),
                EamFacilitySupport.roomTypeLabel(row.roomType()),
                EamFacilitySupport.decimal(row.areaSqm(), 2), row.capacity(), row.status(),
                row.remark(), EamSupport.iso(row.createdAt()), EamSupport.iso(row.updatedAt()));
    }

    Workstation toWorkstation(WorkstationRow row) {
        return new Workstation(row.id(), row.buildingId(), row.buildingName(), row.floorId(),
                row.floorName(), row.roomId(), row.code(), row.zoneName(), row.seatType(),
                EamFacilitySupport.seatTypeLabel(row.seatType()), row.status(),
                EamFacilitySupport.seatStatusLabel(row.status()), row.occupantId(),
                row.occupantName(), row.departmentId(), row.departmentName(),
                EamSupport.iso(row.assignedAt()), row.remark(), EamSupport.iso(row.createdAt()),
                EamSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "eam_facility",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

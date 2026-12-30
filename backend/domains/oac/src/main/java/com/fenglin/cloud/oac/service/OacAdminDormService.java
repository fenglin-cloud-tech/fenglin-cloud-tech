package com.fenglin.cloud.oac.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.oac.dao.OacAdminRepository;
import com.fenglin.cloud.oac.dao.OacAdminRepository.DormAssignmentRow;
import com.fenglin.cloud.oac.dao.OacAdminRepository.DormRoomRow;
import com.fenglin.cloud.oac.dto.OacAdminDtos.AdminPage;
import com.fenglin.cloud.oac.dto.OacAdminDtos.CheckOutRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormAssignment;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormAssignmentRequest;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormRoom;
import com.fenglin.cloud.oac.dto.OacAdminDtos.DormRoomRequest;

/**
 * 行政宿舍：宿舍房间容量管理、员工入住分配与退宿，占用数随分配状态同步。
 */
@Service
public class OacAdminDormService {

    private static final String ROOM_COLUMNS = """
            id, building, room_no, capacity, occupied, gender, status, remark, updated_at
            """;

    private static final String ASSIGNMENT_COLUMNS = """
            id, room_id, building, room_no, bed_no, employee_id, employee_name, department_id,
            check_in_date, check_out_date, status, remark, created_at, updated_at
            """;

    private final JdbcTemplate jdbc;
    private final OacAudit audit;

    public OacAdminDormService(JdbcTemplate jdbc, OacAudit audit) {
        this.jdbc = jdbc;
        this.audit = audit;
    }

    // ---------------------------------------------------------------- 宿舍房间

    /**
     * 处理相关数据，入参依次为状态、检索关键字。
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<DormRoom> rooms(String status, String keyword) {
        String tenantId = OacSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_DORM_ROOM_STATUSES, "status",
                    null));
        }
        OacAdminSupport.appendLike(where, args, keyword, "building", "room_no");
        return jdbc.query("SELECT " + ROOM_COLUMNS + " FROM oac_admin_dorm_room" + where
                        + " ORDER BY building, room_no",
                OacAdminRepository.DORM_ROOM_MAPPER, args.toArray()).stream()
                .map(this::toRoom).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DormRoom createRoom(DormRoomRequest request) {
        String tenantId = OacSupport.requireTenant();
        String building = OacSupport.requireText(request.building(), "楼栋", 64);
        String roomNo = OacSupport.requireText(request.roomNo(), "房间号", 32);
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_dorm_room"
                + " WHERE tenant_id = ? AND building = ? AND room_no = ?", Integer.class, tenantId,
                building, roomNo);
        if (exists != null && exists > 0) {
            throw OacSupport.conflict("宿舍房间已存在：" + building + " " + roomNo);
        }
        String id = OacSupport.id("dorm");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_dorm_room (id, tenant_id, building, room_no, capacity,
                    occupied, gender, status, remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 0, ?, ?, ?, ?, ?)
                """, id, tenantId, building, roomNo,
                OacSupport.intValue(request.capacity(), 4, "capacity", 1, 20),
                OacSupport.enumValue(request.gender(), OacSupport.ADMIN_DORM_GENDERS, "gender",
                        "MIXED"),
                OacSupport.enumValue(request.status(), OacSupport.ADMIN_DORM_ROOM_STATUSES,
                        "status", "ACTIVE"),
                OacSupport.optionalText(request.remark(), 500, "备注"), now, now);
        audit.record("OAC_ADMIN_DORM_ROOM_CREATE", "oac_admin_dorm_room", id,
                "新建宿舍房间：" + building + " " + roomNo);
        return rooms(null, null).stream().filter(room -> room.id().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.conflict("宿舍房间创建失败，请重试"));
    }

    // ---------------------------------------------------------------- 入住分配

    public AdminPage<DormAssignment> assignments(String status, String employeeId, String roomId,
                                                 String page, String size) {
        String tenantId = OacSupport.requireTenant();
        int currentPage = OacSupport.page(page);
        int pageSize = OacSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (OacSupport.trimToNull(status) != null) {
            where.append(" AND status = ?");
            args.add(OacSupport.enumValue(status, OacSupport.ADMIN_DORM_ASSIGNMENT_STATUSES,
                    "status", null));
        }
        if (OacSupport.trimToNull(employeeId) != null) {
            where.append(" AND employee_id = ?");
            args.add(employeeId.trim());
        }
        if (OacSupport.trimToNull(roomId) != null) {
            where.append(" AND room_id = ?");
            args.add(roomId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_dorm_assignment"
                + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<DormAssignment> items = jdbc.query("SELECT " + ASSIGNMENT_COLUMNS
                        + " FROM oac_admin_dorm_assignment" + where
                        + " ORDER BY check_in_date DESC LIMIT ? OFFSET ?",
                OacAdminRepository.DORM_ASSIGNMENT_MAPPER, pageArgs.toArray()).stream()
                .map(this::toAssignment).toList();
        return new AdminPage<>(items, total == null ? 0 : total, currentPage, pageSize,
                OacAdminSupport.statusCounts(jdbc, "oac_admin_dorm_assignment", tenantId));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DormAssignment assign(DormAssignmentRequest request) {
        String tenantId = OacSupport.requireTenant();
        DormRoomRow room = requireRoom(tenantId,
                OacSupport.requireText(request.roomId(), "roomId"));
        if (!"ACTIVE".equals(room.status())) {
            throw OacSupport.conflict("宿舍房间当前不可入住：" + room.building() + " "
                    + room.roomNo());
        }
        if (room.occupied() >= room.capacity()) {
            throw OacSupport.conflict("宿舍房间已满：" + room.building() + " " + room.roomNo());
        }
        String employeeId = OacSupport.requireText(request.employeeId(), "employeeId", 32);
        Integer active = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_dorm_assignment"
                        + " WHERE tenant_id = ? AND employee_id = ? AND status = 'ACTIVE'",
                Integer.class, tenantId, employeeId);
        if (active != null && active > 0) {
            throw OacSupport.conflict("该员工已有在住宿舍，请先办理退宿");
        }
        String bedNo = OacSupport.optionalText(request.bedNo(), 16, "床位号");
        if (bedNo != null) {
            Integer bedUsed = jdbc.queryForObject("SELECT COUNT(*) FROM oac_admin_dorm_assignment"
                            + " WHERE tenant_id = ? AND room_id = ? AND bed_no = ?"
                            + " AND status = 'ACTIVE'", Integer.class, tenantId, room.id(), bedNo);
            if (bedUsed != null && bedUsed > 0) {
                throw OacSupport.conflict("床位已被占用：" + bedNo);
            }
        }
        LocalDate checkIn = OacSupport.dateOrNull(request.checkInDate(), "checkInDate");
        if (checkIn == null) {
            throw ApiException.badRequest("checkInDate 不能为空");
        }
        String id = OacSupport.id("da");
        Timestamp now = OacAdminSupport.now();
        jdbc.update("""
                INSERT INTO oac_admin_dorm_assignment (id, tenant_id, room_id, building, room_no,
                    bed_no, employee_id, employee_name, department_id, check_in_date, status,
                    remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?, ?)
                """, id, tenantId, room.id(), room.building(), room.roomNo(), bedNo, employeeId,
                OacSupport.optionalText(request.employeeName(), 64, "员工姓名"),
                OacSupport.optionalText(request.departmentId(), 32, "departmentId"),
                Date.valueOf(checkIn), OacSupport.optionalText(request.remark(), 500, "备注"), now,
                now);
        int occupied = room.occupied() + 1;
        jdbc.update("""
                UPDATE oac_admin_dorm_room SET occupied = ?, status = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, occupied, occupied >= room.capacity() ? "FULL" : "ACTIVE", now, tenantId,
                room.id());
        audit.record("OAC_ADMIN_DORM_ASSIGN", "oac_admin_dorm_assignment", id,
                "宿舍入住分配：" + room.building() + " " + room.roomNo());
        return requireAssignment(tenantId, id);
    }

    /**
     * 校验相关数据，入参依次为assignmentId 入参、请求体。
     *
     * @param assignmentId assignmentId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public DormAssignment checkOut(String assignmentId, CheckOutRequest request) {
        String tenantId = OacSupport.requireTenant();
        DormAssignmentRow current = requireAssignmentRow(tenantId, assignmentId);
        if (!"ACTIVE".equals(current.status())) {
            throw OacSupport.conflict("只有在住宿舍可以办理退宿，当前状态："
                    + OacSupport.adminDormAssignmentStatusLabel(current.status()));
        }
        LocalDate checkOut = OacSupport.dateOrNull(request == null ? null : request.checkOutDate(),
                "checkOutDate");
        if (checkOut == null) {
            checkOut = LocalDate.now();
        }
        Timestamp now = OacAdminSupport.now();
        int rows = jdbc.update("""
                UPDATE oac_admin_dorm_assignment
                   SET status = 'CHECKED_OUT', check_out_date = ?, remark = COALESCE(?, remark),
                       updated_at = ?
                 WHERE tenant_id = ? AND id = ? AND status = 'ACTIVE'
                """, Date.valueOf(checkOut),
                OacSupport.optionalText(request == null ? null : request.remark(), 500, "备注"),
                now, tenantId, assignmentId);
        OacAdminSupport.requireUpdated(rows, "宿舍分配已被处理，请刷新后重试");
        DormRoomRow room = requireRoom(tenantId, current.roomId());
        int occupied = Math.max(0, room.occupied() - 1);
        jdbc.update("""
                UPDATE oac_admin_dorm_room SET occupied = ?, status = ?, updated_at = ?
                 WHERE tenant_id = ? AND id = ?
                """, occupied, "FULL".equals(room.status()) && occupied < room.capacity()
                        ? "ACTIVE" : room.status(), now, tenantId, room.id());
        audit.record("OAC_ADMIN_DORM_CHECKOUT", "oac_admin_dorm_assignment", assignmentId,
                "宿舍退宿：" + current.building() + " " + current.roomNo());
        return requireAssignment(tenantId, assignmentId);
    }

    // ---------------------------------------------------------------- 内部方法

    private DormRoomRow requireRoom(String tenantId, String roomId) {
        return jdbc.query("SELECT " + ROOM_COLUMNS + " FROM oac_admin_dorm_room"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.DORM_ROOM_MAPPER, tenantId, roomId).stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("宿舍房间不存在：" + roomId));
    }

    private DormAssignmentRow requireAssignmentRow(String tenantId, String assignmentId) {
        return jdbc.query("SELECT " + ASSIGNMENT_COLUMNS + " FROM oac_admin_dorm_assignment"
                                + " WHERE tenant_id = ? AND id = ?",
                        OacAdminRepository.DORM_ASSIGNMENT_MAPPER, tenantId, assignmentId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("宿舍分配不存在：" + assignmentId));
    }

    private DormAssignment requireAssignment(String tenantId, String assignmentId) {
        return toAssignment(requireAssignmentRow(tenantId, assignmentId));
    }

    private DormRoom toRoom(DormRoomRow row) {
        return new DormRoom(row.id(), row.building(), row.roomNo(), row.capacity(), row.occupied(),
                row.gender(), OacSupport.adminDormGenderLabel(row.gender()), row.status(),
                OacSupport.adminDormRoomStatusLabel(row.status()), row.remark(),
                row.updatedAt());
    }

    private DormAssignment toAssignment(DormAssignmentRow row) {
        return new DormAssignment(row.id(), row.roomId(), row.building(), row.roomNo(),
                row.bedNo(), row.employeeId(), row.employeeName(), row.departmentId(),
                row.checkInDate(), row.checkOutDate(), row.status(),
                OacSupport.adminDormAssignmentStatusLabel(row.status()), row.remark(),
                row.createdAt(), row.updatedAt());
    }
}

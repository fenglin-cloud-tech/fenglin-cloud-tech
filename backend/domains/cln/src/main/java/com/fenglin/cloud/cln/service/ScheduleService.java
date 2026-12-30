package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.SlotRow;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotBatchResult;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotPage;
import com.fenglin.cloud.cln.dto.ClnDtos.SlotView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 号源（排班产出）管理：按院区/科室/医生/日期/时段维护名额，支持批量发布与停诊。
 * 余量 = capacity - booked_count - held_count，扣减走原子 UPDATE，见 RegistrationService。
 */
@Service
public class ScheduleService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final ClnOrgService orgService;

    ScheduleService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                    ClnOrgService orgService) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.orgService = orgService;
    }

    public SlotPage list(String campusId, String departmentId, String doctorId, String slotDate,
                         String status, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        if (campusId != null && !campusId.isBlank()) {
            ClnSupport.assertCampus(campusId, "FL210411");
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE s.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND s.campus_id = ?");
            args.add(campusId.trim());
        } else if (!PatientService.TenantContextRoles.allCampus()) {
            var campuses = ClnSupport.allowedCampuses();
            if (campuses.isEmpty()) {
                where.append(" AND 1 = 0");
            } else {
                where.append(" AND s.campus_id IN (")
                        .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                        .append(")");
                args.addAll(campuses);
            }
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND s.department_id = ?");
            args.add(departmentId.trim());
        }
        if (doctorId != null && !doctorId.isBlank()) {
            where.append(" AND s.doctor_id = ?");
            args.add(doctorId.trim());
        }
        if (slotDate != null && !slotDate.isBlank()) {
            where.append(" AND s.slot_date = ?");
            args.add(Date.valueOf(ClnSupport.date(slotDate, "slotDate", null)));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND s.status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM cln_schedule_slot s" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<SlotView> items = jdbc.query("""
                SELECT s.*, COALESCE(c.name, s.campus_id) AS campus_name,
                       COALESCE(d.name, dc.name, s.department_id) AS department_name
                  FROM cln_schedule_slot s
                  LEFT JOIN cln_campus c ON c.tenant_id = s.tenant_id AND c.id = s.campus_id
                  LEFT JOIN cln_department d ON d.tenant_id = s.tenant_id AND d.id = s.department_id
                  LEFT JOIN cln_department dc ON dc.tenant_id = s.tenant_id AND d.id IS NULL
                        AND UPPER(dc.code) = UPPER(s.department_id)
                """ + where + " ORDER BY s.slot_date, s.start_time, s.doctor_id LIMIT ? OFFSET ?",
                this::toViewFromJoin, pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new SlotPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public SlotView create(SlotCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        // 院区/科室按字典归一化为 id：手填标识（如 D001）在写入期就被拒绝，避免列表出现裸 ID
        String campusId = orgService.requireCampusId(request.campusId());
        ClnSupport.assertCampus(campusId, "FL210411");
        String departmentId = orgService.requireDepartmentId(request.departmentId());
        String doctorId = ClnSupport.requireText(request.doctorId(), "医生");
        String doctorName = ClnSupport.requireText(request.doctorName(), "医生姓名");
        LocalDate slotDate = ClnSupport.date(request.slotDate(), "slotDate", null);
        if (slotDate == null) {
            throw ClnErrors.slotParamInvalid("号源日期不能为空");
        }
        if (slotDate.isBefore(ClnSupport.today())) {
            throw ClnErrors.slotParamInvalid("号源日期不能早于今天");
        }
        String period = ClnSupport.enumValue(request.period(), ClnSupport.PERIODS, "时段", null);
        String regType = ClnSupport.enumValue(request.regType(), ClnSupport.REG_TYPES, "号别", null);
        BigDecimal fee = ClnSupport.nonNegative(request.feeAmount(), "挂号费");
        int capacity = ClnSupport.intValue(request.capacity(), 0, "名额", 1, 10000);
        String startTime = ClnSupport.trimToNull(request.startTime());
        String endTime = ClnSupport.trimToNull(request.endTime());
        if (startTime == null || endTime == null) {
            switch (period) {
                case "AM" -> {
                    startTime = "08:00";
                    endTime = "12:00";
                }
                case "PM" -> {
                    startTime = "13:00";
                    endTime = "17:00";
                }
                default -> {
                    startTime = "17:00";
                    endTime = "21:00";
                }
            }
        }
        String id = ClnSupport.id("slot");
        Timestamp now = ClnSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO cln_schedule_slot (id, tenant_id, campus_id, department_id, doctor_id,
                        doctor_name, slot_date, period, start_time, end_time, reg_type, fee_amount,
                        capacity, booked_count, held_count, status, version, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0, 'DRAFT', 0, ?, ?, ?)
                    """, id, tenantId, campusId, departmentId, doctorId, doctorName,
                    Date.valueOf(slotDate), period, startTime, endTime, regType, fee,
                    capacity, ClnSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw new ApiException("FL210212",
                    "同一医生同时段号源已存在", HttpStatus.CONFLICT);
        }
        return requireView(tenantId, id);
    }

    /**
     * 发布相关数据，入参依次为slotIds 入参。
     *
     * @param slotIds slotIds 入参
     *
     * @return 相关数据
     */
    @Transactional
    public SlotBatchResult publish(List<String> slotIds) {
        String tenantId = ClnSupport.requireTenant();
        if (slotIds == null || slotIds.isEmpty()) {
            throw ClnErrors.slotParamInvalid("slotIds 不能为空");
        }
        List<String> published = new ArrayList<>();
        int skipped = 0;
        for (String slotId : slotIds) {
            SlotRow slot = jdbc.query("SELECT id, tenant_id, campus_id, department_id, doctor_id, doctor_name, "
                    + "slot_date, period, start_time, end_time, reg_type, fee_amount, capacity, booked_count, "
                    + "held_count, status, version, created_by, created_at, "
                    + "updated_at FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?",
                    ClnRows::slot, tenantId, slotId).stream().findFirst().orElse(null);
            if (slot == null) {
                skipped++;
                continue;
            }
            ClnSupport.assertCampus(slot.campusId(), "FL210411");
            if (!"DRAFT".equals(slot.status())) {
                skipped++;
                continue;
            }
            jdbc.update("""
                    UPDATE cln_schedule_slot SET status = 'PUBLISHED', version = version + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                    """, ClnSupport.now(), tenantId, slotId);
            published.add(slotId);
        }
        if (!published.isEmpty()) {
            eventPublisher.publish(ClnTopics.SCHEDULE_PUBLISHED, ClnTopics.SCHEDULE_PUBLISHED,
                    Map.of("slotIds", published, "revision", 1,
                            "effectiveAt", Instant.now().toString()));
        }
        return new SlotBatchResult(published.size(), skipped, published);
    }

    /**
     * 关闭相关数据，入参依次为slotId 入参、变更原因。
     *
     * @param slotId slotId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public SlotView close(String slotId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        SlotRow slot = require(tenantId, slotId);
        ClnSupport.assertCampus(slot.campusId(), "FL210411");
        if ("CLOSED".equals(slot.status())) {
            return requireView(tenantId, slotId);
        }
        if (!"PUBLISHED".equals(slot.status()) && !"FULL".equals(slot.status())) {
            throw ClnErrors.slotNotOpen();
        }
        jdbc.update("""
                UPDATE cln_schedule_slot SET status = 'CLOSED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ClnSupport.now(), tenantId, slotId);
        return requireView(tenantId, slotId);
    }

    SlotView requireView(String tenantId, String slotId) {
        List<SlotView> rows = jdbc.query("""
                SELECT s.*, COALESCE(c.name, s.campus_id) AS campus_name,
                       COALESCE(d.name, dc.name, s.department_id) AS department_name
                  FROM cln_schedule_slot s
                  LEFT JOIN cln_campus c ON c.tenant_id = s.tenant_id AND c.id = s.campus_id
                  LEFT JOIN cln_department d ON d.tenant_id = s.tenant_id AND d.id = s.department_id
                  LEFT JOIN cln_department dc ON dc.tenant_id = s.tenant_id AND d.id IS NULL
                        AND UPPER(dc.code) = UPPER(s.department_id)
                 WHERE s.tenant_id = ? AND s.id = ?
                """, this::toViewFromJoin, tenantId, slotId);
        return rows.isEmpty() ? toView(require(tenantId, slotId)) : rows.get(0);
    }

    SlotRow require(String tenantId, String slotId) {
        return jdbc.query("SELECT id, tenant_id, campus_id, department_id, doctor_id, doctor_name, slot_date, "
                + "period, start_time, end_time, reg_type, fee_amount, capacity, booked_count, held_count, status, "
                + "version, created_by, created_at, updated_at FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?",
                        ClnRows::slot, tenantId, slotId).stream().findFirst()
                .orElseThrow(ClnErrors::registrationNotFound);
    }

    SlotView toView(SlotRow row) {
        return toView(row, null, null);
    }

    SlotView toView(SlotRow row, String campusName, String departmentName) {
        return new SlotView(row.id(), row.campusId(), row.departmentId(), row.doctorId(),
                row.doctorName(), ClnSupport.isoDate(row.slotDate()), row.period(), row.startTime(),
                row.endTime(), row.regType(), row.feeAmount(), row.capacity(), row.bookedCount(),
                row.heldCount(), row.available(), row.status(), row.version(),
                campusName == null ? row.campusId() : campusName,
                departmentName == null ? row.departmentId() : departmentName);
    }

    private SlotView toViewFromJoin(ResultSet rs, int index)
            throws SQLException {
        return toView(ClnRows.slot(rs, index), rs.getString("campus_name"),
                rs.getString("department_name"));
    }
}

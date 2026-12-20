package com.fenglin.cloud.cln;

import com.fenglin.cloud.cln.ClnDtos.SlotBatchResult;
import com.fenglin.cloud.cln.ClnDtos.SlotCreateRequest;
import com.fenglin.cloud.cln.ClnDtos.SlotPage;
import com.fenglin.cloud.cln.ClnDtos.SlotView;
import com.fenglin.cloud.cln.ClnRows.SlotRow;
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
import java.util.List;
import java.util.Map;

/**
 * 号源（排班产出）管理：按院区/科室/医生/日期/时段维护名额，支持批量发布与停诊。
 * 余量 = capacity - booked_count - held_count，扣减走原子 UPDATE，见 RegistrationService。
 */
@Service
public class ScheduleService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;

    ScheduleService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
    }

    public SlotPage list(String campusId, String departmentId, String doctorId, String slotDate,
                         String status, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        if (campusId != null && !campusId.isBlank()) {
            ClnSupport.assertCampus(campusId, "FL210411");
        }
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        } else if (!PatientService.TenantContextRoles.allCampus()) {
            var campuses = ClnSupport.allowedCampuses();
            if (campuses.isEmpty()) {
                where.append(" AND 1 = 0");
            } else {
                where.append(" AND campus_id IN (")
                        .append(String.join(",", java.util.Collections.nCopies(campuses.size(), "?")))
                        .append(")");
                args.addAll(campuses);
            }
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (doctorId != null && !doctorId.isBlank()) {
            where.append(" AND doctor_id = ?");
            args.add(doctorId.trim());
        }
        if (slotDate != null && !slotDate.isBlank()) {
            where.append(" AND slot_date = ?");
            args.add(java.sql.Date.valueOf(ClnSupport.date(slotDate, "slotDate", null)));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM cln_schedule_slot" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<SlotView> items = jdbc.query("SELECT * FROM cln_schedule_slot" + where
                + " ORDER BY slot_date, start_time, doctor_id LIMIT ? OFFSET ?",
                ClnRows::slot, pageArgs.toArray()).stream().map(this::toView).toList();
        int totalValue = total == null ? 0 : total;
        return new SlotPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    @Transactional
    public SlotView create(SlotCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String campusId = ClnSupport.requireText(request.campusId(), "院区");
        ClnSupport.assertCampus(campusId, "FL210411");
        String departmentId = ClnSupport.requireText(request.departmentId(), "科室");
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
                    java.sql.Date.valueOf(slotDate), period, startTime, endTime, regType, fee,
                    capacity, ClnSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw new com.fenglin.cloud.common.api.ApiException("FL210212",
                    "同一医生同时段号源已存在", org.springframework.http.HttpStatus.CONFLICT);
        }
        return toView(require(tenantId, id));
    }

    @Transactional
    public SlotBatchResult publish(List<String> slotIds) {
        String tenantId = ClnSupport.requireTenant();
        if (slotIds == null || slotIds.isEmpty()) {
            throw ClnErrors.slotParamInvalid("slotIds 不能为空");
        }
        List<String> published = new ArrayList<>();
        int skipped = 0;
        for (String slotId : slotIds) {
            SlotRow slot = jdbc.query("SELECT * FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?",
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

    @Transactional
    public SlotView close(String slotId, String reason) {
        String tenantId = ClnSupport.requireTenant();
        SlotRow slot = require(tenantId, slotId);
        ClnSupport.assertCampus(slot.campusId(), "FL210411");
        if ("CLOSED".equals(slot.status())) {
            return toView(slot);
        }
        if (!"PUBLISHED".equals(slot.status()) && !"FULL".equals(slot.status())) {
            throw ClnErrors.slotNotOpen();
        }
        jdbc.update("""
                UPDATE cln_schedule_slot SET status = 'CLOSED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ClnSupport.now(), tenantId, slotId);
        return toView(require(tenantId, slotId));
    }

    SlotRow require(String tenantId, String slotId) {
        return jdbc.query("SELECT * FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?",
                        ClnRows::slot, tenantId, slotId).stream().findFirst()
                .orElseThrow(ClnErrors::registrationNotFound);
    }

    SlotView toView(SlotRow row) {
        return new SlotView(row.id(), row.campusId(), row.departmentId(), row.doctorId(),
                row.doctorName(), ClnSupport.isoDate(row.slotDate()), row.period(), row.startTime(),
                row.endTime(), row.regType(), row.feeAmount(), row.capacity(), row.bookedCount(),
                row.heldCount(), row.available(), row.status(), row.version());
    }
}

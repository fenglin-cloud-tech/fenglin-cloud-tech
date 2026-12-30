package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.PatientRow;
import com.fenglin.cloud.cln.dao.ClnRows.RegistrationRow;
import com.fenglin.cloud.cln.dao.ClnRows.SlotRow;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCancelRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCancelResult;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationCreateRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationPage;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationReassignRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.RegistrationView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;

/**
 * 号源挂号（CLN-V02a）：窗口/自助/线上多渠道挂号、退号与改约。
 *
 * <p>防超卖：号源扣减使用带 {@code booked_count + held_count < capacity} 条件的原子 UPDATE，
 * 数据库行锁保证并发下只有一个请求成功；重复挂号由「患者 + 号源 + active_token」唯一索引兜底。
 * 挂号与收费解耦：挂号费收费单由医疗收费服务创建，支付失败可重试或取消。</p>
 */
@Service
public class RegistrationService {

    private final JdbcTemplate jdbc;
    private final PatientService patientService;
    private final ScheduleService scheduleService;
    private final ChargeService chargeService;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;

    /**
     * 列表/详情统一查询：患者姓名、科室名称、医生姓名在查询侧 join 带回，
     * 避免前端只拿到 patientId 与「 / 」占位；字典缺失时回退显示原始 ID。
     */
    private static final String VIEW_SELECT = """
            SELECT r.*, p.name AS patient_name,
                   COALESCE(d.name, dc.name, r.department_id) AS department_name,
                   COALESCE(s.doctor_name, r.doctor_id) AS doctor_name
              FROM cln_registration r
              LEFT JOIN cln_patient p ON p.tenant_id = r.tenant_id AND p.id = r.patient_id
              LEFT JOIN cln_department d ON d.tenant_id = r.tenant_id AND d.id = r.department_id
              LEFT JOIN cln_department dc ON dc.tenant_id = r.tenant_id AND d.id IS NULL
                    AND UPPER(dc.code) = UPPER(r.department_id)
              LEFT JOIN cln_schedule_slot s ON s.tenant_id = r.tenant_id AND s.id = r.slot_id
            """;

    RegistrationService(JdbcTemplate jdbc, PatientService patientService,
                        ScheduleService scheduleService, ChargeService chargeService,
                        ClnSequence sequence, DomainEventPublisher eventPublisher) {
        this.jdbc = jdbc;
        this.patientService = patientService;
        this.scheduleService = scheduleService;
        this.chargeService = chargeService;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
    }

    // ---------------------------------------------------------------- 挂号

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RegistrationView create(RegistrationCreateRequest request) {
        String tenantId = ClnSupport.requireTenant();
        if (request == null || ClnSupport.trimToNull(request.patientId()) == null
                || ClnSupport.trimToNull(request.slotId()) == null) {
            throw ClnErrors.registrationConflict("patientId 与 slotId 不能为空");
        }
        PatientRow patient = patientService.requireActive(tenantId, request.patientId());
        if (!patientService.hasIdentity(patient)) {
            throw ClnErrors.patientNotVerified();
        }
        SlotRow slot = scheduleService.require(tenantId, request.slotId());
        ClnSupport.assertCampus(slot.campusId(), "FL210411");
        String channel = ClnSupport.enumValue(request.channel(), ClnSupport.CHANNELS, "挂号渠道", null);
        if (patient.campusId() != null) {
            ClnSupport.assertCampus(patient.campusId(), "FL210411");
        }
        RegistrationRow existing = findActive(tenantId, slot.id(), patient.id());
        if (existing != null) {
            // 重复挂号：返回原挂号单，不重复占号与收费
            return viewWithNames(tenantId, existing.id(), patient.name());
        }
        if ("DRAFT".equals(slot.status()) || "CLOSED".equals(slot.status())) {
            throw ClnErrors.slotNotOpen();
        }
        if ("FULL".equals(slot.status()) || slot.available() <= 0) {
            throw ClnErrors.slotFull();
        }
        boolean reserved = reserve(tenantId, slot.id());
        if (!reserved) {
            SlotRow latest = scheduleService.require(tenantId, slot.id());
            if (latest.available() <= 0) {
                throw ClnErrors.slotFull();
            }
            if (!"PUBLISHED".equals(latest.status())) {
                throw ClnErrors.slotNotOpen();
            }
            throw ClnErrors.slotFull();
        }

        String regType = ClnSupport.enumValue(request.regType(), ClnSupport.REG_TYPES, "号别",
                slot.regType());
        String insuranceType = ClnSupport.optionalEnumValue(request.insuranceType(),
                ClnSupport.INSURANCE_TYPES, "医保类型");
        String resolvedInsurance = insuranceType == null ? patient.insuranceType() : insuranceType;
        boolean pendingPayment = "APP".equals(channel);
        String status = pendingPayment ? "PENDING_PAYMENT" : "REGISTERED";
        String paymentStatus = pendingPayment ? "UNPAID" : "PAID";
        Timestamp now = ClnSupport.now();
        Timestamp holdExpires = pendingPayment ? Timestamp.from(Instant.now().plusSeconds(600)) : null;
        String registrationId = ClnSupport.id("reg");
        String registrationNo = sequence.next("registration", "REG");
        String queueNo = nextQueueNo(tenantId, slot.departmentId(), slot.slotDate());
        try {
            jdbc.update("""
                    INSERT INTO cln_registration (id, tenant_id, registration_no, patient_id, slot_id,
                        campus_id, department_id, doctor_id, visit_date, period, reg_type, channel,
                        queue_no, fee_amount, charge_id, insurance_type, status, payment_status,
                        hold_expires_at, remark, active_token, version, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, ?, ?, ?, ?, 'Y', 0,
                        ?, ?, ?)
                    """, registrationId, tenantId, registrationNo, patient.id(), slot.id(),
                    slot.campusId(), slot.departmentId(), slot.doctorId(),
                    Date.valueOf(slot.slotDate()), slot.period(), regType, channel,
                    queueNo, slot.feeAmount(), resolvedInsurance, status, paymentStatus,
                    holdExpires, ClnSupport.trimToNull(request.remark()), ClnSupport.operatorId(),
                    now, now);
        } catch (DuplicateKeyException ex) {
            RegistrationRow duplicated = findActive(tenantId, slot.id(), patient.id());
            if (duplicated != null) {
                release(tenantId, slot.id());
                return viewWithNames(tenantId, duplicated.id(), patient.name());
            }
            throw ClnErrors.registrationConflict("并发挂号冲突，请重试");
        }
        // 挂号单先落库再建收费单：并发重复请求被唯一索引拦截时不会产生孤儿收费单
        String chargeId = chargeService.createRegistrationCharge(registrationId, patient.id(),
                slot.campusId(), slot.feeAmount(), !pendingPayment);
        attachCharge(tenantId, registrationId, chargeId);
        log(tenantId, registrationId, "CREATE", null, status, ClnSupport.trimToNull(request.remark()));
        if ("REGISTERED".equals(status)) {
            publishCreated(tenantId, registrationId, registrationNo, patient.id(), slot, queueNo,
                    paymentStatus, 0);
        }
        RegistrationRow created = require(tenantId, registrationId);
        indexRegistration(created, patient.name());
        return viewWithNames(tenantId, created.id(), patient.name());
    }

    /** 单条挂号按联表口径返回，保证建单/改约响应与列表一致地带回患者、科室、医生姓名。 */
    private RegistrationView viewWithNames(String tenantId, String registrationId,
                                           String fallbackPatientName) {
        List<RegistrationView> rows = jdbc.query(VIEW_SELECT + " WHERE r.tenant_id = ? AND r.id = ?",
                this::toViewFromJoin, tenantId, registrationId);
        if (!rows.isEmpty()) {
            return rows.get(0);
        }
        return toView(require(tenantId, registrationId), fallbackPatientName);
    }

    public RegistrationPage list(String patientId, String visitDate, String status, String channel,
                                 String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (patientId != null && !patientId.isBlank()) {
            where.append(" AND r.patient_id = ?");
            args.add(patientId.trim());
        }
        if (visitDate != null && !visitDate.isBlank()) {
            where.append(" AND r.visit_date = ?");
            args.add(Date.valueOf(ClnSupport.date(visitDate, "visitDate", null)));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND r.status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (channel != null && !channel.isBlank()) {
            where.append(" AND r.channel = ?");
            args.add(channel.trim().toUpperCase());
        }
        appendCampusScope(where, args, "r.");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM cln_registration r" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<RegistrationView> items = jdbc.query(VIEW_SELECT + where
                        + " ORDER BY r.created_at DESC LIMIT ? OFFSET ?", this::toViewFromJoin,
                pageArgs.toArray());
        int totalValue = total == null ? 0 : total;
        return new RegistrationPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    /**
     * 处理明细，入参依次为registrationId 入参。
     *
     * @param registrationId registrationId 入参
     *
     * @return 明细
     */
    public RegistrationView detail(String registrationId) {
        String tenantId = ClnSupport.requireTenant();
        List<RegistrationView> rows = jdbc.query(VIEW_SELECT + " WHERE r.tenant_id = ? AND r.id = ?",
                this::toViewFromJoin, tenantId, registrationId);
        if (rows.isEmpty()) {
            throw ClnErrors.registrationNotFound();
        }
        RegistrationView view = rows.get(0);
        ClnSupport.assertCampus(view.campusId(), "FL210411");
        return view;
    }

    // ---------------------------------------------------------------- 退号

    /**
     * 取消相关数据，入参依次为registrationId 入参、请求体。
     *
     * @param registrationId registrationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RegistrationCancelResult cancel(String registrationId, RegistrationCancelRequest request) {
        String tenantId = ClnSupport.requireTenant();
        RegistrationRow row = require(tenantId, registrationId);
        ClnSupport.assertCampus(row.campusId(), "FL210411");
        String reason = ClnSupport.requireText(request == null ? null : request.reason(), "退号原因");
        if ("CANCELLED".equals(row.status())) {
            return new RegistrationCancelResult(row.id(), row.status(), row.paymentStatus(),
                    BigDecimal.ZERO, Boolean.FALSE);
        }
        if ("COMPLETED".equals(row.status()) || "NO_SHOW".equals(row.status())) {
            throw ClnErrors.registrationTransition("挂号单状态 " + row.status() + " 不允许退号");
        }
        if ("IN_VISIT".equals(row.status())) {
            throw ClnErrors.cancelNotAllowed("已接诊不可退号，请走人工");
        }
        if ("CHECKED_IN".equals(row.status())) {
            Integer active = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM cln_visit WHERE tenant_id = ? AND registration_id = ?
                      AND status IN ('IN_PROGRESS','FINISHED')
                    """, Integer.class, tenantId, registrationId);
            if (active != null && active > 0) {
                throw ClnErrors.cancelNotAllowed("已开始就诊，不可退号");
            }
        }
        assertCancelWindow(tenantId, row);
        boolean refundFee = request == null || request.refundFee() == null || request.refundFee();
        BigDecimal refundAmount = BigDecimal.ZERO;
        String paymentStatus = row.paymentStatus();
        if ("PAID".equals(row.paymentStatus()) && refundFee && row.chargeId() != null) {
            refundAmount = chargeService.refundRegistration(row.chargeId(), row.feeAmount(),
                    "退号：" + reason);
            paymentStatus = "REFUNDED";
        } else if ("PAID".equals(row.paymentStatus())) {
            paymentStatus = "PAID";
        }
        int updated = jdbc.update("""
                UPDATE cln_registration SET status = 'CANCELLED', active_token = NULL,
                    payment_status = ?, cancel_reason = ?, cancelled_at = ?, cancelled_by = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, paymentStatus, reason, ClnSupport.now(), ClnSupport.operatorId(),
                ClnSupport.now(), tenantId, registrationId, row.version());
        if (updated == 0) {
            throw ClnErrors.registrationVersionConflict();
        }
        release(tenantId, row.slotId());
        log(tenantId, registrationId, "CANCEL", row.status(), "CANCELLED", reason);
        eventPublisher.publish(ClnTopics.REGISTRATION_CANCELLED, ClnTopics.REGISTRATION_CANCELLED,
                Map.of("registrationId", registrationId, "patientId", row.patientId(),
                        "reason", reason, "refundAmount", refundAmount.toPlainString(),
                        "revision", row.version() + 1, "effectiveAt", Instant.now().toString()));
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.DELETED,
                SearchIndexEvents.tombstone("cln.registration", registrationId,
                        row.version() + 2L));
        return new RegistrationCancelResult(registrationId, "CANCELLED", paymentStatus,
                refundAmount, Boolean.TRUE);
    }

    // ---------------------------------------------------------------- 改约

    /**
     * 处理相关数据，入参依次为registrationId 入参、请求体。
     *
     * @param registrationId registrationId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public RegistrationView reassign(String registrationId, RegistrationReassignRequest request) {
        String tenantId = ClnSupport.requireTenant();
        RegistrationRow row = require(tenantId, registrationId);
        ClnSupport.assertCampus(row.campusId(), "FL210411");
        if (!List.of("REGISTERED", "PENDING_PAYMENT", "CHECKED_IN").contains(row.status())) {
            throw ClnErrors.registrationTransition("挂号单状态 " + row.status() + " 不允许改约");
        }
        SlotRow target = scheduleService.require(tenantId, request.targetSlotId());
        ClnSupport.assertCampus(target.campusId(), "FL210411");
        if (!"PUBLISHED".equals(target.status()) || target.available() <= 0) {
            throw ClnErrors.slotFull();
        }
        RegistrationRow duplicated = findActive(tenantId, target.id(), row.patientId());
        if (duplicated != null && !duplicated.id().equals(registrationId)) {
            throw ClnErrors.registrationConflict("目标号源已有该患者的有效挂号");
        }
        if (!reserve(tenantId, target.id())) {
            throw ClnErrors.slotFull();
        }
        release(tenantId, row.slotId());
        String queueNo = nextQueueNo(tenantId, target.departmentId(), target.slotDate());
        int updated = jdbc.update("""
                UPDATE cln_registration SET slot_id = ?, campus_id = ?, department_id = ?,
                    doctor_id = ?, visit_date = ?, period = ?, reg_type = ?, queue_no = ?,
                    fee_amount = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, target.id(), target.campusId(), target.departmentId(), target.doctorId(),
                Date.valueOf(target.slotDate()), target.period(), target.regType(),
                queueNo, target.feeAmount(), ClnSupport.now(), tenantId, registrationId, row.version());
        if (updated == 0) {
            throw ClnErrors.registrationVersionConflict();
        }
        log(tenantId, registrationId, "REASSIGN", row.status(), row.status(),
                ClnSupport.trimToNull(request.reason()));
        return viewWithNames(tenantId, registrationId, null);
    }

    /** 线上待支付超时取消（定时任务调用）：释放号源并发布取消事件。 */
    @Transactional
    public int expirePending() {
        String tenantId = ClnSupport.requireTenant();
        List<RegistrationRow> expired = jdbc.query("""
                SELECT id, tenant_id, registration_no, patient_id, slot_id, campus_id, department_id, doctor_id,
                       visit_date, period, reg_type, channel, queue_no, fee_amount, charge_id, insurance_type,
                       status, payment_status, hold_expires_at, cancel_reason, cancelled_at, cancelled_by, remark,
                       active_token, version, created_by, created_at, updated_at FROM cln_registration
                WHERE tenant_id = ? AND status = 'PENDING_PAYMENT' AND hold_expires_at < ?
                """, ClnRows::registration, tenantId, ClnSupport.now());
        int count = 0;
        for (RegistrationRow row : expired) {
            int updated = jdbc.update("""
                    UPDATE cln_registration SET status = 'CANCELLED', active_token = NULL,
                        cancel_reason = '待支付超时自动取消', cancelled_at = ?, version = version + 1,
                        updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'PENDING_PAYMENT'
                    """, ClnSupport.now(), ClnSupport.now(), tenantId, row.id());
            if (updated > 0) {
                release(tenantId, row.slotId());
                log(tenantId, row.id(), "CANCEL", "PENDING_PAYMENT", "CANCELLED", "待支付超时");
                eventPublisher.publish(ClnTopics.REGISTRATION_CANCELLED,
                        ClnTopics.REGISTRATION_CANCELLED,
                        Map.of("registrationId", row.id(), "patientId", row.patientId(),
                                "reason", "PAYMENT_TIMEOUT", "revision", row.version() + 1));
                count++;
            }
        }
        return count;
    }

    // ---------------------------------------------------------------- 公共

    RegistrationRow require(String tenantId, String registrationId) {
        return jdbc.query("SELECT id, tenant_id, registration_no, patient_id, slot_id, campus_id, department_id, "
                + "doctor_id, visit_date, period, reg_type, channel, queue_no, fee_amount, charge_id, "
                + "insurance_type, status, payment_status, hold_expires_at, cancel_reason, cancelled_at, "
                + "cancelled_by, remark, active_token, version, created_by, created_at, "
                + "updated_at FROM cln_registration WHERE tenant_id = ? AND id = ?",
                        ClnRows::registration, tenantId, registrationId).stream().findFirst()
                .orElseThrow(ClnErrors::registrationNotFound);
    }

    RegistrationRow findActive(String tenantId, String slotId, String patientId) {
        return jdbc.query("""
                SELECT id, tenant_id, registration_no, patient_id, slot_id, campus_id, department_id, doctor_id,
                       visit_date, period, reg_type, channel, queue_no, fee_amount, charge_id, insurance_type,
                       status, payment_status, hold_expires_at, cancel_reason, cancelled_at, cancelled_by, remark,
                       active_token, version, created_by, created_at, updated_at FROM cln_registration
                WHERE tenant_id = ? AND slot_id = ? AND patient_id = ? AND active_token IS NOT NULL
                """, ClnRows::registration, tenantId, slotId, patientId).stream().findFirst()
                .orElse(null);
    }

    void moveStatus(String tenantId, String registrationId, String from, String to) {
        int updated = jdbc.update("""
                UPDATE cln_registration SET status = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, to, ClnSupport.now(), tenantId, registrationId, from);
        if (updated == 0) {
            throw ClnErrors.registrationTransition("挂号单状态已变更，无法从 " + from + " 迁移到 " + to);
        }
    }

    void attachCharge(String tenantId, String registrationId, String chargeId) {
        jdbc.update("""
                UPDATE cln_registration SET charge_id = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, chargeId, ClnSupport.now(), tenantId, registrationId);
    }

    RegistrationView toView(RegistrationRow row, String patientName) {
        return toView(row, patientName, null, null);
    }

    RegistrationView toView(RegistrationRow row, String patientName, String departmentName,
                            String doctorName) {
        return new RegistrationView(row.id(), row.registrationNo(), row.patientId(), patientName,
                row.slotId(), row.campusId(), row.departmentId(),
                departmentName == null ? row.departmentId() : departmentName, row.doctorId(),
                doctorName == null ? row.doctorId() : doctorName,
                ClnSupport.isoDate(row.visitDate()), row.period(), row.regType(), row.channel(),
                row.queueNo(), row.feeAmount(), row.chargeId(), row.insuranceType(), row.status(),
                row.paymentStatus(), ClnSupport.iso(row.holdExpiresAt()), row.cancelReason(),
                row.version());
    }

    private RegistrationView toViewFromJoin(ResultSet rs, int index)
            throws SQLException {
        return toView(ClnRows.registration(rs, index), rs.getString("patient_name"),
                rs.getString("department_name"), rs.getString("doctor_name"));
    }

    // ---------------------------------------------------------------- 私有

    private boolean reserve(String tenantId, String slotId) {
        int updated = jdbc.update("""
                UPDATE cln_schedule_slot SET booked_count = booked_count + 1, version = version + 1,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                  AND booked_count + held_count < capacity
                """, ClnSupport.now(), tenantId, slotId);
        if (updated == 0) {
            jdbc.update("""
                    UPDATE cln_schedule_slot SET status = 'FULL', version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                      AND booked_count + held_count >= capacity
                    """, ClnSupport.now(), tenantId, slotId);
        } else {
            // 抢到最后一个号的请求在同一事务内把号源置满，后续请求立即得到 FL210211
            jdbc.update("""
                    UPDATE cln_schedule_slot SET status = 'FULL', version = version + 1,
                        updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                      AND booked_count + held_count >= capacity
                    """, ClnSupport.now(), tenantId, slotId);
        }
        return updated > 0;
    }

    private void release(String tenantId, String slotId) {
        jdbc.update("""
                UPDATE cln_schedule_slot SET
                    booked_count = CASE WHEN booked_count > 0 THEN booked_count - 1 ELSE 0 END,
                    status = CASE WHEN status = 'FULL' THEN 'PUBLISHED' ELSE status END,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, ClnSupport.now(), tenantId, slotId);
    }

    private String nextQueueNo(String tenantId, String departmentId, LocalDate date) {
        String seq = sequence.next("queue-" + departmentId + "-" + date, "");
        String suffix = seq.length() >= 3 ? seq.substring(seq.length() - 3) : seq;
        return "A" + suffix;
    }

    private void assertCancelWindow(String tenantId, RegistrationRow row) {
        if (!row.visitDate().equals(ClnSupport.today())) {
            return;
        }
        SlotRow slot = jdbc.query("SELECT id, tenant_id, campus_id, department_id, doctor_id, doctor_name, "
                + "slot_date, period, start_time, end_time, reg_type, fee_amount, capacity, booked_count, "
                + "held_count, status, version, created_by, created_at, "
                + "updated_at FROM cln_schedule_slot WHERE tenant_id = ? AND id = ?",
                ClnRows::slot, tenantId, row.slotId()).stream().findFirst().orElse(null);
        if (slot == null) {
            return;
        }
        LocalTime start;
        try {
            start = LocalTime.parse(slot.startTime());
        } catch (RuntimeException ex) {
            return;
        }
        LocalDateTime deadline = LocalDateTime.of(row.visitDate(), start).minusMinutes(30);
        if (LocalDateTime.now(ClnSupport.ZONE).isAfter(deadline)) {
            throw ClnErrors.cancelNotAllowed("已超过退号截止时间（就诊时段开始前 30 分钟）");
        }
    }

    private void log(String tenantId, String registrationId, String action, String from, String to,
                     String reason) {
        jdbc.update("""
                INSERT INTO cln_registration_log (id, tenant_id, registration_id, action, from_status,
                    to_status, operator_id, operator_name, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ClnSupport.id("rgl"), tenantId, registrationId, action, from, to,
                ClnSupport.operatorId(), ClnSupport.operatorName(), reason, ClnSupport.now());
    }

    private void publishCreated(String tenantId, String registrationId, String registrationNo,
                                String patientId, SlotRow slot, String queueNo, String paymentStatus,
                                int revision) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("registrationId", registrationId);
        payload.put("registrationNo", registrationNo);
        payload.put("patientId", patientId);
        payload.put("slotId", slot.id());
        payload.put("departmentId", slot.departmentId());
        payload.put("doctorId", slot.doctorId());
        payload.put("visitDate", slot.slotDate().toString());
        payload.put("queueNo", queueNo);
        payload.put("paymentStatus", paymentStatus);
        payload.put("revision", revision);
        payload.put("effectiveAt", Instant.now().toString());
        eventPublisher.publish(ClnTopics.REGISTRATION_CREATED, ClnTopics.REGISTRATION_CREATED,
                payload);
    }

    /**
     * 统一搜索索引投影：挂号单号/患者姓名/科室可检索，权限点 cln:registration:read，
     * 单元 CLN-V02a；摘要仅含就诊日期与科室，不落证件号。
     */
    private void indexRegistration(RegistrationRow row, String patientName) {
        String summary = (patientName == null ? "" : patientName + " · ")
                + row.visitDate() + " · " + row.departmentId();
        Map<String, Object> doc = SearchIndexEvents.document("cln.registration", row.id(),
                "挂号 " + row.registrationNo(), summary, "CLN-V02a", "cln:registration:read");
        SearchIndexEvents.with(doc, "body", "科室 " + row.departmentId()
                + " 医生 " + (row.doctorId() == null ? "-" : row.doctorId())
                + " 排队号 " + (row.queueNo() == null ? "-" : row.queueNo()));
        SearchIndexEvents.with(doc, "ownerId", ClnSupport.operatorId());
        SearchIndexEvents.with(doc, "orgId", row.campusId());
        SearchIndexEvents.with(doc, "orgPath", row.campusId() == null ? null : "/" + row.campusId());
        SearchIndexEvents.with(doc, "status", row.status());
        SearchIndexEvents.with(doc, "keywords",
                SearchIndexEvents.keywords(row.registrationNo(), patientName, row.queueNo()));
        SearchIndexEvents.with(doc, "url", "/apps/cln?tab=registration&id=" + row.id());
        doc.put("version", row.version() + 1);
        doc.put("updatedAt", Instant.now().toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }

    private void appendCampusScope(StringBuilder where, List<Object> args, String prefix) {
        if (PatientService.TenantContextRoles.allCampus()) {
            return;
        }
        var campuses = ClnSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND ").append(prefix).append("campus_id IN (")
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }
}

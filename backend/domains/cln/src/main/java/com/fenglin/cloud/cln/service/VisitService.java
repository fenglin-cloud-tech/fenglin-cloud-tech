package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.cln.dao.ClnRows;
import com.fenglin.cloud.cln.dao.ClnRows.ChargeRow;
import com.fenglin.cloud.cln.dao.ClnRows.RegistrationRow;
import com.fenglin.cloud.cln.dao.ClnRows.VisitRow;
import com.fenglin.cloud.cln.dto.ClnDtos;
import com.fenglin.cloud.cln.dto.ClnDtos.CheckInResult;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueSkipRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueTicketView;
import com.fenglin.cloud.cln.dto.ClnDtos.QueueView;
import com.fenglin.cloud.cln.dto.ClnDtos.TriageRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.TriageView;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitFinishRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitFinishResult;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitPage;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitStartRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitTransferRequest;
import com.fenglin.cloud.cln.dto.ClnDtos.VisitView;
import com.fenglin.cloud.cln.event.ClnTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 签到、分诊、叫号与接诊（CLN-V02b）。
 *
 * <p>签到幂等（同一挂号单返回同一 visitId）；叫号/接诊用版本条件 UPDATE 处理并发；
 * 结束就诊强校验「病历已签名 + 无草稿医嘱」，费用由医疗收费服务汇总，不跨域写 FIN 表。</p>
 */
@Service
public class VisitService {

    private final JdbcTemplate jdbc;
    private final RegistrationService registrationService;
    private final PatientService patientService;
    private final ChargeService chargeService;
    private final ClnSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final boolean requireEmrSigned;
    private final int maxSkip;

    VisitService(JdbcTemplate jdbc, RegistrationService registrationService,
                 PatientService patientService, ChargeService chargeService, ClnSequence sequence,
                 DomainEventPublisher eventPublisher,
                 @Value("${fl.cln.visit.require-emr-signed:true}") boolean requireEmrSigned,
                 @Value("${fl.cln.queue.max-skip:3}") int maxSkip) {
        this.jdbc = jdbc;
        this.registrationService = registrationService;
        this.patientService = patientService;
        this.chargeService = chargeService;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.requireEmrSigned = requireEmrSigned;
        this.maxSkip = maxSkip;
    }

    // ---------------------------------------------------------------- 签到

    /**
     * 校验相关数据，入参依次为registrationId 入参。
     *
     * @param registrationId registrationId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public CheckInResult checkIn(String registrationId) {
        String tenantId = ClnSupport.requireTenant();
        RegistrationRow registration = registrationService.require(tenantId, registrationId);
        ClnSupport.assertCampus(registration.campusId(), "FL210421");
        VisitRow existing = findVisitByRegistration(tenantId, registrationId);
        if (existing != null) {
            return checkInResult(existing, registration);
        }
        if ("PENDING_PAYMENT".equals(registration.status())) {
            throw ClnErrors.noEffectiveRegistration();
        }
        if (!"REGISTERED".equals(registration.status())) {
            throw ClnErrors.registrationTransition("挂号单状态 " + registration.status() + " 不可签到");
        }
        if (!registration.visitDate().equals(ClnSupport.today())) {
            throw ClnErrors.notVisitDay();
        }
        String visitId = ClnSupport.id("vis");
        String visitNo = sequence.next("visit", "VIS");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO cln_visit (id, tenant_id, visit_no, patient_id, registration_id,
                    campus_id, department_id, doctor_id, parent_visit_id, visit_type, status,
                    triage_level, started_at, finished_at, chief_complaint, version, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, 'WAITING', NULL, NULL, NULL, NULL, 0, ?, ?)
                """, visitId, tenantId, visitNo, registration.patientId(), registrationId,
                registration.campusId(), registration.departmentId(), registration.doctorId(),
                "EMERGENCY".equals(registration.regType()) ? "EMERGENCY" : "OUTPATIENT", now, now);
        String queueNo = ClnSupport.defaultIfBlank(registration.queueNo(),
                nextQueueNo(tenantId, registration.departmentId(), now));
        createTicket(tenantId, visitId, registration.campusId(), registration.departmentId(),
                registration.doctorId(), queueNo, 3);
        registrationService.moveStatus(tenantId, registrationId, "REGISTERED", "CHECKED_IN");
        VisitRow visit = requireVisit(tenantId, visitId);
        publish(ClnTopics.VISIT_CHECKED_IN, Map.of(
                "visitId", visitId, "registrationId", registrationId,
                "patientId", registration.patientId(), "departmentId", registration.departmentId(),
                "queueNo", queueNo, "revision", 0, "effectiveAt", Instant.now().toString()));
        return checkInResult(visit, registration);
    }

    // ---------------------------------------------------------------- 队列

    /**
     * 处理相关数据，入参依次为departmentId 入参、queueDate 入参。
     *
     * @param departmentId departmentId 入参
     *
     * @param queueDate queueDate 入参
     *
     * @return 相关数据
     */
    public QueueView queues(String departmentId, String queueDate) {
        String tenantId = ClnSupport.requireTenant();
        String department = ClnSupport.requireText(departmentId, "科室");
        LocalDate date = ClnSupport.date(queueDate, "queueDate", ClnSupport.today());
        List<QueueTicketView> called = jdbc.query("""
                SELECT t.*, v.patient_id FROM cln_queue_ticket t
                JOIN cln_visit v ON v.id = t.visit_id AND v.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.department_id = ? AND t.queue_date = ?
                  AND t.status IN ('CALLED','SERVING')
                ORDER BY t.priority, t.called_at
                """, this::mapTicketWithPatient, tenantId, department, Date.valueOf(date));
        List<QueueTicketView> waiting = jdbc.query("""
                SELECT t.*, v.patient_id FROM cln_queue_ticket t
                JOIN cln_visit v ON v.id = t.visit_id AND v.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.department_id = ? AND t.queue_date = ?
                  AND t.status IN ('WAITING','SKIPPED')
                ORDER BY t.priority, t.created_at
                """, this::mapTicketWithPatient, tenantId, department, Date.valueOf(date));
        return new QueueView(department, date.toString(), called, waiting, waiting.size() * 5);
    }

    /**
     * 处理相关数据，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 相关数据
     */
    @Transactional
    public QueueTicketView call(String ticketId) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> ticket = requireTicket(tenantId, ticketId);
        ClnSupport.assertCampus(String.valueOf(ticket.get("campus_id")), "FL210421");
        String status = String.valueOf(ticket.get("status"));
        if ("CALLED".equals(status) || "SERVING".equals(status)) {
            return ticketView(tenantId, ticketId);
        }
        if (!List.of("WAITING", "SKIPPED").contains(status)) {
            throw ClnErrors.queueTransition("队列票状态 " + status + " 不允许叫号");
        }
        int callCount = ((Number) ticket.get("call_count")).intValue() + 1;
        Timestamp now = ClnSupport.now();
        int updated = jdbc.update("""
                UPDATE cln_queue_ticket SET status = 'CALLED', call_count = ?, called_at = ?,
                    called_by = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, callCount, now, ClnSupport.operatorId(), now, tenantId, ticketId,
                ticket.get("version"));
        if (updated == 0) {
            throw ClnErrors.visitVersionConflict();
        }
        publish(ClnTopics.QUEUE_CALLED, Map.of(
                "ticketId", ticketId, "visitId", ticket.get("visit_id"),
                "queueNo", ticket.get("queue_no"), "callCount", callCount, "revision", callCount));
        return ticketView(tenantId, ticketId);
    }

    /**
     * 处理相关数据，入参依次为工单、请求体。
     *
     * @param ticketId 工单
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public QueueTicketView skip(String ticketId, QueueSkipRequest request) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> ticket = requireTicket(tenantId, ticketId);
        String status = String.valueOf(ticket.get("status"));
        if (!List.of("WAITING", "CALLED", "SKIPPED").contains(status)) {
            throw ClnErrors.queueTransition("队列票状态 " + status + " 不允许过号");
        }
        int callCount = ((Number) ticket.get("call_count")).intValue();
        boolean noShow = callCount >= maxSkip;
        jdbc.update("""
                UPDATE cln_queue_ticket SET status = ?, skip_reason = ?, version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, noShow ? "NO_SHOW" : "SKIPPED",
                request == null ? null : ClnSupport.trimToNull(request.reason()),
                ClnSupport.now(), tenantId, ticketId);
        if (noShow) {
            Map<String, Object> visit = jdbc.queryForMap("""
                    SELECT patient_id, registration_id FROM cln_visit
                    WHERE tenant_id = ? AND id = ?
                    """, tenantId, ticket.get("visit_id"));
            jdbc.update("""
                    UPDATE cln_registration SET status = 'NO_SHOW', active_token = NULL,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status IN ('CHECKED_IN','REGISTERED')
                    """, ClnSupport.now(), tenantId, visit.get("registration_id"));
            publish(ClnTopics.REGISTRATION_NO_SHOW, Map.of(
                    "registrationId", visit.get("registration_id"),
                    "patientId", visit.get("patient_id"),
                    "revision", ((Number) ticket.get("version")).intValue() + 1));
        }
        return ticketView(tenantId, ticketId);
    }

    /**
     * 处理相关数据，入参依次为工单。
     *
     * @param ticketId 工单
     *
     * @return 相关数据
     */
    @Transactional
    public QueueTicketView complete(String ticketId) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> ticket = requireTicket(tenantId, ticketId);
        String status = String.valueOf(ticket.get("status"));
        if ("DONE".equals(status)) {
            return ticketView(tenantId, ticketId);
        }
        if (!List.of("WAITING", "CALLED", "SERVING", "SKIPPED").contains(status)) {
            throw ClnErrors.queueTransition("队列票状态 " + status + " 不允许完成");
        }
        jdbc.update("""
                UPDATE cln_queue_ticket SET status = 'DONE', served_at = ?, version = version + 1,
                    updated_at = ? WHERE tenant_id = ? AND id = ?
                """, ClnSupport.now(), ClnSupport.now(), tenantId, ticketId);
        return ticketView(tenantId, ticketId);
    }

    // ---------------------------------------------------------------- 接诊

    /**
     * 启动相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VisitView start(VisitStartRequest request) {
        String tenantId = ClnSupport.requireTenant();
        String registrationId = ClnSupport.requireText(request == null ? null : request.registrationId(),
                "挂号单");
        RegistrationRow registration = registrationService.require(tenantId, registrationId);
        ClnSupport.assertCampus(registration.campusId(), "FL210421");
        String departmentScope = ClnSupport.departmentScope();
        if (departmentScope != null && !departmentScope.equals(registration.departmentId())
                && !PatientService.TenantContextRoles.allCampus()) {
            throw ClnErrors.visitForbidden();
        }
        String doctorId = ClnSupport.defaultIfBlank(ClnSupport.trimToNull(request.doctorId()),
                ClnSupport.operatorId());
        VisitRow visit = findVisitByRegistration(tenantId, registrationId);
        if (visit != null && "IN_PROGRESS".equals(visit.status())) {
            if (!visit.doctorId().equals(doctorId)) {
                throw ClnErrors.alreadyInVisit(visit.doctorId());
            }
            return toView(visit);
        }
        if (visit != null && !"WAITING".equals(visit.status())) {
            throw ClnErrors.visitTransition("就诊状态 " + visit.status() + " 不允许接诊");
        }
        if (!List.of("REGISTERED", "CHECKED_IN").contains(registration.status())) {
            throw ClnErrors.registrationTransition("挂号单状态 " + registration.status() + " 不可接诊");
        }
        Timestamp now = ClnSupport.now();
        if (visit == null) {
            String visitId = ClnSupport.id("vis");
            String visitNo = sequence.next("visit", "VIS");
            jdbc.update("""
                    INSERT INTO cln_visit (id, tenant_id, visit_no, patient_id, registration_id,
                        campus_id, department_id, doctor_id, parent_visit_id, visit_type, status,
                        triage_level, started_at, finished_at, chief_complaint, version, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, NULL, ?, 'IN_PROGRESS', NULL, ?, NULL, NULL, 1,
                        ?, ?)
                    """, visitId, tenantId, visitNo, registration.patientId(), registrationId,
                    registration.campusId(), registration.departmentId(), doctorId,
                    "EMERGENCY".equals(registration.regType()) ? "EMERGENCY" : "OUTPATIENT",
                    now, now, now);
            String queueNo = ClnSupport.defaultIfBlank(registration.queueNo(),
                    nextQueueNo(tenantId, registration.departmentId(), now));
            createTicket(tenantId, visitId, registration.campusId(), registration.departmentId(),
                    doctorId, queueNo, 3);
            visit = requireVisit(tenantId, visitId);
        } else {
            jdbc.update("""
                    UPDATE cln_visit SET status = 'IN_PROGRESS', doctor_id = ?,
                        started_at = COALESCE(started_at, ?), version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'WAITING'
                    """, doctorId, now, now, tenantId, visit.id());
            visit = requireVisit(tenantId, visit.id());
        }
        jdbc.update("""
                UPDATE cln_queue_ticket SET status = 'SERVING', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND visit_id = ? AND status IN ('WAITING','CALLED','SKIPPED')
                """, now, tenantId, visit.id());
        if (!"IN_VISIT".equals(registration.status())) {
            registrationService.moveStatus(tenantId, registrationId, registration.status(), "IN_VISIT");
        }
        publish(ClnTopics.VISIT_STARTED, Map.of(
                "visitId", visit.id(), "patientId", visit.patientId(), "doctorId", doctorId,
                "departmentId", visit.departmentId(), "startedAt", now.toInstant().toString(),
                "revision", visit.version() + 1));
        return toView(requireVisit(tenantId, visit.id()));
    }

    /**
     * 处理明细，入参依次为visitId 入参。
     *
     * @param visitId visitId 入参
     *
     * @return 明细
     */
    public VisitView detail(String visitId) {
        String tenantId = ClnSupport.requireTenant();
        List<VisitWithNames> rows = jdbc.query("SELECT v.*, p.name AS patient_name,"
                        + " COALESCE(d.name, dc.name, v.department_id) AS department_name,"
                        + " COALESCE(s.doctor_name, v.doctor_id) AS doctor_name"
                        + " FROM cln_visit v"
                        + " LEFT JOIN cln_patient p ON p.id = v.patient_id"
                        + " AND p.tenant_id = v.tenant_id"
                        + " LEFT JOIN cln_department d ON d.tenant_id = v.tenant_id"
                        + " AND d.id = v.department_id"
                        + " LEFT JOIN cln_department dc ON dc.tenant_id = v.tenant_id"
                        + " AND d.id IS NULL AND UPPER(dc.code) = UPPER(v.department_id)"
                        + " LEFT JOIN cln_registration r ON r.tenant_id = v.tenant_id"
                        + " AND r.id = v.registration_id"
                        + " LEFT JOIN cln_schedule_slot s ON s.tenant_id = v.tenant_id"
                        + " AND s.id = r.slot_id"
                        + " WHERE v.tenant_id = ? AND v.id = ?", (rs, index) -> new VisitWithNames(
                        ClnRows.visit(rs, index), rs.getString("patient_name"),
                        rs.getString("department_name"), rs.getString("doctor_name")),
                tenantId, visitId);
        if (rows.isEmpty()) {
            throw ClnErrors.visitNotFound();
        }
        VisitWithNames row = rows.get(0);
        ClnSupport.assertCampus(row.visit().campusId(), "FL210421");
        return toView(row.visit(), row.patientName(), row.departmentName(), row.doctorName());
    }

    /** 就诊列表/详情的一次性联表结果：患者姓名、科室名称、医生姓名随查询带回。 */
    private record VisitWithNames(VisitRow visit, String patientName, String departmentName,
                                  String doctorName) {
    }

    /** 就诊列表：科室/医生/状态/就诊日/时间区间/关键字筛选，按院区数据范围收敛。 */
    public VisitPage list(String departmentId, String doctorId, String status, String visitDate,
                          String from, String to, String keyword, String page, String size) {
        String tenantId = ClnSupport.requireTenant();
        int currentPage = ClnSupport.page(page);
        int pageSize = ClnSupport.size(size);
        LocalDate date = ClnSupport.date(visitDate, "visitDate", null);
        Instant fromAt = ClnSupport.instant(from, "from", null);
        Instant toAt = ClnSupport.instant(to, "to", null);
        if (fromAt != null && toAt != null && toAt.isBefore(fromAt)) {
            throw ClnErrors.visitParamInvalid("结束时间不能早于开始时间");
        }
        String resolvedStatus = ClnSupport.optionalEnumValue(status, ClnSupport.VISIT_STATUSES,
                "就诊状态");
        StringBuilder where = new StringBuilder(" WHERE v.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (ClnSupport.trimToNull(departmentId) != null) {
            where.append(" AND v.department_id = ?");
            args.add(departmentId.trim());
        }
        if (ClnSupport.trimToNull(doctorId) != null) {
            where.append(" AND v.doctor_id = ?");
            args.add(doctorId.trim());
        }
        if (resolvedStatus != null) {
            where.append(" AND v.status = ?");
            args.add(resolvedStatus);
        }
        if (date != null) {
            // 业务日按服务端时区切分，避免 TIMESTAMP WITH TIME ZONE 转 DATE 的时区漂移。
            ZoneId zone = ZoneId.systemDefault();
            args.add(Timestamp.from(date.atStartOfDay(zone).toInstant()));
            args.add(Timestamp.from(date.plusDays(1).atStartOfDay(zone).toInstant()));
            where.append(" AND COALESCE(v.started_at, v.created_at) >= ?"
                    + " AND COALESCE(v.started_at, v.created_at) < ?");
        }
        if (fromAt != null) {
            where.append(" AND COALESCE(v.started_at, v.created_at) >= ?");
            args.add(Timestamp.from(fromAt));
        }
        if (toAt != null) {
            where.append(" AND COALESCE(v.started_at, v.created_at) <= ?");
            args.add(Timestamp.from(toAt));
        }
        String resolvedKeyword = ClnSupport.trimToNull(keyword);
        if (resolvedKeyword != null) {
            where.append(" AND (v.id LIKE ? OR v.visit_no LIKE ? OR v.patient_id LIKE ?"
                    + " OR p.patient_no LIKE ? OR p.name LIKE ?)");
            String like = "%" + resolvedKeyword + "%";
            for (int i = 0; i < 5; i++) {
                args.add(like);
            }
        }
        where.append(ClnSupport.campusScope("v.campus_id", args, "FL210421"));
        String fromWhere = " FROM cln_visit v LEFT JOIN cln_patient p"
                + " ON p.id = v.patient_id AND p.tenant_id = v.tenant_id" + where;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + fromWhere, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<VisitWithNames> rows = jdbc.query("SELECT v.*, p.name AS patient_name,"
                        + " COALESCE(d.name, dc.name, v.department_id) AS department_name,"
                        + " COALESCE(s.doctor_name, v.doctor_id) AS doctor_name"
                        + " FROM cln_visit v"
                        + " LEFT JOIN cln_patient p ON p.id = v.patient_id"
                        + " AND p.tenant_id = v.tenant_id"
                        + " LEFT JOIN cln_department d ON d.tenant_id = v.tenant_id"
                        + " AND d.id = v.department_id"
                        + " LEFT JOIN cln_department dc ON dc.tenant_id = v.tenant_id"
                        + " AND d.id IS NULL AND UPPER(dc.code) = UPPER(v.department_id)"
                        + " LEFT JOIN cln_registration r ON r.tenant_id = v.tenant_id"
                        + " AND r.id = v.registration_id"
                        + " LEFT JOIN cln_schedule_slot s ON s.tenant_id = v.tenant_id"
                        + " AND s.id = r.slot_id" + where
                        + " ORDER BY COALESCE(v.started_at, v.created_at) DESC, v.id DESC"
                        + " LIMIT ? OFFSET ?", (rs, index) -> new VisitWithNames(
                        ClnRows.visit(rs, index), rs.getString("patient_name"),
                        rs.getString("department_name"), rs.getString("doctor_name")),
                pageArgs.toArray());
        List<VisitView> items = rows.stream().map(row -> toView(row.visit(), row.patientName(),
                row.departmentName(), row.doctorName())).toList();
        int totalValue = total == null ? 0 : total;
        return new VisitPage(items, totalValue, currentPage, pageSize,
                pageSize <= 0 ? 0 : (totalValue + pageSize - 1) / pageSize);
    }

    // ---------------------------------------------------------------- 分诊

    /**
     * 处理相关数据，入参依次为visitId 入参、请求体。
     *
     * @param visitId visitId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public TriageView triage(String visitId, TriageRequest request) {
        String tenantId = ClnSupport.requireTenant();
        VisitRow visit = requireVisit(tenantId, visitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210421");
        if (!List.of("WAITING", "IN_PROGRESS").contains(visit.status())) {
            throw ClnErrors.visitTransition("就诊状态 " + visit.status() + " 不允许分诊");
        }
        validateVitals(request);
        String level = ClnSupport.enumValue(request.triageLevel(), Set.copyOf(
                ClnSupport.TRIAGE_LEVELS), "分诊级别", null);
        String previous = visit.triageLevel();
        if (previous != null && ClnSupport.TRIAGE_LEVELS.indexOf(level)
                > ClnSupport.TRIAGE_LEVELS.indexOf(previous)
                && ClnSupport.trimToNull(request.overrideReason()) == null) {
            throw ClnErrors.triageOverrideRequired();
        }
        String triageId = ClnSupport.id("trg");
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                INSERT INTO cln_triage_record (id, tenant_id, visit_id, temperature, pulse,
                    respiration, systolic, diastolic, height, weight, pain_score, triage_level,
                    override_reason, note, nurse_id, recorded_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, triageId, tenantId, visitId, request.temperature(), request.pulse(),
                request.respiration(), request.systolic(), request.diastolic(), request.height(),
                request.weight(), request.painScore(), level,
                ClnSupport.trimToNull(request.overrideReason()),
                ClnSupport.trimToNull(request.note()), ClnSupport.operatorId(), now);
        jdbc.update("""
                UPDATE cln_visit SET triage_level = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, level, now, tenantId, visitId);
        jdbc.update("""
                UPDATE cln_queue_ticket SET priority = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND visit_id = ? AND status IN ('WAITING','CALLED','SKIPPED')
                """, ClnSupport.TRIAGE_LEVELS.indexOf(level) + 1, now, tenantId, visitId);
        Map<String, Object> vitals = new LinkedHashMap<>();
        vitals.put("temperature", request.temperature());
        vitals.put("pulse", request.pulse());
        vitals.put("systolic", request.systolic());
        vitals.put("diastolic", request.diastolic());
        publish(ClnTopics.VISIT_TRIAGED, Map.of(
                "visitId", visitId, "triageLevel", level, "vitals", vitals,
                "revision", visit.version() + 1));
        return triageView(tenantId, triageId);
    }

    // ---------------------------------------------------------------- 结束与转诊

    /**
     * 处理相关数据，入参依次为visitId 入参、请求体。
     *
     * @param visitId visitId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VisitFinishResult finish(String visitId, VisitFinishRequest request) {
        String tenantId = ClnSupport.requireTenant();
        VisitRow visit = requireVisit(tenantId, visitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210421");
        if ("FINISHED".equals(visit.status())) {
            ChargeRow charge = chargeService.findChargeByVisit(tenantId, visitId);
            return new VisitFinishResult(visitId, visit.status(),
                    ClnSupport.iso(visit.finishedAt()),
                    new ClnDtos.ChargeReference(charge == null ? null : charge.id(),
                            charge == null ? "PENDING" : "GENERATED"));
        }
        if (!"IN_PROGRESS".equals(visit.status())) {
            throw ClnErrors.visitTransition("就诊状态 " + visit.status() + " 不允许结束");
        }
        if (requireEmrSigned) {
            Integer signed = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM cln_emr_document WHERE tenant_id = ? AND visit_id = ?
                      AND status IN ('SIGNED','AMENDED')
                    """, Integer.class, tenantId, visitId);
            if (signed == null || signed == 0) {
                throw ClnErrors.emrNotSigned();
            }
        }
        Integer drafts = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_order WHERE tenant_id = ? AND visit_id = ? AND status = 'DRAFT'
                """, Integer.class, tenantId, visitId);
        if (drafts != null && drafts > 0) {
            throw ClnErrors.draftOrderExists();
        }
        Timestamp now = ClnSupport.now();
        jdbc.update("""
                UPDATE cln_visit SET status = 'FINISHED', finished_at = ?,
                    diagnosis_summary = COALESCE(?, diagnosis_summary),
                    follow_up_days = COALESCE(?, follow_up_days),
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, request == null ? null : ClnSupport.trimToNull(request.diagnosisSummary()),
                request == null ? null : request.followUpDays(), now, tenantId, visitId);
        jdbc.update("""
                UPDATE cln_queue_ticket SET status = 'DONE', served_at = COALESCE(served_at, ?),
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND visit_id = ? AND status <> 'VOID'
                """, now, now, tenantId, visitId);
        Integer registrationStatus = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_registration WHERE tenant_id = ? AND id = ?
                  AND status = 'IN_VISIT'
                """, Integer.class, tenantId, visit.registrationId());
        if (registrationStatus != null && registrationStatus > 0) {
            registrationService.moveStatus(tenantId, visit.registrationId(), "IN_VISIT",
                    "COMPLETED");
        }
        int orderCount = countOrders(tenantId, visitId);
        publish(ClnTopics.VISIT_FINISHED, Map.of(
                "visitId", visitId, "patientId", visit.patientId(), "orderCount", orderCount,
                "diagnosisSummary", request == null || request.diagnosisSummary() == null
                        ? "" : request.diagnosisSummary(),
                "finishedAt", now.toInstant().toString(), "revision", visit.version() + 1,
                "effectiveAt", now.toInstant().toString()));
        ChargeRow charge = chargeService.aggregateVisit(visitId, visit.patientId(),
                visit.campusId());
        return new VisitFinishResult(visitId, "FINISHED", now.toInstant().toString(),
                new ClnDtos.ChargeReference(charge.id(),
                        charge.totalAmount().signum() > 0 ? "GENERATED" : "PENDING"));
    }

    /**
     * 处理相关数据，入参依次为visitId 入参、请求体。
     *
     * @param visitId visitId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public VisitView transfer(String visitId, VisitTransferRequest request) {
        String tenantId = ClnSupport.requireTenant();
        VisitRow visit = requireVisit(tenantId, visitId);
        ClnSupport.assertCampus(visit.campusId(), "FL210421");
        if (!List.of("WAITING", "IN_PROGRESS").contains(visit.status())) {
            throw ClnErrors.visitTransition("就诊状态 " + visit.status() + " 不允许转诊");
        }
        String toDepartment = ClnSupport.requireText(request.toDepartmentId(), "目标科室");
        String reason = ClnSupport.requireText(request.reason(), "转诊原因");
        String toDoctor = ClnSupport.defaultIfBlank(ClnSupport.trimToNull(request.toDoctorId()),
                visit.doctorId());
        Timestamp now = ClnSupport.now();
        String newVisitId = ClnSupport.id("vis");
        String newVisitNo = sequence.next("visit", "VIS");
        jdbc.update("""
                INSERT INTO cln_visit (id, tenant_id, visit_no, patient_id, registration_id,
                    campus_id, department_id, doctor_id, parent_visit_id, visit_type, status,
                    triage_level, started_at, finished_at, chief_complaint, version, created_at,
                    updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'WAITING', ?, NULL, NULL, ?, 0, ?, ?)
                """, newVisitId, tenantId, newVisitNo, visit.patientId(), visit.registrationId(),
                visit.campusId(), toDepartment, toDoctor, visit.id(), visit.visitType(),
                visit.triageLevel(), visit.chiefComplaint(), now, now);
        String queueNo = nextQueueNo(tenantId, toDepartment, now);
        createTicket(tenantId, newVisitId, visit.campusId(), toDepartment, toDoctor, queueNo,
                visit.triageLevel() == null ? 3
                        : ClnSupport.TRIAGE_LEVELS.indexOf(visit.triageLevel()) + 1);
        jdbc.update("""
                UPDATE cln_queue_ticket SET status = 'VOID', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND visit_id = ? AND status IN ('WAITING','CALLED','SKIPPED')
                """, now, tenantId, visitId);
        jdbc.update("""
                UPDATE cln_visit SET status = 'TRANSFERRED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, now, tenantId, visitId);
        jdbc.update("""
                INSERT INTO cln_visit_transfer (id, tenant_id, visit_id, from_department_id,
                    to_department_id, to_doctor_id, reason, transferred_by, transferred_at,
                    new_visit_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, ClnSupport.id("vtr"), tenantId, visitId, visit.departmentId(), toDepartment,
                toDoctor, reason, ClnSupport.operatorId(), now, newVisitId);
        publish(ClnTopics.VISIT_TRANSFERRED, Map.of(
                "visitId", visitId, "newVisitId", newVisitId, "toDepartmentId", toDepartment,
                "reason", reason, "revision", visit.version() + 1));
        return toView(requireVisit(tenantId, newVisitId));
    }

    // ---------------------------------------------------------------- 公共

    VisitRow requireVisit(String tenantId, String visitId) {
        return jdbc.query("SELECT id, tenant_id, visit_no, patient_id, registration_id, campus_id, department_id, "
                + "doctor_id, parent_visit_id, visit_type, status, triage_level, started_at, finished_at, "
                + "chief_complaint, diagnosis_summary, follow_up_days, version, created_at, "
                + "updated_at FROM cln_visit WHERE tenant_id = ? AND id = ?",
                        ClnRows::visit, tenantId, visitId).stream().findFirst()
                .orElseThrow(ClnErrors::visitNotFound);
    }

    VisitRow findVisitByRegistration(String tenantId, String registrationId) {
        return jdbc.query("""
                SELECT id, tenant_id, visit_no, patient_id, registration_id, campus_id, department_id, doctor_id,
                       parent_visit_id, visit_type, status, triage_level, started_at, finished_at, chief_complaint,
                       diagnosis_summary, follow_up_days, version, created_at,
                       updated_at FROM cln_visit WHERE tenant_id = ? AND registration_id = ?
                  AND status <> 'TRANSFERRED' ORDER BY created_at DESC
                """, ClnRows::visit, tenantId, registrationId).stream().findFirst().orElse(null);
    }

    VisitView toView(VisitRow visit) {
        return toView(visit, null, null, null);
    }

    VisitView toView(VisitRow visit, String patientName, String departmentName,
                     String doctorName) {
        String tenantId = ClnSupport.requireTenant();
        TriageView triage = jdbc.query("""
                SELECT id, tenant_id, visit_id, temperature, pulse, respiration, systolic, diastolic, height, weight,
                       pain_score, triage_level, override_reason, note, nurse_id,
                       recorded_at FROM cln_triage_record WHERE tenant_id = ? AND visit_id = ?
                ORDER BY recorded_at DESC
                """, this::mapTriage, tenantId, visit.id()).stream().findFirst().orElse(null);
        QueueTicketView ticket = jdbc.query("""
                SELECT t.*, v.patient_id FROM cln_queue_ticket t
                JOIN cln_visit v ON v.id = t.visit_id AND v.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.visit_id = ? ORDER BY t.created_at DESC
                """, this::mapTicketWithPatient, tenantId, visit.id()).stream().findFirst()
                .orElse(null);
        return new VisitView(visit.id(), visit.visitNo(), visit.patientId(),
                visit.registrationId(), visit.campusId(), visit.departmentId(), visit.doctorId(),
                visit.visitType(), visit.triageLevel(), visit.status(),
                ClnSupport.iso(visit.startedAt()), ClnSupport.iso(visit.finishedAt()),
                countOrders(tenantId, visit.id()), visit.version(), triage, ticket, patientName,
                departmentName == null ? visit.departmentId() : departmentName,
                doctorName == null ? visit.doctorId() : doctorName);
    }

    TriageView triageView(String tenantId, String triageId) {
        return jdbc.query("SELECT id, tenant_id, visit_id, temperature, pulse, respiration, systolic, diastolic, "
                + "height, weight, pain_score, triage_level, override_reason, note, nurse_id, "
                + "recorded_at FROM cln_triage_record WHERE tenant_id = ? AND id = ?",
                this::mapTriage, tenantId, triageId).stream().findFirst()
                .orElseThrow(ClnErrors::visitNotFound);
    }

    // ---------------------------------------------------------------- 私有

    private CheckInResult checkInResult(VisitRow visit, RegistrationRow registration) {
        String tenantId = ClnSupport.requireTenant();
        Map<String, Object> ticket = jdbc.query("""
                SELECT id, queue_no FROM cln_queue_ticket WHERE tenant_id = ? AND visit_id = ?
                ORDER BY created_at DESC
                """, rs -> rs.next() ? Map.<String, Object>of("id", rs.getString("id"),
                "queue_no", String.valueOf(rs.getString("queue_no"))) : Map.of(),
                tenantId, visit.id());
        int waitingAhead = 0;
        if (!ticket.isEmpty()) {
            Integer ahead = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM cln_queue_ticket
                    WHERE tenant_id = ? AND department_id = ? AND queue_date = ?
                      AND status IN ('WAITING','SKIPPED') AND id <> ?
                    """, Integer.class, tenantId, visit.departmentId(),
                    Date.valueOf(registration.visitDate()), ticket.get("id"));
            waitingAhead = ahead == null ? 0 : ahead;
        }
        return new CheckInResult(visit.id(), visit.visitNo(),
                ticket.isEmpty() ? null : String.valueOf(ticket.get("id")),
                ticket.isEmpty() ? null : String.valueOf(ticket.get("queue_no")),
                null, null, waitingAhead, visit.triageLevel(), visit.status());
    }

    private void createTicket(String tenantId, String visitId, String campusId, String departmentId,
                              String doctorId, String queueNo, int priority) {
        jdbc.update("""
                INSERT INTO cln_queue_ticket (id, tenant_id, queue_date, campus_id, department_id,
                    doctor_id, visit_id, queue_no, priority, status, call_count, version,
                    created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'WAITING', 0, 0, ?, ?)
                """, ClnSupport.id("qt"), tenantId, Date.valueOf(ClnSupport.today()),
                campusId, departmentId, doctorId, visitId, queueNo, priority,
                ClnSupport.now(), ClnSupport.now());
    }

    private String nextQueueNo(String tenantId, String departmentId, Timestamp now) {
        String seq = sequence.next("queue-" + departmentId + "-" + ClnSupport.today(), "");
        String suffix = seq.length() >= 3 ? seq.substring(seq.length() - 3) : seq;
        return "A" + suffix;
    }

    private Map<String, Object> requireTicket(String tenantId, String ticketId) {
        Map<String, Object> ticket = jdbc.query(
                "SELECT id, tenant_id, queue_date, campus_id, department_id, doctor_id, visit_id, queue_no, "
                        + "priority, status, call_count, called_at, called_by, served_at, skip_reason, version, "
                        + "created_at, updated_at FROM cln_queue_ticket WHERE tenant_id = ? AND id = ?",
                rs -> rs.next() ? toTicketMap(rs) : null, tenantId, ticketId);
        if (ticket == null) {
            throw ClnErrors.visitNotFound();
        }
        return ticket;
    }

    private Map<String, Object> toTicketMap(ResultSet rs) throws SQLException {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", rs.getString("id"));
        map.put("campus_id", rs.getString("campus_id"));
        map.put("department_id", rs.getString("department_id"));
        map.put("doctor_id", rs.getString("doctor_id"));
        map.put("visit_id", rs.getString("visit_id"));
        map.put("queue_no", rs.getString("queue_no"));
        map.put("priority", rs.getInt("priority"));
        map.put("status", rs.getString("status"));
        map.put("call_count", rs.getInt("call_count"));
        map.put("called_at", rs.getTimestamp("called_at"));
        map.put("version", rs.getInt("version"));
        return map;
    }

    private QueueTicketView ticketView(String tenantId, String ticketId) {
        return jdbc.query("""
                SELECT t.*, v.patient_id FROM cln_queue_ticket t
                JOIN cln_visit v ON v.id = t.visit_id AND v.tenant_id = t.tenant_id
                WHERE t.tenant_id = ? AND t.id = ?
                """, this::mapTicketWithPatient, tenantId, ticketId).stream().findFirst()
                .orElseThrow(ClnErrors::visitNotFound);
    }

    private QueueTicketView mapTicketWithPatient(ResultSet rs, int index)
            throws SQLException {
        Timestamp calledAt = rs.getTimestamp("called_at");
        int waitingMinutes = calledAt == null ? 0
                : (int) Math.max(0, (System.currentTimeMillis() - calledAt.getTime()) / 60000);
        return new QueueTicketView(rs.getString("id"), rs.getString("visit_id"),
                rs.getString("queue_no"), rs.getString("patient_id"), rs.getInt("priority"),
                rs.getString("status"), rs.getInt("call_count"), ClnSupport.iso(calledAt),
                waitingMinutes);
    }

    private TriageView mapTriage(ResultSet rs, int index) throws SQLException {
        return new TriageView(rs.getString("id"), rs.getString("visit_id"),
                rs.getBigDecimal("temperature"), rs.getObject("pulse") == null ? null
                : rs.getInt("pulse"), rs.getObject("respiration") == null ? null
                : rs.getInt("respiration"), rs.getObject("systolic") == null ? null
                : rs.getInt("systolic"), rs.getObject("diastolic") == null ? null
                : rs.getInt("diastolic"), rs.getBigDecimal("height"),
                rs.getBigDecimal("weight"), rs.getObject("pain_score") == null ? null
                : rs.getInt("pain_score"), rs.getString("triage_level"),
                rs.getString("override_reason"), rs.getString("nurse_id"),
                ClnSupport.iso(rs.getTimestamp("recorded_at")));
    }

    private void validateVitals(TriageRequest request) {
        if (request.temperature() != null && outOfRange(request.temperature(),
                new BigDecimal("30"), new BigDecimal("45"))) {
            throw ClnErrors.visitParamInvalid("体温超出合理范围（30-45℃）");
        }
        if (request.pulse() != null && (request.pulse() < 0 || request.pulse() > 300)) {
            throw ClnErrors.visitParamInvalid("脉搏超出合理范围（0-300）");
        }
        if (request.respiration() != null && (request.respiration() < 0 || request.respiration() > 100)) {
            throw ClnErrors.visitParamInvalid("呼吸超出合理范围（0-100）");
        }
        if (request.systolic() != null && (request.systolic() < 40 || request.systolic() > 300)) {
            throw ClnErrors.visitParamInvalid("收缩压超出合理范围（40-300）");
        }
        if (request.diastolic() != null && (request.diastolic() < 20 || request.diastolic() > 200)) {
            throw ClnErrors.visitParamInvalid("舒张压超出合理范围（20-200）");
        }
        if (request.height() != null && outOfRange(request.height(),
                new BigDecimal("30"), new BigDecimal("250"))) {
            throw ClnErrors.visitParamInvalid("身高超出合理范围（30-250cm）");
        }
        if (request.weight() != null && outOfRange(request.weight(),
                new BigDecimal("0.5"), new BigDecimal("500"))) {
            throw ClnErrors.visitParamInvalid("体重超出合理范围（0.5-500kg）");
        }
        if (request.painScore() != null && (request.painScore() < 0 || request.painScore() > 10)) {
            throw ClnErrors.visitParamInvalid("疼痛评分取值范围为 0-10");
        }
    }

    private boolean outOfRange(BigDecimal value, BigDecimal min, BigDecimal max) {
        return value.compareTo(min) < 0 || value.compareTo(max) > 0;
    }

    private int countOrders(String tenantId, String visitId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM cln_order WHERE tenant_id = ? AND visit_id = ?
                  AND status <> 'CANCELLED'
                """, Integer.class, tenantId, visitId);
        return count == null ? 0 : count;
    }

    private void publish(String topic, Map<String, Object> payload) {
        eventPublisher.publish(topic, topic, payload);
    }
}

package com.fenglin.cloud.edu.service;

import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.AdmissionDtos;
import com.fenglin.cloud.edu.dto.StudentDtos;
import com.fenglin.cloud.edu.dto.StudentDtos.GraduationRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentImportRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.StudentUpdateRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.TermRegisterBatchRequest;
import com.fenglin.cloud.edu.dto.StudentDtos.TermRegisterRequest;
import com.fenglin.cloud.edu.event.EduTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;

/**
 * 学籍与异动（EDU-V02）：学生档案、学期学籍快照、学期注册、异动审批与生效、毕业审核、学籍统计。
 *
 * <p>异动生效幂等：以 {@code UPDATE ... WHERE approval_status='APPROVED'} 抢占生效权，
 * 只有抢到的线程/定时任务实例会改写学生状态并投递一次 {@code status_changed} 事件。</p>
 */
@Service
public class StudentService {

    private final JdbcTemplate jdbc;
    private final EduCrypto crypto;
    private final EduSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;
    private final int importMaxRows;
    private final String registerFeeGate;

    StudentService(JdbcTemplate jdbc, EduCrypto crypto, EduSequence sequence,
                   DomainEventPublisher eventPublisher, TransactionTemplate transactionTemplate,
                   @Value("${fl.edu.student.import-max-rows:5000}") int importMaxRows,
                   @Value("${fl.edu.student.register-fee-gate:ARREARS_OVER_30_DAYS}")
                   String registerFeeGate) {
        this.jdbc = jdbc;
        this.crypto = crypto;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.transactionTemplate = transactionTemplate;
        this.importMaxRows = importMaxRows;
        this.registerFeeGate = registerFeeGate;
    }

    // ---------------------------------------------------------------- 建档

    /**
     * 报到注册建档（EDU-V03 报到单调用）：同报名重复调用返回原学籍，不重复建档。
     */
    @Transactional
    public Map<String, Object> createFromAdmission(StudentRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request.applicationId() != null) {
            Map<String, Object> existing = EduRows.one(jdbc,
                    "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                            + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                            + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                            + "enrollment_date, expected_graduation_date, actual_graduation_date, status, "
                            + "fee_status, application_id, offer_id, enrollment_id, external_ref, remark, "
                            + "active_token, version, created_by, created_at, "
                            + "updated_at FROM edu_student WHERE tenant_id = ? AND application_id = ?",
                    tenantId, request.applicationId());
            if (existing != null) {
                return studentCreatedView(existing, true);
            }
        }
        return doCreate(tenantId, request);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> create(StudentRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        if (request.applicationId() != null) {
            Map<String, Object> existing = EduRows.one(jdbc,
                    "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                            + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                            + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                            + "enrollment_date, expected_graduation_date, actual_graduation_date, status, "
                            + "fee_status, application_id, offer_id, enrollment_id, external_ref, remark, "
                            + "active_token, version, created_by, created_at, "
                            + "updated_at FROM edu_student WHERE tenant_id = ? AND application_id = ?",
                    tenantId, request.applicationId());
            if (existing != null) {
                return studentCreatedView(existing, true);
            }
        }
        return doCreate(tenantId, request);
    }

    private Map<String, Object> doCreate(String tenantId, StudentRequest request) {
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        String name = EduSupport.requireText(request.name(), "name");
        String idCard = EduSupport.requireText(request.idCard(), "idCard");
        if (!idCard.matches("\\d{17}[\\dXx]")) {
            throw EduErrors.studentParam("证件号格式非法");
        }
        String gender = EduSupport.enumValue(request.gender(), EduSupport.GENDERS, "gender", null);
        LocalDate birthDate = EduSupport.requireDate(request.birthDate(), "birthDate");
        String phone = EduSupport.requireText(request.phone(), "phone");
        String campusId = EduSupport.requireText(request.campusId(), "campusId");
        EduSupport.assertCampus(campusId, "FL220411");
        String departmentId = EduSupport.requireText(request.departmentId(), "departmentId");
        String majorCode = EduSupport.requireText(request.majorCode(), "majorCode");
        String level = EduSupport.enumValue(request.level(), EduSupport.LEVELS, "level", null);
        String studyForm = EduSupport.enumValue(request.studyForm(), EduSupport.STUDY_FORMS,
                "studyForm", "FULL_TIME");
        LocalDate enrollmentDate = EduSupport.requireDate(request.enrollmentDate(), "enrollmentDate");
        LocalDate expectedGraduation = EduSupport.date(request.expectedGraduationDate(),
                "expectedGraduationDate", enrollmentDate.plusYears(defaultProgramYears(level)));
        if (!expectedGraduation.isAfter(enrollmentDate)) {
            throw EduErrors.studentParam("预计毕业日期必须晚于入学日期");
        }
        String grade = EduSupport.trimToNull(request.grade()) != null
                ? EduSupport.requireText(request.grade(), "grade")
                : String.valueOf(enrollmentDate.getYear());
        if (!grade.matches("\\d{4}")) {
            throw EduErrors.studentParam("grade 必须为 4 位年份");
        }
        String idCardHash = crypto.blindIndex(idCard);
        Map<String, Object> duplicated = EduRows.one(jdbc, """
                SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash,
                       phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, campus_id,
                       department_id, major_code, major_name, class_id, grade, level, study_form, enrollment_date,
                       expected_graduation_date, actual_graduation_date, status, fee_status, application_id,
                       offer_id, enrollment_id, external_ref, remark, active_token, version, created_by, created_at,
                       updated_at FROM edu_student WHERE tenant_id = ? AND id_card_hash = ? AND level = ?
                  AND active_token = 'Y'
                """, tenantId, idCardHash, level);
        if (duplicated != null) {
            throw EduErrors.studentDuplicate(EduRows.str(duplicated, "student_no"));
        }
        Timestamp now = EduSupport.now();
        String studentId = EduSupport.id("stu");
        String studentNo = enrollmentDate.getYear() + normalizeCode(majorCode)
                + sequence.nextPlain("student-no");
        try {
            jdbc.update("""
                    INSERT INTO edu_student (id, tenant_id, student_no, name, gender, birth_date,
                        id_card_encrypted, id_card_hash, phone_encrypted, phone_hash,
                        guardian_name_encrypted, guardian_phone_encrypted, campus_id, department_id,
                        major_code, major_name, class_id, grade, level, study_form, enrollment_date,
                        expected_graduation_date, status, fee_status, application_id, offer_id,
                        enrollment_id, external_ref, remark, active_token, version, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        'ENROLLED', 'CLEAR', ?, ?, ?, ?, ?, 'Y', 0, ?, ?, ?)
                    """, studentId, tenantId, studentNo, name, gender,
                    Date.valueOf(birthDate), crypto.encrypt(idCard), idCardHash,
                    crypto.encrypt(phone), crypto.blindIndex(phone),
                    crypto.encrypt(EduSupport.trimToNull(request.guardianName())),
                    crypto.encrypt(EduSupport.trimToNull(request.guardianPhone())), campusId,
                    departmentId, majorCode, EduSupport.trimToNull(request.majorName()),
                    EduSupport.trimToNull(request.classId()), grade, level, studyForm,
                    Date.valueOf(enrollmentDate),
                    Date.valueOf(expectedGraduation), request.applicationId(),
                    request.offerId(), request.enrollmentId(),
                    EduSupport.trimToNull(request.sourceType()), EduSupport.trimToNull(request.remark()),
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            Map<String, Object> existing = EduRows.one(jdbc, """
                    SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash,
                           phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, campus_id,
                           department_id, major_code, major_name, class_id, grade, level, study_form,
                           enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status,
                           application_id, offer_id, enrollment_id, external_ref, remark, active_token, version,
                           created_by, created_at,
                           updated_at FROM edu_student WHERE tenant_id = ? AND id_card_hash = ? AND level = ?
                      AND active_token = 'Y'
                    """, tenantId, idCardHash, level);
            if (existing != null) {
                throw EduErrors.studentDuplicate(EduRows.str(existing, "student_no"));
            }
            throw EduErrors.studentConcurrency();
        }
        String firstTerm = EduSupport.termOf(enrollmentDate);
        upsertSnapshot(tenantId, studentId, firstTerm, "ENROLLED", "REGISTERED", "CLEAR",
                "ADMISSION", now);
        Map<String, Object> row = requireStudent(tenantId, studentId);
        indexStudent(row);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", studentId);
        payload.put("studentNo", studentNo);
        payload.put("campusId", campusId);
        payload.put("majorCode", majorCode);
        payload.put("grade", grade);
        payload.put("level", level);
        payload.put("term", firstTerm);
        payload.put("sourceType", "ADMISSION");
        payload.put("revision", 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.STUDENT_REGISTERED, EduTopics.STUDENT_REGISTERED, payload);
        return studentCreatedView(row, false);
    }

    public Map<String, Object> list(String campusId, String departmentId, String majorCode,
                                    String grade, String classId, String status, String keyword,
                                    String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (majorCode != null && !majorCode.isBlank()) {
            where.append(" AND major_code = ?");
            args.add(majorCode.trim());
        }
        if (grade != null && !grade.isBlank()) {
            where.append(" AND grade = ?");
            args.add(grade.trim());
        }
        if (classId != null && !classId.isBlank()) {
            where.append(" AND class_id = ?");
            args.add(classId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.STUDENT_STATUSES, "status", null));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (name LIKE ? OR student_no LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_student" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                        + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                        + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                        + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                        + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_student" + where + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(row -> studentView(row, false)).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 获取相关数据，入参依次为学生标识。
     *
     * @param studentId 学生标识
     *
     * @return 相关数据
     */
    public Map<String, Object> get(String studentId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireStudent(tenantId, studentId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220411");
        return studentView(row, true);
    }

    @Transactional
    public Map<String, Object> update(String studentId, StudentUpdateRequest request,
                                      Integer ifMatchVersion) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireStudent(tenantId, studentId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220411");
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        int version = request.version() != null ? request.version()
                : ifMatchVersion != null ? ifMatchVersion : EduRows.intOr(row, "version", 0);
        if (version != EduRows.intOr(row, "version", 0)) {
            throw EduErrors.studentVersion();
        }
        boolean sensitive = request.name() != null || request.idCard() != null;
        if (sensitive && !EduSupport.hasPermission("edu:student:status")) {
            throw EduErrors.studentForbidden();
        }
        String name = request.name() == null ? EduRows.str(row, "name")
                : EduSupport.requireText(request.name(), "name");
        String idCard = request.idCard() == null
                ? crypto.decrypt(EduRows.str(row, "id_card_encrypted"))
                : EduSupport.requireText(request.idCard(), "idCard");
        if (!idCard.matches("\\d{17}[\\dXx]")) {
            throw EduErrors.studentParam("证件号格式非法");
        }
        String phone = request.phone() == null ? EduRows.str(row, "phone_encrypted")
                : crypto.encrypt(request.phone());
        String phoneHash = request.phone() == null ? EduRows.str(row, "phone_hash")
                : crypto.blindIndex(request.phone());
        String classId = request.classId() == null ? EduRows.str(row, "class_id")
                : EduSupport.trimToNull(request.classId());
        String majorCode = request.majorCode() == null ? EduRows.str(row, "major_code")
                : EduSupport.requireText(request.majorCode(), "majorCode");
        LocalDate expectedGraduation = request.expectedGraduationDate() == null
                ? EduRows.date(row, "expected_graduation_date")
                : EduSupport.requireDate(request.expectedGraduationDate(), "expectedGraduationDate");
        String idCardHash = crypto.blindIndex(idCard);
        try {
            int updated = jdbc.update("""
                    UPDATE edu_student SET name = ?, id_card_encrypted = ?, id_card_hash = ?,
                        phone_encrypted = ?, phone_hash = ?, class_id = ?, major_code = ?,
                        expected_graduation_date = ?, remark = COALESCE(?, remark),
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND version = ?
                    """, name, crypto.encrypt(idCard), idCardHash, phone, phoneHash, classId,
                    majorCode, Date.valueOf(expectedGraduation),
                    request.remark() == null ? null : EduSupport.trimToNull(request.remark()),
                    EduSupport.now(), tenantId, studentId, version);
            if (updated == 0) {
                throw EduErrors.studentVersion();
            }
        } catch (DuplicateKeyException ex) {
            throw EduErrors.studentDuplicate("同证件同层次");
        }
        Map<String, Object> updatedRow = requireStudent(tenantId, studentId);
        indexStudent(updatedRow);
        return studentView(updatedRow, true);
    }

    // ---------------------------------------------------------------- 学期注册

    @Transactional
    public Map<String, Object> registerTerm(String studentId, TermRegisterRequest request,
                                            boolean ignoreFeeGate) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> student = requireStudent(tenantId, studentId);
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        String status = EduRows.str(student, "status");
        if (!"ENROLLED".equals(status)) {
            throw EduErrors.studentStatusNotAllowed("学籍状态 " + status + " 不允许学期注册");
        }
        if (!ignoreFeeGate && gateEnabled()
                && "ARREARS".equals(EduRows.str(student, "fee_status"))) {
            throw EduErrors.studentPrecondition("欠费未清，注册被拦截（特批需 ignoreFeeGate）");
        }
        Timestamp now = EduSupport.now();
        Map<String, Object> snapshot = EduRows.one(jdbc,
                "SELECT id, tenant_id, student_id, term, school_year, campus_id, grade, major_code, class_id, "
                        + "status, registration_status, registered_at, registered_by, fee_status, source, version, "
                        + "created_at, "
                        + "updated_at FROM edu_student_status WHERE tenant_id = ? AND student_id = ? AND term = ?",
                tenantId, studentId, term);
        if (snapshot != null && "REGISTERED".equals(EduRows.str(snapshot, "registration_status"))) {
            return statusSnapshotView(snapshot);
        }
        upsertSnapshot(tenantId, studentId, term, status, "REGISTERED",
                EduRows.str(student, "fee_status"), "MANUAL", now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", studentId);
        payload.put("studentNo", EduRows.str(student, "student_no"));
        payload.put("campusId", EduRows.str(student, "campus_id"));
        payload.put("term", term);
        payload.put("registrationStatus", "REGISTERED");
        payload.put("ignoredFeeGate", ignoreFeeGate);
        payload.put("revision", EduRows.intOr(student, "version", 0) + 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.STUDENT_TERM_REGISTERED, EduTopics.STUDENT_TERM_REGISTERED,
                payload);
        return statusSnapshotView(EduRows.one(jdbc,
                "SELECT id, tenant_id, student_id, term, school_year, campus_id, grade, major_code, class_id, "
                        + "status, registration_status, registered_at, registered_by, fee_status, source, version, "
                        + "created_at, "
                        + "updated_at FROM edu_student_status WHERE tenant_id = ? AND student_id = ? AND term = ?",
                tenantId, studentId, term));
    }

    /**
     * 登记批次，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次
     */
    public Map<String, Object> registerTermBatch(TermRegisterBatchRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null || request.term() == null || request.term().isBlank()) {
            throw EduErrors.studentParam("term 不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        boolean ignoreFeeGate = Boolean.TRUE.equals(request.ignoreFeeGate());
        if (ignoreFeeGate && !EduSupport.hasPermission("edu:student:status")) {
            throw EduErrors.studentForbidden();
        }
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ? AND status = 'ENROLLED'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (request.campusIds() != null && !request.campusIds().isEmpty()) {
            appendIn(where, args, "campus_id", request.campusIds());
        }
        if (request.grades() != null && !request.grades().isEmpty()) {
            appendIn(where, args, "grade", request.grades());
        }
        if (request.majorCodes() != null && !request.majorCodes().isEmpty()) {
            appendIn(where, args, "major_code", request.majorCodes());
        }
        if (request.classIds() != null && !request.classIds().isEmpty()) {
            appendIn(where, args, "class_id", request.classIds());
        }
        if (request.studentIds() != null && !request.studentIds().isEmpty()) {
            appendIn(where, args, "id", request.studentIds());
        }
        appendCampusScope(where, args);
        List<Map<String, Object>> students = EduRows.query(jdbc,
                "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                        + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                        + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                        + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                        + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, "
                        + "created_by, created_at, updated_at FROM edu_student" + where, args.toArray());
        int total = request.studentIds() != null && !request.studentIds().isEmpty()
                ? request.studentIds().size() : students.size();
        if (total > importMaxRows) {
            throw EduErrors.studentCapacity("单批注册不得超过 " + importMaxRows + " 人");
        }
        int succeeded = 0;
        int failed = 0;
        List<Map<String, Object>> failures = new ArrayList<>();
        for (Map<String, Object> student : students) {
            String studentId = EduRows.str(student, "id");
            try {
                transactionTemplate.executeWithoutResult(status ->
                        registerTerm(studentId, new TermRegisterRequest(term, request.remark()),
                                ignoreFeeGate));
                succeeded++;
            } catch (ApiException ex) {
                failed++;
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("studentId", studentId);
                failure.put("code", ex.getCode());
                failure.put("reason", ex.getMessage());
                failures.add(failure);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchNo", "RG" + sequence.nextPlain("term-register-batch"));
        result.put("term", term);
        result.put("total", students.size());
        result.put("succeeded", succeeded);
        result.put("failed", failed);
        result.put("failures", failures);
        return result;
    }

    // ---------------------------------------------------------------- 异动

    @Transactional
    public Map<String, Object> createStatusChange(String studentId,
                                                  StudentDtos.StatusChangeRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> student = requireStudent(tenantId, studentId);
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        String changeType = EduSupport.enumValue(request.changeType(), EduSupport.CHANGE_TYPES,
                "changeType", null);
        String current = EduRows.str(student, "status");
        if (EduSupport.TERMINAL_STUDENT_STATUSES.contains(current)) {
            throw EduErrors.studentStatusNotAllowed("学籍已是终态 " + current + "，不允许发起异动");
        }
        LocalDate effectiveDate = EduSupport.requireDate(request.effectiveDate(), "effectiveDate");
        LocalDate enrollmentDate = EduRows.date(student, "enrollment_date");
        if (effectiveDate.isBefore(enrollmentDate)) {
            throw EduErrors.studentParam("生效日期不得早于入学日期");
        }
        String term = request.term() == null ? EduSupport.termOf(effectiveDate)
                : EduSupport.term(request.term(), "term");
        String reason = EduSupport.requireText(request.reason(), "reason");
        String toStatus;
        String toMajor = null;
        String toDepartment = null;
        String toClass = null;
        String suspendReason = null;
        String withdrawReason = null;
        String extendToTerm = null;
        LocalDate expectedResume = EduSupport.date(request.expectedResumeDate(),
                "expectedResumeDate", null);
        switch (changeType) {
            case "MAJOR_TRANSFER" -> {
                requireStatus(current, "ENROLLED", changeType);
                toMajor = EduSupport.requireText(request.toMajor(), "toMajor");
                toDepartment = EduSupport.trimToNull(request.toDepartmentId());
                toStatus = "ENROLLED";
            }
            case "CLASS_ADJUST" -> {
                requireStatus(current, "ENROLLED", changeType);
                toClass = EduSupport.requireText(request.toClassId(), "toClassId");
                toStatus = "ENROLLED";
            }
            case "SUSPEND" -> {
                requireStatus(current, "ENROLLED", changeType);
                suspendReason = EduSupport.requireText(request.suspendReason(), "suspendReason");
                toStatus = "SUSPENDED";
            }
            case "RESUME" -> {
                requireStatus(current, "SUSPENDED", changeType);
                toStatus = "ENROLLED";
            }
            case "WITHDRAW" -> {
                requireStatus(current, "ENROLLED", "SUSPENDED", changeType);
                withdrawReason = EduSupport.enumValue(request.withdrawReason(),
                        EduSupport.WITHDRAW_REASONS, "withdrawReason", null);
                toStatus = "WITHDRAWN";
            }
            case "EXTEND" -> {
                requireStatus(current, "ENROLLED", changeType);
                extendToTerm = EduSupport.term(request.extendToTerm(), "extendToTerm");
                toStatus = "ENROLLED";
            }
            case "TRANSFER_IN" -> {
                requireStatus(current, "PRE_ENROLLED", changeType);
                toStatus = "ENROLLED";
            }
            case "TRANSFER_OUT" -> {
                requireStatus(current, "ENROLLED", "SUSPENDED", changeType);
                toStatus = "WITHDRAWN";
            }
            case "STATUS_CORRECT" -> {
                toStatus = EduSupport.enumValue(request.toStatus(), EduSupport.STUDENT_STATUSES,
                        "toStatus", null);
                if (EduSupport.TERMINAL_STUDENT_STATUSES.contains(toStatus)) {
                    throw EduErrors.studentParam("学籍更正不得直接置为终态，请走退学/毕业流程");
                }
            }
            default -> throw EduErrors.studentParam("不支持的异动类型：" + changeType);
        }
        if ("EXTEND".equals(changeType)) {
            EduSupport.term(request.extendToTerm(), "extendToTerm");
        }        Map<String, Object> conflict = EduRows.one(jdbc, """
                SELECT id FROM edu_status_change WHERE tenant_id = ? AND student_id = ?
                  AND effective_date = ? AND active_token = 'Y'
                """, tenantId, studentId, Date.valueOf(effectiveDate));
        if (conflict != null) {
            throw EduErrors.statusChangeConflict();
        }
        String changeId = EduSupport.id("stc");
        String changeNo = sequence.next("student-status-change", "STC");
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_status_change (id, tenant_id, change_no, student_id, change_type,
                        apply_date, effective_date, term, from_status, to_status, from_major, to_major,
                        from_class_id, to_class_id, from_department_id, to_department_id,
                        suspend_reason, expected_resume_date, withdraw_reason, extend_to_term, reason,
                        attachments, approval_status, version, created_by, created_at, updated_at,
                        active_token)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        'PENDING', 0, ?, ?, ?, 'Y')
                    """, changeId, tenantId, changeNo, studentId, changeType,
                    Date.valueOf(EduSupport.today()), Date.valueOf(effectiveDate),
                    term, current, toStatus, EduRows.str(student, "major_code"), toMajor,
                    EduRows.str(student, "class_id"), toClass, EduRows.str(student, "department_id"),
                    toDepartment, suspendReason,
                    expectedResume == null ? null : Date.valueOf(expectedResume),
                    withdrawReason, extendToTerm, reason, attachmentsJson(request.attachments()),
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.statusChangeConflict();
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("changeId", changeId);
        payload.put("changeNo", changeNo);
        payload.put("studentId", studentId);
        payload.put("changeType", changeType);
        payload.put("effectiveDate", effectiveDate.toString());
        payload.put("requestedAt", now.toInstant().toString());
        payload.put("revision", 1);
        payload.put("effectiveAt", effectiveDate.toString());
        eventPublisher.publish(EduTopics.STUDENT_STATUS_CHANGE_REQUESTED,
                EduTopics.STUDENT_STATUS_CHANGE_REQUESTED, payload);
        return statusChangeView(requireStatusChange(tenantId, changeId), 0);
    }

    public Map<String, Object> listStatusChanges(String studentId, String status, String page,
                                                 String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (studentId != null && !studentId.isBlank()) {
            where.append(" AND student_id = ?");
            args.add(studentId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND approval_status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.APPROVAL_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_status_change" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, change_no, student_id, change_type, apply_date, effective_date, term, "
                        + "from_status, to_status, from_major, to_major, from_class_id, to_class_id, "
                        + "from_department_id, to_department_id, suspend_reason, expected_resume_date, "
                        + "withdraw_reason, extend_to_term, reason, attachments, approval_status, approver_id, "
                        + "approver_name, approved_at, approval_chain, effective_at, diff_json, active_token, "
                        + "version, created_by, created_at, updated_at FROM edu_status_change" + where
                        + " ORDER BY created_at DESC LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(row -> statusChangeView(row, 1)).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 审批通过相关数据，入参依次为changeId 入参、decision 入参、说明。
     *
     * @param changeId changeId 入参
     *
     * @param decision decision 入参
     *
     * @param comment 说明
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> approveStatusChange(String changeId, String decision, String comment) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> change = requireStatusChange(tenantId, changeId);
        Map<String, Object> student = requireStudent(tenantId, EduRows.str(change, "student_id"));
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if (!"PENDING".equals(EduRows.str(change, "approval_status"))) {
            throw EduErrors.studentStatusNotAllowed("异动单状态 " + EduRows.str(change,
                    "approval_status") + " 不允许审批");
        }
        String normalized = EduSupport.enumValue(decision, Set.of("APPROVE", "REJECT",
                "APPROVED", "REJECTED"), "decision", null);
        boolean approve = normalized.startsWith("APPROVE");
        Timestamp now = EduSupport.now();
        String node = "{\"approverId\":\"" + EduSupport.operatorId() + "\",\"approverName\":\""
                + EduSupport.operatorName() + "\",\"decision\":\"" + (approve ? "APPROVE" : "REJECT")
                + "\",\"comment\":\"" + (comment == null ? "" : comment.replace("\"", "'"))
                + "\",\"at\":\"" + now.toInstant() + "\"}";
        int updated = jdbc.update("""
                UPDATE edu_status_change SET approval_status = ?, approver_id = ?,
                    approver_name = ?, approved_at = ?, approval_chain = ?, active_token = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND approval_status = 'PENDING'
                """, approve ? "APPROVED" : "REJECTED", EduSupport.operatorId(),
                EduSupport.operatorName(), now, node, approve ? "Y" : null, now, tenantId, changeId);
        if (updated == 0) {
            throw EduErrors.studentVersion();
        }
        if (!approve) {
            return statusChangeView(requireStatusChange(tenantId, changeId), 2);
        }
        LocalDate effectiveDate = EduRows.date(change, "effective_date");
        if (!effectiveDate.isAfter(EduSupport.today())) {
            applyStatusChange(tenantId, changeId);
        }
        return statusChangeView(requireStatusChange(tenantId, changeId), 2);
    }

    /**
     * 取消相关数据，入参依次为changeId 入参、变更原因。
     *
     * @param changeId changeId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> cancelStatusChange(String changeId, String reason) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> change = requireStatusChange(tenantId, changeId);
        int updated = jdbc.update("""
                UPDATE edu_status_change SET approval_status = 'CANCELLED', active_token = NULL,
                    diff_json = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND approval_status IN ('PENDING','APPROVED')
                """, reason, EduSupport.now(), tenantId, changeId);
        if (updated == 0) {
            throw EduErrors.studentStatusNotAllowed("异动单状态 " + EduRows.str(change,
                    "approval_status") + " 不允许撤销");
        }
        return statusChangeView(requireStatusChange(tenantId, changeId), 2);
    }

    /**
     * 未来生效异动到点生效：按学生逐个抢占 {@code APPROVED -> EFFECTIVE}，保证只生效一次。
     */
    @Transactional
    public int applyDueStatusChanges(String tenantId) {
        List<Map<String, Object>> due = EduRows.query(jdbc, """
                SELECT id FROM edu_status_change WHERE tenant_id = ? AND approval_status = 'APPROVED'
                  AND effective_date <= ?
                """, tenantId, Date.valueOf(EduSupport.today()));
        int applied = 0;
        for (Map<String, Object> row : due) {
            if (applyStatusChange(tenantId, EduRows.str(row, "id"))) {
                applied++;
            }
        }
        return applied;
    }

    private boolean applyStatusChange(String tenantId, String changeId) {
        Map<String, Object> change = requireStatusChange(tenantId, changeId);
        int claimed = jdbc.update("""
                UPDATE edu_status_change SET approval_status = 'EFFECTIVE', effective_at = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND approval_status = 'APPROVED'
                """, EduSupport.now(), EduSupport.now(), tenantId, changeId);
        if (claimed == 0) {
            return false;
        }
        String studentId = EduRows.str(change, "student_id");
        Map<String, Object> student = requireStudent(tenantId, studentId);
        String changeType = EduRows.str(change, "change_type");
        String toStatus = EduRows.str(change, "to_status");
        Timestamp now = EduSupport.now();
        String newMajor = EduRows.str(student, "major_code");
        String newClass = EduRows.str(student, "class_id");
        String newDepartment = EduRows.str(student, "department_id");
        LocalDate newGraduation = EduRows.date(student, "expected_graduation_date");
        boolean release = false;
        switch (changeType) {
            case "MAJOR_TRANSFER" -> {
                newMajor = EduRows.str(change, "to_major");
                newDepartment = EduRows.str(change, "to_department_id") == null ? newDepartment
                        : EduRows.str(change, "to_department_id");
            }
            case "CLASS_ADJUST" -> newClass = EduRows.str(change, "to_class_id");
            case "EXTEND" -> {
                String extendToTerm = EduSupport.term(EduRows.str(change, "extend_to_term"),
                        "extendToTerm");
                newGraduation = EduSupport.termStartDate(extendToTerm).plusYears(1).minusDays(1);
            }
            case "SUSPEND" -> {
                LocalDate resume = EduRows.date(change, "expected_resume_date");
                if (resume != null) {
                    long months = Math.max(1, ChronoUnit.MONTHS.between(
                            EduRows.date(change, "effective_date"), resume));
                    newGraduation = newGraduation.plusMonths(months);
                }
            }
            case "WITHDRAW", "TRANSFER_OUT" -> release = true;
            default -> {
                // RESUME / TRANSFER_IN / STATUS_CORRECT 仅改状态
            }
        }
        jdbc.update("""
                UPDATE edu_student SET status = ?, major_code = ?, class_id = ?, department_id = ?,
                    expected_graduation_date = ?, actual_graduation_date = CASE WHEN ? = 'WITHDRAWN'
                        THEN ? ELSE actual_graduation_date END,
                    active_token = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, toStatus, newMajor, newClass, newDepartment,
                Date.valueOf(newGraduation), toStatus,
                Date.valueOf(EduSupport.today()), release ? null : "Y", now, tenantId,
                studentId);
        upsertSnapshot(tenantId, studentId, EduRows.str(change, "term"), toStatus,
                "SUSPENDED".equals(toStatus) ? "UNREGISTERED" : "REGISTERED",
                EduRows.str(student, "fee_status"), "STATUS_CHANGE", now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", studentId);
        payload.put("studentNo", EduRows.str(student, "student_no"));
        payload.put("changeId", changeId);
        payload.put("changeType", changeType);
        payload.put("fromStatus", EduRows.str(change, "from_status"));
        payload.put("toStatus", toStatus);
        payload.put("effectiveDate", EduRows.isoDate(change, "effective_date"));
        payload.put("campusId", EduRows.str(student, "campus_id"));
        payload.put("majorCode", newMajor);
        payload.put("classId", newClass);
        payload.put("revision", EduRows.intOr(change, "version", 0) + 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.STUDENT_STATUS_CHANGED, EduTopics.STUDENT_STATUS_CHANGED,
                payload);
        return true;
    }

    // ---------------------------------------------------------------- 毕业

    /**
     * 创建相关数据，入参依次为学生标识、请求体。
     *
     * @param studentId 学生标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createGraduation(String studentId, GraduationRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> student = requireStudent(tenantId, studentId);
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        String status = EduRows.str(student, "status");
        if (!"ENROLLED".equals(status)) {
            throw EduErrors.studentStatusNotAllowed("学籍状态 " + status + " 不允许办理毕业");
        }
        String term = EduSupport.term(request.term(), "term");
        Map<String, Object> existing = EduRows.one(jdbc, """
                SELECT id, tenant_id, student_id, term, graduation_type, audit_status, credits_ok, fee_ok,
                       discipline_ok, materials_ok, audit_detail, certificate_no, issued_at, issued_by, remark,
                       active_token, version, created_at,
                       updated_at FROM edu_graduation WHERE tenant_id = ? AND student_id = ?
                  AND active_token = 'Y'
                """, tenantId, studentId);
        if (existing != null) {
            return graduationView(existing, student);
        }
        String graduationType = EduSupport.enumValue(request.graduationType(),
                Set.of("NORMAL", "COMPLETION", "ASSOCIATE"), "graduationType", "NORMAL");
        boolean feeOk = "CLEAR".equals(EduRows.str(student, "fee_status"));
        boolean creditsOk = Boolean.TRUE.equals(request.creditsOk());
        boolean disciplineOk = true;
        boolean materialsOk = Boolean.TRUE.equals(request.manualMaterialsOk());
        boolean allOk = feeOk && creditsOk && disciplineOk && materialsOk;
        List<String> blocking = new ArrayList<>();
        if (!feeOk) {
            blocking.add("费用未结清，欠费金额待 FIN 出账确认");
        }
        if (!creditsOk) {
            blocking.add("学分未达标（未开通教务成绩单时需人工确认）");
        }
        if (!materialsOk) {
            blocking.add("毕业材料不齐全");
        }
        String graduationId = EduSupport.id("grd");
        jdbc.update("""
                INSERT INTO edu_graduation (id, tenant_id, student_id, term, graduation_type,
                    audit_status, credits_ok, fee_ok, discipline_ok, materials_ok, audit_detail,
                    remark, active_token, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, ?, ?, 'Y', 0, ?, ?)
                """, graduationId, tenantId, studentId, term, graduationType, creditsOk, feeOk,
                disciplineOk, materialsOk, EduSupport.jsonList(blocking),
                EduSupport.trimToNull(request.remark()), EduSupport.now(), EduSupport.now());
        Map<String, Object> view = graduationView(requireGraduation(tenantId, graduationId), student);
        view.put("blockingReasons", blocking);
        return view;
    }

    @Transactional
    public Map<String, Object> approveGraduation(String graduationId, String decision,
                                                 String comment) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireGraduation(tenantId, graduationId);
        Map<String, Object> student = requireStudent(tenantId, EduRows.str(row, "student_id"));
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if (!"PENDING".equals(EduRows.str(row, "audit_status"))) {
            throw EduErrors.studentStatusNotAllowed("毕业单状态 " + EduRows.str(row, "audit_status")
                    + " 不允许审核");
        }
        String normalized = EduSupport.enumValue(decision, Set.of("APPROVE", "REJECT",
                "APPROVED", "REJECTED"), "decision", null);
        boolean approve = normalized.startsWith("APPROVE");
        if (approve) {
            if (!EduRows.bool(row, "credits_ok") || !EduRows.bool(row, "fee_ok")
                    || !EduRows.bool(row, "discipline_ok") || !EduRows.bool(row, "materials_ok")) {
                throw EduErrors.studentPrecondition("毕业条件未满足，禁止审批通过");
            }
            jdbc.update("""
                    UPDATE edu_graduation SET audit_status = 'APPROVED', audit_detail = ?,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND audit_status = 'PENDING'
                    """, comment, EduSupport.now(), tenantId, graduationId);
        } else {
            jdbc.update("""
                    UPDATE edu_graduation SET audit_status = 'REJECTED', audit_detail = ?,
                        active_token = NULL, version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND audit_status = 'PENDING'
                    """, comment, EduSupport.now(), tenantId, graduationId);
        }
        return graduationView(requireGraduation(tenantId, graduationId), student);
    }

    /**
     * 处理相关数据，入参依次为graduationId 入参。
     *
     * @param graduationId graduationId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> issueGraduation(String graduationId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireGraduation(tenantId, graduationId);
        Map<String, Object> student = requireStudent(tenantId, EduRows.str(row, "student_id"));
        EduSupport.assertCampus(EduRows.str(student, "campus_id"), "FL220411");
        if ("ISSUED".equals(EduRows.str(row, "audit_status"))) {
            return graduationView(row, student);
        }
        if (!"APPROVED".equals(EduRows.str(row, "audit_status"))) {
            throw EduErrors.studentStatusNotAllowed("毕业单状态 " + EduRows.str(row, "audit_status")
                    + " 不允许制证");
        }
        String graduationType = EduRows.str(row, "graduation_type");
        String targetStatus = "COMPLETION".equals(graduationType) ? "COMPLETED" : "GRADUATED";
        LocalDate today = EduSupport.today();
        String certificateNo = "CERT" + today.getYear() + sequence.nextPlain("graduation-cert").substring(2);
        Timestamp now = EduSupport.now();
        jdbc.update("""
                UPDATE edu_graduation SET audit_status = 'ISSUED', certificate_no = ?, issued_at = ?,
                    issued_by = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND audit_status = 'APPROVED'
                """, certificateNo, now, EduSupport.operatorId(), now, tenantId, graduationId);
        jdbc.update("""
                UPDATE edu_student SET status = ?, actual_graduation_date = ?,
                    version = version + 1, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, targetStatus, Date.valueOf(today), now, tenantId,
                EduRows.str(row, "student_id"));
        upsertSnapshot(tenantId, EduRows.str(row, "student_id"), EduRows.str(row, "term"),
                targetStatus, "REGISTERED", EduRows.str(student, "fee_status"), "GRADUATION", now);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("studentId", EduRows.str(row, "student_id"));
        payload.put("studentNo", EduRows.str(student, "student_no"));
        payload.put("graduationId", graduationId);
        payload.put("certificateNo", certificateNo);
        payload.put("graduationType", graduationType);
        payload.put("graduatedAt", today.toString());
        payload.put("revision", EduRows.intOr(row, "version", 0) + 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.STUDENT_GRADUATED, EduTopics.STUDENT_GRADUATED, payload);
        return graduationView(requireGraduation(tenantId, graduationId), student);
    }

    @Transactional
    public Map<String, Object> approveGraduationByStudent(String studentId, String decision,
                                                          String comment) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireLatestGraduation(tenantId, studentId);
        return approveGraduation(EduRows.str(row, "id"), decision, comment);
    }

    /**
     * 处理学生，入参依次为学生标识。
     *
     * @param studentId 学生标识
     *
     * @return 学生
     */
    @Transactional
    public Map<String, Object> issueGraduationByStudent(String studentId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireLatestGraduation(tenantId, studentId);
        return issueGraduation(EduRows.str(row, "id"));
    }

    private Map<String, Object> requireLatestGraduation(String tenantId, String studentId) {
        Map<String, Object> row = EduRows.one(jdbc, """
                SELECT id, tenant_id, student_id, term, graduation_type, audit_status, credits_ok, fee_ok,
                       discipline_ok, materials_ok, audit_detail, certificate_no, issued_at, issued_by, remark,
                       active_token, version, created_at,
                       updated_at FROM edu_graduation WHERE tenant_id = ? AND student_id = ?
                ORDER BY created_at DESC LIMIT 1
                """, tenantId, studentId);
        if (row == null) {
            throw EduErrors.studentNotFound();
        }
        return row;
    }

    // ---------------------------------------------------------------- 统计与开放接口

    /**
     * 处理相关数据，入参依次为term 入参、campusId 入参。
     *
     * @param term term 入参
     *
     * @param campusId campusId 入参
     *
     * @return 相关数据
     */
    public Map<String, Object> statistics(String term, String campusId) {
        String tenantId = EduSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        appendCampusScope(where, args);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("term", term);
        result.put("total", count("SELECT COUNT(*) FROM edu_student" + where, args));
        result.put("byStatus", group("status", "edu_student", where, args));
        result.put("byDepartment", group("department_id", "edu_student", where, args));
        result.put("byMajor", group("major_code", "edu_student", where, args));
        result.put("byGrade", group("grade", "edu_student", where, args));
        result.put("byClass", group("class_id", "edu_student", where, args));
        List<Object> snapshotArgs = new ArrayList<>(args);
        StringBuilder snapshotWhere = new StringBuilder(where);
        if (term != null && !term.isBlank()) {
            snapshotWhere.append(" AND term = ?");
            snapshotArgs.add(EduSupport.term(term, "term"));
        }
        result.put("registration", group("registration_status", "edu_student_status", snapshotWhere,
                snapshotArgs));
        return result;
    }

    /**
     * 开启相关数据，入参依次为学生。
     *
     * @param studentNoOrId 学生
     *
     * @return 相关数据
     */
    public Map<String, Object> openStatus(String studentNoOrId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> student = EduRows.one(jdbc, """
                SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash,
                       phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, campus_id,
                       department_id, major_code, major_name, class_id, grade, level, study_form, enrollment_date,
                       expected_graduation_date, actual_graduation_date, status, fee_status, application_id,
                       offer_id, enrollment_id, external_ref, remark, active_token, version, created_by, created_at,
                       updated_at FROM edu_student WHERE tenant_id = ? AND (id = ? OR student_no = ?)
                """, tenantId, studentNoOrId, studentNoOrId);
        if (student == null) {
            throw EduErrors.studentNotFound();
        }
        Map<String, Object> latest = EduRows.one(jdbc, """
                SELECT id, tenant_id, student_id, term, school_year, campus_id, grade, major_code, class_id, status,
                       registration_status, registered_at, registered_by, fee_status, source, version, created_at,
                       updated_at FROM edu_student_status WHERE tenant_id = ? AND student_id = ?
                ORDER BY term DESC LIMIT 1
                """, tenantId, EduRows.str(student, "id"));
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("studentNo", EduRows.str(student, "student_no"));
        view.put("nameMasked", EduSupport.maskName(EduRows.str(student, "name")));
        view.put("level", EduRows.str(student, "level"));
        view.put("majorCode", EduRows.str(student, "major_code"));
        view.put("grade", EduRows.str(student, "grade"));
        view.put("status", EduRows.str(student, "status"));
        view.put("term", latest == null ? null : EduRows.str(latest, "term"));
        view.put("registrationStatus", latest == null ? null
                : EduRows.str(latest, "registration_status"));
        return view;
    }

    // ---------------------------------------------------------------- 批量导入

    /**
     * 导入相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Map<String, Object> importStudents(StudentImportRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.studentParam("请求体不能为空");
        }
        if (request.rows() == null || request.rows().isEmpty()) {
            throw EduErrors.studentParam("rows 不能为空（MVP 以 JSON 行代替 Excel 解析，fileId 预留）");
        }
        if (request.rows().size() > importMaxRows) {
            throw EduErrors.studentCapacity("单次导入不得超过 " + importMaxRows + " 行");
        }
        boolean dryRun = Boolean.TRUE.equals(request.dryRun());
        int succeeded = 0;
        int failed = 0;
        List<Map<String, Object>> failures = new ArrayList<>();
        for (int i = 0; i < request.rows().size(); i++) {
            Map<String, Object> row = request.rows().get(i);
            int rowNo = i + 1;
            try {
                StudentRequest studentRequest = toStudentRequest(row, request.sourceType());
                if (dryRun) {
                    validateOnly(studentRequest);
                } else {
                    transactionTemplate.executeWithoutResult(status -> create(studentRequest));
                }
                succeeded++;
            } catch (ApiException ex) {
                failed++;
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("row", rowNo);
                failure.put("code", ex.getCode());
                failure.put("reason", ex.getMessage());
                failures.add(failure);
            }
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("batchNo", "IMP" + sequence.nextPlain("student-import"));
        result.put("total", request.rows().size());
        result.put("succeeded", succeeded);
        result.put("failed", failed);
        result.put("dryRun", dryRun);
        result.put("failures", failures);
        return result;
    }

    private void validateOnly(StudentRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request.idCard() == null || !request.idCard().matches("\\d{17}[\\dXx]")) {
            throw EduErrors.studentParam("证件号格式非法");
        }
        Map<String, Object> duplicated = EduRows.one(jdbc, """
                SELECT student_no FROM edu_student WHERE tenant_id = ? AND id_card_hash = ?
                  AND level = ? AND active_token = 'Y'
                """, tenantId, crypto.blindIndex(request.idCard()), request.level());
        if (duplicated != null) {
            throw EduErrors.studentDuplicate(EduRows.str(duplicated, "student_no"));
        }
    }

    private StudentRequest toStudentRequest(Map<String, Object> row, String defaultSource) {
        return new StudentRequest(null, null, null, text(row, "name"), text(row, "gender"),
                text(row, "birthDate"), text(row, "idCard"), text(row, "phone"),
                text(row, "guardianName"), text(row, "guardianPhone"), text(row, "campusId"),
                text(row, "departmentId"), text(row, "majorCode"), text(row, "majorName"),
                text(row, "classId"), text(row, "grade"), text(row, "level"), text(row, "studyForm"),
                text(row, "enrollmentDate"), text(row, "expectedGraduationDate"),
                text(row, "sourceType") == null ? defaultSource : text(row, "sourceType"),
                text(row, "remark"));
    }

    private static String text(Map<String, Object> row, String key) {
        Object value = row == null ? null : row.get(key);
        return value == null ? null : String.valueOf(value);
    }

    // ---------------------------------------------------------------- 供 FIN 事件消费

    /** 缴费/欠费投影：CLEAR / PARTIAL / ARREARS（FIN 事件驱动，不在 EDU 重复计算金额）。 */
    public void updateFeeStatus(String tenantId, String studentId, String feeStatus) {
        if (studentId == null || feeStatus == null) {
            return;
        }
        jdbc.update("""
                UPDATE edu_student SET fee_status = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, feeStatus, EduSupport.now(), tenantId, studentId);
        jdbc.update("""
                UPDATE edu_student_status SET fee_status = ?, updated_at = ?
                WHERE tenant_id = ? AND student_id = ?
                """, feeStatus, EduSupport.now(), tenantId, studentId);
    }

    /**
     * 查询学生，入参依次为租户标识、学生。
     *
     * @param tenantId 租户标识
     *
     * @param studentNo 学生
     *
     * @return 学生
     */
    public Map<String, Object> findByStudentNo(String tenantId, String studentNo) {
        return EduRows.one(jdbc, "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, "
                + "id_card_hash, phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, created_by, "
                + "created_at, updated_at FROM edu_student WHERE tenant_id = ? AND student_no = ?",
                tenantId, studentNo);
    }

    // ---------------------------------------------------------------- 内部

    Map<String, Object> requireStudent(String tenantId, String studentId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                        + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                        + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                        + "enrollment_date, expected_graduation_date, actual_graduation_date, status, fee_status, "
                        + "application_id, offer_id, enrollment_id, external_ref, remark, active_token, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_student WHERE tenant_id = ? AND id = ?", tenantId, studentId);
        if (row == null) {
            throw EduErrors.studentNotFound();
        }
        return row;
    }

    private Map<String, Object> requireStatusChange(String tenantId, String changeId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, change_no, student_id, change_type, apply_date, effective_date, term, "
                        + "from_status, to_status, from_major, to_major, from_class_id, to_class_id, "
                        + "from_department_id, to_department_id, suspend_reason, expected_resume_date, "
                        + "withdraw_reason, extend_to_term, reason, attachments, approval_status, approver_id, "
                        + "approver_name, approved_at, approval_chain, effective_at, diff_json, active_token, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM edu_status_change WHERE tenant_id = ? AND id = ?", tenantId, changeId);
        if (row == null) {
            throw EduErrors.studentNotFound();
        }
        return row;
    }

    private Map<String, Object> requireGraduation(String tenantId, String graduationId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, student_id, term, graduation_type, audit_status, credits_ok, fee_ok, "
                        + "discipline_ok, materials_ok, audit_detail, certificate_no, issued_at, issued_by, remark, "
                        + "active_token, version, created_at, "
                        + "updated_at FROM edu_graduation WHERE tenant_id = ? AND id = ?", tenantId, graduationId);
        if (row == null) {
            throw EduErrors.studentNotFound();
        }
        return row;
    }

    private void upsertSnapshot(String tenantId, String studentId, String term, String status,
                                String registrationStatus, String feeStatus, String source,
                                Timestamp now) {
        Map<String, Object> student = requireStudent(tenantId, studentId);
        int updated = jdbc.update("""
                UPDATE edu_student_status SET status = ?, registration_status = ?, fee_status = ?,
                    registered_at = CASE WHEN ? = 'REGISTERED' THEN ? ELSE registered_at END,
                    registered_by = CASE WHEN ? = 'REGISTERED' THEN ? ELSE registered_by END,
                    source = ?, grade = ?, major_code = ?, class_id = ?, campus_id = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND student_id = ? AND term = ?
                """, status, registrationStatus, feeStatus, registrationStatus, now,
                registrationStatus, EduSupport.operatorId(), source,
                EduRows.str(student, "grade"), EduRows.str(student, "major_code"),
                EduRows.str(student, "class_id"), EduRows.str(student, "campus_id"), now,
                tenantId, studentId, term);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO edu_student_status (id, tenant_id, student_id, term, school_year,
                        campus_id, grade, major_code, class_id, status, registration_status,
                        registered_at, registered_by, fee_status, source, version, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?)
                    """, EduSupport.id("ssn"), tenantId, studentId, term,
                    EduSupport.schoolYearOfTerm(term), EduRows.str(student, "campus_id"),
                    EduRows.str(student, "grade"), EduRows.str(student, "major_code"),
                    EduRows.str(student, "class_id"), status, registrationStatus,
                    "REGISTERED".equals(registrationStatus) ? now : null,
                    "REGISTERED".equals(registrationStatus) ? EduSupport.operatorId() : null,
                    feeStatus, source, now, now);
        }
    }

    private Map<String, Object> studentView(Map<String, Object> row, boolean detail) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("studentId", EduRows.str(row, "id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("name", EduRows.str(row, "name"));
        view.put("gender", EduRows.str(row, "gender"));
        view.put("birthDate", EduRows.isoDate(row, "birth_date"));
        view.put("idCardMasked", EduSupport.maskIdNo(
                crypto.decrypt(EduRows.str(row, "id_card_encrypted"))));
        view.put("phoneMasked", EduSupport.maskPhone(
                crypto.decrypt(EduRows.str(row, "phone_encrypted"))));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("majorName", EduRows.str(row, "major_name"));
        view.put("classId", EduRows.str(row, "class_id"));
        view.put("grade", EduRows.str(row, "grade"));
        view.put("level", EduRows.str(row, "level"));
        view.put("studyForm", EduRows.str(row, "study_form"));
        view.put("enrollmentDate", EduRows.isoDate(row, "enrollment_date"));
        view.put("expectedGraduationDate", EduRows.isoDate(row, "expected_graduation_date"));
        view.put("actualGraduationDate", EduRows.isoDate(row, "actual_graduation_date"));
        view.put("status", EduRows.str(row, "status"));
        view.put("feeStatus", EduRows.str(row, "fee_status"));
        view.put("version", EduRows.intOr(row, "version", 0));
        if (detail) {
            view.put("applicationId", EduRows.str(row, "application_id"));
            view.put("offerId", EduRows.str(row, "offer_id"));
            view.put("enrollmentId", EduRows.str(row, "enrollment_id"));
            view.put("remark", EduRows.str(row, "remark"));
            view.put("createdAt", EduRows.iso(row, "created_at"));
            view.put("updatedAt", EduRows.iso(row, "updated_at"));
            view.put("statusHistory", EduRows.query(jdbc, """
                    SELECT term, status, registration_status, registered_at, source
                    FROM edu_student_status WHERE tenant_id = ? AND student_id = ?
                    ORDER BY term
                    """, EduRows.str(row, "tenant_id"), EduRows.str(row, "id")).stream().map(item -> {
                Map<String, Object> snapshot = new LinkedHashMap<>();
                snapshot.put("term", EduRows.str(item, "term"));
                snapshot.put("status", EduRows.str(item, "status"));
                snapshot.put("registrationStatus", EduRows.str(item, "registration_status"));
                snapshot.put("registeredAt", EduRows.iso(item, "registered_at"));
                snapshot.put("source", EduRows.str(item, "source"));
                return snapshot;
            }).toList());
        }
        return view;
    }

    private Map<String, Object> studentCreatedView(Map<String, Object> row, boolean duplicated) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("studentId", EduRows.str(row, "id"));
        view.put("studentNo", EduRows.str(row, "student_no"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("classId", EduRows.str(row, "class_id"));
        view.put("grade", EduRows.str(row, "grade"));
        view.put("level", EduRows.str(row, "level"));
        view.put("status", EduRows.str(row, "status"));
        view.put("feeStatus", EduRows.str(row, "fee_status"));
        view.put("duplicated", duplicated);
        view.put("createdAt", EduRows.iso(row, "created_at"));
        return view;
    }

    private Map<String, Object> statusSnapshotView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("term", EduRows.str(row, "term"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("status", EduRows.str(row, "status"));
        view.put("registrationStatus", EduRows.str(row, "registration_status"));
        view.put("registeredAt", EduRows.iso(row, "registered_at"));
        view.put("feeStatus", EduRows.str(row, "fee_status"));
        return view;
    }

    private Map<String, Object> statusChangeView(Map<String, Object> row, int revisionOffset) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("changeId", EduRows.str(row, "id"));
        view.put("changeNo", EduRows.str(row, "change_no"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("changeType", EduRows.str(row, "change_type"));
        view.put("applyDate", EduRows.isoDate(row, "apply_date"));
        view.put("effectiveDate", EduRows.isoDate(row, "effective_date"));
        view.put("term", EduRows.str(row, "term"));
        view.put("fromStatus", EduRows.str(row, "from_status"));
        view.put("toStatus", EduRows.str(row, "to_status"));
        view.put("toMajor", EduRows.str(row, "to_major"));
        view.put("toClassId", EduRows.str(row, "to_class_id"));
        view.put("approvalStatus", EduRows.str(row, "approval_status"));
        view.put("approverName", EduRows.str(row, "approver_name"));
        view.put("approvedAt", EduRows.iso(row, "approved_at"));
        view.put("effectiveAt", EduRows.iso(row, "effective_at"));
        view.put("reason", EduRows.str(row, "reason"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    private Map<String, Object> graduationView(Map<String, Object> row,
                                               Map<String, Object> student) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("graduationId", EduRows.str(row, "id"));
        view.put("studentId", EduRows.str(row, "student_id"));
        view.put("studentNo", EduRows.str(student, "student_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("graduationType", EduRows.str(row, "graduation_type"));
        view.put("auditStatus", EduRows.str(row, "audit_status"));
        Map<String, Object> checks = new LinkedHashMap<>();
        checks.put("creditsOk", EduRows.bool(row, "credits_ok"));
        checks.put("feeOk", EduRows.bool(row, "fee_ok"));
        checks.put("disciplineOk", EduRows.bool(row, "discipline_ok"));
        checks.put("materialsOk", EduRows.bool(row, "materials_ok"));
        view.put("checks", checks);
        view.put("certificateNo", EduRows.str(row, "certificate_no"));
        view.put("issuedAt", EduRows.iso(row, "issued_at"));
        return view;
    }

    private String attachmentsJson(List<AdmissionDtos.Attachment> attachments) {
        if (attachments == null || attachments.isEmpty()) {
            return null;
        }
        return EduSupport.jsonList(attachments.stream().map(AdmissionDtos.Attachment::fileId)
                .filter(Objects::nonNull).toList());
    }

    private static void requireStatus(String current, String expected, String changeType) {
        if (!expected.equals(current)) {
            throw EduErrors.studentStatusNotAllowed(
                    "学籍状态 " + current + " 不允许发起 " + changeType + "（要求 " + expected + "）");
        }
    }

    private static void requireStatus(String current, String first, String second,
                                      String changeType) {
        if (!first.equals(current) && !second.equals(current)) {
            throw EduErrors.studentStatusNotAllowed(
                    "学籍状态 " + current + " 不允许发起 " + changeType);
        }
    }

    private static int defaultProgramYears(String level) {
        return switch (level) {
            case "SECONDARY_VOCATIONAL", "HIGHER_VOCATIONAL" -> 3;
            case "UNDERGRADUATE" -> 4;
            default -> 1;
        };
    }

    private static String normalizeCode(String majorCode) {
        String digits = majorCode.replaceAll("[^0-9A-Za-z]", "");
        if (digits.length() >= 6) {
            return digits.substring(0, 6);
        }
        return String.format("%-6s", digits).replace(' ', '0');
    }

    private boolean gateEnabled() {
        return registerFeeGate != null && !"NONE".equalsIgnoreCase(registerFeeGate);
    }

    private int count(String sql, List<Object> args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args.toArray());
        return value == null ? 0 : value;
    }

    private List<Map<String, Object>> group(String column, String table, StringBuilder where,
                                            List<Object> args) {
        String sql = "SELECT COALESCE(" + column + ", 'UNKNOWN') AS k, COUNT(*) AS c FROM " + table
                + where + " GROUP BY " + column + " ORDER BY c DESC";
        return EduRows.query(jdbc, sql, args.toArray()).stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("key", EduRows.str(row, "k"));
            item.put("count", EduRows.intOr(row, "c", 0));
            return item;
        }).toList();
    }

    private void appendIn(StringBuilder where, List<Object> args, String column,
                          List<String> values) {
        where.append(" AND ").append(column).append(" IN (")
                .append(String.join(",", Collections.nCopies(values.size(), "?")))
                .append(")");
        args.addAll(values);
    }

    private void appendCampusScope(StringBuilder where, List<Object> args) {
        if (EduSupport.campusScopeAll()) {
            return;
        }
        var campuses = EduSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND campus_id IN (")
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }

    /**
     * 统一搜索索引投影：学生姓名/学号/专业可检索，权限点 edu:student:read，单元 EDU-STU。
     * 证件号与手机号不进入索引，仅保留学号、专业与年级。
     */
    private void indexStudent(Map<String, Object> row) {
        String studentId = EduRows.str(row, "id");
        String studentNo = EduRows.str(row, "student_no");
        String name = EduRows.str(row, "name");
        String majorName = EduRows.str(row, "major_name");
        String summary = studentNo + (majorName == null ? "" : " · " + majorName);
        Map<String, Object> doc = SearchIndexEvents.document("edu.student", studentId, name,
                summary, "EDU-STU", "edu:student:read");
        SearchIndexEvents.with(doc, "body", "年级 " + EduRows.str(row, "grade")
                + " 层次 " + EduRows.str(row, "level")
                + " 院系 " + EduRows.str(row, "department_id"));
        SearchIndexEvents.with(doc, "ownerId", EduSupport.operatorId());
        SearchIndexEvents.with(doc, "orgId", EduRows.str(row, "campus_id"));
        SearchIndexEvents.with(doc, "orgPath", EduRows.str(row, "campus_id") == null ? null
                : "/" + EduRows.str(row, "campus_id"));
        SearchIndexEvents.with(doc, "status", EduRows.str(row, "status"));
        SearchIndexEvents.with(doc, "keywords",
                SearchIndexEvents.keywords(studentNo, name, majorName));
        SearchIndexEvents.with(doc, "url", "/apps/edu?tab=student-roster&id=" + studentId);
        doc.put("version", EduRows.intOr(row, "version", 0) + 1);
        doc.put("updatedAt", Instant.now().toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }
}

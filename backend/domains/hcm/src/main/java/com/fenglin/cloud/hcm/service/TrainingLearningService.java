package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.hcm.dao.HcmRepository;
import com.fenglin.cloud.hcm.dao.TrainingMapper;
import com.fenglin.cloud.hcm.dao.TrainingRepository;
import com.fenglin.cloud.hcm.dto.TrainingDtos.AttemptRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Attendance;
import com.fenglin.cloud.hcm.dto.TrainingDtos.AttendanceRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Certificate;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CertificatePage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CertificateRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ComplianceReport;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ComplianceRow;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Enrollment;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentApprovalRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.EnrollmentRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Exam;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ExamAttempt;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ExamRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.HourStat;
import com.fenglin.cloud.hcm.dto.TrainingDtos.HoursSummary;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Question;
import com.fenglin.cloud.hcm.dto.TrainingDtos.QuestionRequest;
import com.fenglin.cloud.hcm.dto.TrainingDtos.RecordPage;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingMeta;
import com.fenglin.cloud.hcm.event.TrainingTopics;

/**
 * 培训与学习：报名与审批、签到与学时、考试与题库、证书发放与到期提醒、
 * 培训档案与学时统计、合规培训完成率。
 */
@Service
public class TrainingLearningService {

    private static final BigDecimal MAX_ATTENDANCE_HOURS = BigDecimal.valueOf(24);

    private final TrainingRepository repository;
    private final TrainingAccess access;
    private final TrainingCatalogService catalogService;
    private final HcmLookup lookup;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public TrainingLearningService(TrainingRepository repository, TrainingAccess access,
                                   TrainingCatalogService catalogService, HcmLookup lookup,
                                   DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.access = access;
        this.catalogService = catalogService;
        this.lookup = lookup;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 报名与审批

    public EnrollmentPage enrollments(String sessionId, String employeeId, String status,
                                      String page, String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.ENROLLMENT_STATUSES,
                "status", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.EnrollmentRow> rows = repository.findEnrollments(tenantId,
                scope.level().name(), scope.departmentPath(), sessionId, resolvedEmployee,
                resolvedStatus, pageSize, offset);
        int total = repository.countEnrollments(tenantId, scope.level().name(),
                scope.departmentPath(), sessionId, resolvedEmployee, resolvedStatus);
        return new EnrollmentPage(rows.stream().map(TrainingMapper::enrollment).toList(), total,
                currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Enrollment enroll(EnrollmentRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String sessionId = HcmSupport.requireText(request.sessionId(), "培训班次");
        TrainingRepository.SessionRow session = requireSession(tenantId, sessionId);
        if (!"OPEN".equals(session.status())) {
            throw HcmSupport.conflict("仅开放报名的班次可报名");
        }
        String employeeId;
        if (scope.level() == HcmScope.Level.SELF) {
            employeeId = access.effectiveEmployeeId(tenantId, scope, request.employeeId());
        } else {
            employeeId = HcmSupport.requireText(request.employeeId(), "员工");
            access.requireVisibleEmployee(tenantId, scope, employeeId);
        }
        if (repository.findEnrollmentBySessionEmployee(tenantId, sessionId, employeeId).isPresent()) {
            throw HcmSupport.conflict("该员工已报名此班次");
        }
        if (repository.countApprovedEnrollments(tenantId, sessionId) >= session.capacity()) {
            throw HcmSupport.conflict("班次名额已满");
        }
        TrainingRepository.EnrollmentRow row = new TrainingRepository.EnrollmentRow(
                HcmSupport.newId("enr_"), tenantId, sessionId, employeeId, session.planId(),
                "PENDING", scope.level() == HcmScope.Level.SELF ? "SELF" : "ASSIGNED",
                null, null, null, LocalDateTime.now(), Instant.now(), session.sessionNo(), null);
        repository.insertEnrollment(row);
        audit(tenantId, "HCM_TRAINING_ENROLL", row.id(),
                "报名培训班次 " + session.sessionNo() + "，员工 " + employeeId);
        return TrainingMapper.enrollment(
                repository.findEnrollment(tenantId, row.id()).orElseThrow());
    }

    /**
     * 审批通过入学，入参依次为入学、请求体。
     *
     * @param enrollmentId 入学
     *
     * @param request 请求体
     *
     * @return 入学
     */
    @Transactional
    public Enrollment approveEnrollment(String enrollmentId, EnrollmentApprovalRequest request) {
        return decideEnrollment(enrollmentId, request, "APPROVED");
    }

    /**
     * 驳回入学，入参依次为入学、请求体。
     *
     * @param enrollmentId 入学
     *
     * @param request 请求体
     *
     * @return 入学
     */
    @Transactional
    public Enrollment rejectEnrollment(String enrollmentId, EnrollmentApprovalRequest request) {
        return decideEnrollment(enrollmentId, request, "REJECTED");
    }

    private Enrollment decideEnrollment(String enrollmentId, EnrollmentApprovalRequest request,
                                        String target) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        TrainingRepository.EnrollmentRow row = repository.findEnrollment(tenantId, enrollmentId)
                .orElseThrow(() -> ApiException.notFound("报名记录不存在：" + enrollmentId));
        access.requireVisibleEmployee(tenantId, scope, row.employeeId());
        TrainingSupport.checkEnrollmentTransition(row.status(), target);
        String comment = request == null ? null : HcmSupport.trimToNull(request.comment());
        if ("REJECTED".equals(target) && comment == null) {
            throw ApiException.badRequest("驳回报名必须填写原因");
        }
        if ("APPROVED".equals(target)) {
            TrainingRepository.SessionRow session = requireSession(tenantId, row.sessionId());
            if (repository.countApprovedEnrollments(tenantId, row.sessionId()) >= session.capacity()) {
                throw HcmSupport.conflict("班次名额已满，无法通过报名");
            }
        }
        if (repository.updateEnrollmentStatus(tenantId, enrollmentId, row.status(), target, comment,
                HcmSupport.operator(), LocalDateTime.now()) == 0) {
            throw HcmSupport.conflict("报名状态已变化，请刷新后重试");
        }
        audit(tenantId, "HCM_TRAINING_ENROLLMENT_" + target, enrollmentId,
                "报名 " + enrollmentId + " 状态 " + row.status() + " → " + target);
        return TrainingMapper.enrollment(
                repository.findEnrollment(tenantId, enrollmentId).orElseThrow());
    }

    // ---------------------------------------------------------------- 签到与学时

    /**
     * 处理相关数据，入参依次为sessionId 入参。
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public List<Attendance> attendances(String sessionId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        catalogService.requireSession(tenantId, scope, sessionId);
        return repository.findAttendances(tenantId, sessionId).stream()
                .map(TrainingMapper::attendance).toList();
    }

    /**
     * 校验相关数据，入参依次为sessionId 入参、请求体。
     *
     * @param sessionId sessionId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Attendance checkIn(String sessionId, AttendanceRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        TrainingRepository.SessionRow session = requireSession(tenantId, sessionId);
        if (!"OPEN".equals(session.status()) && !"ONGOING".equals(session.status())
                && !"COMPLETED".equals(session.status())) {
            throw HcmSupport.conflict("仅开放报名、进行中或已完成的班次可登记签到");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String employeeId = access.effectiveEmployeeId(tenantId, scope, request.employeeId());
        if (employeeId == null) {
            throw ApiException.badRequest("签到必须指定员工");
        }
        access.requireVisibleEmployee(tenantId, scope, employeeId);
        TrainingRepository.EnrollmentRow enrollment = repository
                .findEnrollmentBySessionEmployee(tenantId, sessionId, employeeId)
                .orElseThrow(() -> ApiException.conflict("该员工尚未报名此班次"));
        if (!"APPROVED".equals(enrollment.status()) && !"COMPLETED".equals(enrollment.status())) {
            throw HcmSupport.conflict("报名尚未审批通过，不能登记签到");
        }
        String status = TrainingSupport.requireEnum(request.status(),
                TrainingSupport.ATTENDANCE_STATUSES, "status", "PRESENT");
        BigDecimal earnedHours = request.earnedHours() == null
                ? defaultEarnedHours(tenantId, session, status) : request.earnedHours();
        if (earnedHours.signum() < 0 || earnedHours.compareTo(MAX_ATTENDANCE_HOURS) > 0) {
            throw ApiException.badRequest("学时取值范围为 0-24 小时");
        }
        LocalDateTime checkInAt = TrainingSupport.parseDateTime(request.checkInAt(), "checkInAt",
                LocalDateTime.now());
        LocalDateTime checkOutAt = TrainingSupport.parseDateTime(request.checkOutAt(),
                "checkOutAt", null);
        if (checkOutAt != null && checkOutAt.isBefore(checkInAt)) {
            throw ApiException.badRequest("签退时间不能早于签到时间");
        }
        TrainingRepository.AttendanceRow row = repository
                .findAttendance(tenantId, sessionId, employeeId).orElse(null);
        String attendanceId;
        if (row == null) {
            attendanceId = HcmSupport.newId("atd_");
            repository.insertAttendance(new TrainingRepository.AttendanceRow(attendanceId, tenantId,
                    sessionId, employeeId, enrollment.id(), checkInAt, checkOutAt, status,
                    earnedHours, HcmSupport.trimToNull(request.remark()), Instant.now(),
                    null));
        } else {
            attendanceId = row.id();
            repository.updateAttendance(tenantId, attendanceId, checkInAt, checkOutAt, status,
                    earnedHours, HcmSupport.trimToNull(request.remark()));
        }
        upsertRecord(tenantId, session, employeeId, status, earnedHours);
        audit(tenantId, "HCM_TRAINING_CHECK_IN", attendanceId,
                "班次 " + session.sessionNo() + " 员工 " + employeeId + " 签到 " + status
                        + "，学时 " + earnedHours);
        return TrainingMapper.attendance(
                repository.findAttendance(tenantId, sessionId, employeeId).orElseThrow());
    }

    private BigDecimal defaultEarnedHours(String tenantId, TrainingRepository.SessionRow session,
                                          String status) {
        if (!"PRESENT".equals(status) && !"LATE".equals(status)) {
            return BigDecimal.ZERO;
        }
        TrainingRepository.CourseRow course = repository
                .findCourse(tenantId, session.courseId()).orElse(null);
        return course == null ? BigDecimal.ZERO : course.creditHours();
    }

    private void upsertRecord(String tenantId, TrainingRepository.SessionRow session,
                              String employeeId, String attendanceStatus, BigDecimal earnedHours) {
        String completion = "PRESENT".equals(attendanceStatus) || "LATE".equals(attendanceStatus)
                ? "COMPLETED" : ("ABSENT".equals(attendanceStatus) ? "ABSENT" : "INCOMPLETE");
        TrainingRepository.RecordRow existing = repository
                .findRecordBySessionEmployee(tenantId, employeeId, session.id()).orElse(null);
        if (existing == null) {
            repository.insertRecord(new TrainingRepository.RecordRow(
                    HcmSupport.newId("rec_"), tenantId, employeeId, session.courseId(),
                    session.id(), session.planId(), completion, earnedHours, null, null, null,
                    LocalDateTime.now(), null, null));
        } else {
            repository.updateRecordProgress(tenantId, existing.id(), completion, earnedHours,
                    null, null, LocalDateTime.now());
        }
    }

    // ---------------------------------------------------------------- 考试与题库

    /**
     * 处理相关数据，入参依次为课程标识、状态。
     *
     * @param courseId 课程标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Exam> exams(String courseId, String status) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.EXAM_STATUSES, "status",
                null);
        if (scope.level() == HcmScope.Level.SELF) {
            resolvedStatus = "PUBLISHED";
        }
        return repository.findExams(tenantId, courseId, resolvedStatus).stream()
                .map(TrainingMapper::exam).toList();
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Exam createExam(ExamRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String courseId = HcmSupport.requireText(request.courseId(), "课程");
        TrainingRepository.CourseRow course = catalogService.requireCourse(tenantId, courseId);
        if (!"PUBLISHED".equals(course.status())) {
            throw HcmSupport.conflict("仅已发布课程可创建考试");
        }
        String sessionId = HcmSupport.trimToNull(request.sessionId());
        if (sessionId != null) {
            TrainingRepository.SessionRow session = requireSession(tenantId, sessionId);
            if (!courseId.equals(session.courseId())) {
                throw ApiException.badRequest("考试关联班次与课程不一致");
            }
        }
        int passScore = request.passScore() == null ? 60 : request.passScore();
        if (passScore < 1 || passScore > 100) {
            throw ApiException.badRequest("及格分取值范围为 1-100");
        }
        int duration = request.durationMinutes() == null ? 60 : request.durationMinutes();
        if (duration < 5 || duration > 480) {
            throw ApiException.badRequest("考试时长取值范围为 5-480 分钟");
        }
        TrainingRepository.ExamRow row = new TrainingRepository.ExamRow(
                HcmSupport.newId("exam_"), tenantId, courseId, sessionId,
                request.title() == null ? course.title() + "考试"
                        : HcmSupport.requireText(request.title(), "考试名称"),
                TrainingSupport.requireEnum(request.examType(), TrainingSupport.EXAM_TYPES,
                        "examType", "EXAM"), passScore, duration, "DRAFT", null,
                HcmSupport.operator(), Instant.now(), course.title(), 0, 0);
        repository.insertExam(row);
        audit(tenantId, "HCM_TRAINING_EXAM_CREATE", row.id(), "创建考试 " + row.title());
        return TrainingMapper.exam(repository.findExam(tenantId, row.id()).orElseThrow());
    }

    /**
     * 新增相关数据，入参依次为examId 入参、请求体。
     *
     * @param examId examId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Question addQuestion(String examId, QuestionRequest request) {
        String tenantId = HcmSupport.requireTenant();
        access.manageScope(tenantId);
        TrainingRepository.ExamRow exam = repository.findExam(tenantId, examId)
                .orElseThrow(() -> ApiException.notFound("考试不存在：" + examId));
        if (!"DRAFT".equals(exam.status())) {
            throw HcmSupport.conflict("仅草稿考试可维护题目");
        }
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        TrainingRepository.QuestionRow question;
        String questionId = HcmSupport.trimToNull(request.questionId());
        if (questionId != null) {
            question = repository.findQuestion(tenantId, questionId)
                    .orElseThrow(() -> ApiException.badRequest("题目不存在：" + questionId));
            if (!exam.courseId().equals(question.courseId())) {
                throw ApiException.badRequest("题目所属课程与考试不一致");
            }
        } else {
            int score = request.score() == null ? 10 : request.score();
            if (score < 1 || score > 100) {
                throw ApiException.badRequest("题目分值取值范围为 1-100");
            }
            question = new TrainingRepository.QuestionRow(HcmSupport.newId("qst_"), tenantId,
                    exam.courseId(),
                    TrainingSupport.requireEnum(request.questionType(),
                            TrainingSupport.QUESTION_TYPES, "questionType", "SINGLE"),
                    HcmSupport.requireText(request.stem(), "题干"),
                    HcmSupport.trimToNull(request.optionsJson()),
                    HcmSupport.requireText(request.answer(), "参考答案"), score,
                    TrainingSupport.requireEnum(request.difficulty(), TrainingSupport.DIFFICULTIES,
                            "difficulty", "MEDIUM"),
                    "ACTIVE", Instant.now());
            repository.insertQuestion(question);
        }
        if (repository.examQuestionExists(tenantId, examId, question.id())) {
            throw HcmSupport.conflict("该题目已加入考试");
        }
        int score = request.score() == null ? question.score() : request.score();
        if (score < 1 || score > 100) {
            throw ApiException.badRequest("题目分值取值范围为 1-100");
        }
        repository.insertExamQuestion(tenantId, HcmSupport.newId("eq_"), examId, question.id(),
                repository.nextQuestionNo(tenantId, examId), score);
        audit(tenantId, "HCM_TRAINING_EXAM_QUESTION_ADD", examId,
                "考试 " + exam.title() + " 新增题目 " + question.id());
        return TrainingMapper.question(question);
    }

    /**
     * 发布相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Exam publishExam(String examId) {
        String tenantId = HcmSupport.requireTenant();
        access.manageScope(tenantId);
        TrainingRepository.ExamRow row = repository.findExam(tenantId, examId)
                .orElseThrow(() -> ApiException.notFound("考试不存在：" + examId));
        TrainingSupport.checkExamTransition(row.status(), "PUBLISHED");
        if (row.questionCount() == 0) {
            throw HcmSupport.conflict("考试至少需要一道题目才能发布");
        }
        if (repository.updateExamStatus(tenantId, examId, row.status(), "PUBLISHED",
                LocalDateTime.now()) == 0) {
            throw HcmSupport.conflict("考试状态已变化，请刷新后重试");
        }
        audit(tenantId, "HCM_TRAINING_EXAM_PUBLISH", examId, "发布考试 " + row.title());
        return TrainingMapper.exam(repository.findExam(tenantId, examId).orElseThrow());
    }

    /**
     * 处理相关数据，入参依次为examId 入参、员工标识。
     *
     * @param examId examId 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<ExamAttempt> attempts(String examId, String employeeId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        return repository.findAttempts(tenantId, examId, resolvedEmployee).stream()
                .map(TrainingMapper::attempt).toList();
    }

    /**
     * 提交相关数据，入参依次为examId 入参、请求体。
     *
     * @param examId examId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ExamAttempt submitAttempt(String examId, AttemptRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        TrainingRepository.ExamRow exam = repository.findExam(tenantId, examId)
                .orElseThrow(() -> ApiException.notFound("考试不存在：" + examId));
        if (!"PUBLISHED".equals(exam.status())) {
            throw HcmSupport.conflict("考试未发布，不能提交成绩");
        }
        if (request == null || request.score() == null) {
            throw ApiException.badRequest("考试得分不能为空");
        }
        BigDecimal score = request.score();
        if (score.signum() < 0 || score.compareTo(BigDecimal.valueOf(100)) > 0) {
            throw ApiException.badRequest("考试得分取值范围为 0-100");
        }
        String employeeId = access.effectiveEmployeeId(tenantId, scope, request.employeeId());
        if (employeeId == null) {
            throw ApiException.badRequest("提交考试成绩必须指定员工");
        }
        access.requireVisibleEmployee(tenantId, scope, employeeId);
        String enrollmentId = HcmSupport.trimToNull(request.enrollmentId());
        if (enrollmentId != null) {
            TrainingRepository.EnrollmentRow enrollment = repository
                    .findEnrollment(tenantId, enrollmentId)
                    .orElseThrow(() -> ApiException.badRequest("报名记录不存在：" + enrollmentId));
            if (!employeeId.equals(enrollment.employeeId())) {
                throw ApiException.badRequest("报名记录与考试员工不一致");
            }
        }
        boolean passed = score.compareTo(BigDecimal.valueOf(exam.passScore())) >= 0;
        LocalDateTime submittedAt = LocalDateTime.now();
        TrainingRepository.AttemptRow row = new TrainingRepository.AttemptRow(
                HcmSupport.newId("att_"), tenantId, examId, employeeId, enrollmentId,
                repository.nextAttemptNo(tenantId, examId, employeeId), score, passed, "GRADED",
                TrainingSupport.parseDateTime(request.startedAt(), "startedAt",
                        submittedAt.minusMinutes(exam.durationMinutes())),
                submittedAt, null);
        repository.insertAttempt(row);
        if (exam.sessionId() != null) {
            repository.updateRecordScore(tenantId, employeeId, exam.sessionId(), score, passed);
        }
        audit(tenantId, "HCM_TRAINING_EXAM_ATTEMPT", row.id(),
                "考试 " + exam.title() + " 员工 " + employeeId + " 得分 " + score
                        + (passed ? "，通过" : "，未通过"));
        return TrainingMapper.attempt(repository.findAttempt(tenantId, row.id()).orElseThrow());
    }

    // ---------------------------------------------------------------- 证书

    public CertificatePage certificates(String employeeId, String status, String page,
                                         String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.CERTIFICATE_STATUSES,
                "status", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.CertificateRow> rows = repository.findCertificates(tenantId,
                scope.level().name(), scope.departmentPath(), resolvedEmployee, resolvedStatus,
                pageSize, offset);
        int total = repository.countCertificates(tenantId, scope.level().name(),
                scope.departmentPath(), resolvedEmployee, resolvedStatus);
        return new CertificatePage(rows.stream().map(TrainingMapper::certificate).toList(), total,
                currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为days 入参、员工标识。
     *
     * @param days days 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<Certificate> expiringCertificates(String days, String employeeId) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        int withinDays = TrainingSupport.intValue(days, 30, "days", 1, 3650);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        return repository.findExpiringCertificates(tenantId, scope.level().name(),
                        scope.departmentPath(), resolvedEmployee,
                        LocalDate.now().plusDays(withinDays)).stream()
                .map(TrainingMapper::certificate).toList();
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Certificate issueCertificate(CertificateRequest request) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.manageScope(tenantId);
        if (request == null) {
            throw ApiException.badRequest("请求体不能为空");
        }
        String attemptId = HcmSupport.requireText(request.attemptId(), "考试记录");
        TrainingRepository.AttemptRow attempt = repository.findAttempt(tenantId, attemptId)
                .orElseThrow(() -> ApiException.badRequest("考试记录不存在：" + attemptId));
        if (!attempt.passed()) {
            throw HcmSupport.conflict("考试未通过，不能发放证书");
        }
        if (repository.findCertificateByAttempt(tenantId, attemptId).isPresent()) {
            throw HcmSupport.conflict("该考试记录已发放证书");
        }
        access.requireVisibleEmployee(tenantId, scope, attempt.employeeId());
        TrainingRepository.ExamRow exam = repository.findExam(tenantId, attempt.examId())
                .orElseThrow(() -> ApiException.badRequest("考试不存在：" + attempt.examId()));
        TrainingRepository.CourseRow course = catalogService.requireCourse(tenantId,
                exam.courseId());
        LocalDateTime issuedAt = LocalDateTime.now();
        LocalDate expiresOn = request.expiresOn() == null
                ? issuedAt.toLocalDate().plusMonths(12)
                : HcmSupport.parseDate(request.expiresOn(), "expiresOn");
        if (!expiresOn.isAfter(issuedAt.toLocalDate())) {
            throw ApiException.badRequest("证书到期日必须晚于签发日");
        }
        int reminderDays = request.reminderDays() == null ? 30 : request.reminderDays();
        if (reminderDays < 1 || reminderDays > 365) {
            throw ApiException.badRequest("到期提醒天数取值范围为 1-365");
        }
        String certificateNo = nextCertificateNo(tenantId, issuedAt.getYear());
        String title = course.title() + "结业证书";
        String issuer = request.issuer() == null || request.issuer().isBlank()
                ? "丰麟云创科技有限公司" : request.issuer().trim();
        TrainingRepository.CertificateRow row = new TrainingRepository.CertificateRow(
                HcmSupport.newId("cert_"), tenantId, certificateNo, attempt.employeeId(),
                course.id(), exam.sessionId(), attemptId, title, issuer, issuedAt, expiresOn,
                "ISSUED", reminderDays, null,
                employeeName(tenantId, attempt.employeeId()), course.title());
        repository.insertCertificate(row);
        if (exam.sessionId() != null) {
            repository.updateRecordCertificate(tenantId, attempt.employeeId(), exam.sessionId(),
                    row.id());
        }
        publishCertificateIssued(tenantId, row);
        audit(tenantId, "HCM_TRAINING_CERTIFICATE_ISSUE", row.id(),
                "发放证书 " + certificateNo + " 给员工 " + attempt.employeeId());
        return TrainingMapper.certificate(
                repository.findCertificate(tenantId, row.id()).orElseThrow());
    }

    private String nextCertificateNo(String tenantId, int year) {
        String prefix = "CERT-" + year + "-";
        int sequence = repository.countCertificateSequence(tenantId, prefix) + 1;
        String candidate = prefix + String.format("%04d", sequence);
        while (repository.certificateNoExists(tenantId, candidate)) {
            sequence++;
            candidate = prefix + String.format("%04d", sequence);
        }
        return candidate;
    }

    private void publishCertificateIssued(String tenantId, TrainingRepository.CertificateRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenantId", tenantId);
        payload.put("certificateId", row.id());
        payload.put("certificateNo", row.certificateNo());
        payload.put("employeeId", row.employeeId());
        payload.put("employeeName", row.employeeName());
        payload.put("courseId", row.courseId());
        payload.put("courseTitle", row.courseTitle());
        payload.put("sessionId", row.sessionId());
        payload.put("issuer", row.issuer());
        payload.put("issuedAt", row.issuedAt().toString());
        payload.put("expiresOn", row.expiresOn().toString());
        eventPublisher.publish(TrainingTopics.CERTIFICATE_ISSUED,
                TrainingTopics.CERTIFICATE_ISSUED, payload);
    }

    // ---------------------------------------------------------------- 档案、学时与合规

    public RecordPage records(String employeeId, String courseId, String status, String page,
                              String size) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        String resolvedStatus = status == null || status.isBlank() || "ALL".equals(status) ? null
                : TrainingSupport.requireEnum(status, TrainingSupport.COMPLETION_STATUSES,
                "status", null);
        int currentPage = TrainingSupport.page(page);
        int pageSize = TrainingSupport.size(size);
        int offset = (currentPage - 1) * pageSize;
        List<TrainingRepository.RecordRow> rows = repository.findRecords(tenantId,
                scope.level().name(), scope.departmentPath(), resolvedEmployee, courseId,
                resolvedStatus, pageSize, offset);
        int total = repository.countRecords(tenantId, scope.level().name(),
                scope.departmentPath(), resolvedEmployee, courseId, resolvedStatus);
        return new RecordPage(rows.stream().map(TrainingMapper::record).toList(), total,
                currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为员工标识、起始时间、截止时间。
     *
     * @param employeeId 员工标识
     *
     * @param from 起始时间
     *
     * @param to 截止时间
     *
     * @return 相关数据
     */
    public HoursSummary hours(String employeeId, String from, String to) {
        String tenantId = HcmSupport.requireTenant();
        HcmScope scope = access.catalogScope(tenantId);
        String resolvedEmployee = access.effectiveEmployeeId(tenantId, scope, employeeId);
        LocalDate fromDate = HcmSupport.parseDate(from, "from");
        LocalDate toDate = HcmSupport.parseDate(to, "to");
        if (fromDate != null && toDate != null && toDate.isBefore(fromDate)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        List<HourStat> items = new ArrayList<>();
        BigDecimal totalHours = BigDecimal.ZERO;
        for (TrainingRepository.HourStatRow row : repository.findHourStats(tenantId,
                scope.level().name(), scope.departmentPath(), resolvedEmployee, fromDate, toDate)) {
            int certificates = repository.countActiveCertificates(tenantId, row.employeeId());
            HourStat stat = TrainingMapper.hourStat(row, certificates);
            items.add(stat);
            totalHours = totalHours.add(row.totalHours() == null ? BigDecimal.ZERO
                    : row.totalHours());
        }
        return new HoursSummary(items, totalHours.setScale(2, RoundingMode.HALF_UP), items.size(),
                fromDate == null ? null : fromDate.toString(),
                toDate == null ? null : toDate.toString());
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public ComplianceReport compliance() {
        String tenantId = HcmSupport.requireTenant();
        access.manageScope(tenantId);
        List<ComplianceRow> items = new ArrayList<>();
        int targetTotal = 0;
        int completedTotal = 0;
        for (TrainingRepository.ComplianceRow row : repository
                .findComplianceRequirements(tenantId)) {
            int targetCount = repository.countTargetEmployees(tenantId, row.targetType(),
                    row.targetId());
            int completed = repository.countCompletedCourse(tenantId, row.courseId(),
                    row.targetType(), row.targetId());
            items.add(TrainingMapper.compliance(row, targetCount, completed));
            targetTotal += targetCount;
            completedTotal += completed;
        }
        double overall = targetTotal == 0 ? 0.0
                : BigDecimal.valueOf(completedTotal * 100.0 / targetTotal)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();
        return new ComplianceReport(items, overall, items.size());
    }

    /**
     * 处理元数据。
     *
     * @return 元数据
     */
    public TrainingMeta meta() {
        String tenantId = HcmSupport.requireTenant();
        access.catalogScope(tenantId);
        return TrainingMapper.meta();
    }

    // ---------------------------------------------------------------- 内部

    private TrainingRepository.SessionRow requireSession(String tenantId, String sessionId) {
        return repository.findSession(tenantId, sessionId)
                .orElseThrow(() -> ApiException.notFound("培训班次不存在：" + sessionId));
    }

    private String employeeName(String tenantId, String employeeId) {
        HcmRepository.EmployeeNameRow row = lookup.load(tenantId).employees().get(employeeId);
        return row == null ? null : row.name();
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "hcm_training",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

package com.fenglin.cloud.edu.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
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
import com.fenglin.cloud.edu.dto.AcademicDtos.ApproveRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassMemberRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ClassUpdateRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ConflictCheckRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.CourseRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ExamRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleAdjustRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleBatchRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.SchedulePublishRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.ScheduleSubstituteRequest;
import com.fenglin.cloud.edu.dto.AcademicDtos.TeachingPlanRequest;
import com.fenglin.cloud.edu.event.EduTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.eventbus.event.SearchIndexEvents;

/**
 * 教务排课与考务（EDU-V01）：课程库、教学计划、行政班/教学班、排课与冲突检测、课表、考试编排。
 *
 * <p>冲突检测口径：同租户同学期、同星期、节次区间相交、周次集合相交；
 * 教师/班级/教室任一维度命中即冲突。ODD 与 EVEN 周次集合不相交，因此不误报。</p>
 */
@Service
public class AcademicService {

    /**
     * 排课写操作的返回：成功时 data 为排课视图，冲突时 data 为空且 conflicts 携带明细，
     * 由控制器返回 409 + FL220221（契约要求冲突明细位于 data）。
     */
    public record Outcome(Map<String, Object> data, List<Map<String, Object>> conflicts) {

        public boolean hasConflicts() {
            return conflicts != null && !conflicts.isEmpty();
        }

        static Outcome ok(Map<String, Object> data) {
            return new Outcome(data, List.of());
        }
    }

    private final JdbcTemplate jdbc;
    private final EduSequence sequence;
    private final DomainEventPublisher eventPublisher;
    private final EduConflictRecorder conflictRecorder;
    private final TransactionTemplate transactionTemplate;
    private final int maxPeriods;
    private final int maxWeeks;
    private final int batchMax;
    private final boolean examBlockOnClassConflict;

    AcademicService(JdbcTemplate jdbc, EduSequence sequence, DomainEventPublisher eventPublisher,
                    EduConflictRecorder conflictRecorder, TransactionTemplate transactionTemplate,
                    @Value("${fl.edu.academic.max-daily-periods:12}") int maxPeriods,
                    @Value("${fl.edu.academic.max-weeks:25}") int maxWeeks,
                    @Value("${fl.edu.academic.batch-schedule-max:5000}") int batchMax,
                    @Value("${fl.edu.academic.exam-block-on-class-conflict:true}")
                    boolean examBlockOnClassConflict) {
        this.jdbc = jdbc;
        this.sequence = sequence;
        this.eventPublisher = eventPublisher;
        this.conflictRecorder = conflictRecorder;
        this.transactionTemplate = transactionTemplate;
        this.maxPeriods = maxPeriods;
        this.maxWeeks = maxWeeks;
        this.batchMax = batchMax;
        this.examBlockOnClassConflict = examBlockOnClassConflict;
    }

    // ---------------------------------------------------------------- 课程库

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createCourse(CourseRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String courseCode = EduSupport.requireText(request.courseCode(), "courseCode");
        String name = EduSupport.requireText(request.name(), "name");
        BigDecimal credits = request.credits() == null ? BigDecimal.ZERO : request.credits();
        if (credits.signum() <= 0 || credits.compareTo(BigDecimal.valueOf(20)) > 0) {
            throw EduErrors.academicParam("credits 取值范围为 0-20");
        }
        int totalHours = EduSupport.intValue(request.totalHours(), 0, "totalHours", 1, 2000);
        int theory = EduSupport.intValue(request.theoryHours(), 0, "theoryHours", 0, 2000);
        int practice = EduSupport.intValue(request.practiceHours(), 0, "practiceHours", 0, 2000);
        if (theory + practice != totalHours) {
            throw EduErrors.academicParam("theoryHours + practiceHours 必须等于 totalHours");
        }
        String courseType = EduSupport.enumValue(request.courseType(), EduSupport.COURSE_TYPES,
                "courseType", null);
        String assessmentType = EduSupport.enumValue(request.assessmentType(),
                EduSupport.ASSESSMENT_TYPES, "assessmentType", "EXAM");
        String departmentId = EduSupport.requireText(request.departmentId(), "departmentId");
        String courseId = EduSupport.id("crs");
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_course (id, tenant_id, course_code, name, credits, total_hours,
                        theory_hours, practice_hours, course_type, assessment_type, department_id,
                        is_active, remark, version, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, ?, ?, ?)
                    """, courseId, tenantId, courseCode, name, credits.setScale(1, RoundingMode.HALF_UP),
                    totalHours, theory, practice, courseType, assessmentType, departmentId,
                    request.isActive() == null || request.isActive(),
                    EduSupport.trimToNull(request.remark()), EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.academicParam("课程编码已存在：" + courseCode);
        }
        return courseView(requireCourse(tenantId, courseId));
    }

    @Transactional
    public Map<String, Object> updateCourse(String courseId, CourseRequest request,
                                            Integer ifMatchVersion) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireCourse(tenantId, courseId);
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        int version = request.version() != null ? request.version()
                : ifMatchVersion != null ? ifMatchVersion : EduRows.intOr(row, "version", 0);
        if (version != EduRows.intOr(row, "version", 0)) {
            throw EduErrors.academicVersion();
        }
        String name = request.name() == null ? EduRows.str(row, "name")
                : EduSupport.requireText(request.name(), "name");
        BigDecimal credits = request.credits() == null ? EduRows.dec(row, "credits")
                : request.credits();
        if (credits.signum() <= 0 || credits.compareTo(BigDecimal.valueOf(20)) > 0) {
            throw EduErrors.academicParam("credits 取值范围为 0-20");
        }
        int theory = request.theoryHours() == null ? EduRows.intOr(row, "theory_hours", 0)
                : EduSupport.intValue(request.theoryHours(), 0, "theoryHours", 0, 2000);
        int practice = request.practiceHours() == null ? EduRows.intOr(row, "practice_hours", 0)
                : EduSupport.intValue(request.practiceHours(), 0, "practiceHours", 0, 2000);
        int total = request.totalHours() == null ? EduRows.intOr(row, "total_hours", 0)
                : EduSupport.intValue(request.totalHours(), 0, "totalHours", 1, 2000);
        if (theory + practice != total) {
            throw EduErrors.academicParam("theoryHours + practiceHours 必须等于 totalHours");
        }
        String courseType = request.courseType() == null ? EduRows.str(row, "course_type")
                : EduSupport.enumValue(request.courseType(), EduSupport.COURSE_TYPES, "courseType",
                null);
        String assessmentType = request.assessmentType() == null
                ? EduRows.str(row, "assessment_type")
                : EduSupport.enumValue(request.assessmentType(), EduSupport.ASSESSMENT_TYPES,
                "assessmentType", null);
        String departmentId = request.departmentId() == null ? EduRows.str(row, "department_id")
                : EduSupport.requireText(request.departmentId(), "departmentId");
        boolean active = request.isActive() == null ? EduRows.bool(row, "is_active")
                : request.isActive();
        int updated = jdbc.update("""
                UPDATE edu_course SET name = ?, credits = ?, total_hours = ?, theory_hours = ?,
                    practice_hours = ?, course_type = ?, assessment_type = ?, department_id = ?,
                    is_active = ?, remark = COALESCE(?, remark), version = version + 1,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, name, credits.setScale(1, RoundingMode.HALF_UP), total, theory, practice,
                courseType, assessmentType, departmentId, active,
                request.remark() == null ? null : EduSupport.trimToNull(request.remark()),
                EduSupport.now(), tenantId, courseId, version);
        if (updated == 0) {
            throw EduErrors.academicVersion();
        }
        return courseView(requireCourse(tenantId, courseId));
    }

    public Map<String, Object> listCourses(String keyword, String courseType, String departmentId,
                                           String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (name LIKE ? OR course_code LIKE ?)");
            args.add("%" + keyword.trim() + "%");
            args.add("%" + keyword.trim() + "%");
        }
        if (courseType != null && !courseType.isBlank()) {
            where.append(" AND course_type = ?");
            args.add(EduSupport.enumValue(courseType, EduSupport.COURSE_TYPES, "courseType", null));
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_course" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, course_code, name, credits, total_hours, theory_hours, practice_hours, "
                        + "course_type, assessment_type, department_id, is_active, remark, version, created_by, "
                        + "created_at, updated_at FROM edu_course" + where + " ORDER BY course_code LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::courseView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 教学计划

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createTeachingPlan(TeachingPlanRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        String courseId = EduSupport.requireText(request.courseId(), "courseId");
        Map<String, Object> course = requireCourse(tenantId, courseId);
        String departmentId = request.departmentId() == null
                ? EduRows.str(course, "department_id")
                : EduSupport.requireText(request.departmentId(), "departmentId");
        String majorCode = EduSupport.requireText(request.majorCode(), "majorCode");
        String grade = EduSupport.requireText(request.grade(), "grade");
        int startWeek = EduSupport.intValue(request.startWeek(), 1, "startWeek", 1, maxWeeks);
        int endWeek = EduSupport.intValue(request.endWeek(), maxWeeks, "endWeek", 1, maxWeeks);
        List<Integer> weeks = EduSupport.expandWeeks(startWeek, endWeek, request.weekPattern(),
                null);
        BigDecimal credits = request.credits() == null
                ? EduRows.dec(course, "credits")
                : request.credits();
        int totalHours = request.totalHours() == null
                ? EduRows.intOr(course, "total_hours", 0) : request.totalHours();
        BigDecimal weeklyHours = request.weeklyHours() == null
                ? BigDecimal.valueOf(totalHours)
                        .divide(BigDecimal.valueOf(weeks.size()), 1, RoundingMode.HALF_UP)
                : request.weeklyHours();
        if (weeklyHours.signum() <= 0) {
            throw EduErrors.academicParam("weeklyHours 必须大于 0");
        }
        String assessmentType = request.assessmentType() == null
                ? EduRows.str(course, "assessment_type")
                : EduSupport.enumValue(request.assessmentType(), EduSupport.ASSESSMENT_TYPES,
                        "assessmentType", null);
        String planId = EduSupport.id("tpl");
        String planNo = "TP" + term.replace("-", "") + sequence.nextPlain("teaching-plan")
                .substring(3);
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_teaching_plan (id, tenant_id, plan_no, term, school_year,
                        course_id, department_id, major_code, grade, credits, total_hours,
                        weekly_hours, start_week, end_week, week_pattern, assessment_type,
                        teacher_id, teacher_name, status, version, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', 0, ?,
                        ?, ?)
                    """, planId, tenantId, planNo, term, EduSupport.schoolYearOfTerm(term), courseId,
                    departmentId, majorCode, grade, credits.setScale(1, RoundingMode.HALF_UP),
                    totalHours, weeklyHours.setScale(1, RoundingMode.HALF_UP), startWeek, endWeek,
                    request.weekPattern() == null ? "ALL" : request.weekPattern().toUpperCase(),
                    assessmentType, EduSupport.trimToNull(request.teacherId()),
                    EduSupport.trimToNull(request.teacherId()), EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.academicParam("同学期同专业同年级同课程教学计划已存在");
        }
        return teachingPlanView(requireTeachingPlan(tenantId, planId));
    }

    /**
     * 审批通过相关数据，入参依次为planId 入参、请求体。
     *
     * @param planId planId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> approveTeachingPlan(String planId, ApproveRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> plan = requireTeachingPlan(tenantId, planId);
        String decision = request == null || request.decision() == null ? "APPROVE"
                : EduSupport.enumValue(request.decision(), Set.of("APPROVE", "REJECT", "APPROVED",
                "REJECTED"), "decision", null);
        boolean approve = decision.startsWith("APPROVE");
        int updated = jdbc.update("""
                UPDATE edu_teaching_plan SET status = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, approve ? "APPROVED" : "DRAFT", EduSupport.now(), tenantId, planId);
        if (updated == 0) {
            throw EduErrors.academicState("教学计划状态 " + EduRows.str(plan, "status")
                    + " 不允许审批");
        }
        return teachingPlanView(requireTeachingPlan(tenantId, planId));
    }

    public Map<String, Object> listTeachingPlans(String term, String majorCode, String grade,
                                                 String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (majorCode != null && !majorCode.isBlank()) {
            where.append(" AND major_code = ?");
            args.add(majorCode.trim());
        }
        if (grade != null && !grade.isBlank()) {
            where.append(" AND grade = ?");
            args.add(grade.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.TEACHING_PLAN_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_teaching_plan" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, plan_no, term, school_year, course_id, department_id, major_code, grade, "
                        + "credits, total_hours, weekly_hours, start_week, end_week, week_pattern, assessment_type, "
                        + "teacher_id, teacher_name, status, version, created_by, created_at, "
                        + "updated_at FROM edu_teaching_plan" + where + " ORDER BY plan_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::teachingPlanView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 班级

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createClass(ClassRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String classType = EduSupport.enumValue(request.classType(), EduSupport.CLASS_TYPES,
                "classType", null);
        String term = EduSupport.term(request.term(), "term");
        String campusId = EduSupport.requireText(request.campusId(), "campusId");
        EduSupport.assertCampus(campusId, "FL220421");
        String departmentId = EduSupport.requireText(request.departmentId(), "departmentId");
        int capacity = EduSupport.intValue(request.capacity(), 50, "capacity", 1, 2000);
        String courseId = null;
        String teachingPlanId = null;
        String teacherId = EduSupport.trimToNull(request.teacherId());
        if ("TEACHING".equals(classType)) {
            courseId = EduSupport.requireText(request.courseId(), "courseId");
            requireCourse(tenantId, courseId);
            teachingPlanId = EduSupport.requireText(request.teachingPlanId(), "teachingPlanId");
            Map<String, Object> plan = requireTeachingPlan(tenantId, teachingPlanId);
            String planStatus = EduRows.str(plan, "status");
            if (!"APPROVED".equals(planStatus) && !"ACTIVE".equals(planStatus)) {
                throw EduErrors.academicPrecondition("教学计划未审批通过，不能建教学班");
            }
            if (!courseId.equals(EduRows.str(plan, "course_id"))) {
                throw EduErrors.academicParam("教学计划与课程不匹配");
            }
            if (teacherId == null) {
                teacherId = EduRows.str(plan, "teacher_id");
            }
            if (teacherId == null) {
                throw EduErrors.academicParam("教学班 teacherId 必填");
            }
        }
        String classNo = EduSupport.trimToNull(request.classNo());
        if (classNo == null) {
            classNo = "CLS" + term.replace("-", "") + sequence.nextPlain("class-no").substring(4);
        }
        String className = EduSupport.requireText(request.className(), "className");
        String classId = EduSupport.id("cls");
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_class (id, tenant_id, class_no, class_name, class_type, term,
                        course_id, teaching_plan_id, teacher_id, teacher_name, campus_id,
                        department_id, major_code, grade, capacity, student_count, status,
                        publish_status, head_teacher_id, version, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'OPEN', 'DRAFT', ?, 0,
                        ?, ?, ?)
                    """, classId, tenantId, classNo, className, classType, term, courseId,
                    teachingPlanId, teacherId, teacherId, campusId, departmentId,
                    EduSupport.trimToNull(request.majorCode()), EduSupport.trimToNull(request.grade()),
                    capacity, EduSupport.trimToNull(request.headTeacherId()),
                    EduSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.academicParam("班级编号或班级名称已存在");
        }
        Map<String, Object> created = requireClass(tenantId, classId);
        indexClass(created);
        return classView(created);
    }

    @Transactional
    public Map<String, Object> updateClass(String classId, ClassUpdateRequest request,
                                           Integer ifMatchVersion) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireClass(tenantId, classId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        int version = request.version() != null ? request.version()
                : ifMatchVersion != null ? ifMatchVersion : EduRows.intOr(row, "version", 0);
        if (version != EduRows.intOr(row, "version", 0)) {
            throw EduErrors.academicVersion();
        }
        String teacherId = request.teacherId() == null ? EduRows.str(row, "teacher_id")
                : EduSupport.requireText(request.teacherId(), "teacherId");
        int capacity = request.capacity() == null ? EduRows.intOr(row, "capacity", 0)
                : EduSupport.intValue(request.capacity(), 0, "capacity", 1, 2000);
        if (capacity < EduRows.intOr(row, "student_count", 0)) {
            throw EduErrors.academicCapacity("容量不得小于已选人数");
        }
        String status = request.status() == null ? EduRows.str(row, "status")
                : EduSupport.enumValue(request.status(), EduSupport.CLASS_STATUSES, "status", null);
        int updated = jdbc.update("""
                UPDATE edu_class SET teacher_id = ?, teacher_name = ?, capacity = ?,
                    head_teacher_id = COALESCE(?, head_teacher_id), status = ?,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND version = ?
                """, teacherId, teacherId, capacity,
                request.headTeacherId() == null ? null : EduSupport.trimToNull(request.headTeacherId()),
                status, EduSupport.now(), tenantId, classId, version);
        if (updated == 0) {
            throw EduErrors.academicVersion();
        }
        if (!Objects.equals(teacherId, EduRows.str(row, "teacher_id"))) {
            scheduleLog(tenantId, "0", "TEACHER_CHANGE", EduRows.str(row, "teacher_id"), teacherId,
                    null, null, null, null, "更换任课教师");
        }
        Map<String, Object> updatedRow = requireClass(tenantId, classId);
        indexClass(updatedRow);
        return classView(updatedRow);
    }

    /**
     * 处理相关数据，入参依次为classId 入参、请求体。
     *
     * @param classId classId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> changeClassMembers(String classId, ClassMemberRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireClass(tenantId, classId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        if (request == null || request.studentIds() == null || request.studentIds().isEmpty()) {
            throw EduErrors.academicParam("studentIds 不能为空");
        }
        if (request.studentIds().size() > 500) {
            throw EduErrors.academicCapacity("单次选课不得超过 500 人");
        }
        String action = EduSupport.enumValue(request.action(), Set.of("ADD", "REMOVE"), "action",
                null);
        String term = EduRows.str(row, "term");
        int changed = 0;
        for (String studentId : request.studentIds()) {
            Map<String, Object> student = EduRows.one(jdbc,
                    "SELECT id, tenant_id, student_no, name, gender, birth_date, id_card_encrypted, id_card_hash, "
                            + "phone_encrypted, phone_hash, guardian_name_encrypted, guardian_phone_encrypted, "
                            + "campus_id, department_id, major_code, major_name, class_id, grade, level, study_form, "
                            + "enrollment_date, expected_graduation_date, actual_graduation_date, status, "
                            + "fee_status, application_id, offer_id, enrollment_id, external_ref, remark, "
                            + "active_token, version, created_by, created_at, "
                            + "updated_at FROM edu_student WHERE tenant_id = ? AND id = ?", tenantId, studentId);
            if (student == null) {
                throw EduErrors.studentNotFound();
            }
            if ("ADD".equals(action)) {
                if (!"ENROLLED".equals(EduRows.str(student, "status"))) {
                    throw EduErrors.academicPrecondition("学生 " + EduRows.str(student, "student_no")
                            + " 非在籍状态，不能加入班级");
                }
                Map<String, Object> snapshot = EduRows.one(jdbc, """
                        SELECT registration_status FROM edu_student_status
                        WHERE tenant_id = ? AND student_id = ? AND term = ?
                        """, tenantId, studentId, term);
                if (snapshot == null || !"REGISTERED".equals(
                        EduRows.str(snapshot, "registration_status"))) {
                    throw EduErrors.academicPrecondition("学生 " + EduRows.str(student, "student_no")
                            + " 本学期未注册，不能加入班级");
                }
                try {
                    jdbc.update("""
                            INSERT INTO edu_class_member (id, tenant_id, class_id, student_id,
                                created_at) VALUES (?, ?, ?, ?, ?)
                            """, EduSupport.id("cmb"), tenantId, classId, studentId, EduSupport.now());
                    changed++;
                } catch (DuplicateKeyException ignored) {
                    // 重复选课幂等
                }
                if ("ADMIN".equals(EduRows.str(row, "class_type"))) {
                    jdbc.update("""
                            UPDATE edu_student SET class_id = ?, version = version + 1, updated_at = ?
                            WHERE tenant_id = ? AND id = ?
                            """, classId, EduSupport.now(), tenantId, studentId);
                }
            } else {
                int removed = jdbc.update("""
                        DELETE FROM edu_class_member WHERE tenant_id = ? AND class_id = ?
                          AND student_id = ?
                        """, tenantId, classId, studentId);
                changed += removed;
                if (removed > 0 && "ADMIN".equals(EduRows.str(row, "class_type"))) {
                    jdbc.update("""
                            UPDATE edu_student SET class_id = NULL, version = version + 1,
                                updated_at = ? WHERE tenant_id = ? AND id = ? AND class_id = ?
                            """, EduSupport.now(), tenantId, studentId, classId);
                }
            }
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM edu_class_member WHERE tenant_id = ? AND class_id = ?
                """, Integer.class, tenantId, classId);
        int studentCount = count == null ? 0 : count;
        if (studentCount > EduRows.intOr(row, "capacity", 0)) {
            throw EduErrors.academicCapacity("选课人数已超过班级容量");
        }
        jdbc.update("""
                UPDATE edu_class SET student_count = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, studentCount, EduSupport.now(), tenantId, classId);
        Map<String, Object> view = classView(requireClass(tenantId, classId));
        view.put("changed", changed);
        return view;
    }

    public Map<String, Object> listClasses(String term, String classType, String campusId,
                                           String departmentId, String teacherId, String status,
                                           String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (classType != null && !classType.isBlank()) {
            where.append(" AND class_type = ?");
            args.add(EduSupport.enumValue(classType, EduSupport.CLASS_TYPES, "classType", null));
        }
        if (campusId != null && !campusId.isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(campusId.trim());
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND department_id = ?");
            args.add(departmentId.trim());
        }
        if (teacherId != null && !teacherId.isBlank()) {
            where.append(" AND teacher_id = ?");
            args.add(teacherId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.CLASS_STATUSES, "status", null));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_class" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, class_no, class_name, class_type, term, course_id, teaching_plan_id, "
                        + "teacher_id, teacher_name, campus_id, department_id, major_code, grade, capacity, "
                        + "student_count, status, publish_status, head_teacher_id, version, created_by, created_at, "
                        + "updated_at FROM edu_class" + where + " ORDER BY class_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::classView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 排课

    /**
     * 创建排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 排班
     */
    public Outcome createSchedule(ScheduleRequest request) {
        return transactionTemplate.execute(status -> createScheduleInTx(request));
    }

    private Outcome createScheduleInTx(ScheduleRequest request) {
        String tenantId = EduSupport.requireTenant();
        Slot slot = slotOf(request);
        Map<String, Object> classRow = requireClass(tenantId, slot.classId());
        EduSupport.assertCampus(EduRows.str(classRow, "campus_id"), "FL220421");
        if (!"OPEN".equals(EduRows.str(classRow, "status"))) {
            throw EduErrors.academicState("班级状态 " + EduRows.str(classRow, "status")
                    + " 不允许新增排课，请走调课");
        }
        if (!slot.term().equals(EduRows.str(classRow, "term"))) {
            throw EduErrors.academicParam("排课学期与班级学期不一致");
        }
        if (slot.roomCapacity() != null
                && slot.roomCapacity() < EduRows.intOr(classRow, "student_count", 0)) {
            throw EduErrors.roomUnavailable("教室容量不足：学生 "
                    + EduRows.intOr(classRow, "student_count", 0) + " 人，教室 "
                    + slot.roomCapacity() + " 座");
        }
        String scheduleId = EduSupport.id("sch");
        List<Map<String, Object>> conflicts = detectConflicts(tenantId, slot, null);
        if (!conflicts.isEmpty()) {
            conflictRecorder.record(tenantId, slot.term(), scheduleId, conflicts);
            return new Outcome(null, conflicts);
        }
        String scheduleNo = "SCH" + slot.term().replace("-", "")
                + sequence.nextPlain("schedule-no").substring(4);
        String conflictStatus = slot.roomId() == null ? "SKIPPED_EAM_UNAVAILABLE" : "NONE";
        Timestamp now = EduSupport.now();
        try {
            jdbc.update("""
                    INSERT INTO edu_schedule (id, tenant_id, schedule_no, term, class_id, course_id,
                        teacher_id, teacher_name, campus_id, room_id, room_name, room_capacity,
                        room_text, weekday, period_start, period_end, week_start, week_end,
                        week_pattern, week_set, status, conflict_status, active_token, version,
                        created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT',
                        ?, 'Y', 0, ?, ?, ?)
                    """, scheduleId, tenantId, scheduleNo, slot.term(), slot.classId(),
                    EduRows.str(classRow, "course_id"), slot.teacherId(), slot.teacherId(),
                    EduRows.str(classRow, "campus_id"), slot.roomId(), slot.roomText(),
                    slot.roomCapacity(), slot.roomText(), slot.weekday(), slot.periodStart(),
                    slot.periodEnd(), slot.weekStart(), slot.weekEnd(), slot.weekPattern(),
                    EduSupport.weekSetText(slot.weeks()), conflictStatus, EduSupport.operatorId(),
                    now, now);
        } catch (DuplicateKeyException ex) {
            throw EduErrors.academicVersion();
        }
        scheduleLog(tenantId, scheduleId, "CREATE", null, slot.teacherId(), null, slot.roomId(),
                null, slotText(slot), "新建排课");
        return Outcome.ok(scheduleView(requireSchedule(tenantId, scheduleId)));
    }

    /**
     * 校验相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Map<String, Object> checkConflicts(ConflictCheckRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        Slot slot = new Slot(EduSupport.term(request.term(), "term"),
                EduSupport.requireText(request.classId(), "classId"),
                EduSupport.requireText(request.teacherId(), "teacherId"),
                EduSupport.trimToNull(request.roomId()), EduSupport.trimToNull(request.roomText()),
                request.roomCapacity(),
                EduSupport.intValue(request.weekday(), 0, "weekday", 1, 7),
                EduSupport.intValue(request.periodStart(), 0, "periodStart", 1, maxPeriods),
                EduSupport.intValue(request.periodEnd(), 0, "periodEnd", 1, maxPeriods),
                EduSupport.intValue(request.weekStart(), 1, "weekStart", 1, maxWeeks),
                EduSupport.intValue(request.weekEnd(), maxWeeks, "weekEnd", 1, maxWeeks),
                request.weekPattern() == null ? "ALL" : request.weekPattern().toUpperCase(),
                EduSupport.expandWeeks(request.weekStart(), request.weekEnd(), request.weekPattern(),
                        request.weeks()));
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("conflicts", detectConflicts(tenantId, slot, request.excludeScheduleId()));
        return result;
    }

    /**
     * 处理排班，入参依次为排班、请求体。
     *
     * @param scheduleId 排班
     *
     * @param request 请求体
     *
     * @return 排班
     */
    public Outcome adjustSchedule(String scheduleId, ScheduleAdjustRequest request) {
        return transactionTemplate.execute(status -> adjustInTx(scheduleId, request));
    }

    private Outcome adjustInTx(String scheduleId, ScheduleAdjustRequest request) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireSchedule(tenantId, scheduleId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        String status = EduRows.str(row, "status");
        if (!List.of("DRAFT", "PUBLISHED").contains(status)) {
            throw EduErrors.academicState("排课状态 " + status + " 不允许调课");
        }
        if (request == null || EduSupport.trimToNull(request.reason()) == null) {
            throw EduErrors.academicParam("调课必须填写 reason");
        }
        Slot slot = new Slot(EduRows.str(row, "term"), EduRows.str(row, "class_id"),
                EduRows.str(row, "teacher_id"),
                request.roomId() == null ? EduRows.str(row, "room_id")
                        : EduSupport.trimToNull(request.roomId()),
                request.roomText() == null ? EduRows.str(row, "room_text")
                        : EduSupport.trimToNull(request.roomText()),
                request.roomCapacity() == null ? EduRows.intOf(row, "room_capacity")
                        : request.roomCapacity(),
                request.weekday() == null ? EduRows.intOr(row, "weekday", 0) : request.weekday(),
                request.periodStart() == null ? EduRows.intOr(row, "period_start", 0)
                        : request.periodStart(),
                request.periodEnd() == null ? EduRows.intOr(row, "period_end", 0)
                        : request.periodEnd(),
                request.weekStart() == null ? EduRows.intOr(row, "week_start", 0)
                        : request.weekStart(),
                request.weekEnd() == null ? EduRows.intOr(row, "week_end", 0) : request.weekEnd(),
                request.weekPattern() == null ? EduRows.str(row, "week_pattern")
                        : request.weekPattern().toUpperCase(),
                request.weekPattern() == null
                        ? EduSupport.parseWeekSet(EduRows.str(row, "week_set"))
                        : EduSupport.expandWeeks(request.weekStart(), request.weekEnd(),
                        request.weekPattern(), null));
        validateSlot(slot);
        List<Map<String, Object>> conflicts = detectConflicts(tenantId, slot, scheduleId);
        if (!conflicts.isEmpty()) {
            conflictRecorder.record(tenantId, slot.term(), scheduleId, conflicts);
            return new Outcome(null, conflicts);
        }
        Timestamp now = EduSupport.now();
        String newId = EduSupport.id("sch");
        String newNo = "SCH" + slot.term().replace("-", "")
                + sequence.nextPlain("schedule-no").substring(4);
        String newStatus = "PUBLISHED".equals(status) ? "PUBLISHED" : "DRAFT";
        jdbc.update("""
                INSERT INTO edu_schedule (id, tenant_id, schedule_no, term, class_id, course_id,
                    teacher_id, teacher_name, campus_id, room_id, room_name, room_capacity, room_text,
                    weekday, period_start, period_end, week_start, week_end, week_pattern, week_set,
                    status, conflict_status, supersedes_schedule_id, adjust_reason, published_at,
                    active_token, version, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'Y',
                    0, ?, ?, ?)
                """, newId, tenantId, newNo, slot.term(), slot.classId(),
                EduRows.str(row, "course_id"), slot.teacherId(), slot.teacherId(),
                EduRows.str(row, "campus_id"), slot.roomId(), slot.roomText(), slot.roomCapacity(),
                slot.roomText(), slot.weekday(), slot.periodStart(), slot.periodEnd(),
                slot.weekStart(), slot.weekEnd(), slot.weekPattern(),
                EduSupport.weekSetText(slot.weeks()), newStatus,
                slot.roomId() == null ? "SKIPPED_EAM_UNAVAILABLE" : "NONE", scheduleId,
                EduSupport.trimToNull(request.reason()),
                "PUBLISHED".equals(newStatus) ? now : null, EduSupport.operatorId(), now, now);
        jdbc.update("""
                UPDATE edu_schedule SET status = CASE WHEN status = 'PUBLISHED' THEN 'ADJUSTED'
                        ELSE 'CANCELLED' END, superseded_by = ?, active_token = NULL,
                    version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, newId, now, tenantId, scheduleId);
        scheduleLog(tenantId, scheduleId, "ADJUST", EduRows.str(row, "teacher_id"),
                slot.teacherId(), EduRows.str(row, "room_id"), slot.roomId(),
                EduRows.str(row, "week_set") + "@" + EduRows.str(row, "weekday") + "-"
                        + EduRows.str(row, "period_start") + "-" + EduRows.str(row, "period_end"),
                slotText(slot), EduSupport.trimToNull(request.reason()));
        scheduleLog(tenantId, newId, "ADJUST", EduRows.str(row, "teacher_id"), slot.teacherId(),
                EduRows.str(row, "room_id"), slot.roomId(), null, slotText(slot),
                EduSupport.trimToNull(request.reason()));
        publishAdjusted(tenantId, newId, "ADJUST", EduRows.str(row, "class_id"), slot,
                EduSupport.trimToNull(request.reason()));
        Map<String, Object> view = scheduleView(requireSchedule(tenantId, newId));
        view.put("supersedesScheduleId", scheduleId);
        return Outcome.ok(view);
    }

    /**
     * 处理相关数据，入参依次为排班、请求体。
     *
     * @param scheduleId 排班
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    public Outcome substituteTeacher(String scheduleId, ScheduleSubstituteRequest request) {
        return transactionTemplate.execute(status -> {
            String tenantId = EduSupport.requireTenant();
            Map<String, Object> row = requireSchedule(tenantId, scheduleId);
            EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
            if (request == null) {
                throw EduErrors.academicParam("请求体不能为空");
            }
            String newTeacher = EduSupport.requireText(request.teacherId(), "teacherId");
            String reason = EduSupport.requireText(request.reason(), "reason");
            String scheduleStatus = EduRows.str(row, "status");
            if (!List.of("DRAFT", "PUBLISHED").contains(scheduleStatus)) {
                throw EduErrors.academicState("排课状态 " + scheduleStatus + " 不允许代课");
            }
            Slot slot = new Slot(EduRows.str(row, "term"), EduRows.str(row, "class_id"),
                    newTeacher, EduRows.str(row, "room_id"), EduRows.str(row, "room_text"),
                    EduRows.intOf(row, "room_capacity"), EduRows.intOr(row, "weekday", 0),
                    EduRows.intOr(row, "period_start", 0), EduRows.intOr(row, "period_end", 0),
                    EduRows.intOr(row, "week_start", 0), EduRows.intOr(row, "week_end", 0),
                    EduRows.str(row, "week_pattern"),
                    EduSupport.parseWeekSet(EduRows.str(row, "week_set")));
            List<Map<String, Object>> conflicts = detectConflicts(tenantId, slot, scheduleId);
            if (!conflicts.isEmpty()) {
                conflictRecorder.record(tenantId, slot.term(), scheduleId, conflicts);
                return new Outcome(null, conflicts);
            }
            Timestamp now = EduSupport.now();
            String newId = EduSupport.id("sch");
            String newNo = "SCH" + slot.term().replace("-", "")
                    + sequence.nextPlain("schedule-no").substring(4);
            String newStatus = "PUBLISHED".equals(scheduleStatus) ? "PUBLISHED" : "DRAFT";
            jdbc.update("""
                    INSERT INTO edu_schedule (id, tenant_id, schedule_no, term, class_id, course_id,
                        teacher_id, teacher_name, campus_id, room_id, room_name, room_capacity,
                        room_text, weekday, period_start, period_end, week_start, week_end,
                        week_pattern, week_set, status, conflict_status, supersedes_schedule_id,
                        adjust_reason, published_at, active_token, version, created_by, created_at,
                        updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        'Y', 0, ?, ?, ?)
                    """, newId, tenantId, newNo, slot.term(), slot.classId(),
                    EduRows.str(row, "course_id"), newTeacher, newTeacher,
                    EduRows.str(row, "campus_id"), slot.roomId(), slot.roomText(),
                    slot.roomCapacity(), slot.roomText(), slot.weekday(), slot.periodStart(),
                    slot.periodEnd(), slot.weekStart(), slot.weekEnd(), slot.weekPattern(),
                    EduSupport.weekSetText(slot.weeks()), newStatus,
                    slot.roomId() == null ? "SKIPPED_EAM_UNAVAILABLE" : "NONE", scheduleId, reason,
                    "PUBLISHED".equals(newStatus) ? now : null, EduSupport.operatorId(), now, now);
            jdbc.update("""
                    UPDATE edu_schedule SET status = CASE WHEN status = 'PUBLISHED' THEN 'ADJUSTED'
                            ELSE 'CANCELLED' END, superseded_by = ?, active_token = NULL,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, newId, now, tenantId, scheduleId);
            scheduleLog(tenantId, scheduleId, "SUBSTITUTE", EduRows.str(row, "teacher_id"),
                    newTeacher, null, null, null, slotText(slot), reason);
            publishAdjusted(tenantId, newId, "SUBSTITUTE", EduRows.str(row, "class_id"), slot, reason);
            Map<String, Object> view = scheduleView(requireSchedule(tenantId, newId));
            view.put("supersedesScheduleId", scheduleId);
            return Outcome.ok(view);
        });
    }

    /**
     * 取消排班，入参依次为排班、变更原因。
     *
     * @param scheduleId 排班
     *
     * @param reason 变更原因
     *
     * @return 排班
     */
    @Transactional
    public Map<String, Object> cancelSchedule(String scheduleId, String reason) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = requireSchedule(tenantId, scheduleId);
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        String status = EduRows.str(row, "status");
        if ("CANCELLED".equals(status)) {
            return scheduleView(row);
        }
        if (!List.of("DRAFT", "PUBLISHED").contains(status)) {
            throw EduErrors.academicState("排课状态 " + status + " 不允许取消");
        }
        if (EduSupport.trimToNull(reason) == null) {
            throw EduErrors.academicParam("取消排课必须填写 reason");
        }
        jdbc.update("""
                UPDATE edu_schedule SET status = 'CANCELLED', active_token = NULL,
                    adjust_reason = ?, version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, reason.trim(), EduSupport.now(), tenantId, scheduleId);
        scheduleLog(tenantId, scheduleId, "CANCEL", null, null, null, null, null, null, reason.trim());
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scheduleId", scheduleId);
        payload.put("term", EduRows.str(row, "term"));
        payload.put("classId", EduRows.str(row, "class_id"));
        payload.put("changeType", "CANCEL");
        payload.put("reason", reason.trim());
        payload.put("revision", EduRows.intOr(row, "version", 0) + 1);
        payload.put("effectiveAt", EduSupport.now().toInstant().toString());
        eventPublisher.publish(EduTopics.SCHEDULE_ADJUSTED, EduTopics.SCHEDULE_ADJUSTED, payload);
        return scheduleView(requireSchedule(tenantId, scheduleId));
    }

    /**
     * 发布相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Outcome publishSchedules(SchedulePublishRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        StringBuilder where = new StringBuilder("""
                 WHERE tenant_id = ? AND term = ? AND status = 'DRAFT'
                """);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(term);
        if (request.classIds() != null && !request.classIds().isEmpty()) {
            where.append(" AND class_id IN (")
                    .append(String.join(",", Collections.nCopies(
                            request.classIds().size(), "?"))).append(")");
            args.addAll(request.classIds());
        }
        if (request.campusId() != null && !request.campusId().isBlank()) {
            where.append(" AND campus_id = ?");
            args.add(request.campusId().trim());
            EduSupport.assertCampus(request.campusId().trim(), "FL220421");
        }
        List<Map<String, Object>> drafts = EduRows.query(jdbc,
                "SELECT id, tenant_id, schedule_no, term, class_id, course_id, teacher_id, teacher_name, campus_id, "
                        + "room_id, room_name, room_capacity, room_text, weekday, period_start, period_end, "
                        + "week_start, week_end, week_pattern, week_set, status, conflict_status, "
                        + "supersedes_schedule_id, superseded_by, adjust_reason, published_at, active_token, "
                        + "version, created_by, created_at, updated_at FROM edu_schedule" + where, args.toArray());
        List<Map<String, Object>> conflicts = new ArrayList<>();
        for (Map<String, Object> draft : drafts) {
            Slot slot = slotOf(draft);
            conflicts.addAll(detectConflicts(tenantId, slot, EduRows.str(draft, "id")));
        }
        if (!conflicts.isEmpty()) {
            conflictRecorder.record(tenantId, term, "publish-" + term, conflicts);
            return new Outcome(null, conflicts);
        }
        Timestamp now = EduSupport.now();
        Set<String> classIds = new HashSet<>();
        for (Map<String, Object> draft : drafts) {
            jdbc.update("""
                    UPDATE edu_schedule SET status = 'PUBLISHED', published_at = ?,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                    """, now, now, tenantId, EduRows.str(draft, "id"));
            classIds.add(EduRows.str(draft, "class_id"));
        }
        for (String classId : classIds) {
            jdbc.update("""
                    UPDATE edu_class SET publish_status = 'PUBLISHED', version = version + 1,
                        updated_at = ? WHERE tenant_id = ? AND id = ?
                    """, now, tenantId, classId);
            Map<String, Object> classRow = requireClass(tenantId, classId);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("classId", classId);
            payload.put("classNo", EduRows.str(classRow, "class_no"));
            payload.put("term", term);
            payload.put("campusId", EduRows.str(classRow, "campus_id"));
            payload.put("publishedAt", now.toInstant().toString());
            payload.put("revision", 1);
            payload.put("effectiveAt", now.toInstant().toString());
            eventPublisher.publish(EduTopics.CLASS_PUBLISHED, EduTopics.CLASS_PUBLISHED, payload);
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("term", term);
        data.put("publishedCount", drafts.size());
        data.put("classIds", classIds);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("term", term);
        payload.put("classIds", new ArrayList<>(classIds));
        payload.put("publishedAt", now.toInstant().toString());
        payload.put("revision", 1);
        payload.put("effectiveAt", now.toInstant().toString());
        eventPublisher.publish(EduTopics.SCHEDULE_PUBLISHED, EduTopics.SCHEDULE_PUBLISHED, payload);
        return new Outcome(data, List.of());
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> unpublishSchedules(SchedulePublishRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        StringBuilder where = new StringBuilder(
                " WHERE tenant_id = ? AND term = ? AND status = 'PUBLISHED'");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(term);
        if (request.classIds() != null && !request.classIds().isEmpty()) {
            where.append(" AND class_id IN (")
                    .append(String.join(",", Collections.nCopies(
                            request.classIds().size(), "?"))).append(")");
            args.addAll(request.classIds());
        }
        List<Map<String, Object>> published = EduRows.query(jdbc, "SELECT id, tenant_id, schedule_no, term, "
                + "class_id, course_id, teacher_id, teacher_name, campus_id, room_id, room_name, room_capacity, "
                + "room_text, weekday, period_start, period_end, week_start, week_end, week_pattern, week_set, "
                + "status, conflict_status, supersedes_schedule_id, superseded_by, adjust_reason, published_at, "
                + "active_token, version, created_by, created_at, updated_at FROM edu_schedule"
                + where, args.toArray());
        Timestamp now = EduSupport.now();
        Set<String> classIds = new HashSet<>();
        for (Map<String, Object> schedule : published) {
            jdbc.update("""
                    UPDATE edu_schedule SET status = 'DRAFT', published_at = NULL,
                        version = version + 1, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                    """, now, tenantId, EduRows.str(schedule, "id"));
            classIds.add(EduRows.str(schedule, "class_id"));
            scheduleLog(tenantId, EduRows.str(schedule, "id"), "UNPUBLISH", null, null, null, null,
                    null, null, "撤回课表发布");
        }
        for (String classId : classIds) {
            Integer remaining = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM edu_schedule WHERE tenant_id = ? AND class_id = ?
                      AND status = 'PUBLISHED'
                    """, Integer.class, tenantId, classId);
            if (remaining == null || remaining == 0) {
                jdbc.update("""
                        UPDATE edu_class SET publish_status = 'DRAFT', version = version + 1,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, now, tenantId, classId);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("term", term);
        data.put("unpublishedCount", published.size());
        data.put("classIds", classIds);
        return data;
    }

    public Map<String, Object> timetable(String term, String classId, String teacherId,
                                         String studentId, Integer week) {
        String tenantId = EduSupport.requireTenant();
        String resolvedTerm = EduSupport.term(term, "term");
        StringBuilder where = new StringBuilder(
                " WHERE tenant_id = ? AND term = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(resolvedTerm);
        boolean privileged = EduSupport.hasPermission("edu:academic:schedule");
        if (!privileged) {
            where.append(" AND status = 'PUBLISHED'");
        } else {
            where.append(" AND status IN ('DRAFT','PUBLISHED')");
        }
        if (classId != null && !classId.isBlank()) {
            where.append(" AND class_id = ?");
            args.add(classId.trim());
        }
        if (teacherId != null && !teacherId.isBlank()) {
            where.append(" AND teacher_id = ?");
            args.add(teacherId.trim());
        }
        if (studentId != null && !studentId.isBlank()) {
            where.append("""
                     AND class_id IN (SELECT class_id FROM edu_class_member
                        WHERE tenant_id = ? AND student_id = ?)
                    """);
            args.add(tenantId);
            args.add(studentId.trim());
        }
        List<Map<String, Object>> rows = EduRows.query(jdbc,
                "SELECT id, tenant_id, schedule_no, term, class_id, course_id, teacher_id, teacher_name, campus_id, "
                        + "room_id, room_name, room_capacity, room_text, weekday, period_start, period_end, "
                        + "week_start, week_end, week_pattern, week_set, status, conflict_status, "
                        + "supersedes_schedule_id, superseded_by, adjust_reason, published_at, active_token, "
                        + "version, created_by, "
                        + "created_at, updated_at FROM edu_schedule" + where + " ORDER BY weekday, "
                        + "period_start", args.toArray());
        List<Map<String, Object>> items = rows.stream()
                .filter(row -> week == null || EduSupport.parseWeekSet(EduRows.str(row, "week_set"))
                        .contains(week))
                .map(row -> {
                    Map<String, Object> view = scheduleView(row);
                    Map<String, Object> course = EduRows.one(jdbc,
                            "SELECT name FROM edu_course WHERE tenant_id = ? AND id = ?",
                            tenantId, EduRows.str(row, "course_id"));
                    view.put("courseName", course == null ? null : EduRows.str(course, "name"));
                    return view;
                }).toList();
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("term", resolvedTerm);
        result.put("week", week);
        result.put("items", items);
        return result;
    }

    public Map<String, Object> listSchedules(String term, String classId, String teacherId,
                                             String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (classId != null && !classId.isBlank()) {
            where.append(" AND class_id = ?");
            args.add(classId.trim());
        }
        if (teacherId != null && !teacherId.isBlank()) {
            where.append(" AND teacher_id = ?");
            args.add(teacherId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.SCHEDULE_STATUSES, "status", null));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_schedule" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, schedule_no, term, class_id, course_id, teacher_id, teacher_name, campus_id, "
                        + "room_id, room_name, room_capacity, room_text, weekday, period_start, period_end, "
                        + "week_start, week_end, week_pattern, week_set, status, conflict_status, "
                        + "supersedes_schedule_id, superseded_by, adjust_reason, published_at, active_token, "
                        + "version, created_by, created_at, updated_at FROM edu_schedule" + where
                        + " ORDER BY weekday, period_start LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::scheduleView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    /**
     * 处理批次排班，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次排班
     */
    public Outcome batchSchedule(ScheduleBatchRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw EduErrors.academicParam("items 不能为空");
        }
        if (request.items().size() > batchMax) {
            throw EduErrors.academicCapacity("单批排课不得超过 " + batchMax + " 条");
        }
        boolean dryRun = Boolean.TRUE.equals(request.dryRun());
        int created = 0;
        List<Map<String, Object>> failures = new ArrayList<>();
        for (int i = 0; i < request.items().size(); i++) {
            ScheduleRequest item = request.items().get(i);
            try {
                if (dryRun) {
                    Slot slot = slotOf(item);
                    List<Map<String, Object>> conflicts = detectConflicts(tenantId, slot, null);
                    if (!conflicts.isEmpty()) {
                        throw EduErrors.scheduleConflict("冲突：" + conflicts.size() + " 处");
                    }
                    created++;
                } else {
                    Outcome outcome = transactionTemplate.execute(status ->
                            createScheduleInTx(item));
                    if (outcome != null && outcome.hasConflicts()) {
                        throw EduErrors.scheduleConflict("冲突：" + outcome.conflicts().size() + " 处");
                    }
                    created++;
                }
            } catch (ApiException ex) {
                Map<String, Object> failure = new LinkedHashMap<>();
                failure.put("index", i);
                failure.put("code", ex.getCode());
                failure.put("reason", ex.getMessage());
                failures.add(failure);
            }
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("total", request.items().size());
        data.put("succeeded", created);
        data.put("failed", failures.size());
        data.put("dryRun", dryRun);
        data.put("failures", failures);
        return Outcome.ok(data);
    }

    // ---------------------------------------------------------------- 考务

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> createExam(ExamRequest request) {
        String tenantId = EduSupport.requireTenant();
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        Map<String, Object> classRow = requireClass(tenantId,
                EduSupport.requireText(request.classId(), "classId"));
        EduSupport.assertCampus(EduRows.str(classRow, "campus_id"), "FL220421");
        if (!term.equals(EduRows.str(classRow, "term"))) {
            throw EduErrors.academicParam("考试学期与班级学期不一致");
        }
        String courseId = request.courseId() == null
                ? EduRows.str(classRow, "course_id")
                : EduSupport.requireText(request.courseId(), "courseId");
        if (courseId == null) {
            throw EduErrors.academicParam("课程不能为空");
        }
        String examType = EduSupport.enumValue(request.examType(), EduSupport.EXAM_TYPES,
                "examType", null);
        LocalDate examDate = EduSupport.requireDate(request.examDate(), "examDate");
        String startTime = EduSupport.requireText(request.startTime(), "startTime");
        String endTime = EduSupport.requireText(request.endTime(), "endTime");
        if (endTime.compareTo(startTime) <= 0) {
            throw EduErrors.academicParam("结束时间必须晚于开始时间");
        }
        String roomText = EduSupport.requireText(request.roomText(), "roomText");
        List<String> invigilators = request.invigilatorIds() == null ? List.of()
                : request.invigilatorIds();
        if (invigilators.isEmpty()) {
            throw EduErrors.academicParam("监考人员 invigilatorIds 必填");
        }
        int studentCount = request.studentCount() == null
                ? EduRows.intOr(classRow, "student_count", 0) : request.studentCount();
        String roomId = EduSupport.trimToNull(request.roomId());
        if (roomId != null) {
            Map<String, Object> roomConflict = EduRows.one(jdbc, """
                    SELECT exam_no FROM edu_exam WHERE tenant_id = ? AND term = ? AND room_id = ?
                      AND exam_date = ? AND status <> 'CANCELLED' AND start_time = ?
                    """, tenantId, term, roomId, Date.valueOf(examDate), startTime);
            if (roomConflict != null) {
                throw EduErrors.examConflict("考场时段已被占用：" + EduRows.str(roomConflict, "exam_no"));
            }
        }
        Map<String, Object> classConflict = EduRows.one(jdbc, """
                SELECT exam_no FROM edu_exam WHERE tenant_id = ? AND class_id = ? AND exam_date = ?
                  AND status <> 'CANCELLED' AND start_time < ? AND end_time > ?
                """, tenantId, EduRows.str(classRow, "id"), Date.valueOf(examDate),
                endTime, startTime);
        if (classConflict != null) {
            throw EduErrors.examConflict("班级该时段已有考试：" + EduRows.str(classConflict, "exam_no"));
        }
        for (String invigilator : invigilators) {
            Map<String, Object> duty = EduRows.one(jdbc, """
                    SELECT exam_no FROM edu_exam WHERE tenant_id = ? AND exam_date = ?
                      AND status <> 'CANCELLED' AND start_time < ? AND end_time > ?
                      AND invigilator_ids LIKE ?
                    """, tenantId, Date.valueOf(examDate), endTime, startTime,
                    "%" + invigilator + "%");
            if (duty != null) {
                throw EduErrors.examConflict("监考 " + invigilator + " 该时段已有监考："
                        + EduRows.str(duty, "exam_no"));
            }
        }
        if (examBlockOnClassConflict) {
            int weekday = examDate.getDayOfWeek().getValue();
            int[] periods = periodsOf(startTime);
            Map<String, Object> classSchedule = EduRows.one(jdbc, """
                    SELECT schedule_no FROM edu_schedule WHERE tenant_id = ? AND class_id = ?
                      AND weekday = ? AND status = 'PUBLISHED' AND period_start <= ?
                      AND period_end >= ?
                    """, tenantId, EduRows.str(classRow, "id"), weekday, periods[1], periods[0]);
            if (classSchedule != null) {
                throw EduErrors.examConflict("与班级课表冲突：" + EduRows.str(classSchedule, "schedule_no"));
            }
        }
        String examId = EduSupport.id("exm");
        String examNo = "EXM" + examDate.toString().replace("-", "")
                + sequence.nextPlain("exam-no").substring(4);
        jdbc.update("""
                INSERT INTO edu_exam (id, tenant_id, exam_no, term, course_id, class_id, exam_type,
                    exam_date, start_time, end_time, room_id, room_text, invigilator_ids,
                    student_count, status, version, created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', 0, ?, ?, ?)
                """, examId, tenantId, examNo, term, courseId, EduRows.str(classRow, "id"), examType,
                Date.valueOf(examDate), startTime, endTime, roomId, roomText,
                EduSupport.jsonList(invigilators), studentCount, EduSupport.operatorId(),
                EduSupport.now(), EduSupport.now());
        return examView(requireExam(tenantId, examId));
    }

    /**
     * 发布相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> publishExam(String examId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> exam = requireExam(tenantId, examId);
        if ("PUBLISHED".equals(EduRows.str(exam, "status"))) {
            return examView(exam);
        }
        int updated = jdbc.update("""
                UPDATE edu_exam SET status = 'PUBLISHED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PLANNED'
                """, EduSupport.now(), tenantId, examId);
        if (updated == 0) {
            throw EduErrors.academicState("考试状态 " + EduRows.str(exam, "status") + " 不允许发布");
        }
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("examId", examId);
        payload.put("examNo", EduRows.str(exam, "exam_no"));
        payload.put("term", EduRows.str(exam, "term"));
        payload.put("classId", EduRows.str(exam, "class_id"));
        payload.put("roomId", EduRows.str(exam, "room_id"));
        payload.put("examDate", EduRows.isoDate(exam, "exam_date"));
        payload.put("startTime", EduRows.str(exam, "start_time"));
        payload.put("endTime", EduRows.str(exam, "end_time"));
        payload.put("invigilatorIds", EduRows.str(exam, "invigilator_ids"));
        payload.put("revision", EduRows.intOr(exam, "version", 0) + 1);
        payload.put("effectiveAt", EduSupport.now().toInstant().toString());
        eventPublisher.publish(EduTopics.EXAM_ARRANGED, EduTopics.EXAM_ARRANGED, payload);
        return examView(requireExam(tenantId, examId));
    }

    /**
     * 取消相关数据，入参依次为examId 入参、变更原因。
     *
     * @param examId examId 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> cancelExam(String examId, String reason) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> exam = requireExam(tenantId, examId);
        if ("CANCELLED".equals(EduRows.str(exam, "status"))) {
            return examView(exam);
        }
        int updated = jdbc.update("""
                UPDATE edu_exam SET status = 'CANCELLED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status IN ('PLANNED','PUBLISHED')
                """, EduSupport.now(), tenantId, examId);
        if (updated == 0) {
            throw EduErrors.academicState("考试状态 " + EduRows.str(exam, "status") + " 不允许取消");
        }
        return examView(requireExam(tenantId, examId));
    }

    /**
     * 处理相关数据，入参依次为examId 入参。
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public Map<String, Object> finishExam(String examId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> exam = requireExam(tenantId, examId);
        if ("FINISHED".equals(EduRows.str(exam, "status"))) {
            return examView(exam);
        }
        int updated = jdbc.update("""
                UPDATE edu_exam SET status = 'FINISHED', version = version + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PUBLISHED'
                """, EduSupport.now(), tenantId, examId);
        if (updated == 0) {
            throw EduErrors.academicState("考试状态 " + EduRows.str(exam, "status") + " 不允许结束");
        }
        return examView(requireExam(tenantId, examId));
    }

    public Map<String, Object> listExams(String term, String classId, String dateFrom,
                                         String dateTo, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (term != null && !term.isBlank()) {
            where.append(" AND term = ?");
            args.add(EduSupport.term(term, "term"));
        }
        if (classId != null && !classId.isBlank()) {
            where.append(" AND class_id = ?");
            args.add(classId.trim());
        }
        LocalDate from = EduSupport.date(dateFrom, "dateFrom", null);
        LocalDate to = EduSupport.date(dateTo, "dateTo", null);
        if (from != null) {
            where.append(" AND exam_date >= ?");
            args.add(Date.valueOf(from));
        }
        if (to != null) {
            where.append(" AND exam_date <= ?");
            args.add(Date.valueOf(to));
        }
        appendCampusScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_exam" + where, Integer.class,
                args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Map<String, Object>> items = EduRows.query(jdbc,
                "SELECT id, tenant_id, exam_no, term, course_id, class_id, exam_type, exam_date, start_time, "
                        + "end_time, room_id, room_text, invigilator_ids, student_count, status, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_exam" + where + " ORDER BY exam_date, start_time LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::examView).toList();
        return EduSupport.page(items, total == null ? 0 : total, currentPage, pageSize);
    }

    // ---------------------------------------------------------------- 冲突检测

    private List<Map<String, Object>> detectConflicts(String tenantId, Slot slot,
                                                      String excludeScheduleId) {
        String sql = """
                SELECT s.*, c.name AS course_name FROM edu_schedule s
                LEFT JOIN edu_course c ON c.id = s.course_id AND c.tenant_id = s.tenant_id
                WHERE s.tenant_id = ? AND s.term = ? AND s.weekday = ?
                  AND s.status IN ('DRAFT','PUBLISHED')
                  AND s.period_start <= ? AND s.period_end >= ?
                  AND (s.teacher_id = ? OR s.class_id = ?
                       OR (s.room_id IS NOT NULL AND s.room_id = ?))
                """;
        List<Map<String, Object>> candidates = EduRows.query(jdbc, sql, tenantId, slot.term(),
                slot.weekday(), slot.periodEnd(), slot.periodStart(), slot.teacherId(),
                slot.classId(), slot.roomId());
        Set<Integer> newWeeks = new HashSet<>(slot.weeks());
        List<Map<String, Object>> conflicts = new ArrayList<>();
        for (Map<String, Object> candidate : candidates) {
            if (excludeScheduleId != null
                    && excludeScheduleId.equals(EduRows.str(candidate, "id"))) {
                continue;
            }
            List<Integer> overlap = new ArrayList<>();
            for (Integer week : EduSupport.parseWeekSet(EduRows.str(candidate, "week_set"))) {
                if (newWeeks.contains(week)) {
                    overlap.add(week);
                }
            }
            if (overlap.isEmpty()) {
                continue;
            }
            if (slot.teacherId().equals(EduRows.str(candidate, "teacher_id"))) {
                conflicts.add(conflictMap("TEACHER", candidate, overlap, slot));
            }
            if (slot.classId().equals(EduRows.str(candidate, "class_id"))) {
                conflicts.add(conflictMap("CLASS", candidate, overlap, slot));
            }
            if (slot.roomId() != null && slot.roomId().equals(EduRows.str(candidate, "room_id"))) {
                conflicts.add(conflictMap("ROOM", candidate, overlap, slot));
            }
        }
        return conflicts;
    }

    private Map<String, Object> conflictMap(String type, Map<String, Object> candidate,
                                            List<Integer> overlap, Slot slot) {
        Map<String, Object> conflict = new LinkedHashMap<>();
        conflict.put("conflictType", type);
        conflict.put("conflictingScheduleId", EduRows.str(candidate, "id"));
        conflict.put("conflictingScheduleNo", EduRows.str(candidate, "schedule_no"));
        conflict.put("courseName", EduRows.str(candidate, "course_name"));
        conflict.put("classId", EduRows.str(candidate, "class_id"));
        conflict.put("teacherId", EduRows.str(candidate, "teacher_id"));
        conflict.put("roomId", EduRows.str(candidate, "room_id"));
        conflict.put("weekday", EduRows.intOr(candidate, "weekday", 0));
        conflict.put("periodStart", EduRows.intOr(candidate, "period_start", 0));
        conflict.put("periodEnd", EduRows.intOr(candidate, "period_end", 0));
        conflict.put("overlapWeeks", overlap);
        String dimension = switch (type) {
            case "TEACHER" -> "教师";
            case "CLASS" -> "班级";
            default -> "教室";
        };
        conflict.put("detail", dimension + "冲突：" + EduRows.str(candidate, "course_name")
                + "（" + EduRows.str(candidate, "schedule_no") + "）星期"
                + slot.weekday() + " 第" + slot.periodStart() + "-" + slot.periodEnd()
                + " 节，重叠周次 " + overlap);
        return conflict;
    }

    private Slot slotOf(ScheduleRequest request) {
        if (request == null) {
            throw EduErrors.academicParam("请求体不能为空");
        }
        String term = EduSupport.term(request.term(), "term");
        String classId = EduSupport.requireText(request.classId(), "classId");
        String teacherId = EduSupport.requireText(request.teacherId(), "teacherId");
        Integer weekday = EduSupport.intValue(request.weekday(), 0, "weekday", 1, 7);
        Integer periodStart = EduSupport.intValue(request.periodStart(), 0, "periodStart", 1,
                maxPeriods);
        Integer periodEnd = EduSupport.intValue(request.periodEnd(), 0, "periodEnd", 1, maxPeriods);
        if (periodStart > periodEnd) {
            throw EduErrors.academicParam("periodStart 不能大于 periodEnd");
        }
        int weekStart = EduSupport.intValue(request.weekStart(), 1, "weekStart", 1, maxWeeks);
        int weekEnd = EduSupport.intValue(request.weekEnd(), maxWeeks, "weekEnd", 1, maxWeeks);
        String pattern = request.weekPattern() == null ? "ALL" : request.weekPattern().toUpperCase();
        if (!EduSupport.WEEK_PATTERNS.contains(pattern)) {
            throw EduErrors.academicParam("weekPattern 取值非法");
        }
        List<Integer> weeks = EduSupport.expandWeeks(weekStart, weekEnd, pattern, request.weeks());
        String roomId = EduSupport.trimToNull(request.roomId());
        String roomText = EduSupport.trimToNull(request.roomText());
        if (roomId == null && roomText == null) {
            throw EduErrors.academicParam("roomId 与 roomText 至少填写一项");
        }
        if (request.roomCapacity() != null && request.roomCapacity() <= 0) {
            throw EduErrors.academicParam("roomCapacity 必须大于 0");
        }
        return new Slot(term, classId, teacherId, roomId, roomText, request.roomCapacity(), weekday,
                periodStart, periodEnd, weekStart, weekEnd, pattern, weeks);
    }

    private Slot slotOf(Map<String, Object> row) {
        return new Slot(EduRows.str(row, "term"), EduRows.str(row, "class_id"),
                EduRows.str(row, "teacher_id"), EduRows.str(row, "room_id"),
                EduRows.str(row, "room_text"), EduRows.intOf(row, "room_capacity"),
                EduRows.intOr(row, "weekday", 0), EduRows.intOr(row, "period_start", 0),
                EduRows.intOr(row, "period_end", 0), EduRows.intOr(row, "week_start", 0),
                EduRows.intOr(row, "week_end", 0), EduRows.str(row, "week_pattern"),
                EduSupport.parseWeekSet(EduRows.str(row, "week_set")));
    }

    private void validateSlot(Slot slot) {
        if (slot.weekday() < 1 || slot.weekday() > 7) {
            throw EduErrors.academicParam("weekday 取值范围为 1-7");
        }
        if (slot.periodStart() < 1 || slot.periodEnd() > maxPeriods
                || slot.periodStart() > slot.periodEnd()) {
            throw EduErrors.academicParam("节次非法");
        }
        if (slot.weekStart() < 1 || slot.weekEnd() > maxWeeks || slot.weekStart() > slot.weekEnd()) {
            throw EduErrors.academicParam("周次非法");
        }
        if (slot.weeks().isEmpty()) {
            throw EduErrors.academicParam("周次集合不能为空");
        }
    }

    // ---------------------------------------------------------------- 私有

    private void publishAdjusted(String tenantId, String scheduleId, String changeType,
                                 String classId, Slot slot, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("scheduleId", scheduleId);
        payload.put("term", slot.term());
        payload.put("classId", classId);
        payload.put("teacherId", slot.teacherId());
        payload.put("roomId", slot.roomId());
        payload.put("weekday", slot.weekday());
        payload.put("periodStart", slot.periodStart());
        payload.put("periodEnd", slot.periodEnd());
        payload.put("changeType", changeType);
        payload.put("reason", reason);
        payload.put("revision", 1);
        payload.put("effectiveAt", EduSupport.now().toInstant().toString());
        eventPublisher.publish(EduTopics.SCHEDULE_ADJUSTED, EduTopics.SCHEDULE_ADJUSTED, payload);
    }

    private void scheduleLog(String tenantId, String scheduleId, String action, String fromTeacher,
                             String toTeacher, String fromRoom, String toRoom, String fromSlot,
                             String toSlot, String reason) {
        jdbc.update("""
                INSERT INTO edu_schedule_log (id, tenant_id, schedule_id, action, from_teacher_id,
                    to_teacher_id, from_room_id, to_room_id, from_slot, to_slot, operator_id,
                    operator_name, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, EduSupport.id("slg"), tenantId, scheduleId, action, fromTeacher, toTeacher,
                fromRoom, toRoom, fromSlot, toSlot, EduSupport.operatorId(),
                EduSupport.operatorName(), reason, EduSupport.now());
    }

    private String slotText(Slot slot) {
        return "D" + slot.weekday() + "P" + slot.periodStart() + "-" + slot.periodEnd()
                + "W" + EduSupport.weekSetText(slot.weeks());
    }

    private int[] periodsOf(String startTime) {
        String hourText = startTime.contains(":") ? startTime.substring(0, startTime.indexOf(':'))
                : startTime;
        int hour;
        try {
            hour = Integer.parseInt(hourText);
        } catch (NumberFormatException ex) {
            throw EduErrors.academicParam("startTime 必须为 HH:mm 格式");
        }
        if (hour < 10) {
            return new int[]{1, 2};
        }
        if (hour < 12) {
            return new int[]{3, 4};
        }
        if (hour < 14) {
            return new int[]{5, 6};
        }
        if (hour < 16) {
            return new int[]{7, 8};
        }
        return new int[]{9, 10};
    }

    Map<String, Object> requireCourse(String tenantId, String courseId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, course_code, name, credits, total_hours, theory_hours, practice_hours, "
                        + "course_type, assessment_type, department_id, is_active, remark, version, created_by, "
                        + "created_at, "
                        + "updated_at FROM edu_course WHERE tenant_id = ? AND id = ?", tenantId, courseId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return row;
    }

    Map<String, Object> requireTeachingPlan(String tenantId, String planId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, plan_no, term, school_year, course_id, department_id, major_code, grade, "
                        + "credits, total_hours, weekly_hours, start_week, end_week, week_pattern, assessment_type, "
                        + "teacher_id, teacher_name, status, version, created_by, created_at, "
                        + "updated_at FROM edu_teaching_plan WHERE tenant_id = ? AND id = ?", tenantId, planId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return row;
    }

    Map<String, Object> requireClass(String tenantId, String classId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, class_no, class_name, class_type, term, course_id, teaching_plan_id, "
                        + "teacher_id, teacher_name, campus_id, department_id, major_code, grade, capacity, "
                        + "student_count, status, publish_status, head_teacher_id, version, created_by, created_at, "
                        + "updated_at FROM edu_class WHERE tenant_id = ? AND id = ?", tenantId, classId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return row;
    }

    Map<String, Object> requireSchedule(String tenantId, String scheduleId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, schedule_no, term, class_id, course_id, teacher_id, teacher_name, campus_id, "
                        + "room_id, room_name, room_capacity, room_text, weekday, period_start, period_end, "
                        + "week_start, week_end, week_pattern, week_set, status, conflict_status, "
                        + "supersedes_schedule_id, superseded_by, adjust_reason, published_at, active_token, "
                        + "version, created_by, created_at, "
                        + "updated_at FROM edu_schedule WHERE tenant_id = ? AND id = ?", tenantId, scheduleId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return row;
    }

    Map<String, Object> requireExam(String tenantId, String examId) {
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, exam_no, term, course_id, class_id, exam_type, exam_date, start_time, "
                        + "end_time, room_id, room_text, invigilator_ids, student_count, status, version, "
                        + "created_by, created_at, "
                        + "updated_at FROM edu_exam WHERE tenant_id = ? AND id = ?", tenantId, examId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return row;
    }

    private Map<String, Object> courseView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("courseId", EduRows.str(row, "id"));
        view.put("courseCode", EduRows.str(row, "course_code"));
        view.put("name", EduRows.str(row, "name"));
        view.put("credits", EduRows.dec(row, "credits"));
        view.put("totalHours", EduRows.intOr(row, "total_hours", 0));
        view.put("theoryHours", EduRows.intOr(row, "theory_hours", 0));
        view.put("practiceHours", EduRows.intOr(row, "practice_hours", 0));
        view.put("courseType", EduRows.str(row, "course_type"));
        view.put("assessmentType", EduRows.str(row, "assessment_type"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("isActive", EduRows.bool(row, "is_active"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    private Map<String, Object> teachingPlanView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("teachingPlanId", EduRows.str(row, "id"));
        view.put("planNo", EduRows.str(row, "plan_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("courseId", EduRows.str(row, "course_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("grade", EduRows.str(row, "grade"));
        view.put("credits", EduRows.dec(row, "credits"));
        view.put("totalHours", EduRows.intOr(row, "total_hours", 0));
        view.put("weeklyHours", EduRows.dec(row, "weekly_hours"));
        view.put("startWeek", EduRows.intOr(row, "start_week", 0));
        view.put("endWeek", EduRows.intOr(row, "end_week", 0));
        view.put("weekPattern", EduRows.str(row, "week_pattern"));
        view.put("assessmentType", EduRows.str(row, "assessment_type"));
        view.put("teacherId", EduRows.str(row, "teacher_id"));
        view.put("status", EduRows.str(row, "status"));
        return view;
    }

    private Map<String, Object> classView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("classId", EduRows.str(row, "id"));
        view.put("classNo", EduRows.str(row, "class_no"));
        view.put("className", EduRows.str(row, "class_name"));
        view.put("classType", EduRows.str(row, "class_type"));
        view.put("term", EduRows.str(row, "term"));
        view.put("courseId", EduRows.str(row, "course_id"));
        view.put("teachingPlanId", EduRows.str(row, "teaching_plan_id"));
        view.put("teacherId", EduRows.str(row, "teacher_id"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("departmentId", EduRows.str(row, "department_id"));
        view.put("majorCode", EduRows.str(row, "major_code"));
        view.put("grade", EduRows.str(row, "grade"));
        view.put("capacity", EduRows.intOr(row, "capacity", 0));
        view.put("studentCount", EduRows.intOr(row, "student_count", 0));
        view.put("status", EduRows.str(row, "status"));
        view.put("publishStatus", EduRows.str(row, "publish_status"));
        view.put("headTeacherId", EduRows.str(row, "head_teacher_id"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    private Map<String, Object> scheduleView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("scheduleId", EduRows.str(row, "id"));
        view.put("scheduleNo", EduRows.str(row, "schedule_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("classId", EduRows.str(row, "class_id"));
        view.put("courseId", EduRows.str(row, "course_id"));
        view.put("teacherId", EduRows.str(row, "teacher_id"));
        view.put("campusId", EduRows.str(row, "campus_id"));
        view.put("roomId", EduRows.str(row, "room_id"));
        view.put("roomText", EduRows.str(row, "room_text"));
        view.put("weekday", EduRows.intOr(row, "weekday", 0));
        view.put("periodStart", EduRows.intOr(row, "period_start", 0));
        view.put("periodEnd", EduRows.intOr(row, "period_end", 0));
        view.put("weekStart", EduRows.intOr(row, "week_start", 0));
        view.put("weekEnd", EduRows.intOr(row, "week_end", 0));
        view.put("weekPattern", EduRows.str(row, "week_pattern"));
        view.put("weekSet", EduRows.str(row, "week_set"));
        view.put("status", EduRows.str(row, "status"));
        view.put("conflictStatus", EduRows.str(row, "conflict_status"));
        view.put("supersedesScheduleId", EduRows.str(row, "supersedes_schedule_id"));
        view.put("supersededBy", EduRows.str(row, "superseded_by"));
        view.put("publishedAt", EduRows.iso(row, "published_at"));
        view.put("version", EduRows.intOr(row, "version", 0));
        return view;
    }

    private Map<String, Object> examView(Map<String, Object> row) {
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("examId", EduRows.str(row, "id"));
        view.put("examNo", EduRows.str(row, "exam_no"));
        view.put("term", EduRows.str(row, "term"));
        view.put("courseId", EduRows.str(row, "course_id"));
        view.put("classId", EduRows.str(row, "class_id"));
        view.put("examType", EduRows.str(row, "exam_type"));
        view.put("examDate", EduRows.isoDate(row, "exam_date"));
        view.put("startTime", EduRows.str(row, "start_time"));
        view.put("endTime", EduRows.str(row, "end_time"));
        view.put("roomId", EduRows.str(row, "room_id"));
        view.put("roomText", EduRows.str(row, "room_text"));
        view.put("invigilatorIds", EduRows.str(row, "invigilator_ids"));
        view.put("studentCount", EduRows.intOr(row, "student_count", 0));
        view.put("status", EduRows.str(row, "status"));
        return view;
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
     * 统一搜索索引投影：班级名称/班号/教师可检索，权限点 edu:academic:read，单元 EDU-ACA。
     */
    private void indexClass(Map<String, Object> row) {
        String classId = EduRows.str(row, "id");
        String classNo = EduRows.str(row, "class_no");
        String className = EduRows.str(row, "class_name");
        Map<String, Object> doc = SearchIndexEvents.document("edu.class", classId, className,
                classNo + " · " + EduRows.str(row, "term"), "EDU-ACA", "edu:academic:read");
        SearchIndexEvents.with(doc, "body", "教师 " + EduRows.str(row, "teacher_name")
                + " 院系 " + EduRows.str(row, "department_id")
                + " 专业 " + EduRows.str(row, "major_code"));
        SearchIndexEvents.with(doc, "ownerId", EduSupport.operatorId());
        SearchIndexEvents.with(doc, "orgId", EduRows.str(row, "campus_id"));
        SearchIndexEvents.with(doc, "orgPath", EduRows.str(row, "campus_id") == null ? null
                : "/" + EduRows.str(row, "campus_id"));
        SearchIndexEvents.with(doc, "status", EduRows.str(row, "status"));
        SearchIndexEvents.with(doc, "keywords",
                SearchIndexEvents.keywords(classNo, className, EduRows.str(row, "teacher_name")));
        SearchIndexEvents.with(doc, "url", "/apps/edu?tab=academic-classes&id=" + classId);
        doc.put("version", EduRows.intOr(row, "version", 0) + 1);
        doc.put("updatedAt", Instant.now().toString());
        eventPublisher.publish(SearchIndexEvents.TOPIC, SearchIndexEvents.UPDATED, doc);
    }

    private record Slot(String term, String classId, String teacherId, String roomId,
                        String roomText, Integer roomCapacity, int weekday, int periodStart,
                        int periodEnd, int weekStart, int weekEnd, String weekPattern,
                        List<Integer> weeks) {
    }
}

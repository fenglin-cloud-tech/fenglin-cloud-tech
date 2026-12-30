package com.fenglin.cloud.hcm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 培训与学习数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 * 计划与班次按部门数据范围收窄，报名、学时与档案通过员工所属部门继承可见范围。
 */
@Repository
public class TrainingRepository {

    private static final String COURSE_COLUMNS = """
            c.id, c.tenant_id, c.course_no, c.title, c.category, c.delivery_mode, c.provider,
            c.credit_hours, c.compliance_flag, c.status, c.description, c.target_audience,
            c.cover_article_id, c.owner_employee_id, c.created_by, c.created_at,
            (SELECT COUNT(*) FROM trn_course_material m
              WHERE m.tenant_id = c.tenant_id AND m.course_id = c.id) AS material_count
            """;

    private static final String MATERIAL_COLUMNS = """
            id, tenant_id, course_id, title, material_type, article_id, file_name, content_type,
            size_bytes, storage_key, duration_minutes, sort_order, created_at
            """;

    private static final String INSTRUCTOR_COLUMNS = """
            id, tenant_id, instructor_no, name, instructor_type, employee_id, organization, title,
            mobile, email, expertise, status, created_at
            """;

    private static final String PLAN_COLUMNS = """
            p.id, p.tenant_id, p.plan_no, p.name, p.plan_year, p.period_start, p.period_end,
            p.department_id, p.owner_employee_id, p.budget_amount, p.used_amount, p.currency,
            p.status, p.approval_comment, p.approved_by, p.approved_at, p.created_by, p.created_at,
            (SELECT d.name FROM hcm_department d
              WHERE d.tenant_id = p.tenant_id AND d.id = p.department_id) AS department_name
            """;

    private static final String SESSION_COLUMNS = """
            s.id, s.tenant_id, s.session_no, s.plan_id, s.course_id, s.instructor_id, s.title,
            s.start_at, s.end_at, s.location, s.delivery_mode, s.capacity, s.cost_amount, s.status,
            s.schedule_note, s.created_by, s.created_at,
            (SELECT p.plan_no FROM trn_plan p
              WHERE p.tenant_id = s.tenant_id AND p.id = s.plan_id) AS plan_no,
            (SELECT c.title FROM trn_course c
              WHERE c.tenant_id = s.tenant_id AND c.id = s.course_id) AS course_title,
            (SELECT i.name FROM trn_instructor i
              WHERE i.tenant_id = s.tenant_id AND i.id = s.instructor_id) AS instructor_name,
            (SELECT COUNT(*) FROM trn_enrollment e
              WHERE e.tenant_id = s.tenant_id AND e.session_id = s.id
                AND e.status IN ('APPROVED', 'COMPLETED')) AS enrolled_count
            """;

    private static final String ENROLLMENT_COLUMNS = """
            e.id, e.tenant_id, e.session_id, e.employee_id, e.plan_id, e.status, e.source,
            e.approval_comment, e.approved_by, e.approved_at, e.enrolled_at, e.created_at,
            (SELECT s.session_no FROM trn_session s
              WHERE s.tenant_id = e.tenant_id AND s.id = e.session_id) AS session_no,
            (SELECT emp.name FROM hcm_employee emp
              WHERE emp.tenant_id = e.tenant_id AND emp.id = e.employee_id) AS employee_name
            """;

    private static final String ATTENDANCE_COLUMNS = """
            a.id, a.tenant_id, a.session_id, a.employee_id, a.enrollment_id, a.check_in_at,
            a.check_out_at, a.status, a.earned_hours, a.remark, a.created_at,
            (SELECT emp.name FROM hcm_employee emp
              WHERE emp.tenant_id = a.tenant_id AND emp.id = a.employee_id) AS employee_name
            """;

    private static final String EXAM_COLUMNS = """
            x.id, x.tenant_id, x.course_id, x.session_id, x.title, x.exam_type, x.pass_score,
            x.duration_minutes, x.status, x.published_at, x.created_by, x.created_at,
            (SELECT c.title FROM trn_course c
              WHERE c.tenant_id = x.tenant_id AND c.id = x.course_id) AS course_title,
            (SELECT COUNT(*) FROM trn_exam_question q
              WHERE q.tenant_id = x.tenant_id AND q.exam_id = x.id) AS question_count,
            (SELECT COALESCE(SUM(q.score), 0) FROM trn_exam_question q
              WHERE q.tenant_id = x.tenant_id AND q.exam_id = x.id) AS total_score
            """;

    private static final String ATTEMPT_COLUMNS = """
            t.id, t.tenant_id, t.exam_id, t.employee_id, t.enrollment_id, t.attempt_no, t.score,
            t.passed, t.status, t.started_at, t.submitted_at,
            (SELECT emp.name FROM hcm_employee emp
              WHERE emp.tenant_id = t.tenant_id AND emp.id = t.employee_id) AS employee_name
            """;

    private static final String CERTIFICATE_COLUMNS = """
            ct.id, ct.tenant_id, ct.certificate_no, ct.employee_id, ct.course_id, ct.session_id,
            ct.attempt_id, ct.title, ct.issuer, ct.issued_at, ct.expires_on, ct.status,
            ct.reminder_days, ct.last_reminded_at,
            (SELECT emp.name FROM hcm_employee emp
              WHERE emp.tenant_id = ct.tenant_id AND emp.id = ct.employee_id) AS employee_name,
            (SELECT c.title FROM trn_course c
              WHERE c.tenant_id = ct.tenant_id AND c.id = ct.course_id) AS course_title
            """;

    private static final String RECORD_COLUMNS = """
            r.id, r.tenant_id, r.employee_id, r.course_id, r.session_id, r.plan_id,
            r.completion_status, r.earned_hours, r.final_score, r.passed, r.certificate_id,
            r.completed_at,
            (SELECT emp.name FROM hcm_employee emp
              WHERE emp.tenant_id = r.tenant_id AND emp.id = r.employee_id) AS employee_name,
            (SELECT c.title FROM trn_course c
              WHERE c.tenant_id = r.tenant_id AND c.id = r.course_id) AS course_title
            """;

    private final JdbcTemplate jdbc;

    public TrainingRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 课程与课件

    public List<CourseRow> findCourses(String tenantId, String status, String category,
                                       String keyword, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = courseWhere(tenantId, status, category, keyword, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + COURSE_COLUMNS + " FROM trn_course c " + where
                        + " ORDER BY c.created_at DESC, c.id LIMIT ? OFFSET ?",
                (rs, i) -> mapCourse(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、状态、分类、检索关键字。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param category 分类
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public int countCourses(String tenantId, String status, String category, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = courseWhere(tenantId, status, category, keyword, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_course c " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String courseWhere(String tenantId, String status, String category, String keyword,
                               List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE c.tenant_id = ?");
        params.add(tenantId);
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND c.status = ?");
            params.add(status);
        }
        if (category != null && !category.isBlank() && !"ALL".equals(category)) {
            where.append(" AND c.category = ?");
            params.add(category);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(c.title) LIKE ? OR LOWER(c.course_no) LIKE ?)");
            params.add(like);
            params.add(like);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<CourseRow> findCourse(String tenantId, String id) {
        return jdbc.query("SELECT " + COURSE_COLUMNS
                                + " FROM trn_course c WHERE c.tenant_id = ? AND c.id = ?",
                        (rs, i) -> mapCourse(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、courseNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param courseNo courseNo 入参
     *
     * @return 相关数据
     */
    public boolean courseNoExists(String tenantId, String courseNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_course WHERE tenant_id = ? AND course_no = ?
                """, Integer.class, tenantId, courseNo);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertCourse(CourseRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_course (id, tenant_id, course_no, title, category,
                            delivery_mode, provider, credit_hours, compliance_flag, status,
                            description, target_audience, cover_article_id, owner_employee_id,
                            created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.courseNo(), row.title(), row.category(),
                row.deliveryMode(), row.provider(), row.creditHours(), row.compliance(),
                row.status(), row.description(), row.targetAudience(), row.coverArticleId(),
                row.ownerEmployeeId(), row.createdBy(), now, now);
    }

    public int updateCourse(String tenantId, String id, String title, String category,
                            String deliveryMode, String provider, BigDecimal creditHours,
                            boolean compliance, String description, String targetAudience,
                            String coverArticleId, String ownerEmployeeId) {
        return jdbc.update("""
                UPDATE trn_course SET title = ?, category = ?, delivery_mode = ?, provider = ?,
                    credit_hours = ?, compliance_flag = ?, description = ?, target_audience = ?,
                    cover_article_id = ?, owner_employee_id = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, title, category, deliveryMode, provider, creditHours, compliance, description,
                targetAudience, coverArticleId, ownerEmployeeId, Timestamp.from(Instant.now()),
                tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为租户标识、主键、fromStatus 入参、toStatus 入参。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param fromStatus fromStatus 入参
     *
     * @param toStatus toStatus 入参
     *
     * @return 相关数据
     */
    public int updateCourseStatus(String tenantId, String id, String fromStatus, String toStatus) {
        return jdbc.update("""
                UPDATE trn_course SET status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, Timestamp.from(Instant.now()), tenantId, id, fromStatus);
    }

    /**
     * 查询相关数据，入参依次为租户标识、课程标识。
     *
     * @param tenantId 租户标识
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    public List<MaterialRow> findMaterials(String tenantId, String courseId) {
        return jdbc.query("SELECT " + MATERIAL_COLUMNS
                        + " FROM trn_course_material WHERE tenant_id = ? AND course_id = ?"
                        + " ORDER BY sort_order, created_at",
                (rs, i) -> mapMaterial(rs), tenantId, courseId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertMaterial(MaterialRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_course_material (id, tenant_id, course_id, title,
                            material_type, article_id, file_name, content_type, size_bytes,
                            storage_key, duration_minutes, sort_order, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.courseId(), row.title(), row.materialType(),
                row.articleId(), row.fileName(), row.contentType(), row.sizeBytes(),
                row.storageKey(), row.durationMinutes(), row.sortOrder(), now, now);
    }

    // ---------------------------------------------------------------- 讲师

    public List<InstructorRow> findInstructors(String tenantId, String instructorType,
                                               String status, String keyword) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        params.add(tenantId);
        if (instructorType != null && !instructorType.isBlank() && !"ALL".equals(instructorType)) {
            where.append(" AND instructor_type = ?");
            params.add(instructorType);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND status = ?");
            params.add(status);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(name) LIKE ? OR LOWER(instructor_no) LIKE ?"
                    + " OR LOWER(COALESCE(expertise, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        return jdbc.query("SELECT " + INSTRUCTOR_COLUMNS + " FROM trn_instructor " + where
                        + " ORDER BY instructor_no",
                (rs, i) -> mapInstructor(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<InstructorRow> findInstructor(String tenantId, String id) {
        return jdbc.query("SELECT " + INSTRUCTOR_COLUMNS
                                + " FROM trn_instructor WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapInstructor(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、instructorNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param instructorNo instructorNo 入参
     *
     * @return 相关数据
     */
    public boolean instructorNoExists(String tenantId, String instructorNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_instructor WHERE tenant_id = ? AND instructor_no = ?
                """, Integer.class, tenantId, instructorNo);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertInstructor(InstructorRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_instructor (id, tenant_id, instructor_no, name,
                            instructor_type, employee_id, organization, title, mobile, email,
                            expertise, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.instructorNo(), row.name(), row.instructorType(),
                row.employeeId(), row.organization(), row.title(), row.mobile(), row.email(),
                row.expertise(), row.status(), now, now);
    }

    public int updateInstructor(String tenantId, String id, String name, String instructorType,
                                String employeeId, String organization, String title,
                                String mobile, String email, String expertise, String status) {
        return jdbc.update("""
                UPDATE trn_instructor SET name = ?, instructor_type = ?, employee_id = ?,
                    organization = ?, title = ?, mobile = ?, email = ?, expertise = ?, status = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, instructorType, employeeId, organization, title, mobile, email, expertise,
                status, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 计划与预算

    public List<PlanRow> findPlans(String tenantId, String scopeLevel, String scopePath,
                                   Integer year, String status, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = planWhere(tenantId, scopeLevel, scopePath, year, status, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + PLAN_COLUMNS + " FROM trn_plan p " + where
                        + " ORDER BY p.plan_year DESC, p.created_at DESC LIMIT ? OFFSET ?",
                (rs, i) -> mapPlan(rs), params.toArray());
    }

    public int countPlans(String tenantId, String scopeLevel, String scopePath, Integer year,
                          String status) {
        List<Object> params = new ArrayList<>();
        String where = planWhere(tenantId, scopeLevel, scopePath, year, status, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_plan p " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String planWhere(String tenantId, String scopeLevel, String scopePath, Integer year,
                             String status, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE p.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND p.department_id IN (SELECT d.id FROM hcm_department d"
                    + " WHERE d.tenant_id = ? AND d.path LIKE ?)");
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (year != null) {
            where.append(" AND p.plan_year = ?");
            params.add(year);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND p.status = ?");
            params.add(status);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<PlanRow> findPlan(String tenantId, String id) {
        return jdbc.query("SELECT " + PLAN_COLUMNS
                                + " FROM trn_plan p WHERE p.tenant_id = ? AND p.id = ?",
                        (rs, i) -> mapPlan(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、planNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param planNo planNo 入参
     *
     * @return 相关数据
     */
    public boolean planNoExists(String tenantId, String planNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_plan WHERE tenant_id = ? AND plan_no = ?
                """, Integer.class, tenantId, planNo);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertPlan(PlanRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_plan (id, tenant_id, plan_no, name, plan_year, period_start,
                            period_end, department_id, owner_employee_id, budget_amount, used_amount,
                            currency, status, created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.planNo(), row.name(), row.year(),
                date(row.periodStart()), date(row.periodEnd()), row.departmentId(),
                row.ownerEmployeeId(), row.budgetAmount(), row.usedAmount(), row.currency(),
                row.status(), row.createdBy(), now, now);
    }

    /**
     * 班次占用预算：仅当剩余预算足够时累加，避免并行排课导致超预算。
     */
    public int consumeBudget(String tenantId, String planId, BigDecimal amount) {
        return jdbc.update("""
                UPDATE trn_plan SET used_amount = used_amount + ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND used_amount + ? <= budget_amount
                """, amount, Timestamp.from(Instant.now()), tenantId, planId, amount);
    }

    public int updatePlanStatus(String tenantId, String id, String fromStatus, String toStatus,
                                String comment, String approvedBy, LocalDateTime approvedAt) {
        return jdbc.update("""
                UPDATE trn_plan SET status = ?, approval_comment = COALESCE(?, approval_comment),
                    approved_by = COALESCE(?, approved_by), approved_at = COALESCE(?, approved_at),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, comment, approvedBy, timestamp(approvedAt),
                Timestamp.from(Instant.now()), tenantId, id, fromStatus);
    }

    // ---------------------------------------------------------------- 班次与排课

    public List<SessionRow> findSessions(String tenantId, String scopeLevel, String scopePath,
                                         String planId, String courseId, String status,
                                         LocalDateTime from, LocalDateTime to, int limit,
                                         int offset) {
        List<Object> params = new ArrayList<>();
        String where = sessionWhere(tenantId, scopeLevel, scopePath, planId, courseId, status,
                from, to, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + SESSION_COLUMNS + " FROM trn_session s " + where
                        + " ORDER BY s.start_at DESC, s.id LIMIT ? OFFSET ?",
                (rs, i) -> mapSession(rs), params.toArray());
    }

    public int countSessions(String tenantId, String scopeLevel, String scopePath, String planId,
                             String courseId, String status, LocalDateTime from, LocalDateTime to) {
        List<Object> params = new ArrayList<>();
        String where = sessionWhere(tenantId, scopeLevel, scopePath, planId, courseId, status,
                from, to, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_session s " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String sessionWhere(String tenantId, String scopeLevel, String scopePath, String planId,
                                String courseId, String status, LocalDateTime from,
                                LocalDateTime to, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE s.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND s.plan_id IN (SELECT p.id FROM trn_plan p WHERE p.tenant_id = ?"
                    + " AND p.department_id IN (SELECT d.id FROM hcm_department d"
                    + " WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        } else if ("SELF".equals(scopeLevel)) {
            where.append(" AND s.status IN ('OPEN', 'ONGOING', 'COMPLETED')");
        }
        if (planId != null && !planId.isBlank()) {
            where.append(" AND s.plan_id = ?");
            params.add(planId);
        }
        if (courseId != null && !courseId.isBlank()) {
            where.append(" AND s.course_id = ?");
            params.add(courseId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND s.status = ?");
            params.add(status);
        }
        if (from != null) {
            where.append(" AND s.start_at >= ?");
            params.add(timestamp(from));
        }
        if (to != null) {
            where.append(" AND s.start_at <= ?");
            params.add(timestamp(to));
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<SessionRow> findSession(String tenantId, String id) {
        return jdbc.query("SELECT " + SESSION_COLUMNS
                                + " FROM trn_session s WHERE s.tenant_id = ? AND s.id = ?",
                        (rs, i) -> mapSession(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、sessionNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param sessionNo sessionNo 入参
     *
     * @return 相关数据
     */
    public boolean sessionNoExists(String tenantId, String sessionNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_session WHERE tenant_id = ? AND session_no = ?
                """, Integer.class, tenantId, sessionNo);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertSession(SessionRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_session (id, tenant_id, session_no, plan_id, course_id,
                            instructor_id, title, start_at, end_at, location, delivery_mode,
                            capacity, cost_amount, status, schedule_note, created_by, created_at,
                            updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.sessionNo(), row.planId(), row.courseId(),
                row.instructorId(), row.title(), timestamp(row.startAt()), timestamp(row.endAt()),
                row.location(), row.deliveryMode(), row.capacity(), row.costAmount(), row.status(),
                row.scheduleNote(), row.createdBy(), now, now);
    }

    public int updateSessionStatus(String tenantId, String id, String fromStatus, String toStatus,
                                   String note) {
        return jdbc.update("""
                UPDATE trn_session SET status = ?, schedule_note = COALESCE(?, schedule_note),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, note, Timestamp.from(Instant.now()), tenantId, id, fromStatus);
    }

    /**
     * 统计相关数据，入参依次为租户标识、sessionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public int countApprovedEnrollments(String tenantId, String sessionId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_enrollment
                WHERE tenant_id = ? AND session_id = ? AND status IN ('APPROVED', 'COMPLETED')
                """, Integer.class, tenantId, sessionId);
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 报名

    public List<EnrollmentRow> findEnrollments(String tenantId, String scopeLevel, String scopePath,
                                               String sessionId, String employeeId, String status,
                                               int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = enrollmentWhere(tenantId, scopeLevel, scopePath, sessionId, employeeId,
                status, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + ENROLLMENT_COLUMNS + " FROM trn_enrollment e " + where
                        + " ORDER BY e.enrolled_at DESC, e.id LIMIT ? OFFSET ?",
                (rs, i) -> mapEnrollment(rs), params.toArray());
    }

    public int countEnrollments(String tenantId, String scopeLevel, String scopePath,
                                String sessionId, String employeeId, String status) {
        List<Object> params = new ArrayList<>();
        String where = enrollmentWhere(tenantId, scopeLevel, scopePath, sessionId, employeeId,
                status, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_enrollment e " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String enrollmentWhere(String tenantId, String scopeLevel, String scopePath,
                                   String sessionId, String employeeId, String status,
                                   List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE e.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND e.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (sessionId != null && !sessionId.isBlank()) {
            where.append(" AND e.session_id = ?");
            params.add(sessionId);
        }
        if (employeeId != null && !employeeId.isBlank()) {
            where.append(" AND e.employee_id = ?");
            params.add(employeeId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND e.status = ?");
            params.add(status);
        }
        return where.toString();
    }

    /**
     * 查询入学，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 入学
     */
    public Optional<EnrollmentRow> findEnrollment(String tenantId, String id) {
        return jdbc.query("SELECT " + ENROLLMENT_COLUMNS
                                + " FROM trn_enrollment e WHERE e.tenant_id = ? AND e.id = ?",
                        (rs, i) -> mapEnrollment(rs), tenantId, id).stream().findFirst();
    }

    public Optional<EnrollmentRow> findEnrollmentBySessionEmployee(String tenantId,
                                                                    String sessionId,
                                                                    String employeeId) {
        return jdbc.query("SELECT " + ENROLLMENT_COLUMNS
                                + " FROM trn_enrollment e WHERE e.tenant_id = ? AND e.session_id = ?"
                        + " AND e.employee_id = ?",
                (rs, i) -> mapEnrollment(rs), tenantId, sessionId, employeeId).stream().findFirst();
    }

    /**
     * 写入入学，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertEnrollment(EnrollmentRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_enrollment (id, tenant_id, session_id, employee_id, plan_id,
                            status, source, approval_comment, approved_by, approved_at, enrolled_at,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.sessionId(), row.employeeId(), row.planId(),
                row.status(), row.source(), row.approvalComment(), row.approvedBy(),
                timestamp(row.approvedAt()), timestamp(row.enrolledAt()), now, now);
    }

    public int updateEnrollmentStatus(String tenantId, String id, String fromStatus, String toStatus,
                                      String comment, String approvedBy, LocalDateTime approvedAt) {
        return jdbc.update("""
                UPDATE trn_enrollment SET status = ?, approval_comment = COALESCE(?, approval_comment),
                    approved_by = COALESCE(?, approved_by), approved_at = COALESCE(?, approved_at),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, comment, approvedBy, timestamp(approvedAt),
                Timestamp.from(Instant.now()), tenantId, id, fromStatus);
    }

    /**
     * 查询相关数据，入参依次为租户标识、sessionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public List<EnrollmentRow> findSessionEnrollments(String tenantId, String sessionId) {
        return jdbc.query("SELECT " + ENROLLMENT_COLUMNS
                        + " FROM trn_enrollment e WHERE e.tenant_id = ? AND e.session_id = ?"
                        + " ORDER BY e.enrolled_at",
                (rs, i) -> mapEnrollment(rs), tenantId, sessionId);
    }

    // ---------------------------------------------------------------- 签到与学时

    /**
     * 查询相关数据，入参依次为租户标识、sessionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public List<AttendanceRow> findAttendances(String tenantId, String sessionId) {
        return jdbc.query("SELECT " + ATTENDANCE_COLUMNS
                        + " FROM trn_attendance a WHERE a.tenant_id = ? AND a.session_id = ?"
                        + " ORDER BY a.created_at, a.id",
                (rs, i) -> mapAttendance(rs), tenantId, sessionId);
    }

    public Optional<AttendanceRow> findAttendance(String tenantId, String sessionId,
                                                  String employeeId) {
        return jdbc.query("SELECT " + ATTENDANCE_COLUMNS
                                + " FROM trn_attendance a WHERE a.tenant_id = ? AND a.session_id = ?"
                        + " AND a.employee_id = ?",
                (rs, i) -> mapAttendance(rs), tenantId, sessionId, employeeId).stream().findFirst();
    }

    /**
     * 写入考勤，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertAttendance(AttendanceRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_attendance (id, tenant_id, session_id, employee_id,
                            enrollment_id, check_in_at, check_out_at, status, earned_hours, remark,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.sessionId(), row.employeeId(), row.enrollmentId(),
                timestamp(row.checkInAt()), timestamp(row.checkOutAt()), row.status(),
                row.earnedHours(), row.remark(), now, now);
    }

    public int updateAttendance(String tenantId, String id, LocalDateTime checkInAt,
                                LocalDateTime checkOutAt, String status, BigDecimal earnedHours,
                                String remark) {
        return jdbc.update("""
                UPDATE trn_attendance SET check_in_at = ?, check_out_at = ?, status = ?,
                    earned_hours = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, timestamp(checkInAt), timestamp(checkOutAt), status, earnedHours, remark,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public Optional<RecordRow> findRecordBySessionEmployee(String tenantId, String employeeId,
                                                           String sessionId) {
        return jdbc.query("SELECT " + RECORD_COLUMNS
                                + " FROM trn_record r WHERE r.tenant_id = ? AND r.employee_id = ?"
                        + " AND r.session_id = ?",
                (rs, i) -> mapRecord(rs), tenantId, employeeId, sessionId).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertRecord(RecordRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_record (id, tenant_id, employee_id, course_id, session_id,
                            plan_id, completion_status, earned_hours, final_score, passed,
                            certificate_id, completed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), row.courseId(), row.sessionId(),
                row.planId(), row.completionStatus(), row.earnedHours(), row.finalScore(),
                row.passed(), row.certificateId(), timestamp(row.completedAt()), now, now);
    }

    public int updateRecordProgress(String tenantId, String id, String completionStatus,
                                    BigDecimal earnedHours, BigDecimal finalScore, Boolean passed,
                                    LocalDateTime completedAt) {
        return jdbc.update("""
                UPDATE trn_record SET completion_status = ?, earned_hours = ?,
                    final_score = COALESCE(?, final_score), passed = COALESCE(?, passed),
                    completed_at = COALESCE(?, completed_at), updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, completionStatus, earnedHours, finalScore, passed, timestamp(completedAt),
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public int updateRecordScore(String tenantId, String employeeId, String sessionId,
                                 BigDecimal score, boolean passed) {
        return jdbc.update("""
                UPDATE trn_record SET final_score = ?, passed = ?, updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND session_id = ?
                """, score, passed, Timestamp.from(Instant.now()), tenantId, employeeId, sessionId);
    }

    public int updateRecordCertificate(String tenantId, String employeeId, String sessionId,
                                       String certificateId) {
        return jdbc.update("""
                UPDATE trn_record SET certificate_id = ?, completion_status = 'COMPLETED',
                    completed_at = COALESCE(completed_at, ?), updated_at = ?
                WHERE tenant_id = ? AND employee_id = ? AND session_id = ?
                """, certificateId, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()),
                tenantId, employeeId, sessionId);
    }

    // ---------------------------------------------------------------- 题库与考试

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<QuestionRow> findQuestion(String tenantId, String id) {
        return jdbc.query("""
                        SELECT id, tenant_id, course_id, question_type, stem, options_json, answer,
                               score, difficulty, status, created_at
                        FROM trn_question WHERE tenant_id = ? AND id = ?
                        """,
                (rs, i) -> mapQuestion(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、课程标识。
     *
     * @param tenantId 租户标识
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    public List<QuestionRow> findQuestions(String tenantId, String courseId) {
        return jdbc.query("""
                        SELECT id, tenant_id, course_id, question_type, stem, options_json, answer,
                               score, difficulty, status, created_at
                        FROM trn_question WHERE tenant_id = ? AND course_id = ?
                        ORDER BY created_at, id
                        """,
                (rs, i) -> mapQuestion(rs), tenantId, courseId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertQuestion(QuestionRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_question (id, tenant_id, course_id, question_type, stem,
                            options_json, answer, score, difficulty, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.courseId(), row.questionType(), row.stem(),
                row.optionsJson(), row.answer(), row.score(), row.difficulty(), "ACTIVE", now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<ExamRow> findExam(String tenantId, String id) {
        return jdbc.query("SELECT " + EXAM_COLUMNS
                                + " FROM trn_exam x WHERE x.tenant_id = ? AND x.id = ?",
                        (rs, i) -> mapExam(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、课程标识、状态。
     *
     * @param tenantId 租户标识
     *
     * @param courseId 课程标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<ExamRow> findExams(String tenantId, String courseId, String status) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE x.tenant_id = ?");
        params.add(tenantId);
        if (courseId != null && !courseId.isBlank()) {
            where.append(" AND x.course_id = ?");
            params.add(courseId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND x.status = ?");
            params.add(status);
        }
        return jdbc.query("SELECT " + EXAM_COLUMNS + " FROM trn_exam x " + where
                        + " ORDER BY x.created_at DESC, x.id",
                (rs, i) -> mapExam(rs), params.toArray());
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertExam(ExamRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_exam (id, tenant_id, course_id, session_id, title, exam_type,
                            pass_score, duration_minutes, status, published_at, created_by,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.courseId(), row.sessionId(), row.title(),
                row.examType(), row.passScore(), row.durationMinutes(), row.status(),
                timestamp(row.publishedAt()), row.createdBy(), now, now);
    }

    public int updateExamStatus(String tenantId, String id, String fromStatus, String toStatus,
                                LocalDateTime publishedAt) {
        return jdbc.update("""
                UPDATE trn_exam SET status = ?, published_at = COALESCE(?, published_at),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, timestamp(publishedAt), Timestamp.from(Instant.now()), tenantId, id,
                fromStatus);
    }

    /**
     * 处理相关数据，入参依次为租户标识、examId 入参、questionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param examId examId 入参
     *
     * @param questionId questionId 入参
     *
     * @return 相关数据
     */
    public boolean examQuestionExists(String tenantId, String examId, String questionId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_exam_question
                WHERE tenant_id = ? AND exam_id = ? AND question_id = ?
                """, Integer.class, tenantId, examId, questionId);
        return count != null && count > 0;
    }

    /**
     * 处理相关数据，入参依次为租户标识、examId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param examId examId 入参
     *
     * @return 相关数据
     */
    public int nextQuestionNo(String tenantId, String examId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(question_no), 0) FROM trn_exam_question
                WHERE tenant_id = ? AND exam_id = ?
                """, Integer.class, tenantId, examId);
        return (max == null ? 0 : max) + 1;
    }

    public void insertExamQuestion(String tenantId, String id, String examId, String questionId,
                                   int questionNo, int score) {
        jdbc.update("""
                INSERT INTO trn_exam_question (id, tenant_id, exam_id, question_id, question_no,
                    score, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, examId, questionId, questionNo, score,
                Timestamp.from(Instant.now()));
    }

    /**
     * 处理相关数据，入参依次为租户标识、examId 入参、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param examId examId 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public int nextAttemptNo(String tenantId, String examId, String employeeId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(attempt_no), 0) FROM trn_exam_attempt
                WHERE tenant_id = ? AND exam_id = ? AND employee_id = ?
                """, Integer.class, tenantId, examId, employeeId);
        return (max == null ? 0 : max) + 1;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertAttempt(AttemptRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_exam_attempt (id, tenant_id, exam_id, employee_id,
                            enrollment_id, attempt_no, score, passed, status, started_at,
                            submitted_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.examId(), row.employeeId(), row.enrollmentId(),
                row.attemptNo(), row.score(), row.passed(), row.status(),
                timestamp(row.startedAt()), timestamp(row.submittedAt()), now, now);
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<AttemptRow> findAttempt(String tenantId, String id) {
        return jdbc.query("SELECT " + ATTEMPT_COLUMNS
                                + " FROM trn_exam_attempt t WHERE t.tenant_id = ? AND t.id = ?",
                        (rs, i) -> mapAttempt(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、examId 入参、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param examId examId 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<AttemptRow> findAttempts(String tenantId, String examId, String employeeId) {
        List<Object> params = new ArrayList<>();
        StringBuilder where = new StringBuilder(" WHERE t.tenant_id = ?");
        params.add(tenantId);
        if (examId != null && !examId.isBlank()) {
            where.append(" AND t.exam_id = ?");
            params.add(examId);
        }
        if (employeeId != null && !employeeId.isBlank()) {
            where.append(" AND t.employee_id = ?");
            params.add(employeeId);
        }
        return jdbc.query("SELECT " + ATTEMPT_COLUMNS + " FROM trn_exam_attempt t " + where
                        + " ORDER BY t.submitted_at DESC, t.id",
                (rs, i) -> mapAttempt(rs), params.toArray());
    }

    // ---------------------------------------------------------------- 证书

    public List<CertificateRow> findCertificates(String tenantId, String scopeLevel,
                                                 String scopePath, String employeeId,
                                                 String status, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = certificateWhere(tenantId, scopeLevel, scopePath, employeeId, status,
                params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + CERTIFICATE_COLUMNS + " FROM trn_certificate ct " + where
                        + " ORDER BY ct.issued_at DESC, ct.id LIMIT ? OFFSET ?",
                (rs, i) -> mapCertificate(rs), params.toArray());
    }

    public int countCertificates(String tenantId, String scopeLevel, String scopePath,
                                 String employeeId, String status) {
        List<Object> params = new ArrayList<>();
        String where = certificateWhere(tenantId, scopeLevel, scopePath, employeeId, status,
                params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_certificate ct " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String certificateWhere(String tenantId, String scopeLevel, String scopePath,
                                    String employeeId, String status, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE ct.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND ct.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (employeeId != null && !employeeId.isBlank()) {
            where.append(" AND ct.employee_id = ?");
            params.add(employeeId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND ct.status = ?");
            params.add(status);
        }
        return where.toString();
    }

    public List<CertificateRow> findExpiringCertificates(String tenantId, String scopeLevel,
                                                         String scopePath, String employeeId,
                                                         LocalDate deadline) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + CERTIFICATE_COLUMNS
                + " FROM trn_certificate ct WHERE ct.tenant_id = ? AND ct.status = 'ISSUED'"
                + " AND ct.expires_on <= ?");
        params.add(tenantId);
        params.add(date(deadline));
        if ("SUBTREE".equals(scopeLevel)) {
            sql.append(" AND ct.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND ct.employee_id = ?");
            params.add(employeeId);
        }
        sql.append(" ORDER BY ct.expires_on, ct.id");
        return jdbc.query(sql.toString(), (rs, i) -> mapCertificate(rs), params.toArray());
    }

    /**
     * 查询相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public Optional<CertificateRow> findCertificate(String tenantId, String id) {
        return jdbc.query("SELECT " + CERTIFICATE_COLUMNS
                                + " FROM trn_certificate ct WHERE ct.tenant_id = ? AND ct.id = ?",
                        (rs, i) -> mapCertificate(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、attemptId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param attemptId attemptId 入参
     *
     * @return 相关数据
     */
    public Optional<CertificateRow> findCertificateByAttempt(String tenantId, String attemptId) {
        return jdbc.query("SELECT " + CERTIFICATE_COLUMNS
                                + " FROM trn_certificate ct WHERE ct.tenant_id = ? AND ct.attempt_id = ?",
                        (rs, i) -> mapCertificate(rs), tenantId, attemptId).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、certificateNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param certificateNo certificateNo 入参
     *
     * @return 相关数据
     */
    public boolean certificateNoExists(String tenantId, String certificateNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_certificate WHERE tenant_id = ? AND certificate_no = ?
                """, Integer.class, tenantId, certificateNo);
        return count != null && count > 0;
    }

    /**
     * 统计序列，入参依次为租户标识、prefix 入参。
     *
     * @param tenantId 租户标识
     *
     * @param prefix prefix 入参
     *
     * @return 序列
     */
    public int countCertificateSequence(String tenantId, String prefix) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_certificate
                WHERE tenant_id = ? AND certificate_no LIKE ?
                """, Integer.class, tenantId, prefix + "%");
        return count == null ? 0 : count;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertCertificate(CertificateRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO trn_certificate (id, tenant_id, certificate_no, employee_id,
                            course_id, session_id, attempt_id, title, issuer, issued_at, expires_on,
                            status, reminder_days, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.certificateNo(), row.employeeId(), row.courseId(),
                row.sessionId(), row.attemptId(), row.title(), row.issuer(),
                timestamp(row.issuedAt()), date(row.expiresOn()), row.status(),
                row.reminderDays(), now, now);
    }

    // ---------------------------------------------------------------- 档案、学时与合规

    public List<RecordRow> findRecords(String tenantId, String scopeLevel, String scopePath,
                                       String employeeId, String courseId, String status,
                                       int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = recordWhere(tenantId, scopeLevel, scopePath, employeeId, courseId, status,
                params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + RECORD_COLUMNS + " FROM trn_record r " + where
                        + " ORDER BY r.completed_at DESC, r.id LIMIT ? OFFSET ?",
                (rs, i) -> mapRecord(rs), params.toArray());
    }

    public int countRecords(String tenantId, String scopeLevel, String scopePath, String employeeId,
                            String courseId, String status) {
        List<Object> params = new ArrayList<>();
        String where = recordWhere(tenantId, scopeLevel, scopePath, employeeId, courseId, status,
                params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM trn_record r " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String recordWhere(String tenantId, String scopeLevel, String scopePath,
                               String employeeId, String courseId, String status,
                               List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND r.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (employeeId != null && !employeeId.isBlank()) {
            where.append(" AND r.employee_id = ?");
            params.add(employeeId);
        }
        if (courseId != null && !courseId.isBlank()) {
            where.append(" AND r.course_id = ?");
            params.add(courseId);
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND r.completion_status = ?");
            params.add(status);
        }
        return where.toString();
    }

    /**
     * 查询相关数据，入参依次为租户标识、sessionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param sessionId sessionId 入参
     *
     * @return 相关数据
     */
    public List<RecordRow> findSessionRecords(String tenantId, String sessionId) {
        return jdbc.query("SELECT " + RECORD_COLUMNS
                        + " FROM trn_record r WHERE r.tenant_id = ? AND r.session_id = ?"
                        + " ORDER BY r.employee_id",
                (rs, i) -> mapRecord(rs), tenantId, sessionId);
    }

    public List<HourStatRow> findHourStats(String tenantId, String scopeLevel, String scopePath,
                                           String employeeId, LocalDate from, LocalDate to) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT r.employee_id,
                       (SELECT emp.name FROM hcm_employee emp
                         WHERE emp.tenant_id = r.tenant_id AND emp.id = r.employee_id) AS employee_name,
                       SUM(r.earned_hours) AS total_hours,
                       SUM(CASE WHEN r.completion_status = 'COMPLETED' THEN 1 ELSE 0 END)
                           AS completed_courses,
                       COUNT(DISTINCT r.session_id) AS sessions
                FROM trn_record r WHERE r.tenant_id = ?
                """);
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            sql.append(" AND r.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND r.employee_id = ?");
            params.add(employeeId);
        }
        if (from != null) {
            sql.append(" AND r.created_at >= ?");
            params.add(Timestamp.valueOf(from.atStartOfDay()));
        }
        if (to != null) {
            sql.append(" AND r.created_at < ?");
            params.add(Timestamp.valueOf(to.plusDays(1).atStartOfDay()));
        }
        sql.append(" GROUP BY r.employee_id ORDER BY total_hours DESC, r.employee_id");
        return jdbc.query(sql.toString(), (rs, i) -> new HourStatRow(rs.getString("employee_id"),
                rs.getString("employee_name"), rs.getBigDecimal("total_hours"),
                rs.getInt("completed_courses"), rs.getInt("sessions")), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public int countActiveCertificates(String tenantId, String employeeId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM trn_certificate
                WHERE tenant_id = ? AND employee_id = ? AND status = 'ISSUED'
                """, Integer.class, tenantId, employeeId);
        return count == null ? 0 : count;
    }

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<ComplianceRow> findComplianceRequirements(String tenantId) {
        return jdbc.query("""
                        SELECT cr.id, cr.course_id, cr.name, cr.target_type, cr.target_id,
                               cr.required_by, cr.status,
                               (SELECT c.title FROM trn_course c
                                 WHERE c.tenant_id = cr.tenant_id AND c.id = cr.course_id)
                                   AS course_title,
                               (SELECT d.name FROM hcm_department d
                                 WHERE d.tenant_id = cr.tenant_id AND d.id = cr.target_id)
                                   AS target_name
                        FROM trn_compliance_requirement cr
                        WHERE cr.tenant_id = ?
                        ORDER BY cr.required_by, cr.id
                        """,
                (rs, i) -> new ComplianceRow(rs.getString("id"), rs.getString("name"),
                        rs.getString("course_id"), rs.getString("course_title"),
                        rs.getString("target_type"), rs.getString("target_id"),
                        rs.getString("target_name"), localDate(rs, "required_by"),
                        rs.getString("status")), tenantId);
    }

    /**
     * 统计相关数据，入参依次为租户标识、targetType 入参、targetId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param targetType targetType 入参
     *
     * @param targetId targetId 入参
     *
     * @return 相关数据
     */
    public int countTargetEmployees(String tenantId, String targetType, String targetId) {
        if ("DEPARTMENT".equals(targetType)) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM hcm_employee
                    WHERE tenant_id = ? AND status = 'ACTIVE' AND department_id = ?
                    """, Integer.class, tenantId, targetId);
            return count == null ? 0 : count;
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hcm_employee WHERE tenant_id = ? AND status = 'ACTIVE'
                """, Integer.class, tenantId);
        return count == null ? 0 : count;
    }

    public int countCompletedCourse(String tenantId, String courseId, String targetType,
                                    String targetId) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(DISTINCT r.employee_id) FROM trn_record r
                WHERE r.tenant_id = ? AND r.course_id = ? AND r.completion_status = 'COMPLETED'
                """);
        params.add(tenantId);
        params.add(courseId);
        if ("DEPARTMENT".equals(targetType)) {
            sql.append(" AND r.employee_id IN (SELECT emp.id FROM hcm_employee emp"
                    + " WHERE emp.tenant_id = ? AND emp.department_id = ?)");
            params.add(tenantId);
            params.add(targetId);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 映射

    private CourseRow mapCourse(ResultSet rs) throws SQLException {
        return new CourseRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("course_no"), rs.getString("title"), rs.getString("category"),
                rs.getString("delivery_mode"), rs.getString("provider"),
                rs.getBigDecimal("credit_hours"), rs.getBoolean("compliance_flag"),
                rs.getString("status"), rs.getString("description"),
                rs.getString("target_audience"), rs.getString("cover_article_id"),
                rs.getString("owner_employee_id"), rs.getString("created_by"),
                instant(rs, "created_at"), rs.getInt("material_count"));
    }

    private MaterialRow mapMaterial(ResultSet rs) throws SQLException {
        return new MaterialRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("course_id"), rs.getString("title"), rs.getString("material_type"),
                rs.getString("article_id"), rs.getString("file_name"),
                rs.getString("content_type"), nullableLong(rs, "size_bytes"),
                rs.getString("storage_key"), (Integer) rs.getObject("duration_minutes"),
                rs.getInt("sort_order"), instant(rs, "created_at"));
    }

    private InstructorRow mapInstructor(ResultSet rs) throws SQLException {
        return new InstructorRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("instructor_no"), rs.getString("name"),
                rs.getString("instructor_type"), rs.getString("employee_id"),
                rs.getString("organization"), rs.getString("title"), rs.getString("mobile"),
                rs.getString("email"), rs.getString("expertise"), rs.getString("status"),
                instant(rs, "created_at"));
    }

    private PlanRow mapPlan(ResultSet rs) throws SQLException {
        return new PlanRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("plan_no"), rs.getString("name"), rs.getInt("plan_year"),
                localDate(rs, "period_start"), localDate(rs, "period_end"),
                rs.getString("department_id"), rs.getString("owner_employee_id"),
                rs.getBigDecimal("budget_amount"), rs.getBigDecimal("used_amount"),
                rs.getString("currency"), rs.getString("status"),
                rs.getString("approval_comment"), rs.getString("approved_by"),
                localDateTime(rs, "approved_at"), rs.getString("created_by"),
                instant(rs, "created_at"), rs.getString("department_name"));
    }

    private SessionRow mapSession(ResultSet rs) throws SQLException {
        return new SessionRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("session_no"), rs.getString("plan_id"), rs.getString("course_id"),
                rs.getString("instructor_id"), rs.getString("title"),
                localDateTime(rs, "start_at"), localDateTime(rs, "end_at"),
                rs.getString("location"), rs.getString("delivery_mode"), rs.getInt("capacity"),
                rs.getBigDecimal("cost_amount"), rs.getString("status"),
                rs.getString("schedule_note"), rs.getString("created_by"),
                instant(rs, "created_at"), rs.getString("plan_no"),
                rs.getString("course_title"), rs.getString("instructor_name"),
                rs.getInt("enrolled_count"));
    }

    private EnrollmentRow mapEnrollment(ResultSet rs) throws SQLException {
        return new EnrollmentRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("session_id"), rs.getString("employee_id"), rs.getString("plan_id"),
                rs.getString("status"), rs.getString("source"),
                rs.getString("approval_comment"), rs.getString("approved_by"),
                localDateTime(rs, "approved_at"), localDateTime(rs, "enrolled_at"),
                instant(rs, "created_at"), rs.getString("session_no"),
                rs.getString("employee_name"));
    }

    private AttendanceRow mapAttendance(ResultSet rs) throws SQLException {
        return new AttendanceRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("session_id"), rs.getString("employee_id"),
                rs.getString("enrollment_id"), localDateTime(rs, "check_in_at"),
                localDateTime(rs, "check_out_at"), rs.getString("status"),
                rs.getBigDecimal("earned_hours"), rs.getString("remark"),
                instant(rs, "created_at"), rs.getString("employee_name"));
    }

    private QuestionRow mapQuestion(ResultSet rs) throws SQLException {
        return new QuestionRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("course_id"), rs.getString("question_type"), rs.getString("stem"),
                rs.getString("options_json"), rs.getString("answer"), rs.getInt("score"),
                rs.getString("difficulty"), rs.getString("status"), instant(rs, "created_at"));
    }

    private ExamRow mapExam(ResultSet rs) throws SQLException {
        return new ExamRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("course_id"), rs.getString("session_id"), rs.getString("title"),
                rs.getString("exam_type"), rs.getInt("pass_score"),
                rs.getInt("duration_minutes"), rs.getString("status"),
                localDateTime(rs, "published_at"), rs.getString("created_by"),
                instant(rs, "created_at"), rs.getString("course_title"),
                rs.getInt("question_count"), rs.getInt("total_score"));
    }

    private AttemptRow mapAttempt(ResultSet rs) throws SQLException {
        return new AttemptRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("exam_id"), rs.getString("employee_id"),
                rs.getString("enrollment_id"), rs.getInt("attempt_no"), rs.getBigDecimal("score"),
                rs.getBoolean("passed"), rs.getString("status"),
                localDateTime(rs, "started_at"), localDateTime(rs, "submitted_at"),
                rs.getString("employee_name"));
    }

    private CertificateRow mapCertificate(ResultSet rs) throws SQLException {
        return new CertificateRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("certificate_no"), rs.getString("employee_id"),
                rs.getString("course_id"), rs.getString("session_id"), rs.getString("attempt_id"),
                rs.getString("title"), rs.getString("issuer"), localDateTime(rs, "issued_at"),
                localDate(rs, "expires_on"), rs.getString("status"), rs.getInt("reminder_days"),
                localDateTime(rs, "last_reminded_at"), rs.getString("employee_name"),
                rs.getString("course_title"));
    }

    private RecordRow mapRecord(ResultSet rs) throws SQLException {
        return new RecordRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_id"), rs.getString("course_id"),
                rs.getString("session_id"), rs.getString("plan_id"),
                rs.getString("completion_status"), rs.getBigDecimal("earned_hours"),
                rs.getBigDecimal("final_score"), (Boolean) rs.getObject("passed"),
                rs.getString("certificate_id"), localDateTime(rs, "completed_at"),
                rs.getString("employee_name"), rs.getString("course_title"));
    }

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static LocalDateTime localDateTime(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toLocalDateTime();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Timestamp timestamp(LocalDateTime value) {
        return value == null ? null : Timestamp.valueOf(value);
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    // ---------------------------------------------------------------- 行记录

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CourseRow(String id, String tenantId, String courseNo, String title,
                            String category, String deliveryMode, String provider,
                            BigDecimal creditHours, boolean compliance, String status,
                            String description, String targetAudience, String coverArticleId,
                            String ownerEmployeeId, String createdBy, Instant createdAt,
                            int materialCount) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record MaterialRow(String id, String tenantId, String courseId, String title,
                              String materialType, String articleId, String fileName,
                              String contentType, Long sizeBytes, String storageKey,
                              Integer durationMinutes, int sortOrder, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record InstructorRow(String id, String tenantId, String instructorNo, String name,
                                String instructorType, String employeeId, String organization,
                                String title, String mobile, String email, String expertise,
                                String status, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record PlanRow(String id, String tenantId, String planNo, String name, int year,
                          LocalDate periodStart, LocalDate periodEnd, String departmentId,
                          String ownerEmployeeId, BigDecimal budgetAmount, BigDecimal usedAmount,
                          String currency, String status, String approvalComment,
                          String approvedBy, LocalDateTime approvedAt, String createdBy,
                          Instant createdAt, String departmentName) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record SessionRow(String id, String tenantId, String sessionNo, String planId,
                             String courseId, String instructorId, String title,
                             LocalDateTime startAt, LocalDateTime endAt, String location,
                             String deliveryMode, int capacity, BigDecimal costAmount,
                             String status, String scheduleNote, String createdBy,
                             Instant createdAt, String planNo, String courseTitle,
                             String instructorName, int enrolledCount) {
    }

    /**
     * 入学记录，作为人力资源域内部传递的数据载体。
     */
    public record EnrollmentRow(String id, String tenantId, String sessionId, String employeeId,
                                String planId, String status, String source,
                                String approvalComment, String approvedBy,
                                LocalDateTime approvedAt, LocalDateTime enrolledAt,
                                Instant createdAt, String sessionNo, String employeeName) {
    }

    /**
     * 考勤记录，作为人力资源域内部传递的数据载体。
     */
    public record AttendanceRow(String id, String tenantId, String sessionId, String employeeId,
                                String enrollmentId, LocalDateTime checkInAt,
                                LocalDateTime checkOutAt, String status, BigDecimal earnedHours,
                                String remark, Instant createdAt, String employeeName) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record QuestionRow(String id, String tenantId, String courseId, String questionType,
                              String stem, String optionsJson, String answer, int score,
                              String difficulty, String status, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ExamRow(String id, String tenantId, String courseId, String sessionId,
                          String title, String examType, int passScore, int durationMinutes,
                          String status, LocalDateTime publishedAt, String createdBy,
                          Instant createdAt, String courseTitle, int questionCount,
                          int totalScore) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record AttemptRow(String id, String tenantId, String examId, String employeeId,
                             String enrollmentId, int attemptNo, BigDecimal score, boolean passed,
                             String status, LocalDateTime startedAt, LocalDateTime submittedAt,
                             String employeeName) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CertificateRow(String id, String tenantId, String certificateNo,
                                 String employeeId, String courseId, String sessionId,
                                 String attemptId, String title, String issuer,
                                 LocalDateTime issuedAt, LocalDate expiresOn, String status,
                                 int reminderDays, LocalDateTime lastRemindedAt,
                                 String employeeName, String courseTitle) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record RecordRow(String id, String tenantId, String employeeId, String courseId,
                            String sessionId, String planId, String completionStatus,
                            BigDecimal earnedHours, BigDecimal finalScore, Boolean passed,
                            String certificateId, LocalDateTime completedAt,
                            String employeeName, String courseTitle) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record HourStatRow(String employeeId, String employeeName, BigDecimal totalHours,
                              int completedCourses, int sessions) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ComplianceRow(String id, String name, String courseId, String courseTitle,
                                String targetType, String targetId, String targetName,
                                LocalDate requiredBy, String status) {
    }
}

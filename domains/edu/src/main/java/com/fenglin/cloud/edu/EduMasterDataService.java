package com.fenglin.cloud.edu;

import com.fenglin.cloud.edu.EduMasterDtos.Campus;
import com.fenglin.cloud.edu.EduMasterDtos.ClassInfo;
import com.fenglin.cloud.edu.EduMasterDtos.Course;
import com.fenglin.cloud.edu.EduMasterDtos.Grade;
import com.fenglin.cloud.edu.EduMasterDtos.Page;
import com.fenglin.cloud.edu.EduMasterDtos.Semester;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 教育主数据查询（只读）：校区、学期、年级、课程、班级的列表与详情。
 *
 * <p>写接口仍走 academic/admission 既有链路，本服务只补前端联调与统一检索所需的只读契约。
 * 所有查询强制 {@code tenant_id = ?}；校区/班级沿用 {@link EduSupport#assertCampus} 的
 * 校区数据范围，越权详情返回 403、跨租户按不存在处理（404），避免资源探测。</p>
 */
@Service
public class EduMasterDataService {

    static final Set<String> CAMPUS_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> SEMESTER_STATUSES = Set.of("PLANNED", "ACTIVE", "CLOSED");
    static final Set<String> GRADE_STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final JdbcTemplate jdbc;

    EduMasterDataService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 校区

    public Page<Campus> campuses(String keyword, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(name) LIKE ? OR LOWER(campus_no) LIKE ?"
                    + " OR LOWER(COALESCE(city,'')) LIKE ?)");
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, CAMPUS_STATUSES, "status", null));
        }
        appendCampusTableScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_campus" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Campus> items = EduRows.query(jdbc,
                "SELECT * FROM edu_campus" + where + " ORDER BY campus_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toCampus).toList();
        return page(items, total, currentPage, pageSize);
    }

    public Campus campus(String campusId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT * FROM edu_campus WHERE tenant_id = ? AND id = ?", tenantId, campusId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        EduSupport.assertCampus(EduRows.str(row, "id"), "FL220421");
        return toCampus(row);
    }

    // ---------------------------------------------------------------- 学期

    public Page<Semester> semesters(String schoolYear, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (schoolYear != null && !schoolYear.isBlank()) {
            where.append(" AND school_year = ?");
            args.add(EduSupport.schoolYear(schoolYear, "schoolYear"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, SEMESTER_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_semester" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Semester> items = EduRows.query(jdbc,
                "SELECT * FROM edu_semester" + where
                        + " ORDER BY start_date DESC, term LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toSemester).toList();
        return page(items, total, currentPage, pageSize);
    }

    public Semester semester(String semesterId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT * FROM edu_semester WHERE tenant_id = ? AND id = ?", tenantId, semesterId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return toSemester(row);
    }

    // ---------------------------------------------------------------- 年级

    public Page<Grade> grades(String level, String status, String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(EduSupport.enumValue(level, EduSupport.LEVELS, "level", null));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, GRADE_STATUSES, "status", null));
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_grade" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Grade> items = EduRows.query(jdbc,
                "SELECT * FROM edu_grade" + where + " ORDER BY entry_year DESC, grade_code"
                        + " LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toGrade).toList();
        return page(items, total, currentPage, pageSize);
    }

    public Grade grade(String gradeId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT * FROM edu_grade WHERE tenant_id = ? AND id = ?", tenantId, gradeId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return toGrade(row);
    }

    // ---------------------------------------------------------------- 课程

    public Page<Course> courses(String keyword, String courseType, String departmentId,
                                String page, String size) {
        String tenantId = EduSupport.requireTenant();
        int currentPage = EduSupport.page(page);
        int pageSize = EduSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(name) LIKE ? OR LOWER(course_code) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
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
        List<Course> items = EduRows.query(jdbc,
                "SELECT * FROM edu_course" + where + " ORDER BY course_code LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toCourse).toList();
        return page(items, total, currentPage, pageSize);
    }

    public Course course(String courseId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT * FROM edu_course WHERE tenant_id = ? AND id = ?", tenantId, courseId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return toCourse(row);
    }

    // ---------------------------------------------------------------- 班级

    public Page<ClassInfo> classes(String term, String classType, String campusId, String status,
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
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(EduSupport.enumValue(status, EduSupport.CLASS_STATUSES, "status", null));
        }
        appendCampusIdScope(where, args);
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM edu_class" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<ClassInfo> items = EduRows.query(jdbc,
                "SELECT * FROM edu_class" + where + " ORDER BY class_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toClass).toList();
        return page(items, total, currentPage, pageSize);
    }

    public ClassInfo clazz(String classId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT * FROM edu_class WHERE tenant_id = ? AND id = ?", tenantId, classId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        return toClass(row);
    }

    // ---------------------------------------------------------------- 映射与范围

    private Campus toCampus(Map<String, Object> row) {
        return new Campus(EduRows.str(row, "id"), EduRows.str(row, "campus_no"),
                EduRows.str(row, "name"), EduRows.str(row, "city"), EduRows.str(row, "address"),
                EduRows.str(row, "contact_name"), EduRows.str(row, "contact_phone"),
                EduRows.str(row, "status"), EduRows.iso(row, "created_at"),
                EduRows.iso(row, "updated_at"));
    }

    private Semester toSemester(Map<String, Object> row) {
        return new Semester(EduRows.str(row, "id"), EduRows.str(row, "term"),
                EduRows.str(row, "name"), EduRows.str(row, "school_year"),
                EduRows.isoDate(row, "start_date"), EduRows.isoDate(row, "end_date"),
                EduRows.str(row, "status"), EduRows.bool(row, "is_current"));
    }

    private Grade toGrade(Map<String, Object> row) {
        return new Grade(EduRows.str(row, "id"), EduRows.str(row, "grade_code"),
                EduRows.str(row, "name"), EduRows.str(row, "level"),
                EduRows.intOr(row, "entry_year", 0), EduRows.str(row, "status"));
    }

    private Course toCourse(Map<String, Object> row) {
        return new Course(EduRows.str(row, "id"), EduRows.str(row, "course_code"),
                EduRows.str(row, "name"), EduRows.dec(row, "credits"),
                EduRows.intOr(row, "total_hours", 0), EduRows.intOr(row, "theory_hours", 0),
                EduRows.intOr(row, "practice_hours", 0), EduRows.str(row, "course_type"),
                EduRows.str(row, "assessment_type"), EduRows.str(row, "department_id"),
                EduRows.bool(row, "is_active"), EduRows.intOr(row, "version", 0));
    }

    private ClassInfo toClass(Map<String, Object> row) {
        return new ClassInfo(EduRows.str(row, "id"), EduRows.str(row, "class_no"),
                EduRows.str(row, "class_name"), EduRows.str(row, "class_type"),
                EduRows.str(row, "term"), EduRows.str(row, "course_id"),
                EduRows.str(row, "teaching_plan_id"), EduRows.str(row, "teacher_id"),
                EduRows.str(row, "teacher_name"), EduRows.str(row, "campus_id"),
                EduRows.str(row, "department_id"), EduRows.str(row, "major_code"),
                EduRows.str(row, "grade"), EduRows.intOr(row, "capacity", 0),
                EduRows.intOr(row, "student_count", 0), EduRows.str(row, "status"),
                EduRows.str(row, "publish_status"), EduRows.str(row, "head_teacher_id"),
                EduRows.intOr(row, "version", 0));
    }

    /** 校区列表按数据范围下推：全校角色不限制，其余角色只返回授权校区。 */
    private void appendCampusTableScope(StringBuilder where, List<Object> args) {
        if (EduSupport.campusScopeAll()) {
            return;
        }
        var campuses = EduSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND id IN (")
                .append(String.join(",", java.util.Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }

    /** 校区列表按数据范围下推：全校角色不限制，其余角色只返回授权校区。 */
    private void appendCampusIdScope(StringBuilder where, List<Object> args) {
        if (EduSupport.campusScopeAll()) {
            return;
        }
        var campuses = EduSupport.allowedCampuses();
        if (campuses.isEmpty()) {
            where.append(" AND 1 = 0");
            return;
        }
        where.append(" AND campus_id IN (")
                .append(String.join(",", java.util.Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }

    private static <T> Page<T> page(List<T> items, Integer total, int page, int size) {
        int totalValue = total == null ? 0 : total;
        return new Page<>(items, totalValue, page, size,
                size <= 0 ? 0 : (totalValue + size - 1) / size);
    }
}

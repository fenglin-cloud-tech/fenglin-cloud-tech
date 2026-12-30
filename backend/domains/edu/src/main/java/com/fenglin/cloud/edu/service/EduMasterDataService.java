package com.fenglin.cloud.edu.service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import com.fenglin.cloud.edu.dao.EduRows;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Campus;
import com.fenglin.cloud.edu.dto.EduMasterDtos.ClassInfo;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Course;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Grade;
import com.fenglin.cloud.edu.dto.EduMasterDtos.MetaOption;
import com.fenglin.cloud.edu.dto.EduMasterDtos.MetaOptions;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Page;
import com.fenglin.cloud.edu.dto.EduMasterDtos.Semester;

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

    /**
     * 处理相关数据，入参依次为检索关键字、状态、页码、每页条数。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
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
                "SELECT id, tenant_id, campus_no, name, city, address, contact_name, contact_phone, status, "
                        + "created_at, updated_at FROM edu_campus" + where + " ORDER BY campus_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toCampus).toList();
        return page(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为campusId 入参。
     *
     * @param campusId campusId 入参
     *
     * @return 相关数据
     */
    public Campus campus(String campusId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, campus_no, name, city, address, contact_name, contact_phone, status, "
                        + "created_at, "
                        + "updated_at FROM edu_campus WHERE tenant_id = ? AND id = ?", tenantId, campusId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        EduSupport.assertCampus(EduRows.str(row, "id"), "FL220421");
        return toCampus(row);
    }

    // ---------------------------------------------------------------- 学期

    /**
     * 处理相关数据，入参依次为schoolYear 入参、状态、页码、每页条数。
     *
     * @param schoolYear schoolYear 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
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
                "SELECT id, tenant_id, term, name, school_year, start_date, end_date, status, is_current, "
                        + "created_at, updated_at FROM edu_semester" + where
                        + " ORDER BY start_date DESC, term LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toSemester).toList();
        return page(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为semesterId 入参。
     *
     * @param semesterId semesterId 入参
     *
     * @return 相关数据
     */
    public Semester semester(String semesterId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, term, name, school_year, start_date, end_date, status, is_current, "
                        + "created_at, "
                        + "updated_at FROM edu_semester WHERE tenant_id = ? AND id = ?", tenantId, semesterId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        return toSemester(row);
    }

    // ---------------------------------------------------------------- 年级

    /**
     * 处理相关数据，入参依次为level 入参、状态、页码、每页条数。
     *
     * @param level level 入参
     *
     * @param status 状态
     *
     * @param page 页码
     *
     * @param size 每页条数
     *
     * @return 相关数据
     */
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
                "SELECT id, tenant_id, grade_code, name, level, entry_year, status, created_at, "
                        + "updated_at FROM edu_grade" + where + " ORDER BY entry_year DESC, grade_code"
                        + " LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toGrade).toList();
        return page(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为gradeId 入参。
     *
     * @param gradeId gradeId 入参
     *
     * @return 相关数据
     */
    public Grade grade(String gradeId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, grade_code, name, level, entry_year, status, created_at, "
                        + "updated_at FROM edu_grade WHERE tenant_id = ? AND id = ?", tenantId, gradeId);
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
                "SELECT id, tenant_id, course_code, name, credits, total_hours, theory_hours, practice_hours, "
                        + "course_type, assessment_type, department_id, is_active, remark, version, created_by, "
                        + "created_at, updated_at FROM edu_course" + where + " ORDER BY course_code LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toCourse).toList();
        return page(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为课程标识。
     *
     * @param courseId 课程标识
     *
     * @return 相关数据
     */
    public Course course(String courseId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, course_code, name, credits, total_hours, theory_hours, practice_hours, "
                        + "course_type, assessment_type, department_id, is_active, remark, version, created_by, "
                        + "created_at, "
                        + "updated_at FROM edu_course WHERE tenant_id = ? AND id = ?", tenantId, courseId);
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
                "SELECT id, tenant_id, class_no, class_name, class_type, term, course_id, teaching_plan_id, "
                        + "teacher_id, teacher_name, campus_id, department_id, major_code, grade, capacity, "
                        + "student_count, status, publish_status, head_teacher_id, version, created_by, created_at, "
                        + "updated_at FROM edu_class" + where + " ORDER BY class_no LIMIT ? OFFSET ?",
                pageArgs.toArray()).stream().map(this::toClass).toList();
        return page(items, total, currentPage, pageSize);
    }

    /**
     * 处理相关数据，入参依次为classId 入参。
     *
     * @param classId classId 入参
     *
     * @return 相关数据
     */
    public ClassInfo clazz(String classId) {
        String tenantId = EduSupport.requireTenant();
        Map<String, Object> row = EduRows.one(jdbc,
                "SELECT id, tenant_id, class_no, class_name, class_type, term, course_id, teaching_plan_id, "
                        + "teacher_id, teacher_name, campus_id, department_id, major_code, grade, capacity, "
                        + "student_count, status, publish_status, head_teacher_id, version, created_by, created_at, "
                        + "updated_at FROM edu_class WHERE tenant_id = ? AND id = ?", tenantId, classId);
        if (row == null) {
            throw EduErrors.academicNotFound();
        }
        EduSupport.assertCampus(EduRows.str(row, "campus_id"), "FL220421");
        return toClass(row);
    }

    // ---------------------------------------------------------------- 聚合字典

    /**
     * 前端主数据字典：一次返回校区、院系、专业、年级、学期，供学籍/班级/招生表单联动。
     * 校区按数据范围裁剪；院系/专业/年级/学期按租户返回启用记录，空字典返回空列表而非 404。
     */
    public MetaOptions metaOptions() {
        String tenantId = EduSupport.requireTenant();
        StringBuilder campusWhere = new StringBuilder(
                " WHERE tenant_id = ? AND status = 'ACTIVE'");
        List<Object> campusArgs = new ArrayList<>();
        campusArgs.add(tenantId);
        appendCampusTableScope(campusWhere, campusArgs);
        List<MetaOption> campuses = EduRows.query(jdbc,
                        "SELECT id, campus_no, name FROM edu_campus" + campusWhere
                                + " ORDER BY campus_no", campusArgs.toArray()).stream()
                .map(row -> {
                    String id = EduRows.str(row, "id");
                    String code = EduRows.str(row, "campus_no");
                    String name = EduRows.str(row, "name");
                    return new MetaOption(id, code, name, name, id, null, null, null, null,
                            false);
                }).toList();
        List<MetaOption> departments = EduRows.query(jdbc,
                "SELECT id, department_no, name, campus_id FROM edu_department"
                        + " WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY department_no",
                tenantId).stream().map(row -> {
                    String id = EduRows.str(row, "id");
                    String name = EduRows.str(row, "name");
                    return new MetaOption(id, EduRows.str(row, "department_no"), name, name, null,
                            id, null, null, null, false);
                }).toList();
        List<MetaOption> majors = EduRows.query(jdbc,
                "SELECT id, major_code, name, department_id FROM edu_major"
                        + " WHERE tenant_id = ? AND status = 'ACTIVE' ORDER BY major_code",
                tenantId).stream().map(row -> {
                    String code = EduRows.str(row, "major_code");
                    String name = EduRows.str(row, "name");
                    return new MetaOption(EduRows.str(row, "id"), code, name, name, null,
                            EduRows.str(row, "department_id"), code, null, null, false);
                }).toList();
        List<MetaOption> grades = EduRows.query(jdbc,
                "SELECT id, grade_code, name FROM edu_grade"
                        + " WHERE tenant_id = ? AND status = 'ACTIVE'"
                        + " ORDER BY entry_year DESC, grade_code", tenantId).stream()
                .map(row -> {
                    String code = EduRows.str(row, "grade_code");
                    String name = EduRows.str(row, "name");
                    return new MetaOption(EduRows.str(row, "id"), code, name, name, null, null,
                            null, code, null, false);
                }).toList();
        List<Map<String, Object>> semesterRows = EduRows.query(jdbc,
                "SELECT id, term, name, school_year, is_current FROM edu_semester"
                        + " WHERE tenant_id = ? AND (status IS NULL OR status <> 'CLOSED')"
                        + " ORDER BY start_date DESC, term", tenantId);
        List<MetaOption> terms = semesterRows.stream().map(row -> {
            String term = EduRows.str(row, "term");
            String name = EduRows.str(row, "name");
            boolean current = EduRows.bool(row, "is_current");
            return new MetaOption(EduRows.str(row, "id"), term, name,
                    name == null || name.isBlank() ? term : name, null, null, null, null, term,
                    current);
        }).toList();
        String currentTerm = terms.stream().filter(MetaOption::current).map(MetaOption::term)
                .findFirst().orElse(terms.isEmpty() ? null : terms.get(0).term());
        List<String> schoolYears = semesterRows.stream()
                .map(row -> EduRows.str(row, "school_year"))
                .filter(item -> item != null && !item.isBlank()).distinct().toList();
        return new MetaOptions(campuses, departments, majors, grades, terms, List.of(),
                List.of(), schoolYears, currentTerm);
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
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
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
                .append(String.join(",", Collections.nCopies(campuses.size(), "?")))
                .append(")");
        args.addAll(campuses);
    }

    private static <T> Page<T> page(List<T> items, Integer total, int page, int size) {
        int totalValue = total == null ? 0 : total;
        return new Page<>(items, totalValue, page, size,
                size <= 0 ? 0 : (totalValue + size - 1) / size);
    }
}

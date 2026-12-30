package com.fenglin.cloud.hcm.dao;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 组织人事数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 * 员工查询按数据范围（全部 / 组织子树 / 本人）在 SQL 层收窄，避免越权数据出库。
 */
@Repository
public class HcmRepository {

    private static final String EMPLOYEE_COLUMNS = """
            id, tenant_id, employee_no, name, gender, mobile, email, id_card_masked, birth_date,
            legal_entity_id, department_id, position_id, manager_id, employment_type, status,
            hire_date, probation_months, probation_end_date, regularization_date, leave_date,
            leave_reason, iam_user_id, iam_username, iam_status, created_at
            """;

    private static final String DEPARTMENT_COLUMNS = """
            id, tenant_id, legal_entity_id, parent_id, name, code, path, level_no,
            manager_employee_id, status, sort_order, cost_center
            """;

    private static final String POSITION_COLUMNS = """
            id, tenant_id, code, name, job_family, job_level, status
            """;

    private final JdbcTemplate jdbc;

    public HcmRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 法人

    /**
     * 查询法务，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 法务
     */
    public List<LegalEntityRow> findLegalEntities(String tenantId) {
        return jdbc.query("SELECT id, tenant_id, name, short_name, credit_code, status"
                        + " FROM hcm_legal_entity WHERE tenant_id = ? ORDER BY name",
                (rs, i) -> new LegalEntityRow(rs.getString("id"), rs.getString("tenant_id"),
                        rs.getString("name"), rs.getString("short_name"),
                        rs.getString("credit_code"), rs.getString("status")),
                tenantId);
    }

    /**
     * 查询法务，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 法务
     */
    public Optional<LegalEntityRow> findLegalEntity(String tenantId, String id) {
        return jdbc.query("SELECT id, tenant_id, name, short_name, credit_code, status"
                                + " FROM hcm_legal_entity WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> new LegalEntityRow(rs.getString("id"), rs.getString("tenant_id"),
                                rs.getString("name"), rs.getString("short_name"),
                                rs.getString("credit_code"), rs.getString("status")),
                        tenantId, id).stream().findFirst();
    }

    // ---------------------------------------------------------------- 部门

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<DepartmentRow> findDepartments(String tenantId) {
        return jdbc.query("SELECT " + DEPARTMENT_COLUMNS + " FROM hcm_department"
                        + " WHERE tenant_id = ? ORDER BY level_no, sort_order, name",
                (rs, i) -> mapDepartment(rs), tenantId);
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
    public Optional<DepartmentRow> findDepartment(String tenantId, String id) {
        return jdbc.query("SELECT " + DEPARTMENT_COLUMNS
                                + " FROM hcm_department WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapDepartment(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理编码，入参依次为租户标识、编码、excludeId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @param excludeId excludeId 入参
     *
     * @return 编码
     */
    public boolean departmentCodeExists(String tenantId, String code, String excludeId) {
        Integer count = excludeId == null
                ? jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_department WHERE tenant_id = ? AND code = ?
                        """, Integer.class, tenantId, code)
                : jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_department
                        WHERE tenant_id = ? AND code = ? AND id <> ?
                        """, Integer.class, tenantId, code, excludeId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertDepartment(DepartmentRow row) {
        jdbc.update("""
                        INSERT INTO hcm_department (id, tenant_id, legal_entity_id, parent_id, name, code,
                            path, level_no, manager_employee_id, status, sort_order, cost_center,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.legalEntityId(), row.parentId(), row.name(), row.code(),
                row.path(), row.level(), row.managerEmployeeId(), row.status(), row.sortOrder(),
                row.costCenter(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    public int updateDepartment(String tenantId, String id, String name, String managerEmployeeId,
                                int sortOrder, String status, String costCenter) {
        return jdbc.update("""
                UPDATE hcm_department SET name = ?, manager_employee_id = ?, sort_order = ?, status = ?,
                    cost_center = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                """, name, managerEmployeeId, sortOrder, status, costCenter,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 判断相关数据，入参依次为租户标识、departmentId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public boolean hasChildDepartment(String tenantId, String departmentId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hcm_department WHERE tenant_id = ? AND parent_id = ?
                """, Integer.class, tenantId, departmentId);
        return count != null && count > 0;
    }

    /**
     * 统计相关数据，入参依次为租户标识、departmentId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public long countEmployeesInDepartment(String tenantId, String departmentId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_employee
                        WHERE tenant_id = ? AND department_id = ? AND status <> 'LEFT'
                        """, Long.class, tenantId, departmentId);
        return count == null ? 0 : count;
    }

    /**
     * 处理员工，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 员工
     */
    public Map<String, Long> employeeCountByDepartment(String tenantId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT department_id, COUNT(*) AS cnt FROM hcm_employee
                        WHERE tenant_id = ? AND status <> 'LEFT' AND department_id IS NOT NULL
                        GROUP BY department_id
                        """,
                rs -> {
                    counts.put(rs.getString("department_id"), rs.getLong("cnt"));
                }, tenantId);
        return counts;
    }

    // ---------------------------------------------------------------- 岗位

    /**
     * 查询相关数据，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 相关数据
     */
    public List<PositionRow> findPositions(String tenantId) {
        return jdbc.query("SELECT " + POSITION_COLUMNS + " FROM hcm_position"
                + " WHERE tenant_id = ? ORDER BY code", (rs, i) -> mapPosition(rs), tenantId);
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
    public Optional<PositionRow> findPosition(String tenantId, String id) {
        return jdbc.query("SELECT " + POSITION_COLUMNS
                                + " FROM hcm_position WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapPosition(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理编码，入参依次为租户标识、编码、excludeId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @param excludeId excludeId 入参
     *
     * @return 编码
     */
    public boolean positionCodeExists(String tenantId, String code, String excludeId) {
        Integer count = excludeId == null
                ? jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_position WHERE tenant_id = ? AND code = ?
                        """, Integer.class, tenantId, code)
                : jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_position
                        WHERE tenant_id = ? AND code = ? AND id <> ?
                        """, Integer.class, tenantId, code, excludeId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertPosition(PositionRow row) {
        jdbc.update("""
                        INSERT INTO hcm_position (id, tenant_id, code, name, job_family, job_level, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.code(), row.name(), row.jobFamily(), row.jobLevel(),
                row.status(), Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
    }

    public int updatePosition(String tenantId, String id, String name, String jobFamily,
                              String jobLevel, String status) {
        return jdbc.update("""
                UPDATE hcm_position SET name = ?, job_family = ?, job_level = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, jobFamily, jobLevel, status, Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 统计相关数据，入参依次为租户标识、positionId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param positionId positionId 入参
     *
     * @return 相关数据
     */
    public long countEmployeesInPosition(String tenantId, String positionId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_employee
                        WHERE tenant_id = ? AND position_id = ? AND status <> 'LEFT'
                        """, Long.class, tenantId, positionId);
        return count == null ? 0 : count;
    }

    public long countEmployeesInDepartmentPosition(String tenantId, String departmentId,
                                                   String positionId) {
        Long count = jdbc.queryForObject("""
                        SELECT COUNT(*) FROM hcm_employee
                        WHERE tenant_id = ? AND department_id = ? AND position_id = ? AND status <> 'LEFT'
                        """, Long.class, tenantId, departmentId, positionId);
        return count == null ? 0 : count;
    }

    /**
     * 处理员工，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 员工
     */
    public Map<String, Long> employeeCountByPosition(String tenantId) {
        Map<String, Long> counts = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT position_id, COUNT(*) AS cnt FROM hcm_employee
                        WHERE tenant_id = ? AND status <> 'LEFT' AND position_id IS NOT NULL
                        GROUP BY position_id
                        """,
                rs -> {
                    counts.put(rs.getString("position_id"), rs.getLong("cnt"));
                }, tenantId);
        return counts;
    }

    // ---------------------------------------------------------------- 编制

    /**
     * 查询相关数据，入参依次为租户标识、departmentId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param departmentId departmentId 入参
     *
     * @return 相关数据
     */
    public List<HeadcountRow> findHeadcounts(String tenantId, String departmentId) {
        List<Object> params = new ArrayList<>();
        params.add(tenantId);
        StringBuilder sql = new StringBuilder("""
                SELECT h.department_id, d.name AS department_name, h.position_id,
                       p.name AS position_name, h.planned_count,
                       (SELECT COUNT(*) FROM hcm_employee e
                        WHERE e.tenant_id = h.tenant_id AND e.department_id = h.department_id
                          AND e.position_id = h.position_id AND e.status <> 'LEFT') AS filled_count
                FROM hcm_headcount h
                LEFT JOIN hcm_department d ON d.tenant_id = h.tenant_id AND d.id = h.department_id
                LEFT JOIN hcm_position p ON p.tenant_id = h.tenant_id AND p.id = h.position_id
                WHERE h.tenant_id = ?
                """);
        if (departmentId != null && !departmentId.isBlank()) {
            sql.append(" AND h.department_id = ?");
            params.add(departmentId);
        }
        sql.append(" ORDER BY h.department_id, h.position_id");
        return jdbc.query(sql.toString(), (rs, i) -> new HeadcountRow(
                rs.getString("department_id"), rs.getString("department_name"),
                rs.getString("position_id"), rs.getString("position_name"),
                rs.getInt("planned_count"), rs.getLong("filled_count")), params.toArray());
    }

    public Optional<HeadcountRow> findHeadcount(String tenantId, String departmentId,
                                                String positionId) {
        return findHeadcounts(tenantId, departmentId).stream()
                .filter(row -> row.positionId().equals(positionId))
                .findFirst();
    }

    public void insertHeadcount(String tenantId, String departmentId, String positionId,
                                int plannedCount) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO hcm_headcount (tenant_id, department_id, position_id, planned_count,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?)
                        """, tenantId, departmentId, positionId, plannedCount, now, now);
    }

    public int updateHeadcount(String tenantId, String departmentId, String positionId,
                               int plannedCount) {
        return jdbc.update("""
                UPDATE hcm_headcount SET planned_count = ?, updated_at = ?
                WHERE tenant_id = ? AND department_id = ? AND position_id = ?
                """, plannedCount, Timestamp.from(Instant.now()), tenantId, departmentId, positionId);
    }

    // ---------------------------------------------------------------- 员工

    public List<EmployeeRow> findEmployees(String tenantId, String scopeLevel, String scopePath,
                                           String scopeUserId, String keyword, String departmentId,
                                           String status, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = employeeWhere(tenantId, scopeLevel, scopePath, scopeUserId, keyword,
                departmentId, status, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + EMPLOYEE_COLUMNS + " FROM hcm_employee e " + where
                        + " ORDER BY e.hire_date DESC, e.employee_no LIMIT ? OFFSET ?",
                (rs, i) -> mapEmployee(rs), params.toArray());
    }

    public int countEmployees(String tenantId, String scopeLevel, String scopePath,
                              String scopeUserId, String keyword, String departmentId,
                              String status) {
        List<Object> params = new ArrayList<>();
        String where = employeeWhere(tenantId, scopeLevel, scopePath, scopeUserId, keyword,
                departmentId, status, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM hcm_employee e " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String employeeWhere(String tenantId, String scopeLevel, String scopePath,
                                 String scopeUserId, String keyword, String departmentId,
                                 String status, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE e.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND e.department_id IN (SELECT d.id FROM hcm_department d"
                    + " WHERE d.tenant_id = ? AND d.path LIKE ?)");
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        } else if ("SELF".equals(scopeLevel)) {
            where.append(" AND e.iam_user_id = ?");
            params.add(scopeUserId == null ? "" : scopeUserId);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(e.name) LIKE ? OR LOWER(e.employee_no) LIKE ?"
                    + " OR LOWER(COALESCE(e.mobile, '')) LIKE ? OR LOWER(COALESCE(e.email, '')) LIKE ?)");
            params.add(like);
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND e.department_id = ?");
            params.add(departmentId);
        }
        if (status != null && "EMPLOYED".equals(status)) {
            where.append(" AND e.status <> 'LEFT'");
        } else if (status != null && !"ALL".equals(status)) {
            where.append(" AND e.status = ?");
            params.add(status);
        }
        return where.toString();
    }

    /**
     * 查询员工，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 员工
     */
    public Optional<EmployeeRow> findEmployee(String tenantId, String id) {
        return jdbc.query("SELECT " + EMPLOYEE_COLUMNS
                                + " FROM hcm_employee WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapEmployee(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 查询员工，入参依次为租户标识、员工。
     *
     * @param tenantId 租户标识
     *
     * @param employeeNo 员工
     *
     * @return 员工
     */
    public Optional<EmployeeRow> findEmployeeByNo(String tenantId, String employeeNo) {
        return jdbc.query("SELECT " + EMPLOYEE_COLUMNS
                                + " FROM hcm_employee WHERE tenant_id = ? AND employee_no = ?",
                        (rs, i) -> mapEmployee(rs), tenantId, employeeNo).stream().findFirst();
    }

    /**
     * 查询员工身份，入参依次为租户标识、身份。
     *
     * @param tenantId 租户标识
     *
     * @param iamUserId 身份
     *
     * @return 员工身份
     */
    public Optional<EmployeeRow> findEmployeeByIamUser(String tenantId, String iamUserId) {
        if (iamUserId == null || iamUserId.isBlank()) {
            return Optional.empty();
        }
        return jdbc.query("SELECT " + EMPLOYEE_COLUMNS
                                + " FROM hcm_employee WHERE tenant_id = ? AND iam_user_id = ?",
                        (rs, i) -> mapEmployee(rs), tenantId, iamUserId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为租户标识、managerId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param managerId managerId 入参
     *
     * @return 相关数据
     */
    public List<EmployeeRow> findDirectReports(String tenantId, String managerId) {
        return jdbc.query("SELECT " + EMPLOYEE_COLUMNS
                        + " FROM hcm_employee WHERE tenant_id = ? AND manager_id = ? AND status <> 'LEFT'"
                        + " ORDER BY name",
                (rs, i) -> mapEmployee(rs), tenantId, managerId);
    }

    /**
     * 查询员工，入参依次为租户标识。
     *
     * @param tenantId 租户标识
     *
     * @return 员工
     */
    public Map<String, EmployeeNameRow> findAllEmployeeNames(String tenantId) {
        Map<String, EmployeeNameRow> names = new LinkedHashMap<>();
        jdbc.query("SELECT id, employee_no, name FROM hcm_employee WHERE tenant_id = ?",
                rs -> {
                    names.put(rs.getString("id"), new EmployeeNameRow(rs.getString("id"),
                            rs.getString("employee_no"), rs.getString("name")));
                }, tenantId);
        return names;
    }

    /**
     * 按需加载员工姓名（仅列表页与审批人引用到的 ID）。
     * 与 {@link #findAllEmployeeNames(String)} 相比避免每次列表请求全量读取本租户员工。
     */
    public Map<String, EmployeeNameRow> findEmployeeNames(String tenantId, Collection<String> ids) {
        if (ids == null) {
            return findAllEmployeeNames(tenantId);
        }
        Map<String, EmployeeNameRow> names = new LinkedHashMap<>();
        List<String> distinct = new ArrayList<>(new LinkedHashSet<>(ids));
        if (distinct.isEmpty()) {
            return names;
        }
        // 分片绑定，避免单条 SQL 参数过多导致执行计划退化
        int chunk = 500;
        for (int from = 0; from < distinct.size(); from += chunk) {
            List<String> slice = distinct.subList(from, Math.min(from + chunk, distinct.size()));
            String placeholders = String.join(",", Collections.nCopies(slice.size(), "?"));
            List<Object> params = new ArrayList<>(slice.size() + 1);
            params.add(tenantId);
            params.addAll(slice);
            jdbc.query("SELECT id, employee_no, name FROM hcm_employee"
                            + " WHERE tenant_id = ? AND id IN (" + placeholders + ")",
                    rs -> {
                        names.put(rs.getString("id"), new EmployeeNameRow(rs.getString("id"),
                                rs.getString("employee_no"), rs.getString("name")));
                    }, params.toArray());
        }
        return names;
    }

    /**
     * 写入员工，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertEmployee(EmployeeRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO hcm_employee (id, tenant_id, employee_no, name, gender, mobile, email,
                            id_card_masked, birth_date, legal_entity_id, department_id, position_id,
                            manager_id, employment_type, status, hire_date, probation_months,
                            probation_end_date, regularization_date, leave_date, leave_reason,
                            iam_user_id, iam_username, iam_status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeNo(), row.name(), row.gender(), row.mobile(),
                row.email(), row.idCardMasked(), date(row.birthDate()), row.legalEntityId(),
                row.departmentId(), row.positionId(), row.managerId(), row.employmentType(),
                row.status(), date(row.hireDate()), row.probationMonths(), date(row.probationEndDate()),
                date(row.regularizationDate()), date(row.leaveDate()), row.leaveReason(),
                row.iamUserId(), row.iamUsername(), row.iamStatus(), now, now);
    }

    /**
     * 处理相关数据，入参依次为租户标识、主键、effectiveDate 入参。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param effectiveDate effectiveDate 入参
     *
     * @return 相关数据
     */
    public int markRegularized(String tenantId, String id, LocalDate effectiveDate) {
        return jdbc.update("""
                UPDATE hcm_employee SET status = 'ACTIVE', regularization_date = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PROBATION'
                """, date(effectiveDate), Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为租户标识、主键、leaveDate 入参、变更原因。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param leaveDate leaveDate 入参
     *
     * @param reason 变更原因
     *
     * @return 相关数据
     */
    public int markOffboarded(String tenantId, String id, LocalDate leaveDate, String reason) {
        return jdbc.update("""
                UPDATE hcm_employee SET status = 'LEFT', leave_date = ?, leave_reason = ?,
                    iam_status = CASE WHEN iam_user_id IS NULL THEN iam_status ELSE 'DISABLED' END,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status <> 'LEFT'
                """, date(leaveDate), reason, Timestamp.from(Instant.now()), tenantId, id);
    }

    public int updateAssignment(String tenantId, String id, String departmentId, String positionId,
                                String managerId) {
        return jdbc.update("""
                UPDATE hcm_employee SET department_id = ?, position_id = ?, manager_id = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, departmentId, positionId, managerId, Timestamp.from(Instant.now()), tenantId, id);
    }

    public int updateIamAccount(String tenantId, String id, String iamUserId, String iamUsername,
                                String iamStatus) {
        return jdbc.update("""
                UPDATE hcm_employee SET iam_user_id = ?, iam_username = ?, iam_status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, iamUserId, iamUsername, iamStatus, Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 更新身份，入参依次为租户标识、主键、身份。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param iamStatus 身份
     *
     * @return 身份
     */
    public int updateIamStatus(String tenantId, String id, String iamStatus) {
        return jdbc.update("""
                UPDATE hcm_employee SET iam_status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, iamStatus, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 异动时间线

    /**
     * 查询相关数据，入参依次为租户标识、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<EventRow> findEvents(String tenantId, String employeeId) {
        return jdbc.query("""
                        SELECT id, tenant_id, employee_id, event_type, effective_date,
                               from_department_id, to_department_id, from_position_id, to_position_id,
                               from_manager_id, to_manager_id, remark, operator, created_at
                        FROM hcm_employment_event WHERE tenant_id = ? AND employee_id = ?
                        ORDER BY created_at DESC, id DESC
                        """,
                (rs, i) -> new EventRow(rs.getString("id"), rs.getString("tenant_id"),
                        rs.getString("employee_id"), rs.getString("event_type"),
                        localDate(rs, "effective_date"), rs.getString("from_department_id"),
                        rs.getString("to_department_id"), rs.getString("from_position_id"),
                        rs.getString("to_position_id"), rs.getString("from_manager_id"),
                        rs.getString("to_manager_id"), rs.getString("remark"),
                        rs.getString("operator"), instant(rs, "created_at")),
                tenantId, employeeId);
    }

    /**
     * 写入事件，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertEvent(EventRow row) {
        jdbc.update("""
                        INSERT INTO hcm_employment_event (id, tenant_id, employee_id, event_type,
                            effective_date, from_department_id, to_department_id, from_position_id,
                            to_position_id, from_manager_id, to_manager_id, remark, operator, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), row.eventType(),
                date(row.effectiveDate()), row.fromDepartmentId(), row.toDepartmentId(),
                row.fromPositionId(), row.toPositionId(), row.fromManagerId(), row.toManagerId(),
                row.remark(), row.operator(), Timestamp.from(row.createdAt()));
    }

    // ---------------------------------------------------------------- 劳动合同

    /**
     * 查询相关数据，入参依次为租户标识、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<ContractRow> findContracts(String tenantId, String employeeId) {
        return jdbc.query("""
                        SELECT id, tenant_id, employee_id, contract_no, contract_type, start_date,
                               end_date, status, attachment_file_name, attachment_content_type,
                               attachment_size_bytes, attachment_storage_key, created_at
                        FROM hcm_contract WHERE tenant_id = ? AND employee_id = ?
                        ORDER BY start_date DESC, id DESC
                        """,
                (rs, i) -> new ContractRow(rs.getString("id"), rs.getString("tenant_id"),
                        rs.getString("employee_id"), rs.getString("contract_no"),
                        rs.getString("contract_type"), localDate(rs, "start_date"),
                        localDate(rs, "end_date"), rs.getString("status"),
                        rs.getString("attachment_file_name"), rs.getString("attachment_content_type"),
                        nullableLong(rs, "attachment_size_bytes"),
                        rs.getString("attachment_storage_key"), instant(rs, "created_at")),
                tenantId, employeeId);
    }

    /**
     * 写入合同，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertContract(ContractRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO hcm_contract (id, tenant_id, employee_id, contract_no, contract_type,
                            start_date, end_date, status, attachment_file_name, attachment_content_type,
                            attachment_size_bytes, attachment_storage_key, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.employeeId(), row.contractNo(), row.contractType(),
                date(row.startDate()), date(row.endDate()), row.status(),
                row.attachmentFileName(), row.attachmentContentType(), row.attachmentSizeBytes(),
                row.attachmentStorageKey(), now, now);
    }

    /**
     * 处理合同，入参依次为租户标识、合同。
     *
     * @param tenantId 租户标识
     *
     * @param contractNo 合同
     *
     * @return 合同
     */
    public boolean contractNoExists(String tenantId, String contractNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM hcm_contract WHERE tenant_id = ? AND contract_no = ?
                """, Integer.class, tenantId, contractNo);
        return count != null && count > 0;
    }

    // ---------------------------------------------------------------- 映射

    private DepartmentRow mapDepartment(ResultSet rs) throws SQLException {
        return new DepartmentRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("legal_entity_id"), rs.getString("parent_id"), rs.getString("name"),
                rs.getString("code"), rs.getString("path"), rs.getInt("level_no"),
                rs.getString("manager_employee_id"), rs.getString("status"), rs.getInt("sort_order"),
                rs.getString("cost_center"));
    }

    /**
     * 费用域员工组织投影同步：跨租户读取员工、部门成本中心与直属上级。
     * 仅供服务间内部接口使用，不经过用户端网关。
     */
    public List<EmployeeOrgRow> findEmployeeOrgProjections(String tenantId) {
        String sql = """
                SELECT e.tenant_id, e.id, e.employee_no, e.name, e.iam_user_id, e.status,
                       e.department_id, d.name AS department_name, d.cost_center,
                       e.manager_id, m.name AS manager_name, m.iam_user_id AS manager_iam_user_id,
                       m.status AS manager_status
                FROM hcm_employee e
                LEFT JOIN hcm_department d ON d.tenant_id = e.tenant_id AND d.id = e.department_id
                LEFT JOIN hcm_employee m ON m.tenant_id = e.tenant_id AND m.id = e.manager_id
                """;
        if (tenantId == null || tenantId.isBlank()) {
            return jdbc.query(sql + " ORDER BY e.tenant_id, e.employee_no",
                    (rs, i) -> mapEmployeeOrg(rs));
        }
        return jdbc.query(sql + " WHERE e.tenant_id = ? ORDER BY e.employee_no",
                (rs, i) -> mapEmployeeOrg(rs), tenantId);
    }

    private EmployeeOrgRow mapEmployeeOrg(ResultSet rs) throws SQLException {
        return new EmployeeOrgRow(rs.getString("tenant_id"), rs.getString("id"),
                rs.getString("employee_no"), rs.getString("name"), rs.getString("iam_user_id"),
                rs.getString("status"), rs.getString("department_id"),
                rs.getString("department_name"), rs.getString("cost_center"),
                rs.getString("manager_id"), rs.getString("manager_name"),
                rs.getString("manager_iam_user_id"), rs.getString("manager_status"));
    }

    private PositionRow mapPosition(ResultSet rs) throws SQLException {
        return new PositionRow(rs.getString("id"), rs.getString("tenant_id"), rs.getString("code"),
                rs.getString("name"), rs.getString("job_family"), rs.getString("job_level"),
                rs.getString("status"));
    }

    private EmployeeRow mapEmployee(ResultSet rs) throws SQLException {
        return new EmployeeRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("employee_no"), rs.getString("name"), rs.getString("gender"),
                rs.getString("mobile"), rs.getString("email"), rs.getString("id_card_masked"),
                localDate(rs, "birth_date"), rs.getString("legal_entity_id"),
                rs.getString("department_id"), rs.getString("position_id"),
                rs.getString("manager_id"), rs.getString("employment_type"), rs.getString("status"),
                localDate(rs, "hire_date"), rs.getInt("probation_months"),
                localDate(rs, "probation_end_date"), localDate(rs, "regularization_date"),
                localDate(rs, "leave_date"), rs.getString("leave_reason"),
                rs.getString("iam_user_id"), rs.getString("iam_username"),
                rs.getString("iam_status"), instant(rs, "created_at"));
    }

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate();
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant();
    }

    private static Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private static Date date(LocalDate value) {
        return value == null ? null : Date.valueOf(value);
    }

    // ---------------------------------------------------------------- 行记录

    /**
     * 法务记录，作为人力资源域内部传递的数据载体。
     */
    public record LegalEntityRow(String id, String tenantId, String name, String shortName,
                                 String creditCode, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record DepartmentRow(String id, String tenantId, String legalEntityId, String parentId,
                                String name, String code, String path, int level,
                                String managerEmployeeId, String status, int sortOrder,
                                String costCenter) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record PositionRow(String id, String tenantId, String code, String name, String jobFamily,
                              String jobLevel, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record HeadcountRow(String departmentId, String departmentName, String positionId,
                               String positionName, int plannedCount, long filledCount) {
    }

    /**
     * 员工记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeeRow(String id, String tenantId, String employeeNo, String name, String gender,
                              String mobile, String email, String idCardMasked, LocalDate birthDate,
                              String legalEntityId, String departmentId, String positionId,
                              String managerId, String employmentType, String status,
                              LocalDate hireDate, int probationMonths, LocalDate probationEndDate,
                              LocalDate regularizationDate, LocalDate leaveDate, String leaveReason,
                              String iamUserId, String iamUsername, String iamStatus,
                              Instant createdAt) {
    }

    /**
     * 员工记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeeNameRow(String id, String employeeNo, String name) {
    }

    /**
     * 员工组织记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeeOrgRow(String tenantId, String employeeId, String employeeNo, String name,
                                 String iamUserId, String status, String departmentId,
                                 String departmentName, String costCenter, String managerId,
                                 String managerName, String managerIamUserId, String managerStatus) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record EventRow(String id, String tenantId, String employeeId, String eventType,
                           LocalDate effectiveDate, String fromDepartmentId, String toDepartmentId,
                           String fromPositionId, String toPositionId, String fromManagerId,
                           String toManagerId, String remark, String operator, Instant createdAt) {
    }

    /**
     * 合同记录，作为人力资源域内部传递的数据载体。
     */
    public record ContractRow(String id, String tenantId, String employeeId, String contractNo,
                              String contractType, LocalDate startDate, LocalDate endDate,
                              String status, String attachmentFileName,
                              String attachmentContentType, Long attachmentSizeBytes,
                              String attachmentStorageKey, Instant createdAt) {
    }
}

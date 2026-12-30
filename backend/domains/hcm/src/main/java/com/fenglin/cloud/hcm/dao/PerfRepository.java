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
 * 绩效与目标数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 */
@Repository
public class PerfRepository {

    private static final String CYCLE_COLUMNS = """
            id, tenant_id, code, name, period_type, period_start, period_end, scope_type,
            scope_department_id, status, self_review_due, manager_review_due, closed_at, closed_by,
            created_at
            """;

    private static final String GOAL_COLUMNS = """
            id, tenant_id, cycle_id, employee_id, objective, category, weight, progress, status,
            created_at
            """;

    private static final String KEY_RESULT_COLUMNS = """
            id, tenant_id, goal_id, title, target_value, current_value, unit, weight, progress
            """;

    private static final String REVIEW_COLUMNS = """
            id, tenant_id, cycle_id, employee_id, reviewer_employee_id, review_type, score, grade,
            comment, status, submitted_at, created_at
            """;

    private static final String CALIBRATION_COLUMNS = """
            id, tenant_id, cycle_id, employee_id, calibrated_by, original_score, calibrated_score,
            original_grade, calibrated_grade, comment, created_at
            """;

    private static final String RESULT_COLUMNS = """
            tenant_id, cycle_id, employee_id, self_score, manager_score, final_score, grade, bucket,
            created_at
            """;

    private final JdbcTemplate jdbc;

    public PerfRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 绩效周期

    /**
     * 查询相关数据，入参依次为租户标识、状态、limit 入参、offset 入参。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @param limit limit 入参
     *
     * @param offset offset 入参
     *
     * @return 相关数据
     */
    public List<CycleRow> findCycles(String tenantId, String status, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + CYCLE_COLUMNS + " FROM perf_cycle"
                + " WHERE tenant_id = ?");
        params.add(tenantId);
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND status = ?");
            params.add(status);
        }
        sql.append(" ORDER BY period_start DESC, id LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);
        return jdbc.query(sql.toString(), (rs, i) -> mapCycle(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、状态。
     *
     * @param tenantId 租户标识
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countCycles(String tenantId, String status) {
        Integer count = status == null || status.isBlank() || "ALL".equals(status)
                ? jdbc.queryForObject("SELECT COUNT(*) FROM perf_cycle WHERE tenant_id = ?",
                Integer.class, tenantId)
                : jdbc.queryForObject("""
                        SELECT COUNT(*) FROM perf_cycle WHERE tenant_id = ? AND status = ?
                        """, Integer.class, tenantId, status);
        return count == null ? 0 : count;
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
    public Optional<CycleRow> findCycle(String tenantId, String id) {
        return jdbc.query("SELECT " + CYCLE_COLUMNS
                                + " FROM perf_cycle WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapCycle(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理编码，入参依次为租户标识、编码。
     *
     * @param tenantId 租户标识
     *
     * @param code 编码
     *
     * @return 编码
     */
    public boolean cycleCodeExists(String tenantId, String code) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM perf_cycle WHERE tenant_id = ? AND code = ?
                """, Integer.class, tenantId, code);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertCycle(CycleRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO perf_cycle (id, tenant_id, code, name, period_type, period_start,
                            period_end, scope_type, scope_department_id, status, self_review_due,
                            manager_review_due, closed_at, closed_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.code(), row.name(), row.periodType(),
                date(row.periodStart()), date(row.periodEnd()), row.scopeType(),
                row.scopeDepartmentId(), row.status(), date(row.selfReviewDue()),
                date(row.managerReviewDue()), timestamp(row.closedAt()), row.closedBy(), now, now);
    }

    public int updateCycle(String tenantId, String id, String name, LocalDate periodStart,
                           LocalDate periodEnd, String scopeType, String scopeDepartmentId,
                           LocalDate selfReviewDue, LocalDate managerReviewDue) {
        return jdbc.update("""
                UPDATE perf_cycle SET name = ?, period_start = ?, period_end = ?, scope_type = ?,
                    scope_department_id = ?, self_review_due = ?, manager_review_due = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, date(periodStart), date(periodEnd), scopeType, scopeDepartmentId,
                date(selfReviewDue), date(managerReviewDue), Timestamp.from(Instant.now()),
                tenantId, id);
    }

    public int updateCycleStatus(String tenantId, String id, String fromStatus, String toStatus,
                                 LocalDateTime closedAt, String closedBy) {
        return jdbc.update("""
                UPDATE perf_cycle SET status = ?, closed_at = ?, closed_by = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, timestamp(closedAt), closedBy, Timestamp.from(Instant.now()),
                tenantId, id, fromStatus);
    }

    /**
     * 统计相关数据，入参依次为租户标识、cycleId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    public int countGoals(String tenantId, String cycleId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM perf_goal WHERE tenant_id = ? AND cycle_id = ?
                """, Integer.class, tenantId, cycleId);
        return count == null ? 0 : count;
    }

    /**
     * 统计相关数据，入参依次为租户标识、cycleId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    public int countReviews(String tenantId, String cycleId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM perf_review WHERE tenant_id = ? AND cycle_id = ?
                """, Integer.class, tenantId, cycleId);
        return count == null ? 0 : count;
    }

    // ---------------------------------------------------------------- 目标

    /**
     * 查询相关数据，入参依次为租户标识、cycleId 入参、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param cycleId cycleId 入参
     *
     * @param employeeId 员工标识
     *
     * @return 相关数据
     */
    public List<GoalRow> findGoals(String tenantId, String cycleId, String employeeId) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + GOAL_COLUMNS + " FROM perf_goal"
                + " WHERE tenant_id = ? AND cycle_id = ?");
        params.add(tenantId);
        params.add(cycleId);
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND employee_id = ?");
            params.add(employeeId);
        }
        sql.append(" ORDER BY employee_id, created_at, id");
        return jdbc.query(sql.toString(), (rs, i) -> mapGoal(rs), params.toArray());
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
    public Optional<GoalRow> findGoal(String tenantId, String id) {
        return jdbc.query("SELECT " + GOAL_COLUMNS
                                + " FROM perf_goal WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapGoal(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertGoal(GoalRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO perf_goal (id, tenant_id, cycle_id, employee_id, objective,
                            category, weight, progress, status, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.cycleId(), row.employeeId(), row.objective(),
                row.category(), row.weight(), row.progress(), row.status(), now, now);
    }

    public int updateGoal(String tenantId, String id, String objective, String category,
                          BigDecimal weight, BigDecimal progress, String status) {
        return jdbc.update("""
                UPDATE perf_goal SET objective = ?, category = ?, weight = ?, progress = ?, status = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, objective, category, weight, progress, status, Timestamp.from(Instant.now()),
                tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为租户标识、主键、progress 入参、状态。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param progress progress 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int updateGoalProgress(String tenantId, String id, BigDecimal progress, String status) {
        return jdbc.update("""
                UPDATE perf_goal SET progress = ?, status = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, progress, status, Timestamp.from(Instant.now()), tenantId, id);
    }

    /**
     * 查询密钥，入参依次为租户标识、goalId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param goalId goalId 入参
     *
     * @return 密钥
     */
    public List<KeyResultRow> findKeyResults(String tenantId, String goalId) {
        return jdbc.query("SELECT " + KEY_RESULT_COLUMNS
                        + " FROM perf_key_result WHERE tenant_id = ? AND goal_id = ? ORDER BY title",
                (rs, i) -> mapKeyResult(rs), tenantId, goalId);
    }

    /**
     * 写入密钥，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertKeyResult(KeyResultRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO perf_key_result (id, tenant_id, goal_id, title, target_value,
                            current_value, unit, weight, progress, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.goalId(), row.title(), row.targetValue(),
                row.currentValue(), row.unit(), row.weight(), row.progress(), now, now);
    }

    /**
     * 删除密钥，入参依次为租户标识、goalId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param goalId goalId 入参
     *
     * @return 密钥
     */
    public int deleteKeyResults(String tenantId, String goalId) {
        return jdbc.update("DELETE FROM perf_key_result WHERE tenant_id = ? AND goal_id = ?",
                tenantId, goalId);
    }

    // ---------------------------------------------------------------- 评价

    public List<ReviewRow> findReviews(String tenantId, String cycleId, String employeeId,
                                       String reviewType) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + REVIEW_COLUMNS + " FROM perf_review"
                + " WHERE tenant_id = ? AND cycle_id = ?");
        params.add(tenantId);
        params.add(cycleId);
        if (employeeId != null && !employeeId.isBlank()) {
            sql.append(" AND employee_id = ?");
            params.add(employeeId);
        }
        if (reviewType != null && !reviewType.isBlank()) {
            sql.append(" AND review_type = ?");
            params.add(reviewType);
        }
        sql.append(" ORDER BY employee_id, review_type, created_at");
        return jdbc.query(sql.toString(), (rs, i) -> mapReview(rs), params.toArray());
    }

    /**
     * 查询审阅，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 审阅
     */
    public Optional<ReviewRow> findReview(String tenantId, String id) {
        return jdbc.query("SELECT " + REVIEW_COLUMNS
                                + " FROM perf_review WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapReview(rs), tenantId, id).stream().findFirst();
    }

    public Optional<ReviewRow> findReviewBySource(String tenantId, String cycleId, String employeeId,
                                                  String reviewType, String reviewerEmployeeId) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + REVIEW_COLUMNS + " FROM perf_review"
                + " WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ? AND review_type = ?");
        params.add(tenantId);
        params.add(cycleId);
        params.add(employeeId);
        params.add(reviewType);
        if (reviewerEmployeeId == null) {
            sql.append(" AND reviewer_employee_id IS NULL");
        } else {
            sql.append(" AND reviewer_employee_id = ?");
            params.add(reviewerEmployeeId);
        }
        return jdbc.query(sql.toString(), (rs, i) -> mapReview(rs), params.toArray()).stream()
                .findFirst();
    }

    /**
     * 写入审阅，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertReview(ReviewRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO perf_review (id, tenant_id, cycle_id, employee_id,
                            reviewer_employee_id, review_type, score, grade, comment, status,
                            submitted_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.cycleId(), row.employeeId(),
                row.reviewerEmployeeId(), row.reviewType(), row.score(), row.grade(), row.comment(),
                row.status(), timestamp(row.submittedAt()), now, now);
    }

    public int updateReview(String tenantId, String id, BigDecimal score, String grade,
                            String comment, String status, LocalDateTime submittedAt) {
        return jdbc.update("""
                UPDATE perf_review SET score = ?, grade = ?, comment = ?, status = ?,
                    submitted_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, score, grade, comment, status, timestamp(submittedAt),
                Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 校准与结果

    /**
     * 查询相关数据，入参依次为租户标识、cycleId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    public List<CalibrationRow> findCalibrations(String tenantId, String cycleId) {
        return jdbc.query("SELECT " + CALIBRATION_COLUMNS
                        + " FROM perf_calibration WHERE tenant_id = ? AND cycle_id = ?"
                        + " ORDER BY employee_id, created_at",
                (rs, i) -> mapCalibration(rs), tenantId, cycleId);
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertCalibration(CalibrationRow row) {
        jdbc.update("""
                        INSERT INTO perf_calibration (id, tenant_id, cycle_id, employee_id,
                            calibrated_by, original_score, calibrated_score, original_grade,
                            calibrated_grade, comment, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.cycleId(), row.employeeId(), row.calibratedBy(),
                row.originalScore(), row.calibratedScore(), row.originalGrade(),
                row.calibratedGrade(), row.comment(), Timestamp.from(Instant.now()));
    }

    /**
     * 查询相关数据，入参依次为租户标识、cycleId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param cycleId cycleId 入参
     *
     * @return 相关数据
     */
    public List<ResultRow> findResults(String tenantId, String cycleId) {
        return jdbc.query("SELECT " + RESULT_COLUMNS
                        + " FROM perf_result WHERE tenant_id = ? AND cycle_id = ?"
                        + " ORDER BY employee_id",
                (rs, i) -> mapResult(rs), tenantId, cycleId);
    }

    /**
     * 保存相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void upsertResult(ResultRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM perf_result
                WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?
                """, Integer.class, row.tenantId(), row.cycleId(), row.employeeId());
        if (count != null && count > 0) {
            jdbc.update("""
                    UPDATE perf_result SET self_score = ?, manager_score = ?, final_score = ?,
                        grade = ?, bucket = ?, updated_at = ?
                    WHERE tenant_id = ? AND cycle_id = ? AND employee_id = ?
                    """, row.selfScore(), row.managerScore(), row.finalScore(), row.grade(),
                    row.bucket(), now, row.tenantId(), row.cycleId(), row.employeeId());
        } else {
            jdbc.update("""
                    INSERT INTO perf_result (tenant_id, cycle_id, employee_id, self_score,
                        manager_score, final_score, grade, bucket, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.tenantId(), row.cycleId(), row.employeeId(), row.selfScore(),
                    row.managerScore(), row.finalScore(), row.grade(), row.bucket(), now, now);
        }
    }

    // ---------------------------------------------------------------- 映射

    private CycleRow mapCycle(ResultSet rs) throws SQLException {
        return new CycleRow(rs.getString("id"), rs.getString("tenant_id"), rs.getString("code"),
                rs.getString("name"), rs.getString("period_type"), localDate(rs, "period_start"),
                localDate(rs, "period_end"), rs.getString("scope_type"),
                rs.getString("scope_department_id"), rs.getString("status"),
                localDate(rs, "self_review_due"), localDate(rs, "manager_review_due"),
                localDateTime(rs, "closed_at"), rs.getString("closed_by"), instant(rs, "created_at"));
    }

    private GoalRow mapGoal(ResultSet rs) throws SQLException {
        return new GoalRow(rs.getString("id"), rs.getString("tenant_id"), rs.getString("cycle_id"),
                rs.getString("employee_id"), rs.getString("objective"), rs.getString("category"),
                rs.getBigDecimal("weight"), rs.getBigDecimal("progress"), rs.getString("status"),
                instant(rs, "created_at"));
    }

    private KeyResultRow mapKeyResult(ResultSet rs) throws SQLException {
        return new KeyResultRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("goal_id"), rs.getString("title"), rs.getBigDecimal("target_value"),
                rs.getBigDecimal("current_value"), rs.getString("unit"),
                rs.getBigDecimal("weight"), rs.getBigDecimal("progress"));
    }

    private ReviewRow mapReview(ResultSet rs) throws SQLException {
        return new ReviewRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("cycle_id"), rs.getString("employee_id"),
                rs.getString("reviewer_employee_id"), rs.getString("review_type"),
                rs.getBigDecimal("score"), rs.getString("grade"), rs.getString("comment"),
                rs.getString("status"), localDateTime(rs, "submitted_at"),
                instant(rs, "created_at"));
    }

    private CalibrationRow mapCalibration(ResultSet rs) throws SQLException {
        return new CalibrationRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("cycle_id"), rs.getString("employee_id"), rs.getString("calibrated_by"),
                rs.getBigDecimal("original_score"), rs.getBigDecimal("calibrated_score"),
                rs.getString("original_grade"), rs.getString("calibrated_grade"),
                rs.getString("comment"), instant(rs, "created_at"));
    }

    private ResultRow mapResult(ResultSet rs) throws SQLException {
        return new ResultRow(rs.getString("tenant_id"), rs.getString("cycle_id"),
                rs.getString("employee_id"), rs.getBigDecimal("self_score"),
                rs.getBigDecimal("manager_score"), rs.getBigDecimal("final_score"),
                rs.getString("grade"), rs.getString("bucket"), instant(rs, "created_at"));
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
    public record CycleRow(String id, String tenantId, String code, String name, String periodType,
                           LocalDate periodStart, LocalDate periodEnd, String scopeType,
                           String scopeDepartmentId, String status, LocalDate selfReviewDue,
                           LocalDate managerReviewDue, LocalDateTime closedAt, String closedBy,
                           Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record GoalRow(String id, String tenantId, String cycleId, String employeeId,
                          String objective, String category, BigDecimal weight,
                          BigDecimal progress, String status, Instant createdAt) {
    }

    /**
     * 密钥记录，作为人力资源域内部传递的数据载体。
     */
    public record KeyResultRow(String id, String tenantId, String goalId, String title,
                               BigDecimal targetValue, BigDecimal currentValue, String unit,
                               BigDecimal weight, BigDecimal progress) {
    }

    /**
     * 审阅记录，作为人力资源域内部传递的数据载体。
     */
    public record ReviewRow(String id, String tenantId, String cycleId, String employeeId,
                            String reviewerEmployeeId, String reviewType, BigDecimal score,
                            String grade, String comment, String status,
                            LocalDateTime submittedAt, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CalibrationRow(String id, String tenantId, String cycleId, String employeeId,
                                 String calibratedBy, BigDecimal originalScore,
                                 BigDecimal calibratedScore, String originalGrade,
                                 String calibratedGrade, String comment, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ResultRow(String tenantId, String cycleId, String employeeId, BigDecimal selfScore,
                            BigDecimal managerScore, BigDecimal finalScore, String grade,
                            String bucket, Instant createdAt) {
    }
}

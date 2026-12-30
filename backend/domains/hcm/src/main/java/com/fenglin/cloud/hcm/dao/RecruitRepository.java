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
 * 招聘与人才数据访问：所有查询显式带 tenant_id，与 PostgreSQL RLS 形成双保险。
 * 招聘需求按部门数据范围收窄，候选人/面试/Offer 通过所属需求继承可见范围。
 */
@Repository
public class RecruitRepository {

    private static final String REQUISITION_COLUMNS = """
            id, tenant_id, requisition_no, title, department_id, position_id, headcount,
            filled_count, employment_type, status, owner_employee_id, description, opened_at,
            closed_at, created_by, created_at
            """;

    private static final String CANDIDATE_COLUMNS = """
            id, tenant_id, requisition_id, name, mobile, email, source, stage, current_company,
            expected_salary, resume_file_name, resume_content_type, resume_size_bytes,
            resume_storage_key, owner_employee_id, employee_id, reject_reason, created_at
            """;

    private static final String INTERVIEW_COLUMNS = """
            id, tenant_id, candidate_id, round_no, round_name, interviewer_employee_id,
            scheduled_at, duration_minutes, mode, status, feedback, score, created_at
            """;

    private static final String OFFER_COLUMNS = """
            id, tenant_id, candidate_id, requisition_id, base_salary, bonus, currency, status,
            approver_employee_id, approved_at, approval_comment, accepted_at, declined_at,
            decline_reason, expires_on, created_by, created_at
            """;

    private final JdbcTemplate jdbc;

    public RecruitRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ---------------------------------------------------------------- 招聘需求

    public List<RequisitionRow> findRequisitions(String tenantId, String scopeLevel, String scopePath,
                                                 String status, String departmentId, String keyword,
                                                 int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = requisitionWhere(tenantId, scopeLevel, scopePath, status, departmentId,
                keyword, params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + REQUISITION_COLUMNS + " FROM rec_requisition r " + where
                        + " ORDER BY r.created_at DESC, r.id LIMIT ? OFFSET ?",
                (rs, i) -> mapRequisition(rs), params.toArray());
    }

    public int countRequisitions(String tenantId, String scopeLevel, String scopePath, String status,
                                 String departmentId, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = requisitionWhere(tenantId, scopeLevel, scopePath, status, departmentId,
                keyword, params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM rec_requisition r " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String requisitionWhere(String tenantId, String scopeLevel, String scopePath,
                                    String status, String departmentId, String keyword,
                                    List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE r.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND r.department_id IN (SELECT d.id FROM hcm_department d"
                    + " WHERE d.tenant_id = ? AND d.path LIKE ?)");
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            where.append(" AND r.status = ?");
            params.add(status);
        }
        if (departmentId != null && !departmentId.isBlank()) {
            where.append(" AND r.department_id = ?");
            params.add(departmentId);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(r.title) LIKE ? OR LOWER(r.requisition_no) LIKE ?)");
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
    public Optional<RequisitionRow> findRequisition(String tenantId, String id) {
        return jdbc.query("SELECT " + REQUISITION_COLUMNS
                                + " FROM rec_requisition WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapRequisition(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、requisitionNo 入参。
     *
     * @param tenantId 租户标识
     *
     * @param requisitionNo requisitionNo 入参
     *
     * @return 相关数据
     */
    public boolean requisitionNoExists(String tenantId, String requisitionNo) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM rec_requisition WHERE tenant_id = ? AND requisition_no = ?
                """, Integer.class, tenantId, requisitionNo);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertRequisition(RequisitionRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO rec_requisition (id, tenant_id, requisition_no, title, department_id,
                            position_id, headcount, filled_count, employment_type, status,
                            owner_employee_id, description, opened_at, closed_at, created_by,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.requisitionNo(), row.title(), row.departmentId(),
                row.positionId(), row.headcount(), row.filledCount(), row.employmentType(),
                row.status(), row.ownerEmployeeId(), row.description(), timestamp(row.openedAt()),
                timestamp(row.closedAt()), row.createdBy(), now, now);
    }

    public int updateRequisition(String tenantId, String id, String title, int headcount,
                                 String employmentType, String ownerEmployeeId, String description) {
        return jdbc.update("""
                UPDATE rec_requisition SET title = ?, headcount = ?, employment_type = ?,
                    owner_employee_id = ?, description = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, title, headcount, employmentType, ownerEmployeeId, description,
                Timestamp.from(Instant.now()), tenantId, id);
    }

    public int updateRequisitionStatus(String tenantId, String id, String fromStatus, String toStatus,
                                       LocalDateTime openedAt, LocalDateTime closedAt) {
        return jdbc.update("""
                UPDATE rec_requisition
                SET status = ?, opened_at = COALESCE(?, opened_at), closed_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, timestamp(openedAt), timestamp(closedAt),
                Timestamp.from(Instant.now()), tenantId, id, fromStatus);
    }

    /**
     * 处理相关数据，入参依次为租户标识、主键。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @return 相关数据
     */
    public int incrementFilledCount(String tenantId, String id) {
        return jdbc.update("""
                UPDATE rec_requisition SET filled_count = filled_count + 1, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 候选人

    public List<CandidateRow> findCandidates(String tenantId, String scopeLevel, String scopePath,
                                             String requisitionId, String stage, String keyword,
                                             int limit, int offset) {
        List<Object> params = new ArrayList<>();
        String where = candidateWhere(tenantId, scopeLevel, scopePath, requisitionId, stage, keyword,
                params);
        params.add(limit);
        params.add(offset);
        return jdbc.query("SELECT " + CANDIDATE_COLUMNS + " FROM rec_candidate c " + where
                        + " ORDER BY c.created_at DESC, c.id LIMIT ? OFFSET ?",
                (rs, i) -> mapCandidate(rs), params.toArray());
    }

    public int countCandidates(String tenantId, String scopeLevel, String scopePath,
                               String requisitionId, String stage, String keyword) {
        List<Object> params = new ArrayList<>();
        String where = candidateWhere(tenantId, scopeLevel, scopePath, requisitionId, stage, keyword,
                params);
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM rec_candidate c " + where,
                Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private String candidateWhere(String tenantId, String scopeLevel, String scopePath,
                                  String requisitionId, String stage, String keyword,
                                  List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE c.tenant_id = ?");
        params.add(tenantId);
        if ("SUBTREE".equals(scopeLevel)) {
            where.append(" AND c.requisition_id IN (SELECT r.id FROM rec_requisition r"
                    + " WHERE r.tenant_id = ? AND r.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
        if (requisitionId != null && !requisitionId.isBlank()) {
            where.append(" AND c.requisition_id = ?");
            params.add(requisitionId);
        }
        if (stage != null && !stage.isBlank() && !"ALL".equals(stage)) {
            where.append(" AND c.stage = ?");
            params.add(stage);
        }
        if (keyword != null && !keyword.isBlank()) {
            String like = "%" + keyword.trim().toLowerCase() + "%";
            where.append(" AND (LOWER(c.name) LIKE ? OR LOWER(COALESCE(c.mobile, '')) LIKE ?"
                    + " OR LOWER(COALESCE(c.email, '')) LIKE ?)");
            params.add(like);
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
    public Optional<CandidateRow> findCandidate(String tenantId, String id) {
        return jdbc.query("SELECT " + CANDIDATE_COLUMNS
                                + " FROM rec_candidate WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapCandidate(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertCandidate(CandidateRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO rec_candidate (id, tenant_id, requisition_id, name, mobile, email,
                            source, stage, current_company, expected_salary, resume_file_name,
                            resume_content_type, resume_size_bytes, resume_storage_key,
                            owner_employee_id, employee_id, reject_reason, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.requisitionId(), row.name(), row.mobile(), row.email(),
                row.source(), row.stage(), row.currentCompany(), row.expectedSalary(),
                row.resumeFileName(), row.resumeContentType(), row.resumeSizeBytes(),
                row.resumeStorageKey(), row.ownerEmployeeId(), row.employeeId(), row.rejectReason(),
                now, now);
    }

    public int updateCandidateStage(String tenantId, String id, String fromStage, String toStage,
                                    String rejectReason) {
        return jdbc.update("""
                UPDATE rec_candidate SET stage = ?, reject_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND stage = ?
                """, toStage, rejectReason, Timestamp.from(Instant.now()), tenantId, id, fromStage);
    }

    /**
     * 更新员工，入参依次为租户标识、主键、员工标识。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param employeeId 员工标识
     *
     * @return 员工
     */
    public int updateCandidateEmployee(String tenantId, String id, String employeeId) {
        return jdbc.update("""
                UPDATE rec_candidate SET employee_id = ?, stage = 'HIRED', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND stage = 'OFFER'
                """, employeeId, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- 面试

    /**
     * 查询相关数据，入参依次为租户标识、candidateId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public List<InterviewRow> findInterviews(String tenantId, String candidateId) {
        return jdbc.query("SELECT " + INTERVIEW_COLUMNS
                        + " FROM rec_interview WHERE tenant_id = ? AND candidate_id = ?"
                        + " ORDER BY round_no",
                (rs, i) -> mapInterview(rs), tenantId, candidateId);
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
    public Optional<InterviewRow> findInterview(String tenantId, String id) {
        return jdbc.query("SELECT " + INTERVIEW_COLUMNS
                                + " FROM rec_interview WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapInterview(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 处理相关数据，入参依次为租户标识、candidateId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public int nextRoundNo(String tenantId, String candidateId) {
        Integer max = jdbc.queryForObject("""
                SELECT COALESCE(MAX(round_no), 0) FROM rec_interview
                WHERE tenant_id = ? AND candidate_id = ?
                """, Integer.class, tenantId, candidateId);
        return (max == null ? 0 : max) + 1;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertInterview(InterviewRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO rec_interview (id, tenant_id, candidate_id, round_no, round_name,
                            interviewer_employee_id, scheduled_at, duration_minutes, mode, status,
                            feedback, score, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.candidateId(), row.roundNo(), row.roundName(),
                row.interviewerEmployeeId(), timestamp(row.scheduledAt()), row.durationMinutes(),
                row.mode(), row.status(), row.feedback(), row.score(), now, now);
    }

    /**
     * 处理相关数据，入参依次为租户标识、主键、feedback 入参、score 入参。
     *
     * @param tenantId 租户标识
     *
     * @param id 主键
     *
     * @param feedback feedback 入参
     *
     * @param score score 入参
     *
     * @return 相关数据
     */
    public int completeInterview(String tenantId, String id, String feedback, Integer score) {
        return jdbc.update("""
                UPDATE rec_interview SET feedback = ?, score = ?, status = 'DONE', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SCHEDULED'
                """, feedback, score, Timestamp.from(Instant.now()), tenantId, id);
    }

    // ---------------------------------------------------------------- Offer

    /**
     * 查询相关数据，入参依次为租户标识、candidateId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public List<OfferRow> findOffersByCandidate(String tenantId, String candidateId) {
        return jdbc.query("SELECT " + OFFER_COLUMNS
                        + " FROM rec_offer WHERE tenant_id = ? AND candidate_id = ?"
                        + " ORDER BY created_at DESC",
                (rs, i) -> mapOffer(rs), tenantId, candidateId);
    }

    public List<OfferRow> findOffers(String tenantId, String scopeLevel, String scopePath,
                                     String status, int limit, int offset) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT " + OFFER_COLUMNS + " FROM rec_offer o"
                + " WHERE o.tenant_id = ?");
        params.add(tenantId);
        appendOfferScope(sql, tenantId, scopeLevel, scopePath, params);
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND o.status = ?");
            params.add(status);
        }
        sql.append(" ORDER BY o.created_at DESC LIMIT ? OFFSET ?");
        params.add(limit);
        params.add(offset);
        return jdbc.query(sql.toString(), (rs, i) -> mapOffer(rs), params.toArray());
    }

    /**
     * 统计相关数据，入参依次为租户标识、scopeLevel 入参、scopePath 入参、状态。
     *
     * @param tenantId 租户标识
     *
     * @param scopeLevel scopeLevel 入参
     *
     * @param scopePath scopePath 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public int countOffers(String tenantId, String scopeLevel, String scopePath, String status) {
        List<Object> params = new ArrayList<>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM rec_offer o WHERE o.tenant_id = ?");
        params.add(tenantId);
        appendOfferScope(sql, tenantId, scopeLevel, scopePath, params);
        if (status != null && !status.isBlank() && !"ALL".equals(status)) {
            sql.append(" AND o.status = ?");
            params.add(status);
        }
        Integer count = jdbc.queryForObject(sql.toString(), Integer.class, params.toArray());
        return count == null ? 0 : count;
    }

    private void appendOfferScope(StringBuilder sql, String tenantId, String scopeLevel,
                                  String scopePath, List<Object> params) {
        if ("SUBTREE".equals(scopeLevel)) {
            sql.append(" AND o.requisition_id IN (SELECT r.id FROM rec_requisition r"
                    + " WHERE r.tenant_id = ? AND r.department_id IN"
                    + " (SELECT d.id FROM hcm_department d WHERE d.tenant_id = ? AND d.path LIKE ?))");
            params.add(tenantId);
            params.add(tenantId);
            params.add((scopePath == null ? "/" : scopePath) + "%");
        }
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
    public Optional<OfferRow> findOffer(String tenantId, String id) {
        return jdbc.query("SELECT " + OFFER_COLUMNS
                                + " FROM rec_offer WHERE tenant_id = ? AND id = ?",
                        (rs, i) -> mapOffer(rs), tenantId, id).stream().findFirst();
    }

    /**
     * 判断相关数据，入参依次为租户标识、candidateId 入参。
     *
     * @param tenantId 租户标识
     *
     * @param candidateId candidateId 入参
     *
     * @return 相关数据
     */
    public boolean hasActiveOffer(String tenantId, String candidateId) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM rec_offer
                WHERE tenant_id = ? AND candidate_id = ?
                  AND status IN ('PENDING_APPROVAL', 'APPROVED', 'ACCEPTED')
                """, Integer.class, tenantId, candidateId);
        return count != null && count > 0;
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertOffer(OfferRow row) {
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO rec_offer (id, tenant_id, candidate_id, requisition_id, base_salary,
                            bonus, currency, status, approver_employee_id, approved_at,
                            approval_comment, accepted_at, declined_at, decline_reason, expires_on,
                            created_by, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                row.id(), row.tenantId(), row.candidateId(), row.requisitionId(), row.baseSalary(),
                row.bonus(), row.currency(), row.status(), row.approverEmployeeId(),
                timestamp(row.approvedAt()), row.approvalComment(), timestamp(row.acceptedAt()),
                timestamp(row.declinedAt()), row.declineReason(), date(row.expiresOn()),
                row.createdBy(), now, now);
    }

    public int updateOfferStatus(String tenantId, String id, String fromStatus, String toStatus,
                                 String approverEmployeeId, LocalDateTime actedAt, String comment,
                                 String declineReason) {
        return jdbc.update("""
                UPDATE rec_offer
                SET status = ?, approver_employee_id = COALESCE(?, approver_employee_id),
                    approval_comment = COALESCE(?, approval_comment),
                    accepted_at = CASE WHEN ? = 'ACCEPTED' THEN ? ELSE accepted_at END,
                    declined_at = CASE WHEN ? = 'DECLINED' THEN ? ELSE declined_at END,
                    decline_reason = COALESCE(?, decline_reason),
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = ?
                """, toStatus, approverEmployeeId, comment, toStatus, timestamp(actedAt),
                toStatus, timestamp(actedAt), declineReason, Timestamp.from(Instant.now()),
                tenantId, id, fromStatus);
    }

    // ---------------------------------------------------------------- 映射

    private RequisitionRow mapRequisition(ResultSet rs) throws SQLException {
        return new RequisitionRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("requisition_no"), rs.getString("title"),
                rs.getString("department_id"), rs.getString("position_id"),
                rs.getInt("headcount"), rs.getInt("filled_count"), rs.getString("employment_type"),
                rs.getString("status"), rs.getString("owner_employee_id"),
                rs.getString("description"), localDateTime(rs, "opened_at"),
                localDateTime(rs, "closed_at"), rs.getString("created_by"),
                instant(rs, "created_at"));
    }

    private CandidateRow mapCandidate(ResultSet rs) throws SQLException {
        return new CandidateRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("requisition_id"), rs.getString("name"), rs.getString("mobile"),
                rs.getString("email"), rs.getString("source"), rs.getString("stage"),
                rs.getString("current_company"), rs.getBigDecimal("expected_salary"),
                rs.getString("resume_file_name"), rs.getString("resume_content_type"),
                nullableLong(rs, "resume_size_bytes"), rs.getString("resume_storage_key"),
                rs.getString("owner_employee_id"), rs.getString("employee_id"),
                rs.getString("reject_reason"), instant(rs, "created_at"));
    }

    private InterviewRow mapInterview(ResultSet rs) throws SQLException {
        return new InterviewRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("candidate_id"), rs.getInt("round_no"), rs.getString("round_name"),
                rs.getString("interviewer_employee_id"), localDateTime(rs, "scheduled_at"),
                rs.getInt("duration_minutes"), rs.getString("mode"), rs.getString("status"),
                rs.getString("feedback"), (Integer) rs.getObject("score"),
                instant(rs, "created_at"));
    }

    private OfferRow mapOffer(ResultSet rs) throws SQLException {
        return new OfferRow(rs.getString("id"), rs.getString("tenant_id"),
                rs.getString("candidate_id"), rs.getString("requisition_id"),
                rs.getBigDecimal("base_salary"), rs.getBigDecimal("bonus"),
                rs.getString("currency"), rs.getString("status"),
                rs.getString("approver_employee_id"), localDateTime(rs, "approved_at"),
                rs.getString("approval_comment"), localDateTime(rs, "accepted_at"),
                localDateTime(rs, "declined_at"), rs.getString("decline_reason"),
                localDate(rs, "expires_on"), rs.getString("created_by"),
                instant(rs, "created_at"));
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
    public record RequisitionRow(String id, String tenantId, String requisitionNo, String title,
                                 String departmentId, String positionId, int headcount,
                                 int filledCount, String employmentType, String status,
                                 String ownerEmployeeId, String description, LocalDateTime openedAt,
                                 LocalDateTime closedAt, String createdBy, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CandidateRow(String id, String tenantId, String requisitionId, String name,
                               String mobile, String email, String source, String stage,
                               String currentCompany, BigDecimal expectedSalary,
                               String resumeFileName, String resumeContentType,
                               Long resumeSizeBytes, String resumeStorageKey,
                               String ownerEmployeeId, String employeeId, String rejectReason,
                               Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record InterviewRow(String id, String tenantId, String candidateId, int roundNo,
                               String roundName, String interviewerEmployeeId,
                               LocalDateTime scheduledAt, int durationMinutes, String mode,
                               String status, String feedback, Integer score, Instant createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record OfferRow(String id, String tenantId, String candidateId, String requisitionId,
                           BigDecimal baseSalary, BigDecimal bonus, String currency, String status,
                           String approverEmployeeId, LocalDateTime approvedAt, String approvalComment,
                           LocalDateTime acceptedAt, LocalDateTime declinedAt, String declineReason,
                           LocalDate expiresOn, String createdBy, Instant createdAt) {
    }
}

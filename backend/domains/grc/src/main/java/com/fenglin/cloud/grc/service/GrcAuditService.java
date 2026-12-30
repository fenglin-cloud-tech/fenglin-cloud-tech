package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditFinding;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditFindingRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditOverview;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditOverviewTotals;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditPlan;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditPlanRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditProject;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditProjectRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditRisk;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditRiskRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditSeverityCount;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditWorkpaper;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.AuditWorkpaperRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlPoint;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlPointRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlProcess;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ControlProcessRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Investigation;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.InvestigationCloseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.InvestigationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.MisconductReport;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.MisconductReportRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Rectification;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationSubmitRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.RectificationVerifyRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.WorkpaperReviewRequest;
import com.fenglin.cloud.grc.event.GrcTopics;

/**
 * 内控与审计（GRC-03）：风险矩阵、内控流程与关键控制点、审计计划与项目、审计底稿、
 * 问题与整改跟踪、举报与调查（匿名编号）。
 * 问题提出时写入留痕并发布 {@code fl.grc.audit.finding.raised.v1}；整改全部验证通过后问题关闭。
 */
@Service
public class GrcAuditService {

    private static final String PROJECT_COLUMNS = """
            p.id, p.project_no, p.plan_id, l.plan_no, p.name, p.audit_type, p.objective,
            p.risk_level, p.start_date, p.end_date, p.lead_auditor, p.department_name, p.status,
            p.closed_at,
            (SELECT COUNT(*) FROM grc_audit_workpaper w
              WHERE w.tenant_id = p.tenant_id AND w.project_id = p.id) AS workpaper_count,
            (SELECT COUNT(*) FROM grc_audit_finding f
              WHERE f.tenant_id = p.tenant_id AND f.project_id = p.id) AS finding_count,
            (SELECT COUNT(*) FROM grc_audit_finding f
              WHERE f.tenant_id = p.tenant_id AND f.project_id = p.id AND f.status <> 'CLOSED')
              AS open_finding_count
            FROM grc_audit_project p
            LEFT JOIN grc_audit_plan l ON l.tenant_id = p.tenant_id AND l.id = p.plan_id
            """;

    private static final String FINDING_COLUMNS = """
            id, project_id, project_no, finding_no, title, description, severity, category,
            responsible_dept, responsible_person, status, due_date, raised_by, raised_at,
            closed_at,
            (SELECT COUNT(*) FROM grc_audit_rectification r
              WHERE r.tenant_id = f.tenant_id AND r.finding_id = f.id)
              AS rectification_count,
            (SELECT COUNT(*) FROM grc_audit_rectification r
              WHERE r.tenant_id = f.tenant_id AND r.finding_id = f.id
                AND r.status = 'VERIFIED') AS verified_rectification_count
            FROM grc_audit_finding f
            """;

    private static final Set<String> CLOSED_PROJECT_STATUSES = Set.of("CLOSED");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public GrcAuditService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                           AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 看板

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public AuditOverview overview() {
        String tenantId = GrcSupport.requireTenant();
        int planCount = count("SELECT COUNT(*) FROM grc_audit_plan WHERE tenant_id = ?", tenantId);
        int projectCount = count("SELECT COUNT(*) FROM grc_audit_project WHERE tenant_id = ?",
                tenantId);
        int openProjectCount = count("SELECT COUNT(*) FROM grc_audit_project WHERE tenant_id = ?"
                + " AND status <> 'CLOSED'", tenantId);
        int findingCount = count("SELECT COUNT(*) FROM grc_audit_finding WHERE tenant_id = ?",
                tenantId);
        int openFindingCount = count("SELECT COUNT(*) FROM grc_audit_finding WHERE tenant_id = ?"
                + " AND status <> 'CLOSED'", tenantId);
        int rectificationCount = count("SELECT COUNT(*) FROM grc_audit_rectification"
                + " WHERE tenant_id = ?", tenantId);
        int verifiedCount = count("SELECT COUNT(*) FROM grc_audit_rectification"
                + " WHERE tenant_id = ? AND status = 'VERIFIED'", tenantId);
        BigDecimal rate = rectificationCount == 0 ? BigDecimal.ZERO
                : BigDecimal.valueOf(verifiedCount * 100L)
                .divide(BigDecimal.valueOf(rectificationCount), 1, RoundingMode.HALF_UP);
        int riskCount = count("SELECT COUNT(*) FROM grc_audit_risk WHERE tenant_id = ?", tenantId);
        int criticalRiskCount = count("SELECT COUNT(*) FROM grc_audit_risk WHERE tenant_id = ?"
                + " AND level = 'CRITICAL'", tenantId);
        int reportCount = count("SELECT COUNT(*) FROM grc_audit_report WHERE tenant_id = ?",
                tenantId);
        int investigatingCount = count("SELECT COUNT(*) FROM grc_audit_report WHERE tenant_id = ?"
                + " AND status = 'INVESTIGATING'", tenantId);
        AuditOverviewTotals totals = new AuditOverviewTotals(planCount, projectCount,
                openProjectCount, findingCount, openFindingCount, rectificationCount, verifiedCount,
                rate, riskCount, criticalRiskCount, reportCount, investigatingCount);

        List<AuditSeverityCount> bySeverity = severityCounts(tenantId);
        List<AuditSeverityCount> byProjectStatus = jdbc.query("""
                        SELECT status, COUNT(*) AS total FROM grc_audit_project WHERE tenant_id = ?
                        GROUP BY status ORDER BY total DESC
                        """,
                (rs, index) -> new AuditSeverityCount(rs.getString("status"),
                        GrcLegalAuditSupport.projectStatusLabel(rs.getString("status")),
                        rs.getInt("total")), tenantId);
        List<AuditFinding> openFindings = findings(null, null, "OPEN");
        return new AuditOverview(totals, bySeverity, byProjectStatus, openFindings);
    }

    // ---------------------------------------------------------------- 风险矩阵

    /**
     * 处理相关数据，入参依次为分类、level 入参、状态。
     *
     * @param category 分类
     *
     * @param level level 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<AuditRisk> risks(String category, String level, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ?");
            args.add(GrcSupport.enumValue(category, GrcLegalAuditSupport.AUDIT_RISK_CATEGORIES,
                    "风险分类", "OPERATIONAL"));
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(GrcSupport.enumValue(level, Set.of("LOW", "MEDIUM", "HIGH", "CRITICAL"),
                    "风险等级", "MEDIUM"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.AUDIT_RISK_STATUSES,
                    "风险状态", "OPEN"));
        }
        return jdbc.query("""
                        SELECT id, risk_no, name, category, likelihood, impact, score, level,
                               response, owner_name, department_name, status, remark
                        FROM grc_audit_risk
                        """ + where + " ORDER BY score DESC, risk_no", this::mapAuditRisk,
                args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AuditRisk createRisk(AuditRiskRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String name = GrcSupport.requireText(request == null ? null : request.name(), "风险名称");
        int likelihood = GrcSupport.intValue(request == null ? null : request.likelihood(), 3,
                "发生可能性", 1, 5);
        int impact = GrcSupport.intValue(request == null ? null : request.impact(), 3,
                "影响程度", 1, 5);
        int score = likelihood * impact;
        String riskNo = nextNo(tenantId, "grc_audit_risk", "risk_no", "AR-",
                LocalDate.now().getYear(), 4);
        String id = GrcSupport.id("ar");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_risk (id, tenant_id, risk_no, name, category,
                            likelihood, impact, score, level, response, owner_name,
                            department_name, status, remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, riskNo, name,
                GrcSupport.enumValue(request == null ? null : request.category(),
                        GrcLegalAuditSupport.AUDIT_RISK_CATEGORIES, "风险分类", "OPERATIONAL"),
                likelihood, impact, score, GrcLegalAuditSupport.auditRiskLevel(score),
                GrcSupport.enumValue(request == null ? null : request.response(),
                        GrcLegalAuditSupport.AUDIT_RISK_RESPONSES, "风险应对策略", "MITIGATE"),
                request == null ? null : GrcSupport.trimToNull(request.ownerName()),
                request == null ? null : GrcSupport.trimToNull(request.departmentName()),
                GrcSupport.enumValue(request == null ? null : request.status(),
                        GrcLegalAuditSupport.AUDIT_RISK_STATUSES, "风险状态", "OPEN"),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_AUDIT_RISK_CREATE", id, "登记风险矩阵 " + riskNo + " 分值 " + score);
        return requireRisk(tenantId, id);
    }

    // ---------------------------------------------------------------- 内控流程与关键控制点

    /**
     * 处理相关数据，入参依次为领域、检索关键字。
     *
     * @param domain 领域
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<ControlProcess> processes(String domain, String keyword) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (domain != null && !domain.isBlank()) {
            where.append(" AND domain = ?");
            args.add(GrcSupport.enumValue(domain, GrcLegalAuditSupport.CONTROL_DOMAINS,
                    "流程域", "OTHER"));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(code) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        return jdbc.query("""
                        SELECT id, code, name, domain, owner_name, department_name, status,
                               description
                        FROM grc_audit_process
                        """ + where + " ORDER BY code", (rs, index) -> new ControlProcess(
                        rs.getString("id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("domain"), rs.getString("owner_name"),
                        rs.getString("department_name"), rs.getString("status"),
                        rs.getString("description"),
                        count("SELECT COUNT(*) FROM grc_audit_control_point"
                                + " WHERE tenant_id = ? AND process_id = ? AND key_control = TRUE",
                                tenantId, rs.getString("id")),
                        controlPoints(tenantId, rs.getString("id"))), args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ControlProcess createProcess(ControlProcessRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request == null ? null : request.code(), "流程编码");
        String name = GrcSupport.requireText(request == null ? null : request.name(), "流程名称");
        if (count("SELECT COUNT(*) FROM grc_audit_process WHERE tenant_id = ? AND code = ?",
                tenantId, code) > 0) {
            throw GrcSupport.conflict("流程编码已存在：" + code);
        }
        String id = GrcSupport.id("ap");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_process (id, tenant_id, code, name, domain, owner_name,
                            department_name, status, description, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, code, name,
                GrcSupport.enumValue(request == null ? null : request.domain(),
                        GrcLegalAuditSupport.CONTROL_DOMAINS, "流程域", "OTHER"),
                request == null ? null : GrcSupport.trimToNull(request.ownerName()),
                request == null ? null : GrcSupport.trimToNull(request.departmentName()),
                GrcSupport.enumValue(request == null ? null : request.status(),
                        GrcLegalAuditSupport.PROCESS_STATUSES, "流程状态", "ACTIVE"),
                request == null ? null : GrcSupport.trimToNull(request.description()), now, now);
        audit(tenantId, "GRC_AUDIT_PROCESS_CREATE", id, "登记内控流程 " + code + " " + name);
        return requireProcess(tenantId, id);
    }

    /**
     * 新增相关数据，入参依次为processId 入参、请求体。
     *
     * @param processId processId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ControlPoint addControlPoint(String processId, ControlPointRequest request) {
        String tenantId = GrcSupport.requireTenant();
        ControlProcess process = requireProcess(tenantId, processId);
        String code = GrcSupport.requireText(request == null ? null : request.code(), "控制点编码");
        String name = GrcSupport.requireText(request == null ? null : request.name(), "控制点名称");
        if (count("SELECT COUNT(*) FROM grc_audit_control_point WHERE tenant_id = ?"
                + " AND process_id = ? AND code = ?", tenantId, processId, code) > 0) {
            throw GrcSupport.conflict("控制点编码已存在：" + code);
        }
        String id = GrcSupport.id("acp");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_control_point (id, tenant_id, process_id, code, name,
                            control_type, frequency, key_control, test_method, owner_name, status,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, processId, code, name,
                GrcSupport.enumValue(request == null ? null : request.controlType(),
                        GrcLegalAuditSupport.CONTROL_TYPES, "控制类型", "PREVENTIVE"),
                GrcSupport.enumValue(request == null ? null : request.frequency(),
                        GrcLegalAuditSupport.CONTROL_FREQUENCIES, "控制频率", "PER_TRANSACTION"),
                request != null && Boolean.TRUE.equals(request.keyControl()),
                request == null ? null : GrcSupport.trimToNull(request.testMethod()),
                request == null ? null : GrcSupport.trimToNull(request.ownerName()),
                GrcSupport.enumValue(request == null ? null : request.status(),
                        GrcLegalAuditSupport.PROCESS_STATUSES, "控制点状态", "ACTIVE"), now, now);
        audit(tenantId, "GRC_AUDIT_CONTROL_CREATE", processId, "新增关键控制点 " + code
                + "（" + process.code() + "）");
        return requireControlPoint(tenantId, id);
    }

    // ---------------------------------------------------------------- 审计计划

    /**
     * 处理相关数据，入参依次为状态、年度。
     *
     * @param status 状态
     *
     * @param year 年度
     *
     * @return 相关数据
     */
    public List<AuditPlan> plans(String status, String year) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.PLAN_STATUSES,
                    "计划状态", "DRAFT"));
        }
        if (year != null && !year.isBlank()) {
            where.append(" AND plan_year = ?");
            args.add(GrcSupport.intValue(yearValue(year), 0, "计划年度", 2000, 2100));
        }
        return jdbc.query("""
                        SELECT id, plan_no, name, plan_year, plan_type, scope, start_date, end_date,
                               status, owner_name, approved_at, remark
                        FROM grc_audit_plan
                        """ + where + " ORDER BY plan_no DESC", (rs, index) -> new AuditPlan(
                        rs.getString("id"), rs.getString("plan_no"), rs.getString("name"),
                        rs.getInt("plan_year"), rs.getString("plan_type"),
                        GrcLegalAuditSupport.planTypeLabel(rs.getString("plan_type")),
                        rs.getString("scope"), localDate(rs, "start_date"),
                        localDate(rs, "end_date"), rs.getString("status"),
                        GrcLegalAuditSupport.planStatusLabel(rs.getString("status")),
                        rs.getString("owner_name"), iso(rs, "approved_at"), rs.getString("remark"),
                        count("SELECT COUNT(*) FROM grc_audit_project WHERE tenant_id = ?"
                                + " AND plan_id = ?", tenantId, rs.getString("id"))),
                args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AuditPlan createPlan(AuditPlanRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String name = GrcSupport.requireText(request == null ? null : request.name(), "计划名称");
        int planYear = GrcSupport.intValue(request == null ? null : request.planYear(),
                LocalDate.now().getYear(), "计划年度", 2000, 2100);
        LocalDate startDate = GrcSupport.date(request == null ? null : request.startDate(),
                "开始日期", LocalDate.now());
        LocalDate endDate = GrcSupport.date(request == null ? null : request.endDate(),
                "结束日期", startDate.plusMonths(3));
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("计划结束日期不能早于开始日期");
        }
        String planNo = nextNo(tenantId, "grc_audit_plan", "plan_no", "APL-", planYear, 4);
        String id = GrcSupport.id("apl");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_plan (id, tenant_id, plan_no, name, plan_year,
                            plan_type, scope, start_date, end_date, status, owner_name, approved_at,
                            remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, NULL, ?, ?, ?)
                        """,
                id, tenantId, planNo, name, planYear,
                GrcSupport.enumValue(request == null ? null : request.planType(),
                        GrcLegalAuditSupport.PLAN_TYPES, "计划类型", "ANNUAL"),
                request == null ? null : GrcSupport.trimToNull(request.scope()), startDate, endDate,
                request == null || request.ownerName() == null || request.ownerName().isBlank()
                        ? GrcSupport.operatorName() : request.ownerName().trim(),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_AUDIT_PLAN_CREATE", id, "创建审计计划 " + planNo + " " + name);
        return requirePlan(tenantId, id);
    }

    /**
     * 审批通过相关数据，入参依次为planId 入参。
     *
     * @param planId planId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AuditPlan approvePlan(String planId) {
        String tenantId = GrcSupport.requireTenant();
        AuditPlan plan = requirePlan(tenantId, planId);
        if (!"DRAFT".equals(plan.status())) {
            throw GrcSupport.conflict("只有草稿状态的审计计划可以批准，当前："
                    + GrcLegalAuditSupport.planStatusLabel(plan.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_plan SET status = 'APPROVED', approved_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, planId);
        audit(tenantId, "GRC_AUDIT_PLAN_APPROVE", planId, "批准审计计划 " + plan.planNo());
        return requirePlan(tenantId, planId);
    }

    // ---------------------------------------------------------------- 审计项目

    /**
     * 处理相关数据，入参依次为planId 入参、状态。
     *
     * @param planId planId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<AuditProject> projects(String planId, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE p.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (planId != null && !planId.isBlank()) {
            where.append(" AND p.plan_id = ?");
            args.add(planId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND p.status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.PROJECT_STATUSES,
                    "项目状态", "PLANNED"));
        }
        return jdbc.query("SELECT " + PROJECT_COLUMNS + where + " ORDER BY p.project_no",
                this::mapProject, args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AuditProject createProject(AuditProjectRequest request) {
        String tenantId = GrcSupport.requireTenant();
        AuditPlan plan = requirePlan(tenantId,
                GrcSupport.requireText(request == null ? null : request.planId(), "审计计划"));
        String name = GrcSupport.requireText(request == null ? null : request.name(), "项目名称");
        LocalDate startDate = GrcSupport.date(request == null ? null : request.startDate(),
                "开始日期", LocalDate.now());
        LocalDate endDate = GrcSupport.date(request == null ? null : request.endDate(),
                "结束日期", startDate.plusMonths(1));
        if (endDate.isBefore(startDate)) {
            throw ApiException.badRequest("项目结束日期不能早于开始日期");
        }
        String projectNo = nextNo(tenantId, "grc_audit_project", "project_no", "AP-",
                startDate.getYear(), 4);
        String id = GrcSupport.id("apr");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_project (id, tenant_id, project_no, plan_id, name,
                            audit_type, objective, risk_level, start_date, end_date, lead_auditor,
                            department_name, status, closed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'PLANNED', NULL, ?, ?)
                        """,
                id, tenantId, projectNo, plan.id(), name,
                GrcSupport.enumValue(request == null ? null : request.auditType(),
                        GrcLegalAuditSupport.AUDIT_TYPES, "审计类型", "COMPLIANCE"),
                request == null ? null : GrcSupport.trimToNull(request.objective()),
                GrcSupport.enumValue(request == null ? null : request.riskLevel(),
                        GrcSupport.RISK_LEVELS, "风险等级", "MEDIUM"),
                startDate, endDate,
                request == null ? null : GrcSupport.trimToNull(request.leadAuditor()),
                request == null ? null : GrcSupport.trimToNull(request.departmentName()), now, now);
        audit(tenantId, "GRC_AUDIT_PROJECT_CREATE", id, "创建审计项目 " + projectNo + " " + name);
        return requireProject(tenantId, id);
    }

    /**
     * 启动相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @Transactional
    public AuditProject startProject(String projectId) {
        String tenantId = GrcSupport.requireTenant();
        AuditProject project = requireProject(tenantId, projectId);
        if (!"PLANNED".equals(project.status())) {
            throw GrcSupport.conflict("只有已立项的项目可以启动，当前："
                    + GrcLegalAuditSupport.projectStatusLabel(project.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_project SET status = 'IN_PROGRESS', updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, tenantId, projectId);
        jdbc.update("""
                        UPDATE grc_audit_plan SET status = 'IN_PROGRESS', updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND status = 'APPROVED'
                        """, now, tenantId, project.planId());
        audit(tenantId, "GRC_AUDIT_PROJECT_START", projectId, "启动审计项目 " + project.projectNo());
        return requireProject(tenantId, projectId);
    }

    /**
     * 关闭相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @Transactional
    public AuditProject closeProject(String projectId) {
        String tenantId = GrcSupport.requireTenant();
        AuditProject project = requireProject(tenantId, projectId);
        if (CLOSED_PROJECT_STATUSES.contains(project.status())) {
            throw GrcSupport.conflict("项目已结项，请勿重复结项");
        }
        int openFindings = count("SELECT COUNT(*) FROM grc_audit_finding WHERE tenant_id = ?"
                + " AND project_id = ? AND status <> 'CLOSED'", tenantId, projectId);
        if (openFindings > 0) {
            throw GrcSupport.conflict("仍有 " + openFindings + " 个问题未完成整改，不能结项");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_project SET status = 'CLOSED', closed_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, projectId);
        int remaining = count("SELECT COUNT(*) FROM grc_audit_project WHERE tenant_id = ?"
                + " AND plan_id = ? AND status <> 'CLOSED'", tenantId, project.planId());
        if (remaining == 0) {
            jdbc.update("""
                            UPDATE grc_audit_plan SET status = 'COMPLETED', updated_at = ?
                            WHERE tenant_id = ? AND id = ?
                            """, now, tenantId, project.planId());
        }
        audit(tenantId, "GRC_AUDIT_PROJECT_CLOSE", projectId, "审计项目结项 " + project.projectNo());
        return requireProject(tenantId, projectId);
    }

    // ---------------------------------------------------------------- 审计底稿

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<AuditWorkpaper> workpapers(String projectId) {
        String tenantId = GrcSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, project_id, workpaper_no, title, procedure_desc, sample_size,
                               conclusion, status, prepared_by, reviewed_by, submitted_at,
                               reviewed_at
                        FROM grc_audit_workpaper WHERE tenant_id = ? AND project_id = ?
                        ORDER BY workpaper_no
                        """, this::mapWorkpaper, tenantId, projectId);
    }

    /**
     * 创建相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AuditWorkpaper createWorkpaper(String projectId, AuditWorkpaperRequest request) {
        String tenantId = GrcSupport.requireTenant();
        AuditProject project = requireProject(tenantId, projectId);
        if ("CLOSED".equals(project.status())) {
            throw GrcSupport.conflict("项目已结项，不能新增底稿");
        }
        String title = GrcSupport.requireText(request == null ? null : request.title(), "底稿标题");
        int sampleSize = GrcSupport.intValue(request == null ? null : request.sampleSize(), 1,
                "抽样数量", 1, 10000);
        String workpaperNo = nextNo(tenantId, "grc_audit_workpaper", "workpaper_no", "WP-",
                LocalDate.now().getYear(), 4);
        String id = GrcSupport.id("awp");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_workpaper (id, tenant_id, project_id, workpaper_no,
                            title, procedure_desc, sample_size, conclusion, status, prepared_by,
                            reviewed_by, submitted_at, reviewed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, NULL, NULL, NULL, ?, ?)
                        """,
                id, tenantId, projectId, workpaperNo, title,
                request == null ? null : GrcSupport.trimToNull(request.procedureDesc()), sampleSize,
                request == null ? null : GrcSupport.trimToNull(request.conclusion()),
                request == null || request.preparedBy() == null || request.preparedBy().isBlank()
                        ? GrcSupport.operatorName() : request.preparedBy().trim(), now, now);
        audit(tenantId, "GRC_AUDIT_WORKPAPER_CREATE", id, "编制审计底稿 " + workpaperNo
                + "，项目 " + project.projectNo());
        return requireWorkpaper(tenantId, id);
    }

    /**
     * 提交相关数据，入参依次为workpaperId 入参。
     *
     * @param workpaperId workpaperId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public AuditWorkpaper submitWorkpaper(String workpaperId) {
        String tenantId = GrcSupport.requireTenant();
        AuditWorkpaper workpaper = requireWorkpaper(tenantId, workpaperId);
        if (!"DRAFT".equals(workpaper.status())) {
            throw GrcSupport.conflict("只有编制中的底稿可以提交复核，当前："
                    + GrcLegalAuditSupport.workpaperStatusLabel(workpaper.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_workpaper SET status = 'SUBMITTED', submitted_at = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, workpaperId);
        audit(tenantId, "GRC_AUDIT_WORKPAPER_SUBMIT", workpaperId,
                "提交底稿 " + workpaper.workpaperNo() + " 复核");
        return requireWorkpaper(tenantId, workpaperId);
    }

    /**
     * 处理审阅，入参依次为workpaperId 入参、请求体。
     *
     * @param workpaperId workpaperId 入参
     *
     * @param request 请求体
     *
     * @return 审阅
     */
    @Transactional
    public AuditWorkpaper reviewWorkpaper(String workpaperId, WorkpaperReviewRequest request) {
        String tenantId = GrcSupport.requireTenant();
        AuditWorkpaper workpaper = requireWorkpaper(tenantId, workpaperId);
        if (!"SUBMITTED".equals(workpaper.status())) {
            throw GrcSupport.conflict("只有已提交的底稿可以复核，当前："
                    + GrcLegalAuditSupport.workpaperStatusLabel(workpaper.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_workpaper SET status = 'REVIEWED', reviewed_by = ?,
                            conclusion = COALESCE(?, conclusion), reviewed_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                GrcSupport.operatorName(),
                request == null ? null : GrcSupport.trimToNull(request.conclusion()),
                now, now, tenantId, workpaperId);
        audit(tenantId, "GRC_AUDIT_WORKPAPER_REVIEW", workpaperId,
                "复核底稿 " + workpaper.workpaperNo());
        return requireWorkpaper(tenantId, workpaperId);
    }

    // ---------------------------------------------------------------- 问题与整改

    /**
     * 处理相关数据，入参依次为项目标识、severity 入参、状态。
     *
     * @param projectId 项目标识
     *
     * @param severity severity 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<AuditFinding> findings(String projectId, String severity, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (projectId != null && !projectId.isBlank()) {
            where.append(" AND project_id = ?");
            args.add(projectId.trim());
        }
        if (severity != null && !severity.isBlank()) {
            where.append(" AND severity = ?");
            args.add(GrcSupport.enumValue(severity, GrcLegalAuditSupport.FINDING_SEVERITIES,
                    "问题严重度", "MEDIUM"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.FINDING_STATUSES,
                    "问题状态", "OPEN"));
        }
        return jdbc.query("SELECT " + FINDING_COLUMNS + where + " ORDER BY finding_no",
                this::mapFinding, args.toArray());
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public AuditFinding raiseFinding(AuditFindingRequest request) {
        String tenantId = GrcSupport.requireTenant();
        AuditProject project = requireProject(tenantId,
                GrcSupport.requireText(request == null ? null : request.projectId(), "审计项目"));
        if ("CLOSED".equals(project.status())) {
            throw GrcSupport.conflict("项目已结项，不能新增问题");
        }
        String title = GrcSupport.requireText(request == null ? null : request.title(), "问题标题");
        LocalDate dueDate = GrcSupport.requireDate(request == null ? null : request.dueDate(),
                "整改期限");
        String findingNo = nextNo(tenantId, "grc_audit_finding", "finding_no", "AF-",
                LocalDate.now().getYear(), 4);
        String id = GrcSupport.id("af");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_finding (id, tenant_id, project_id, project_no,
                            finding_no, title, description, severity, category, responsible_dept,
                            responsible_person, status, due_date, raised_by, raised_at, closed_at,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, NULL, ?, ?)
                        """,
                id, tenantId, project.id(), project.projectNo(), findingNo, title,
                request == null ? null : GrcSupport.trimToNull(request.description()),
                GrcSupport.enumValue(request == null ? null : request.severity(),
                        GrcLegalAuditSupport.FINDING_SEVERITIES, "问题严重度", "MEDIUM"),
                GrcSupport.enumValue(request == null ? null : request.category(),
                        GrcLegalAuditSupport.FINDING_CATEGORIES, "问题分类", "COMPLIANCE"),
                request == null ? null : GrcSupport.trimToNull(request.responsibleDept()),
                request == null ? null : GrcSupport.trimToNull(request.responsiblePerson()),
                dueDate, GrcSupport.operatorName(), now, now, now);
        AuditFinding finding = requireFinding(tenantId, id);
        publishFindingRaised(finding);
        audit(tenantId, "GRC_AUDIT_FINDING_RAISE", id, "提出审计问题 " + findingNo
                + "，项目 " + project.projectNo());
        return finding;
    }

    /**
     * 处理相关数据，入参依次为findingId 入参。
     *
     * @param findingId findingId 入参
     *
     * @return 相关数据
     */
    public List<Rectification> rectifications(String findingId) {
        String tenantId = GrcSupport.requireTenant();
        requireFinding(tenantId, findingId);
        return jdbc.query("""
                        SELECT id, finding_id, action, owner_name, due_date, status, evidence,
                               submitted_at, verified_at, verified_by, remark
                        FROM grc_audit_rectification WHERE tenant_id = ? AND finding_id = ?
                        ORDER BY created_at
                        """, this::mapRectification, tenantId, findingId);
    }

    /**
     * 创建相关数据，入参依次为findingId 入参、请求体。
     *
     * @param findingId findingId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Rectification createRectification(String findingId, RectificationRequest request) {
        String tenantId = GrcSupport.requireTenant();
        AuditFinding finding = requireFinding(tenantId, findingId);
        if ("CLOSED".equals(finding.status())) {
            throw GrcSupport.conflict("问题已关闭，不能新增整改");
        }
        String action = GrcSupport.requireText(request == null ? null : request.action(), "整改措施");
        LocalDate dueDate = GrcSupport.requireDate(request == null ? null : request.dueDate(),
                "整改期限");
        Timestamp now = Timestamp.from(Instant.now());
        String id = GrcSupport.id("arc");
        jdbc.update("""
                        INSERT INTO grc_audit_rectification (id, tenant_id, finding_id, action,
                            owner_name, due_date, status, evidence, submitted_at, verified_at,
                            verified_by, remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'PENDING', NULL, NULL, NULL, NULL, ?, ?, ?)
                        """,
                id, tenantId, findingId, action,
                request == null || request.ownerName() == null || request.ownerName().isBlank()
                        ? finding.responsiblePerson() : request.ownerName().trim(),
                dueDate, request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        jdbc.update("""
                        UPDATE grc_audit_finding SET status = 'RECTIFYING', updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND status = 'OPEN'
                        """, now, tenantId, findingId);
        audit(tenantId, "GRC_AUDIT_RECTIFICATION_CREATE", id, "新增整改计划，问题 "
                + finding.findingNo());
        return requireRectification(tenantId, id);
    }

    @Transactional
    public Rectification submitRectification(String rectificationId,
                                             RectificationSubmitRequest request) {
        String tenantId = GrcSupport.requireTenant();
        Rectification current = requireRectification(tenantId, rectificationId);
        if (!Set.of("PENDING", "IN_PROGRESS", "REJECTED").contains(current.status())) {
            throw GrcSupport.conflict("当前整改状态不允许提交：" + current.status());
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_rectification SET status = 'SUBMITTED', evidence = ?,
                            submitted_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, request == null ? null : GrcSupport.trimToNull(request.evidence()),
                now, now, tenantId, rectificationId);
        jdbc.update("""
                        UPDATE grc_audit_finding SET status = 'RECTIFYING', updated_at = ?
                        WHERE tenant_id = ? AND id = ? AND status <> 'CLOSED'
                        """, now, tenantId, current.findingId());
        audit(tenantId, "GRC_AUDIT_RECTIFICATION_SUBMIT", rectificationId, "提交整改验证");
        return requireRectification(tenantId, rectificationId);
    }

    @Transactional
    public Rectification verifyRectification(String rectificationId,
                                             RectificationVerifyRequest request) {
        String tenantId = GrcSupport.requireTenant();
        Rectification current = requireRectification(tenantId, rectificationId);
        if (!"SUBMITTED".equals(current.status())) {
            throw GrcSupport.conflict("只有待验证的整改可以验证，当前："
                    + GrcLegalAuditSupport.rectificationStatusLabel(current.status()));
        }
        String result = GrcSupport.enumValue(request == null ? null : request.result(),
                Set.of("VERIFY", "REJECT"), "验证结果", "VERIFY");
        boolean verified = "VERIFY".equals(result);
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_rectification SET status = ?, verified_at = ?,
                            verified_by = ?, remark = COALESCE(?, remark), updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, verified ? "VERIFIED" : "REJECTED", now, GrcSupport.operatorName(),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now, tenantId,
                rectificationId);
        if (verified) {
            int pending = count("SELECT COUNT(*) FROM grc_audit_rectification"
                    + " WHERE tenant_id = ? AND finding_id = ? AND status <> 'VERIFIED'",
                    tenantId, current.findingId());
            if (pending == 0) {
                jdbc.update("""
                                UPDATE grc_audit_finding SET status = 'CLOSED', closed_at = ?,
                                    updated_at = ? WHERE tenant_id = ? AND id = ?
                                """, now, now, tenantId, current.findingId());
            } else {
                jdbc.update("""
                                UPDATE grc_audit_finding SET status = 'VERIFIED', updated_at = ?
                                WHERE tenant_id = ? AND id = ?
                                """, now, tenantId, current.findingId());
            }
        }
        audit(tenantId, "GRC_AUDIT_RECTIFICATION_VERIFY", rectificationId,
                verified ? "整改验证通过" : "整改验证不通过");
        return requireRectification(tenantId, rectificationId);
    }

    // ---------------------------------------------------------------- 举报与调查

    /**
     * 处理相关数据，入参依次为状态、分类。
     *
     * @param status 状态
     *
     * @param category 分类
     *
     * @return 相关数据
     */
    public List<MisconductReport> reports(String status, String category) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.REPORT_STATUSES,
                    "举报状态", "RECEIVED"));
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ?");
            args.add(GrcSupport.enumValue(category, GrcLegalAuditSupport.REPORT_CATEGORIES,
                    "举报分类", "OTHER"));
        }
        return jdbc.query("""
                        SELECT r.id, r.report_no, r.channel, r.category, r.anonymous,
                               r.reporter_code, r.content, r.status, r.received_at, r.closed_at,
                               (SELECT i.investigation_no FROM grc_audit_investigation i
                                 WHERE i.tenant_id = r.tenant_id AND i.report_id = r.id
                                 ORDER BY i.created_at DESC LIMIT 1) AS investigation_no
                        FROM grc_audit_report r
                        """ + where + " ORDER BY r.report_no DESC", this::mapReport, args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public MisconductReport createReport(MisconductReportRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String content = GrcSupport.requireText(request == null ? null : request.content(),
                "举报内容");
        Timestamp receivedAt = request == null || request.receivedAt() == null
                || request.receivedAt().isBlank() ? Timestamp.from(Instant.now())
                : Timestamp.from(GrcSupport.instant(request.receivedAt(), Instant.now()));
        int year = receivedAt.toLocalDateTime().getYear();
        String reportNo = nextNo(tenantId, "grc_audit_report", "report_no", "WB-", year, 4);
        String reporterCode = nextNo(tenantId, "grc_audit_report", "reporter_code", "ANON-",
                year, 4);
        String id = GrcSupport.id("awb");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_report (id, tenant_id, report_no, channel, category,
                            anonymous, reporter_code, content, status, received_at, closed_at,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'RECEIVED', ?, NULL, ?, ?)
                        """,
                id, tenantId, reportNo,
                GrcSupport.enumValue(request == null ? null : request.channel(),
                        GrcLegalAuditSupport.REPORT_CHANNELS, "举报渠道", "ONLINE"),
                GrcSupport.enumValue(request == null ? null : request.category(),
                        GrcLegalAuditSupport.REPORT_CATEGORIES, "举报分类", "OTHER"),
                request != null && Boolean.TRUE.equals(request.anonymous()), reporterCode, content,
                receivedAt, now, now);
        audit(tenantId, "GRC_AUDIT_REPORT_CREATE", id, "受理举报 " + reportNo
                + "，匿名编号 " + reporterCode);
        return requireReport(tenantId, id);
    }

    /**
     * 启动相关数据，入参依次为reportId 入参、请求体。
     *
     * @param reportId reportId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Investigation startInvestigation(String reportId, InvestigationRequest request) {
        String tenantId = GrcSupport.requireTenant();
        MisconductReport report = requireReport(tenantId, reportId);
        if (!"RECEIVED".equals(report.status())) {
            throw GrcSupport.conflict("只有待受理的举报可以发起调查，当前："
                    + GrcLegalAuditSupport.reportStatusLabel(report.status()));
        }
        LocalDate startDate = GrcSupport.date(request == null ? null : request.startDate(),
                "调查开始日期", LocalDate.now());
        String investigationNo = nextNo(tenantId, "grc_audit_investigation", "investigation_no",
                "IV-", startDate.getYear(), 4);
        String id = GrcSupport.id("aiv");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_audit_investigation (id, tenant_id, report_id,
                            investigation_no, lead_investigator, team_members, start_date,
                            conclusion, status, closed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, NULL, 'ONGOING', NULL, ?, ?)
                        """,
                id, tenantId, reportId, investigationNo,
                request == null || request.leadInvestigator() == null
                        || request.leadInvestigator().isBlank()
                        ? GrcSupport.operatorName() : request.leadInvestigator().trim(),
                request == null ? null : GrcSupport.trimToNull(request.teamMembers()), startDate,
                now, now);
        jdbc.update("""
                        UPDATE grc_audit_report SET status = 'INVESTIGATING', updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, tenantId, reportId);
        audit(tenantId, "GRC_AUDIT_INVESTIGATION_START", reportId,
                "发起调查 " + investigationNo + "，举报 " + report.reportNo());
        return requireInvestigation(tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为状态。
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Investigation> investigations(String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE i.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND i.status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.INVESTIGATION_STATUSES,
                    "调查状态", "ONGOING"));
        }
        return jdbc.query("""
                        SELECT i.id, i.report_id, r.report_no, i.investigation_no,
                               i.lead_investigator, i.team_members, i.start_date, i.conclusion,
                               i.status, i.closed_at
                        FROM grc_audit_investigation i
                        JOIN grc_audit_report r ON r.tenant_id = i.tenant_id AND r.id = i.report_id
                        """ + where + " ORDER BY i.investigation_no DESC", this::mapInvestigation,
                args.toArray());
    }

    @Transactional
    public Investigation closeInvestigation(String investigationId,
                                            InvestigationCloseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        Investigation investigation = requireInvestigation(tenantId, investigationId);
        if ("CLOSED".equals(investigation.status())) {
            throw GrcSupport.conflict("调查已结案，请勿重复结案");
        }
        String conclusion = GrcSupport.requireText(request == null ? null : request.conclusion(),
                "调查结论");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_audit_investigation SET status = 'CLOSED', conclusion = ?,
                            closed_at = ?, updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, conclusion, now, now, tenantId, investigationId);
        jdbc.update("""
                        UPDATE grc_audit_report SET status = 'CLOSED', closed_at = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, investigation.reportId());
        audit(tenantId, "GRC_AUDIT_INVESTIGATION_CLOSE", investigationId,
                "调查结案 " + investigation.investigationNo());
        return requireInvestigation(tenantId, investigationId);
    }

    // ---------------------------------------------------------------- 内部查询与映射

    private AuditRisk requireRisk(String tenantId, String riskId) {
        return jdbc.query("""
                        SELECT id, risk_no, name, category, likelihood, impact, score, level,
                               response, owner_name, department_name, status, remark
                        FROM grc_audit_risk WHERE tenant_id = ? AND id = ?
                        """, this::mapAuditRisk, tenantId, riskId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("风险项不存在：" + riskId));
    }

    private ControlProcess requireProcess(String tenantId, String processId) {
        return jdbc.query("""
                        SELECT id, code, name, domain, owner_name, department_name, status,
                               description
                        FROM grc_audit_process WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new ControlProcess(rs.getString("id"),
                        rs.getString("code"), rs.getString("name"), rs.getString("domain"),
                        rs.getString("owner_name"), rs.getString("department_name"),
                        rs.getString("status"), rs.getString("description"),
                        count("SELECT COUNT(*) FROM grc_audit_control_point"
                                + " WHERE tenant_id = ? AND process_id = ? AND key_control = TRUE",
                                tenantId, rs.getString("id")),
                        controlPoints(tenantId, rs.getString("id"))),
                tenantId, processId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("内控流程不存在：" + processId));
    }

    private List<ControlPoint> controlPoints(String tenantId, String processId) {
        return jdbc.query("""
                        SELECT id, process_id, code, name, control_type, frequency, key_control,
                               test_method, owner_name, status
                        FROM grc_audit_control_point WHERE tenant_id = ? AND process_id = ?
                        ORDER BY code
                        """, (rs, index) -> new ControlPoint(rs.getString("id"),
                        rs.getString("process_id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("control_type"),
                        GrcLegalAuditSupport.controlTypeLabel(rs.getString("control_type")),
                        rs.getString("frequency"), rs.getBoolean("key_control"),
                        rs.getString("test_method"), rs.getString("owner_name"),
                        rs.getString("status")), tenantId, processId);
    }

    private ControlPoint requireControlPoint(String tenantId, String controlPointId) {
        return jdbc.query("""
                        SELECT id, process_id, code, name, control_type, frequency, key_control,
                               test_method, owner_name, status
                        FROM grc_audit_control_point WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new ControlPoint(rs.getString("id"),
                        rs.getString("process_id"), rs.getString("code"), rs.getString("name"),
                        rs.getString("control_type"),
                        GrcLegalAuditSupport.controlTypeLabel(rs.getString("control_type")),
                        rs.getString("frequency"), rs.getBoolean("key_control"),
                        rs.getString("test_method"), rs.getString("owner_name"),
                        rs.getString("status")), tenantId, controlPointId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("关键控制点不存在：" + controlPointId));
    }

    private AuditPlan requirePlan(String tenantId, String planId) {
        return jdbc.query("""
                        SELECT id, plan_no, name, plan_year, plan_type, scope, start_date, end_date,
                               status, owner_name, approved_at, remark
                        FROM grc_audit_plan WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new AuditPlan(rs.getString("id"),
                        rs.getString("plan_no"), rs.getString("name"), rs.getInt("plan_year"),
                        rs.getString("plan_type"),
                        GrcLegalAuditSupport.planTypeLabel(rs.getString("plan_type")),
                        rs.getString("scope"), localDate(rs, "start_date"),
                        localDate(rs, "end_date"), rs.getString("status"),
                        GrcLegalAuditSupport.planStatusLabel(rs.getString("status")),
                        rs.getString("owner_name"), iso(rs, "approved_at"), rs.getString("remark"),
                        count("SELECT COUNT(*) FROM grc_audit_project WHERE tenant_id = ?"
                                + " AND plan_id = ?", tenantId, rs.getString("id"))),
                tenantId, planId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("审计计划不存在：" + planId));
    }

    private AuditProject requireProject(String tenantId, String projectId) {
        return jdbc.query("SELECT " + PROJECT_COLUMNS + " WHERE p.tenant_id = ? AND p.id = ?",
                this::mapProject, tenantId, projectId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("审计项目不存在：" + projectId));
    }

    private AuditWorkpaper requireWorkpaper(String tenantId, String workpaperId) {
        return jdbc.query("""
                        SELECT id, project_id, workpaper_no, title, procedure_desc, sample_size,
                               conclusion, status, prepared_by, reviewed_by, submitted_at,
                               reviewed_at
                        FROM grc_audit_workpaper WHERE tenant_id = ? AND id = ?
                        """, this::mapWorkpaper, tenantId, workpaperId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("审计底稿不存在：" + workpaperId));
    }

    private AuditFinding requireFinding(String tenantId, String findingId) {
        return jdbc.query("SELECT " + FINDING_COLUMNS + " WHERE tenant_id = ? AND id = ?",
                this::mapFinding, tenantId, findingId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("审计问题不存在：" + findingId));
    }

    private Rectification requireRectification(String tenantId, String rectificationId) {
        return jdbc.query("""
                        SELECT id, finding_id, action, owner_name, due_date, status, evidence,
                               submitted_at, verified_at, verified_by, remark
                        FROM grc_audit_rectification WHERE tenant_id = ? AND id = ?
                        """, this::mapRectification, tenantId, rectificationId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("整改记录不存在：" + rectificationId));
    }

    private MisconductReport requireReport(String tenantId, String reportId) {
        return jdbc.query("""
                        SELECT r.id, r.report_no, r.channel, r.category, r.anonymous,
                               r.reporter_code, r.content, r.status, r.received_at, r.closed_at,
                               (SELECT i.investigation_no FROM grc_audit_investigation i
                                 WHERE i.tenant_id = r.tenant_id AND i.report_id = r.id
                                 ORDER BY i.created_at DESC LIMIT 1) AS investigation_no
                        FROM grc_audit_report r WHERE r.tenant_id = ? AND r.id = ?
                        """, this::mapReport, tenantId, reportId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("举报不存在：" + reportId));
    }

    private Investigation requireInvestigation(String tenantId, String investigationId) {
        return jdbc.query("""
                        SELECT i.id, i.report_id, r.report_no, i.investigation_no,
                               i.lead_investigator, i.team_members, i.start_date, i.conclusion,
                               i.status, i.closed_at
                        FROM grc_audit_investigation i
                        JOIN grc_audit_report r ON r.tenant_id = i.tenant_id AND r.id = i.report_id
                        WHERE i.tenant_id = ? AND i.id = ?
                        """, this::mapInvestigation, tenantId, investigationId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("调查不存在：" + investigationId));
    }

    private AuditRisk mapAuditRisk(ResultSet rs, int index) throws SQLException {
        return new AuditRisk(rs.getString("id"), rs.getString("risk_no"), rs.getString("name"),
                rs.getString("category"),
                GrcLegalAuditSupport.auditRiskCategoryLabel(rs.getString("category")),
                rs.getInt("likelihood"), rs.getInt("impact"), rs.getInt("score"),
                rs.getString("level"),
                GrcLegalAuditSupport.auditRiskLevelLabel(rs.getString("level")),
                rs.getString("response"), rs.getString("owner_name"),
                rs.getString("department_name"), rs.getString("status"),
                GrcLegalAuditSupport.auditRiskStatusLabel(rs.getString("status")),
                rs.getString("remark"));
    }

    private AuditProject mapProject(ResultSet rs, int index) throws SQLException {
        return new AuditProject(rs.getString("id"), rs.getString("project_no"),
                rs.getString("plan_id"), rs.getString("plan_no"), rs.getString("name"),
                rs.getString("audit_type"), rs.getString("objective"), rs.getString("risk_level"),
                localDate(rs, "start_date"), localDate(rs, "end_date"),
                rs.getString("lead_auditor"), rs.getString("department_name"),
                rs.getString("status"),
                GrcLegalAuditSupport.projectStatusLabel(rs.getString("status")),
                iso(rs, "closed_at"), rs.getInt("workpaper_count"),
                rs.getInt("finding_count"), rs.getInt("open_finding_count"));
    }

    private AuditWorkpaper mapWorkpaper(ResultSet rs, int index) throws SQLException {
        return new AuditWorkpaper(rs.getString("id"), rs.getString("project_id"),
                rs.getString("workpaper_no"), rs.getString("title"),
                rs.getString("procedure_desc"), rs.getInt("sample_size"),
                rs.getString("conclusion"), rs.getString("status"),
                GrcLegalAuditSupport.workpaperStatusLabel(rs.getString("status")),
                rs.getString("prepared_by"), rs.getString("reviewed_by"),
                iso(rs, "submitted_at"), iso(rs, "reviewed_at"));
    }

    private AuditFinding mapFinding(ResultSet rs, int index) throws SQLException {
        return new AuditFinding(rs.getString("id"), rs.getString("project_id"),
                rs.getString("project_no"), rs.getString("finding_no"), rs.getString("title"),
                rs.getString("description"), rs.getString("severity"),
                GrcLegalAuditSupport.findingSeverityLabel(rs.getString("severity")),
                rs.getString("category"),
                GrcLegalAuditSupport.findingCategoryLabel(rs.getString("category")),
                rs.getString("responsible_dept"), rs.getString("responsible_person"),
                rs.getString("status"),
                GrcLegalAuditSupport.findingStatusLabel(rs.getString("status")),
                localDate(rs, "due_date"), rs.getString("raised_by"), iso(rs, "raised_at"),
                iso(rs, "closed_at"), rs.getInt("rectification_count"),
                rs.getInt("verified_rectification_count"));
    }

    private Rectification mapRectification(ResultSet rs, int index) throws SQLException {
        return new Rectification(rs.getString("id"), rs.getString("finding_id"),
                rs.getString("action"), rs.getString("owner_name"), localDate(rs, "due_date"),
                rs.getString("status"),
                GrcLegalAuditSupport.rectificationStatusLabel(rs.getString("status")),
                rs.getString("evidence"), iso(rs, "submitted_at"), iso(rs, "verified_at"),
                rs.getString("verified_by"), rs.getString("remark"));
    }

    private MisconductReport mapReport(ResultSet rs, int index) throws SQLException {
        return new MisconductReport(rs.getString("id"), rs.getString("report_no"),
                rs.getString("channel"), rs.getString("category"),
                GrcLegalAuditSupport.reportCategoryLabel(rs.getString("category")),
                rs.getBoolean("anonymous"), rs.getString("reporter_code"),
                rs.getString("content"), rs.getString("status"),
                GrcLegalAuditSupport.reportStatusLabel(rs.getString("status")),
                iso(rs, "received_at"), iso(rs, "closed_at"),
                rs.getString("investigation_no"));
    }

    private Investigation mapInvestigation(ResultSet rs, int index) throws SQLException {
        return new Investigation(rs.getString("id"), rs.getString("report_id"),
                rs.getString("report_no"), rs.getString("investigation_no"),
                rs.getString("lead_investigator"), rs.getString("team_members"),
                localDate(rs, "start_date"), rs.getString("conclusion"), rs.getString("status"),
                GrcLegalAuditSupport.investigationStatusLabel(rs.getString("status")),
                iso(rs, "closed_at"));
    }

    private List<AuditSeverityCount> severityCounts(String tenantId) {
        List<AuditSeverityCount> counts = new ArrayList<>();
        for (String severity : List.of("CRITICAL", "HIGH", "MEDIUM", "LOW")) {
            counts.add(new AuditSeverityCount(severity,
                    GrcLegalAuditSupport.findingSeverityLabel(severity),
                    count("SELECT COUNT(*) FROM grc_audit_finding WHERE tenant_id = ?"
                            + " AND severity = ?", tenantId, severity)));
        }
        return counts;
    }

    private String nextNo(String tenantId, String table, String column, String prefix, int year,
                          int width) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        String candidate = prefix + year + "-" + String.format("%0" + width + "d", sequence);
        int guard = 0;
        while (count("SELECT COUNT(*) FROM " + table + " WHERE tenant_id = ? AND " + column
                + " = ?", tenantId, candidate) > 0 && guard++ < 500) {
            sequence++;
            candidate = prefix + year + "-" + String.format("%0" + width + "d", sequence);
        }
        return candidate;
    }

    private Integer yearValue(String value) {
        try {
            return Integer.valueOf(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest("year 必须为整数：" + value);
        }
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private static String iso(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant().toString();
    }

    private static String localDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate().toString();
    }

    private void publishFindingRaised(AuditFinding finding) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("findingId", finding.id());
        payload.put("findingNo", finding.findingNo());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("projectId", finding.projectId());
        payload.put("projectNo", finding.projectNo());
        payload.put("title", finding.title());
        payload.put("severity", finding.severity());
        payload.put("category", finding.category());
        payload.put("responsibleDept", finding.responsibleDept());
        payload.put("responsiblePerson", finding.responsiblePerson());
        payload.put("dueDate", finding.dueDate());
        payload.put("status", finding.status());
        payload.put("raisedBy", finding.raisedBy());
        payload.put("raisedAt", finding.raisedAt());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.AUDIT_FINDING_RAISED, GrcTopics.AUDIT_FINDING_RAISED,
                payload);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_audit",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

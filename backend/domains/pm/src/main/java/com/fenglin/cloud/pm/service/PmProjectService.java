package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.BaselineItemRow;
import com.fenglin.cloud.pm.dao.PmRepository.BaselineRow;
import com.fenglin.cloud.pm.dao.PmRepository.BudgetRow;
import com.fenglin.cloud.pm.dao.PmRepository.CharterRow;
import com.fenglin.cloud.pm.dao.PmRepository.MilestoneRow;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.ResourceRow;
import com.fenglin.cloud.pm.dao.PmRepository.TaskRow;
import com.fenglin.cloud.pm.dao.PmRepository.WbsRow;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Baseline;
import com.fenglin.cloud.pm.dto.PmDtos.BaselineItem;
import com.fenglin.cloud.pm.dto.PmDtos.BaselineRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Budget;
import com.fenglin.cloud.pm.dto.PmDtos.BudgetRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Charter;
import com.fenglin.cloud.pm.dto.PmDtos.CharterRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Dependency;
import com.fenglin.cloud.pm.dto.PmDtos.DependencyRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Milestone;
import com.fenglin.cloud.pm.dto.PmDtos.MilestoneReachRequest;
import com.fenglin.cloud.pm.dto.PmDtos.MilestoneRequest;
import com.fenglin.cloud.pm.dto.PmDtos.Project;
import com.fenglin.cloud.pm.dto.PmDtos.ProjectPage;
import com.fenglin.cloud.pm.dto.PmDtos.ProjectRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ResourcePlan;
import com.fenglin.cloud.pm.dto.PmDtos.ResourcePlanRequest;
import com.fenglin.cloud.pm.dto.PmDtos.WbsNode;
import com.fenglin.cloud.pm.dto.PmDtos.WbsRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 立项与计划：项目立项与审批、项目章程、WBS/任务结构、里程碑与依赖、基线、
 * 资源计划与项目预算。立项审批通过发布 {@code fl.pm.project.approved.v1}，
 * 里程碑达成发布 {@code fl.pm.milestone.reached.v1}，按里程碑确认收入的项目同时自动确认收入。
 */
@Service
public class PmProjectService {

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;
    private final PmRevenueRecorder revenueRecorder;

    public PmProjectService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                            AuditClient auditClient, PmRevenueRecorder revenueRecorder) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
        this.revenueRecorder = revenueRecorder;
    }

    // ---------------------------------------------------------------- 项目立项

    public ProjectPage projects(String keyword, String status, String managerId, String page,
                                String size) {
        String tenantId = PmSupport.requireTenant();
        int currentPage = PmSupport.page(page);
        int pageSize = PmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(project_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(customer_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(status.trim().toUpperCase());
        }
        if (managerId != null && !managerId.isBlank()) {
            where.append(" AND manager_id = ?");
            args.add(managerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM pm_project" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Project> items = jdbc.query("SELECT id, tenant_id, project_no, name, project_type, customer_id, "
                + "customer_name, manager_id, manager_name, department, status, priority, planned_start, "
                + "planned_end, contract_amount, budget_amount, default_hourly_rate, revenue_method, currency, "
                + "description, approval_note, approved_by, approved_at, reject_reason, created_by, created_at, "
                + "updated_at, contract_id, tax_rate FROM pm_project" + where
                        + " ORDER BY project_no DESC LIMIT ? OFFSET ?",
                PmRepository.PROJECT_MAPPER, pageArgs.toArray()).stream()
                .map(this::toProject).toList();
        return new ProjectPage(items, total == null ? 0 : total, currentPage, pageSize,
                statusCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 明细
     */
    public Project detail(String projectId) {
        String tenantId = PmSupport.requireTenant();
        return toProject(requireProject(tenantId, projectId));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Project create(ProjectRequest request) {
        String tenantId = PmSupport.requireTenant();
        String name = PmSupport.requireText(request.name(), "项目名称");
        String projectType = PmSupport.enumValue(request.projectType(), PmSupport.PROJECT_TYPES,
                "项目类型", "CUSTOMER");
        String priority = PmSupport.enumValue(request.priority(), PmSupport.PRIORITIES,
                "优先级", "MEDIUM");
        String revenueMethod = PmSupport.enumValue(request.revenueMethod(),
                PmSupport.REVENUE_METHODS, "收入确认方式", "MILESTONE");
        LocalDate plannedStart = PmSupport.date(request.plannedStart(), "计划开始日期", null);
        LocalDate plannedEnd = PmSupport.date(request.plannedEnd(), "计划结束日期", null);
        validateDateRange(plannedStart, plannedEnd);
        BigDecimal contractAmount = PmSupport.nonNegativeAmount(request.contractAmount(),
                "合同金额");
        BigDecimal budgetAmount = PmSupport.nonNegativeAmount(request.budgetAmount(), "预算金额");
        BigDecimal defaultRate = PmSupport.rate(request.defaultHourlyRate() == null
                ? new BigDecimal("200.00") : request.defaultHourlyRate());
        String projectNo = nextProjectNo(tenantId);
        String id = PmSupport.id("pm");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_project (id, tenant_id, project_no, name, project_type,
                        customer_id, customer_name, manager_id, manager_name, department, status,
                        priority, planned_start, planned_end, contract_amount, budget_amount,
                        default_hourly_rate, revenue_method, currency, description, approval_note,
                        approved_by, approved_at, reject_reason, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?, ?, ?, NULL,
                        NULL, NULL, NULL, ?, ?, ?)
                    """, id, tenantId, projectNo, name, projectType,
                    PmSupport.trimToNull(request.customerId()),
                    PmSupport.trimToNull(request.customerName()),
                    PmSupport.defaultIfBlank(request.managerId(), PmSupport.operatorId()),
                    PmSupport.defaultIfBlank(request.managerName(), PmSupport.operatorName()),
                    PmSupport.trimToNull(request.department()), priority, plannedStart, plannedEnd,
                    contractAmount, budgetAmount, defaultRate, revenueMethod, PmSupport.CURRENCY,
                    PmSupport.trimToNull(request.description()), PmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("项目编号已存在：" + projectNo);
        }
        audit(tenantId, "PM_PROJECT_CREATE", id, "新建项目 " + projectNo + " " + name);
        return toProject(requireProject(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Project update(String projectId, ProjectRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow row = requireProject(tenantId, projectId);
        if (!"DRAFT".equals(row.status()) && !"REJECTED".equals(row.status())) {
            throw PmSupport.conflict("只有草稿或已驳回项目可以修改，当前状态："
                    + PmSupport.projectStatusLabel(row.status()));
        }
        String name = PmSupport.requireText(request.name(), "项目名称");
        String projectType = PmSupport.enumValue(request.projectType(), PmSupport.PROJECT_TYPES,
                "项目类型", row.projectType());
        String priority = PmSupport.enumValue(request.priority(), PmSupport.PRIORITIES,
                "优先级", row.priority());
        String revenueMethod = PmSupport.enumValue(request.revenueMethod(),
                PmSupport.REVENUE_METHODS, "收入确认方式", row.revenueMethod());
        LocalDate plannedStart = PmSupport.date(request.plannedStart(), "计划开始日期",
                row.plannedStart());
        LocalDate plannedEnd = PmSupport.date(request.plannedEnd(), "计划结束日期",
                row.plannedEnd());
        validateDateRange(plannedStart, plannedEnd);
        BigDecimal contractAmount = PmSupport.nonNegativeAmount(request.contractAmount(),
                "合同金额");
        BigDecimal budgetAmount = PmSupport.nonNegativeAmount(request.budgetAmount(), "预算金额");
        BigDecimal defaultRate = PmSupport.rate(request.defaultHourlyRate() == null
                ? row.defaultHourlyRate() : request.defaultHourlyRate());
        int updated = jdbc.update("""
                UPDATE pm_project SET name = ?, project_type = ?, customer_id = ?,
                    customer_name = ?, manager_id = ?, manager_name = ?, department = ?,
                    priority = ?, planned_start = ?, planned_end = ?, contract_amount = ?,
                    budget_amount = ?, default_hourly_rate = ?, revenue_method = ?, description = ?,
                    status = 'DRAFT', reject_reason = NULL, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, projectType, PmSupport.trimToNull(request.customerId()),
                PmSupport.trimToNull(request.customerName()),
                PmSupport.defaultIfBlank(request.managerId(), row.managerId()),
                PmSupport.defaultIfBlank(request.managerName(), row.managerName()),
                PmSupport.trimToNull(request.department()), priority, plannedStart, plannedEnd,
                contractAmount, budgetAmount, defaultRate, revenueMethod,
                PmSupport.trimToNull(request.description()), Timestamp.from(Instant.now()),
                tenantId, projectId);
        if (updated == 0) {
            throw PmSupport.conflict("项目状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_PROJECT_UPDATE", projectId, "修改项目 " + row.projectNo());
        return toProject(requireProject(tenantId, projectId));
    }

    /**
     * 提交相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    @Transactional
    public Project submit(String projectId) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow row = requireProject(tenantId, projectId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿项目可以提交审批，当前状态："
                    + PmSupport.projectStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE pm_project SET status = 'PENDING', updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), tenantId, projectId);
        if (updated == 0) {
            throw PmSupport.conflict("项目状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_PROJECT_SUBMIT", projectId, "提交立项审批 " + row.projectNo());
        return toProject(requireProject(tenantId, projectId));
    }

    /**
     * 审批通过相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Project approve(String projectId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow row = requireProject(tenantId, projectId);
        if (!"PENDING".equals(row.status())) {
            throw PmSupport.conflict("只有待审批项目可以审批，当前状态："
                    + PmSupport.projectStatusLabel(row.status()));
        }
        String note = request == null || PmSupport.trimToNull(request.comment()) == null
                ? "立项审批通过" : request.comment().trim();
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_project SET status = 'APPROVED', approval_note = ?, approved_by = ?,
                    approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, note, PmSupport.operatorId(), now, now, tenantId, projectId);
        if (updated == 0) {
            throw PmSupport.conflict("项目状态已变化，请刷新后重试");
        }
        ProjectRow approved = requireProject(tenantId, projectId);
        publishProjectApproved(tenantId, approved);
        audit(tenantId, "PM_PROJECT_APPROVE", projectId, "立项审批通过 " + row.projectNo());
        return toProject(approved);
    }

    /**
     * 驳回相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Project reject(String projectId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow row = requireProject(tenantId, projectId);
        if (!"PENDING".equals(row.status())) {
            throw PmSupport.conflict("只有待审批项目可以驳回，当前状态："
                    + PmSupport.projectStatusLabel(row.status()));
        }
        String reason = PmSupport.requireText(request == null ? null : request.reason(), "驳回原因");
        int updated = jdbc.update("""
                UPDATE pm_project SET status = 'REJECTED', reject_reason = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'PENDING'
                """, reason, Timestamp.from(Instant.now()), tenantId, projectId);
        if (updated == 0) {
            throw PmSupport.conflict("项目状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_PROJECT_REJECT", projectId,
                "立项驳回 " + row.projectNo() + "，原因：" + reason);
        return toProject(requireProject(tenantId, projectId));
    }

    // ---------------------------------------------------------------- 项目章程

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public Charter charter(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("SELECT id, tenant_id, project_id, version, background, objectives, scope_text, "
                + "deliverables, success_criteria, assumptions, constraint_notes, status, confirmed_by, "
                + "confirmed_at, created_by, created_at, "
                + "updated_at FROM pm_project_charter WHERE tenant_id = ? AND project_id = ?",
                        PmRepository.CHARTER_MAPPER, tenantId, projectId).stream().findFirst()
                .map(this::toCharter)
                .orElseThrow(() -> ApiException.notFound("项目章程尚未创建：" + projectId));
    }

    /**
     * 保存相关数据，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Charter saveCharter(String projectId, CharterRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = requireProject(tenantId, projectId);
        String status = PmSupport.enumValue(request.status(), PmSupport.CHARTER_STATUSES,
                "章程状态", "DRAFT");
        Timestamp now = Timestamp.from(Instant.now());
        CharterRow existing = jdbc.query("""
                        SELECT id, tenant_id, project_id, version, background, objectives, scope_text, deliverables,
                               success_criteria, assumptions, constraint_notes, status, confirmed_by, confirmed_at,
                               created_by, created_at,
                               updated_at FROM pm_project_charter WHERE tenant_id = ? AND project_id = ?
                        """, PmRepository.CHARTER_MAPPER, tenantId, projectId)
                .stream().findFirst().orElse(null);
        String id = existing == null ? PmSupport.id("pchar") : existing.id();
        int version = existing == null ? 1 : existing.version() + 1;
        Timestamp confirmedAt = "CONFIRMED".equals(status) ? now
                : (existing == null ? null : existing.confirmedAt());
        String confirmedBy = "CONFIRMED".equals(status) ? PmSupport.operatorId()
                : (existing == null ? null : existing.confirmedBy());
        if (existing == null) {
            jdbc.update("""
                    INSERT INTO pm_project_charter (id, tenant_id, project_id, version, background,
                        objectives, scope_text, deliverables, success_criteria, assumptions,
                        constraint_notes, status, confirmed_by, confirmed_at, created_by,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, projectId, version,
                    PmSupport.trimToNull(request.background()),
                    PmSupport.trimToNull(request.objectives()),
                    PmSupport.trimToNull(request.scope()),
                    PmSupport.trimToNull(request.deliverables()),
                    PmSupport.trimToNull(request.successCriteria()),
                    PmSupport.trimToNull(request.assumptions()),
                    PmSupport.trimToNull(request.constraints()), status, confirmedBy, confirmedAt,
                    PmSupport.operatorId(), now, now);
        } else {
            jdbc.update("""
                    UPDATE pm_project_charter SET version = ?, background = ?, objectives = ?,
                        scope_text = ?, deliverables = ?, success_criteria = ?, assumptions = ?,
                        constraint_notes = ?, status = ?, confirmed_by = ?, confirmed_at = ?,
                        updated_at = ?
                    WHERE tenant_id = ? AND id = ?
                    """, version, PmSupport.trimToNull(request.background()),
                    PmSupport.trimToNull(request.objectives()),
                    PmSupport.trimToNull(request.scope()),
                    PmSupport.trimToNull(request.deliverables()),
                    PmSupport.trimToNull(request.successCriteria()),
                    PmSupport.trimToNull(request.assumptions()),
                    PmSupport.trimToNull(request.constraints()), status, confirmedBy, confirmedAt,
                    now, tenantId, id);
        }
        audit(tenantId, "PM_CHARTER_SAVE", projectId,
                "更新项目章程 " + project.projectNo() + " v" + version);
        return charter(projectId);
    }

    // ---------------------------------------------------------------- WBS

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<WbsNode> wbs(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, parent_id, code, name, wbs_level, sort_order, weight,
                               description, created_at,
                               updated_at FROM pm_wbs_node WHERE tenant_id = ? AND project_id = ?
                        ORDER BY code
                        """, PmRepository.WBS_MAPPER, tenantId, projectId).stream()
                .map(this::toWbs).toList();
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
    public WbsNode createWbs(String projectId, WbsRequest request) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        String code = PmSupport.requireText(request.code(), "WBS 编码");
        String name = PmSupport.requireText(request.name(), "WBS 名称");
        String parentId = PmSupport.trimToNull(request.parentId());
        int level = 1;
        if (parentId != null) {
            WbsRow parent = jdbc.query("""
                            SELECT id, tenant_id, project_id, parent_id, code, name, wbs_level, sort_order, weight,
                                   description, created_at, updated_at FROM pm_wbs_node
                            WHERE tenant_id = ? AND project_id = ? AND id = ?
                            """, PmRepository.WBS_MAPPER, tenantId, projectId, parentId)
                    .stream().findFirst()
                    .orElseThrow(() -> ApiException.badRequest("上级 WBS 节点不存在：" + parentId));
            level = parent.level() + 1;
        }
        Integer maxSort = jdbc.queryForObject("""
                SELECT COALESCE(MAX(sort_order), 0) FROM pm_wbs_node
                WHERE tenant_id = ? AND project_id = ?
                """, Integer.class, tenantId, projectId);
        BigDecimal weight = PmSupport.ratio(request.weight() == null ? BigDecimal.ZERO
                : request.weight(), "WBS 权重");
        String id = PmSupport.id("wbs");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_wbs_node (id, tenant_id, project_id, parent_id, code, name,
                        wbs_level, sort_order, weight, description, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, projectId, parentId, code, name, level,
                    (maxSort == null ? 0 : maxSort) + 1, weight,
                    PmSupport.trimToNull(request.description()), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("WBS 编码已存在：" + code);
        }
        audit(tenantId, "PM_WBS_CREATE", id, "新增 WBS " + code + " " + name);
        return toWbs(jdbc.query("SELECT id, tenant_id, project_id, parent_id, code, name, wbs_level, sort_order, "
                + "weight, description, created_at, updated_at FROM pm_wbs_node WHERE tenant_id = ? AND id = ?",
                        PmRepository.WBS_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("WBS 写入失败：" + id)));
    }

    // ---------------------------------------------------------------- 里程碑与依赖

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Milestone> milestones(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, weight,
                               revenue_amount, description, reached_by, reached_at, created_at,
                               updated_at FROM pm_milestone WHERE tenant_id = ? AND project_id = ?
                        ORDER BY planned_date, id
                        """, PmRepository.MILESTONE_MAPPER, tenantId, projectId).stream()
                .map(this::toMilestone).toList();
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
    public Milestone createMilestone(String projectId, MilestoneRequest request) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        String name = PmSupport.requireText(request.name(), "里程碑名称");
        LocalDate plannedDate = PmSupport.date(request.plannedDate(), "计划日期", null);
        BigDecimal weight = PmSupport.ratio(request.weight() == null ? BigDecimal.ZERO
                : request.weight(), "里程碑权重");
        BigDecimal revenueAmount = PmSupport.nonNegativeAmount(request.revenueAmount(),
                "里程碑收入金额");
        String id = PmSupport.id("ms");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_milestone (id, tenant_id, project_id, name, planned_date,
                    actual_date, status, weight, revenue_amount, description, reached_by,
                    reached_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, NULL, 'PLANNED', ?, ?, ?, NULL, NULL, ?, ?)
                """, id, tenantId, projectId, name, plannedDate, weight, revenueAmount,
                PmSupport.trimToNull(request.description()), now, now);
        audit(tenantId, "PM_MILESTONE_CREATE", id, "新增里程碑 " + name);
        return toMilestone(jdbc.query("SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, "
                + "weight, revenue_amount, description, reached_by, reached_at, created_at, "
                + "updated_at FROM pm_milestone WHERE tenant_id = ? AND id = ?",
                        PmRepository.MILESTONE_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("里程碑写入失败：" + id)));
    }

    /**
     * 里程碑达成：状态守卫保证只达成一次并只投递一次事件；
     * 按里程碑确认收入的项目在同事务内自动生成收入记录并投递收入确认事件。
     */
    @Transactional
    public Milestone reachMilestone(String projectId, String milestoneId,
                                    MilestoneReachRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = requireProject(tenantId, projectId);
        MilestoneRow row = jdbc.query("""
                        SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, weight,
                               revenue_amount, description, reached_by, reached_at, created_at,
                               updated_at FROM pm_milestone
                        WHERE tenant_id = ? AND project_id = ? AND id = ?
                        """, PmRepository.MILESTONE_MAPPER, tenantId, projectId, milestoneId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("里程碑不存在：" + milestoneId));
        if ("REACHED".equals(row.status())) {
            throw PmSupport.conflict("里程碑已达成：" + row.name());
        }
        LocalDate actualDate = PmSupport.date(request == null ? null : request.actualDate(),
                "实际达成日期", LocalDate.now());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_milestone SET status = 'REACHED', actual_date = ?, reached_by = ?,
                    reached_at = ?, updated_at = ?
                WHERE tenant_id = ? AND project_id = ? AND id = ? AND status <> 'REACHED'
                """, actualDate, PmSupport.operatorId(), now, now, tenantId, projectId,
                milestoneId);
        if (updated == 0) {
            throw PmSupport.conflict("里程碑状态已变化，请刷新后重试");
        }
        MilestoneRow reached = jdbc.query("""
                        SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, weight,
                               revenue_amount, description, reached_by, reached_at, created_at,
                               updated_at FROM pm_milestone WHERE tenant_id = ? AND id = ?
                        """, PmRepository.MILESTONE_MAPPER, tenantId, milestoneId).stream()
                .findFirst().orElseThrow(() -> ApiException.notFound("里程碑不存在：" + milestoneId));
        publishMilestoneReached(tenantId, project, reached);
        if ("MILESTONE".equals(project.revenueMethod())
                && reached.revenueAmount().signum() > 0
                && !revenueRecorder.existsForMilestone(tenantId, projectId, milestoneId)) {
            revenueRecorder.insert(tenantId, project, "MILESTONE", milestoneId, reached.weight(),
                    reached.revenueAmount(), actualDate, "里程碑 " + reached.name() + " 达成自动确认收入");
        }
        audit(tenantId, "PM_MILESTONE_REACH", milestoneId,
                "里程碑达成 " + reached.name() + "，实际日期 " + actualDate);
        return toMilestone(reached);
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Dependency> dependencies(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        Map<String, String> taskNames = idNames("pm_task", tenantId, projectId);
        Map<String, String> milestoneNames = idNames("pm_milestone", tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, predecessor_type, predecessor_id, successor_type,
                               successor_id, dependency_type, lag_days,
                               created_at FROM pm_dependency WHERE tenant_id = ? AND project_id = ?
                        ORDER BY created_at, id
                        """, PmRepository.DEPENDENCY_MAPPER, tenantId, projectId).stream()
                .map(row -> new Dependency(row.id(), row.projectId(), row.predecessorType(),
                        row.predecessorId(), nameOf(row.predecessorType(), row.predecessorId(),
                        taskNames, milestoneNames),
                        row.successorType(), row.successorId(),
                        nameOf(row.successorType(), row.successorId(), taskNames, milestoneNames),
                        row.dependencyType(), row.lagDays(), PmSupport.iso(row.createdAt())))
                .toList();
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
    public Dependency createDependency(String projectId, DependencyRequest request) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        String predecessorType = PmSupport.enumValue(request.predecessorType(),
                PmSupport.DEPENDENCY_ITEM_TYPES, "前置类型", null);
        String successorType = PmSupport.enumValue(request.successorType(),
                PmSupport.DEPENDENCY_ITEM_TYPES, "后置类型", null);
        String predecessorId = PmSupport.requireText(request.predecessorId(), "前置对象");
        String successorId = PmSupport.requireText(request.successorId(), "后置对象");
        requireDependencyTarget(tenantId, projectId, predecessorType, predecessorId);
        requireDependencyTarget(tenantId, projectId, successorType, successorId);
        String dependencyType = PmSupport.enumValue(request.dependencyType(),
                PmSupport.DEPENDENCY_TYPES, "依赖类型", "FS");
        int lagDays = request.lagDays() == null ? 0 : request.lagDays();
        String id = PmSupport.id("dep");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_dependency (id, tenant_id, project_id, predecessor_type,
                        predecessor_id, successor_type, successor_id, dependency_type, lag_days,
                        created_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, projectId, predecessorType, predecessorId, successorType,
                    successorId, dependencyType, lagDays, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("该依赖关系已存在");
        }
        audit(tenantId, "PM_DEPENDENCY_CREATE", id,
                "新增依赖 " + predecessorType + ":" + predecessorId + " → "
                        + successorType + ":" + successorId);
        Map<String, String> taskNames = idNames("pm_task", tenantId, projectId);
        Map<String, String> milestoneNames = idNames("pm_milestone", tenantId, projectId);
        return new Dependency(id, projectId, predecessorType, predecessorId,
                nameOf(predecessorType, predecessorId, taskNames, milestoneNames), successorType,
                successorId, nameOf(successorType, successorId, taskNames, milestoneNames),
                dependencyType, lagDays, PmSupport.iso(now));
    }

    // ---------------------------------------------------------------- 基线、资源与预算

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Baseline> baselines(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, version, name, baseline_date, status, total_hours,
                               total_cost, description, approved_by, approved_at, created_by, created_at,
                               updated_at FROM pm_baseline WHERE tenant_id = ? AND project_id = ?
                        ORDER BY version DESC
                        """, PmRepository.BASELINE_MAPPER, tenantId, projectId).stream()
                .map(row -> toBaseline(row, baselineItems(tenantId, row.id()))).toList();
    }

    /** 生成计划基线：快照当前任务计划工时与里程碑计划日期，成本按项目默认工时费率折算。 */
    @Transactional
    public Baseline createBaseline(String projectId, BaselineRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = requireProject(tenantId, projectId);
        String name = PmSupport.requireText(request.name(), "基线名称");
        LocalDate baselineDate = PmSupport.date(request.baselineDate(), "基线日期", LocalDate.now());
        Integer maxVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version), 0) FROM pm_baseline
                WHERE tenant_id = ? AND project_id = ?
                """, Integer.class, tenantId, projectId);
        int version = (maxVersion == null ? 0 : maxVersion) + 1;
        List<TaskRow> tasks = jdbc.query("""
                        SELECT id, tenant_id, project_id, wbs_id, task_no, name, assignee_id, assignee_name, status,
                               priority, progress, planned_start, planned_end, actual_start, actual_end,
                               estimated_hours, actual_hours, description, created_by, created_at,
                               updated_at FROM pm_task WHERE tenant_id = ? AND project_id = ?
                        ORDER BY task_no
                        """, PmRepository.TASK_MAPPER, tenantId, projectId);
        List<MilestoneRow> milestones = jdbc.query("""
                        SELECT id, tenant_id, project_id, name, planned_date, actual_date, status, weight,
                               revenue_amount, description, reached_by, reached_at, created_at,
                               updated_at FROM pm_milestone WHERE tenant_id = ? AND project_id = ?
                        ORDER BY planned_date, id
                        """, PmRepository.MILESTONE_MAPPER, tenantId, projectId);
        BigDecimal totalHours = PmSupport.ZERO_HOURS;
        BigDecimal totalCost = PmSupport.ZERO_AMOUNT;
        Timestamp now = Timestamp.from(Instant.now());
        String baselineId = PmSupport.id("bl");
        jdbc.update("""
                INSERT INTO pm_baseline (id, tenant_id, project_id, version, name, baseline_date,
                    status, total_hours, total_cost, description, approved_by, approved_at,
                    created_by, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, 'DRAFT', 0, 0, ?, NULL, NULL, ?, ?, ?)
                """, baselineId, tenantId, projectId, version, name, baselineDate,
                PmSupport.trimToNull(request.description()), PmSupport.operatorId(), now, now);
        for (TaskRow task : tasks) {
            BigDecimal hours = PmSupport.hours(task.estimatedHours());
            BigDecimal cost = PmSupport.money(hours, project.defaultHourlyRate());
            totalHours = totalHours.add(hours);
            totalCost = totalCost.add(cost);
            insertBaselineItem(tenantId, baselineId, "TASK", task.id(), task.name(),
                    task.plannedStart(), task.plannedEnd(), hours, cost, now);
        }
        for (MilestoneRow milestone : milestones) {
            insertBaselineItem(tenantId, baselineId, "MILESTONE", milestone.id(), milestone.name(),
                    milestone.plannedDate(), milestone.plannedDate(), PmSupport.ZERO_HOURS,
                    PmSupport.ZERO_AMOUNT, now);
        }
        jdbc.update("""
                UPDATE pm_baseline SET total_hours = ?, total_cost = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, PmSupport.hours(totalHours), PmSupport.amount(totalCost), now, tenantId,
                baselineId);
        audit(tenantId, "PM_BASELINE_CREATE", baselineId,
                "生成项目基线 " + project.projectNo() + " v" + version);
        BaselineRow row = jdbc.query("SELECT id, tenant_id, project_id, version, name, baseline_date, status, "
                + "total_hours, total_cost, description, approved_by, approved_at, created_by, created_at, "
                + "updated_at FROM pm_baseline WHERE tenant_id = ? AND id = ?",
                        PmRepository.BASELINE_MAPPER, tenantId, baselineId).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("基线写入失败：" + baselineId));
        return toBaseline(row, baselineItems(tenantId, baselineId));
    }

    /**
     * 审批通过相关数据，入参依次为baselineId 入参、请求体。
     *
     * @param baselineId baselineId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Baseline approveBaseline(String baselineId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        BaselineRow row = jdbc.query("SELECT id, tenant_id, project_id, version, name, baseline_date, status, "
                + "total_hours, total_cost, description, approved_by, approved_at, created_by, created_at, "
                + "updated_at FROM pm_baseline WHERE tenant_id = ? AND id = ?",
                        PmRepository.BASELINE_MAPPER, tenantId, baselineId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("基线不存在：" + baselineId));
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿基线可以批准，当前状态："
                    + PmSupport.baselineStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_baseline SET status = 'APPROVED', approved_by = ?, approved_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, PmSupport.operatorId(), now, now, tenantId, baselineId);
        if (updated == 0) {
            throw PmSupport.conflict("基线状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_BASELINE_APPROVE", baselineId,
                "批准项目基线 v" + row.version());
        BaselineRow approved = jdbc.query("SELECT id, tenant_id, project_id, version, name, baseline_date, status, "
                + "total_hours, total_cost, description, approved_by, approved_at, created_by, created_at, "
                + "updated_at FROM pm_baseline WHERE tenant_id = ? AND id = ?",
                        PmRepository.BASELINE_MAPPER, tenantId, baselineId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("基线不存在：" + baselineId));
        return toBaseline(approved, baselineItems(tenantId, baselineId));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<ResourcePlan> resources(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, role_name, user_id, user_name, planned_hours, hourly_rate,
                               planned_cost, start_date, end_date, remark, created_at,
                               updated_at FROM pm_resource_plan WHERE tenant_id = ? AND project_id = ?
                        ORDER BY created_at, id
                        """, PmRepository.RESOURCE_MAPPER, tenantId, projectId).stream()
                .map(this::toResource).toList();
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
    public ResourcePlan createResource(String projectId, ResourcePlanRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = requireProject(tenantId, projectId);
        String roleName = PmSupport.requireText(request.roleName(), "资源角色");
        BigDecimal plannedHours = PmSupport.hours(request.plannedHours());
        if (plannedHours.signum() <= 0) {
            throw ApiException.badRequest("计划工时必须大于 0");
        }
        BigDecimal hourlyRate = PmSupport.rate(request.hourlyRate() == null
                ? project.defaultHourlyRate() : request.hourlyRate());
        String id = PmSupport.id("res");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                INSERT INTO pm_resource_plan (id, tenant_id, project_id, role_name, user_id,
                    user_name, planned_hours, hourly_rate, planned_cost, start_date, end_date,
                    remark, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, id, tenantId, projectId, roleName, PmSupport.trimToNull(request.userId()),
                PmSupport.trimToNull(request.userName()), plannedHours, hourlyRate,
                PmSupport.money(plannedHours, hourlyRate),
                PmSupport.date(request.startDate(), "开始日期", null),
                PmSupport.date(request.endDate(), "结束日期", null),
                PmSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "PM_RESOURCE_CREATE", id, "新增资源计划 " + roleName);
        return toResource(jdbc.query("SELECT id, tenant_id, project_id, role_name, user_id, user_name, "
                + "planned_hours, hourly_rate, planned_cost, start_date, end_date, remark, created_at, "
                + "updated_at FROM pm_resource_plan WHERE tenant_id = ? AND id = ?",
                        PmRepository.RESOURCE_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("资源计划写入失败：" + id)));
    }

    /**
     * 处理相关数据，入参依次为项目标识。
     *
     * @param projectId 项目标识
     *
     * @return 相关数据
     */
    public List<Budget> budgets(String projectId) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, category, budget_amount, remark, created_at,
                               updated_at FROM pm_project_budget WHERE tenant_id = ? AND project_id = ?
                        ORDER BY category
                        """, PmRepository.BUDGET_MAPPER, tenantId, projectId).stream()
                .map(this::toBudget).toList();
    }

    /**
     * 创建预算，入参依次为项目标识、请求体。
     *
     * @param projectId 项目标识
     *
     * @param request 请求体
     *
     * @return 预算
     */
    @Transactional
    public Budget createBudget(String projectId, BudgetRequest request) {
        String tenantId = PmSupport.requireTenant();
        requireProject(tenantId, projectId);
        String category = PmSupport.enumValue(request.category(), PmSupport.BUDGET_CATEGORIES,
                "预算科目", null);
        BigDecimal amount = PmSupport.nonNegativeAmount(request.budgetAmount(), "预算金额");
        String id = PmSupport.id("bud");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_project_budget (id, tenant_id, project_id, category,
                        budget_amount, remark, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, id, tenantId, projectId, category, amount,
                    PmSupport.trimToNull(request.remark()), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("该预算科目已存在：" + category);
        }
        audit(tenantId, "PM_BUDGET_CREATE", id, "新增预算科目 " + category + " " + amount);
        return toBudget(jdbc.query("SELECT id, tenant_id, project_id, category, budget_amount, remark, created_at, "
                + "updated_at FROM pm_project_budget WHERE tenant_id = ? AND id = ?",
                        PmRepository.BUDGET_MAPPER, tenantId, id).stream().findFirst()
                .orElseThrow(() -> new IllegalStateException("预算写入失败：" + id)));
    }

    // ---------------------------------------------------------------- 跨服务复用

    ProjectRow requireProject(String tenantId, String projectId) {
        if (projectId == null || projectId.isBlank()) {
            throw ApiException.badRequest("项目 ID 不能为空");
        }
        return jdbc.query("SELECT id, tenant_id, project_no, name, project_type, customer_id, customer_name, "
                + "manager_id, manager_name, department, status, priority, planned_start, planned_end, "
                + "contract_amount, budget_amount, default_hourly_rate, revenue_method, currency, description, "
                + "approval_note, approved_by, approved_at, reject_reason, created_by, created_at, updated_at, "
                + "contract_id, tax_rate FROM pm_project WHERE tenant_id = ? AND id = ?",
                        PmRepository.PROJECT_MAPPER, tenantId, projectId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("项目不存在：" + projectId));
    }

    ProjectRow requireApprovedProject(String tenantId, String projectId) {
        ProjectRow project = requireProject(tenantId, projectId);
        if (!"APPROVED".equals(project.status())) {
            throw PmSupport.conflict("项目尚未立项，不能执行该操作，当前状态："
                    + PmSupport.projectStatusLabel(project.status()));
        }
        return project;
    }

    Project toProject(ProjectRow row) {
        return new Project(row.id(), row.projectNo(), row.name(), row.projectType(),
                PmSupport.projectTypeLabel(row.projectType()), row.customerId(),
                row.customerName(), row.managerId(), row.managerName(), row.department(),
                row.status(), PmSupport.projectStatusLabel(row.status()), row.priority(),
                PmSupport.priorityLabel(row.priority()), PmSupport.dateText(row.plannedStart()),
                PmSupport.dateText(row.plannedEnd()), PmSupport.amount(row.contractAmount()),
                PmSupport.amount(row.budgetAmount()), PmSupport.rate(row.defaultHourlyRate()),
                row.revenueMethod(), PmSupport.revenueMethodLabel(row.revenueMethod()),
                row.currency(), row.description(), row.approvalNote(), row.approvedBy(),
                PmSupport.iso(row.approvedAt()), row.rejectReason(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    // ---------------------------------------------------------------- 内部方法

    private void publishProjectApproved(String tenantId, ProjectRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", row.id());
        payload.put("projectNo", row.projectNo());
        payload.put("name", row.name());
        payload.put("projectType", row.projectType());
        payload.put("tenantId", tenantId);
        payload.put("managerId", row.managerId());
        payload.put("contractAmount", PmSupport.amount(row.contractAmount()));
        payload.put("budgetAmount", PmSupport.amount(row.budgetAmount()));
        payload.put("revenueMethod", row.revenueMethod());
        payload.put("currency", row.currency());
        payload.put("approvedBy", row.approvedBy());
        payload.put("approvedAt", PmSupport.iso(row.approvedAt()));
        eventPublisher.publish(PmTopics.PROJECT_APPROVED, PmTopics.PROJECT_APPROVED, payload);
    }

    private void publishMilestoneReached(String tenantId, ProjectRow project, MilestoneRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", project.id());
        payload.put("projectNo", project.projectNo());
        payload.put("milestoneId", row.id());
        payload.put("milestoneName", row.name());
        payload.put("tenantId", tenantId);
        payload.put("plannedDate", PmSupport.dateText(row.plannedDate()));
        payload.put("actualDate", PmSupport.dateText(row.actualDate()));
        payload.put("revenueAmount", PmSupport.amount(row.revenueAmount()));
        payload.put("currency", project.currency());
        eventPublisher.publish(PmTopics.MILESTONE_REACHED, PmTopics.MILESTONE_REACHED, payload);
    }

    private void insertBaselineItem(String tenantId, String baselineId, String itemType,
                                    String itemId, String itemName, LocalDate plannedStart,
                                    LocalDate plannedEnd, BigDecimal plannedHours,
                                    BigDecimal plannedCost, Timestamp now) {
        jdbc.update("""
                INSERT INTO pm_baseline_item (id, tenant_id, baseline_id, item_type, item_id,
                    item_name, planned_start, planned_end, planned_hours, planned_cost, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, PmSupport.id("blitem"), tenantId, baselineId, itemType, itemId, itemName,
                plannedStart, plannedEnd, PmSupport.hours(plannedHours),
                PmSupport.amount(plannedCost), now);
    }

    private List<BaselineItemRow> baselineItems(String tenantId, String baselineId) {
        return jdbc.query("""
                        SELECT id, tenant_id, baseline_id, item_type, item_id, item_name, planned_start, planned_end,
                               planned_hours, planned_cost,
                               created_at FROM pm_baseline_item WHERE tenant_id = ? AND baseline_id = ?
                        ORDER BY item_type, item_name
                        """, PmRepository.BASELINE_ITEM_MAPPER, tenantId, baselineId);
    }

    private void requireDependencyTarget(String tenantId, String projectId, String type,
                                         String targetId) {
        String table = "TASK".equals(type) ? "pm_task" : "pm_milestone";
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                        + " WHERE tenant_id = ? AND project_id = ? AND id = ?", Integer.class,
                tenantId, projectId, targetId);
        if (count == null || count == 0) {
            throw ApiException.badRequest("依赖对象不存在：" + type + ":" + targetId);
        }
    }

    private Map<String, String> idNames(String table, String tenantId, String projectId) {
        return jdbc.query("SELECT id, name FROM " + table + " WHERE tenant_id = ? AND project_id = ?",
                        (rs, i) -> Map.entry(rs.getString("id"), rs.getString("name")),
                        tenantId, projectId).stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                        (left, right) -> left, LinkedHashMap::new));
    }

    private String nameOf(String type, String id, Map<String, String> taskNames,
                          Map<String, String> milestoneNames) {
        return ("TASK".equals(type) ? taskNames : milestoneNames).get(id);
    }

    private Map<String, Integer> statusCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String status : List.of("DRAFT", "PENDING", "APPROVED", "REJECTED")) {
            counts.put(status, 0);
        }
        jdbc.query("SELECT status, COUNT(*) total FROM pm_project WHERE tenant_id = ?"
                + " GROUP BY status", rs -> {
                    counts.put(rs.getString("status"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private String nextProjectNo(String tenantId) {
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM pm_project WHERE tenant_id = ?",
                Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "PRJ-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsProjectNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "PRJ-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsProjectNo(String tenantId, String projectNo) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM pm_project WHERE tenant_id = ? AND project_no = ?",
                Integer.class, tenantId, projectNo);
        return count != null && count > 0;
    }

    private void validateDateRange(LocalDate start, LocalDate end) {
        if (start != null && end != null && start.isAfter(end)) {
            throw ApiException.badRequest("计划开始日期不能晚于计划结束日期");
        }
    }

    private Charter toCharter(CharterRow row) {
        return new Charter(row.id(), row.projectId(), row.version(), row.background(),
                row.objectives(), row.scope(), row.deliverables(), row.successCriteria(),
                row.assumptions(), row.constraints(), row.status(),
                "CONFIRMED".equals(row.status()) ? "已确认" : "草稿", row.confirmedBy(),
                PmSupport.iso(row.confirmedAt()), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private WbsNode toWbs(WbsRow row) {
        return new WbsNode(row.id(), row.projectId(), row.parentId(), row.code(), row.name(),
                row.level(), row.sortOrder(), row.weight(), row.description(),
                PmSupport.iso(row.createdAt()));
    }

    private Milestone toMilestone(MilestoneRow row) {
        return new Milestone(row.id(), row.projectId(), row.name(),
                PmSupport.dateText(row.plannedDate()), PmSupport.dateText(row.actualDate()),
                row.status(), PmSupport.milestoneStatusLabel(row.status()), row.weight(),
                PmSupport.amount(row.revenueAmount()), row.description(), row.reachedBy(),
                PmSupport.iso(row.reachedAt()), PmSupport.iso(row.createdAt()),
                PmSupport.iso(row.updatedAt()));
    }

    private Baseline toBaseline(BaselineRow row, List<BaselineItemRow> itemRows) {
        List<BaselineItem> items = itemRows.stream()
                .map(item -> new BaselineItem(item.id(), item.itemType(), item.itemId(),
                        item.itemName(), PmSupport.dateText(item.plannedStart()),
                        PmSupport.dateText(item.plannedEnd()),
                        PmSupport.hours(item.plannedHours()),
                        PmSupport.amount(item.plannedCost())))
                .toList();
        return new Baseline(row.id(), row.projectId(), row.version(), row.name(),
                PmSupport.dateText(row.baselineDate()), row.status(),
                PmSupport.baselineStatusLabel(row.status()), PmSupport.hours(row.totalHours()),
                PmSupport.amount(row.totalCost()), row.description(), row.approvedBy(),
                PmSupport.iso(row.approvedAt()), PmSupport.iso(row.createdAt()), items);
    }

    private ResourcePlan toResource(ResourceRow row) {
        return new ResourcePlan(row.id(), row.projectId(), row.roleName(), row.userId(),
                row.userName(), PmSupport.hours(row.plannedHours()),
                PmSupport.rate(row.hourlyRate()), PmSupport.amount(row.plannedCost()),
                PmSupport.dateText(row.startDate()), PmSupport.dateText(row.endDate()),
                row.remark(), PmSupport.iso(row.createdAt()));
    }

    Budget toBudget(BudgetRow row) {
        return new Budget(row.id(), row.projectId(), row.category(),
                PmSupport.costTypeLabel(row.category()), PmSupport.amount(row.budgetAmount()),
                row.remark(), PmSupport.iso(row.updatedAt()));
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_project", objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

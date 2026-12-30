package com.fenglin.cloud.pm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;
import com.fenglin.cloud.pm.dao.PmConstructionRepository;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.VisualProgressRow;
import com.fenglin.cloud.pm.dao.PmConstructionRepository.WbsProgressRow;
import com.fenglin.cloud.pm.dao.PmRepository;
import com.fenglin.cloud.pm.dao.PmRepository.ProjectRow;
import com.fenglin.cloud.pm.dao.PmRepository.WbsRow;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.VisualProgress;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.VisualProgressRequest;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.WbsProgress;
import com.fenglin.cloud.pm.dto.PmConstructionDtos.WbsProgressRequest;
import com.fenglin.cloud.pm.dto.PmDtos.ActionRequest;
import com.fenglin.cloud.pm.event.PmTopics;

/**
 * 施工进度填报：WBS 形象进度填报与审批、现场形象进度节点确认，并提供项目级进度汇总。
 *
 * <p>WBS 进度按 (项目, WBS, 计量期) 唯一，累计进度 = 已批准填报之和 + 本期填报，
 * 不得超过 100%；审批与驳回均要求待审批状态，重复审批由状态守卫阻断。</p>
 */
@Service
public class PmProgressService {

    private final JdbcTemplate jdbc;
    private final PmProjectService projectService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public PmProgressService(JdbcTemplate jdbc, PmProjectService projectService,
                             DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.projectService = projectService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- WBS 进度填报

    /**
     * 处理相关数据，入参依次为项目标识、期间。
     *
     * @param projectId 项目标识
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<WbsProgress> wbsReports(String projectId, String period) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        String suffix = "";
        if (period != null && !period.isBlank()) {
            suffix = " AND r.period_no = ?";
            args.add(PmSupport.period(period, "计量期"));
        }
        return jdbc.query("""
                        SELECT r.*, w.code AS wbs_code, w.name AS wbs_name
                        FROM pm_wbs_progress_report r
                        LEFT JOIN pm_wbs_node w
                          ON w.tenant_id = r.tenant_id AND w.id = r.wbs_id
                        WHERE r.tenant_id = ? AND r.project_id = ?
                        """ + suffix + " ORDER BY r.period_no DESC, w.sort_order",
                        PmConstructionRepository.WBS_PROGRESS_MAPPER, args.toArray()).stream()
                .map(this::toWbsProgress).toList();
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
    public WbsProgress createWbsReport(String projectId, WbsProgressRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String wbsId = PmSupport.requireText(request.wbsId(), "WBS 节点");
        requireWbs(tenantId, projectId, wbsId);
        String period = PmSupport.period(request.period(), "计量期");
        BigDecimal reported = PmSupport.ratio(request.reportedPercent(), "本期完成比例");
        if (reported.signum() <= 0) {
            throw ApiException.badRequest("本期完成比例必须大于 0");
        }
        List<Map<String, Object>> existing = jdbc.queryForList("""
                SELECT id, status FROM pm_wbs_progress_report
                WHERE tenant_id = ? AND project_id = ? AND wbs_id = ? AND period_no = ?
                """, tenantId, projectId, wbsId, period);
        String existingId = existing.isEmpty() ? null : String.valueOf(existing.get(0).get("id"));
        String existingStatus = existing.isEmpty() ? null
                : String.valueOf(existing.get(0).get("status"));
        if (existingId != null && !"REJECTED".equals(existingStatus)) {
            throw PmSupport.conflict("该 WBS 在 " + period + " 已填报进度，请勿重复填报");
        }
        BigDecimal cumulative = approvedPercent(tenantId, projectId, wbsId, existingId)
                .add(reported);
        if (cumulative.compareTo(BigDecimal.ONE) > 0) {
            throw ApiException.badRequest("WBS 累计进度不能超过 100%，已批准 "
                    + percentText(approvedPercent(tenantId, projectId, wbsId, existingId)));
        }
        String id = existingId == null ? PmSupport.id("wsp") : existingId;
        Timestamp now = Timestamp.from(Instant.now());
        if (existingId != null) {
            // 驳回后允许在同一计量期重新填报，复用原记录并重置审批痕迹。
            int resubmitted = jdbc.update("""
                    UPDATE pm_wbs_progress_report SET reported_percent = ?,
                        cumulative_percent = ?, description = ?, status = 'DRAFT',
                        reporter_id = ?, reporter_name = ?, approver = NULL, submitted_at = NULL,
                        approved_at = NULL, reject_reason = NULL, updated_at = ?
                    WHERE tenant_id = ? AND id = ? AND status = 'REJECTED'
                    """, reported, cumulative.setScale(4, RoundingMode.HALF_UP),
                    PmSupport.trimToNull(request.description()), PmSupport.operatorId(),
                    PmSupport.operatorName(), now, tenantId, id);
            if (resubmitted == 0) {
                throw PmSupport.conflict("进度填报状态已变化，请刷新后重试");
            }
            audit(tenantId, "PM_WBS_PROGRESS_RESUBMIT", id, "项目 " + project.projectNo()
                    + " WBS 进度重新填报 " + period + " " + percentText(reported));
            return requireWbsReport(tenantId, id);
        }
        try {
            jdbc.update("""
                    INSERT INTO pm_wbs_progress_report (id, tenant_id, project_id, wbs_id, period_no,
                        reported_percent, cumulative_percent, description, status, reporter_id,
                        reporter_name, approver, submitted_at, approved_at, reject_reason,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, NULL, NULL, NULL, NULL, ?, ?)
                    """, id, tenantId, projectId, wbsId, period, reported,
                    cumulative.setScale(4, RoundingMode.HALF_UP),
                    PmSupport.trimToNull(request.description()), PmSupport.operatorId(),
                    PmSupport.operatorName(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("该 WBS 在 " + period + " 已填报进度，请勿重复填报");
        }
        audit(tenantId, "PM_WBS_PROGRESS_CREATE", id, "项目 " + project.projectNo()
                + " WBS 进度填报 " + period + " " + percentText(reported));
        return requireWbsReport(tenantId, id);
    }

    /**
     * 提交相关数据，入参依次为reportId 入参。
     *
     * @param reportId reportId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public WbsProgress submitWbsReport(String reportId) {
        String tenantId = PmSupport.requireTenant();
        WbsProgressRow row = requireWbsReportRow(tenantId, reportId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿进度填报可以提交，当前状态："
                    + PmSupport.progressReportStatusLabel(row.status()));
        }
        int updated = jdbc.update("""
                UPDATE pm_wbs_progress_report SET status = 'SUBMITTED', submitted_at = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()), tenantId,
                reportId);
        if (updated == 0) {
            throw PmSupport.conflict("进度填报状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_WBS_PROGRESS_SUBMIT", reportId,
                "WBS 进度填报提交 " + row.period());
        return requireWbsReport(tenantId, reportId);
    }

    /**
     * 审批通过相关数据，入参依次为reportId 入参、请求体。
     *
     * @param reportId reportId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WbsProgress approveWbsReport(String reportId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        WbsProgressRow row = requireWbsReportRow(tenantId, reportId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批进度填报可以审批，当前状态："
                    + PmSupport.progressReportStatusLabel(row.status()));
        }
        BigDecimal others = approvedPercent(tenantId, row.projectId(), row.wbsId(), reportId);
        BigDecimal cumulative = others.add(row.reportedPercent());
        if (cumulative.compareTo(BigDecimal.ONE) > 0) {
            throw PmSupport.conflict("WBS 累计进度将超过 100%，已批准 " + percentText(others)
                    + "，本次 " + percentText(row.reportedPercent()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_wbs_progress_report SET status = 'APPROVED', cumulative_percent = ?,
                    approver = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, cumulative.setScale(4, RoundingMode.HALF_UP), PmSupport.operatorId(), now, now,
                tenantId, reportId);
        if (updated == 0) {
            throw PmSupport.conflict("进度填报状态已变化，请刷新后重试");
        }
        WbsProgressRow approved = requireWbsReportRow(tenantId, reportId);
        publishWbsProgress(tenantId, approved);
        audit(tenantId, "PM_WBS_PROGRESS_APPROVE", reportId,
                "WBS 进度审批通过 " + approved.period() + "，累计 "
                        + percentText(approved.cumulativePercent()));
        return requireWbsReport(tenantId, reportId);
    }

    /**
     * 驳回相关数据，入参依次为reportId 入参、请求体。
     *
     * @param reportId reportId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public WbsProgress rejectWbsReport(String reportId, ActionRequest request) {
        String tenantId = PmSupport.requireTenant();
        WbsProgressRow row = requireWbsReportRow(tenantId, reportId);
        if (!"SUBMITTED".equals(row.status())) {
            throw PmSupport.conflict("只有待审批进度填报可以驳回，当前状态："
                    + PmSupport.progressReportStatusLabel(row.status()));
        }
        String reason = request == null ? null : PmSupport.trimToNull(request.reason());
        if (reason == null) {
            throw ApiException.badRequest("驳回原因不能为空");
        }
        int updated = jdbc.update("""
                UPDATE pm_wbs_progress_report SET status = 'REJECTED', reject_reason = ?,
                    approver = ?, approved_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'SUBMITTED'
                """, reason, PmSupport.operatorId(), Timestamp.from(Instant.now()),
                Timestamp.from(Instant.now()), tenantId, reportId);
        if (updated == 0) {
            throw PmSupport.conflict("进度填报状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_WBS_PROGRESS_REJECT", reportId, "WBS 进度填报驳回 " + row.period());
        return requireWbsReport(tenantId, reportId);
    }

    // ---------------------------------------------------------------- 形象进度

    /**
     * 处理相关数据，入参依次为项目标识、期间。
     *
     * @param projectId 项目标识
     *
     * @param period 期间
     *
     * @return 相关数据
     */
    public List<VisualProgress> visualProgress(String projectId, String period) {
        String tenantId = PmSupport.requireTenant();
        projectService.requireProject(tenantId, projectId);
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        String suffix = "";
        if (period != null && !period.isBlank()) {
            suffix = " AND period_no = ?";
            args.add(PmSupport.period(period, "计量期"));
        }
        return jdbc.query("SELECT id, tenant_id, project_id, period_no, milestone_id, node_name, planned_percent, "
                + "actual_percent, description, status, reporter_id, reporter_name, confirmed_by, confirmed_at, "
                + "created_at, updated_at FROM pm_visual_progress WHERE tenant_id = ? AND project_id = ?"
                        + suffix + " ORDER BY period_no DESC, node_name",
                PmConstructionRepository.VISUAL_PROGRESS_MAPPER, args.toArray()).stream()
                .map(this::toVisualProgress).toList();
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
    public VisualProgress createVisualProgress(String projectId, VisualProgressRequest request) {
        String tenantId = PmSupport.requireTenant();
        ProjectRow project = projectService.requireApprovedProject(tenantId, projectId);
        String period = PmSupport.period(request.period(), "计量期");
        String nodeName = PmSupport.requireText(request.nodeName(), "形象进度节点");
        String milestoneId = PmSupport.trimToNull(request.milestoneId());
        if (milestoneId != null) {
            Integer count = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM pm_milestone
                    WHERE tenant_id = ? AND project_id = ? AND id = ?
                    """, Integer.class, tenantId, projectId, milestoneId);
            if (count == null || count == 0) {
                throw ApiException.badRequest("里程碑不属于该项目：" + milestoneId);
            }
        }
        BigDecimal planned = PmSupport.ratio(request.plannedPercent(), "计划形象进度");
        BigDecimal actual = PmSupport.ratio(request.actualPercent(), "实际形象进度");
        String id = PmSupport.id("vpg");
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO pm_visual_progress (id, tenant_id, project_id, period_no,
                        milestone_id, node_name, planned_percent, actual_percent, description,
                        status, reporter_id, reporter_name, confirmed_by, confirmed_at,
                        created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?, NULL, NULL, ?, ?)
                    """, id, tenantId, projectId, period, milestoneId, nodeName, planned, actual,
                    PmSupport.trimToNull(request.description()), PmSupport.operatorId(),
                    PmSupport.operatorName(), now, now);
        } catch (DuplicateKeyException ex) {
            throw PmSupport.conflict("该形象进度节点在 " + period + " 已登记，请勿重复登记");
        }
        audit(tenantId, "PM_VISUAL_PROGRESS_CREATE", id,
                "项目 " + project.projectNo() + " 形象进度 " + nodeName);
        return requireVisualProgress(tenantId, id);
    }

    /**
     * 确认相关数据，入参依次为progressId 入参。
     *
     * @param progressId progressId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public VisualProgress confirmVisualProgress(String progressId) {
        String tenantId = PmSupport.requireTenant();
        VisualProgressRow row = requireVisualProgressRow(tenantId, progressId);
        if (!"DRAFT".equals(row.status())) {
            throw PmSupport.conflict("只有草稿形象进度可以确认，当前状态："
                    + PmSupport.visualProgressStatusLabel(row.status()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE pm_visual_progress SET status = 'CONFIRMED', confirmed_by = ?,
                    confirmed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND status = 'DRAFT'
                """, PmSupport.operatorId(), now, now, tenantId, progressId);
        if (updated == 0) {
            throw PmSupport.conflict("形象进度状态已变化，请刷新后重试");
        }
        audit(tenantId, "PM_VISUAL_PROGRESS_CONFIRM", progressId,
                "形象进度确认 " + row.nodeName());
        return requireVisualProgress(tenantId, progressId);
    }

    // ---------------------------------------------------------------- 进度汇总

    /** 项目 WBS 形象进度：按叶子节点权重加权已批准累计进度，返回 0-1 小数。 */
    BigDecimal wbsProgress(String tenantId, String projectId) {
        List<Map<String, Object>> leaves = jdbc.queryForList("""
                SELECT w.id, w.weight,
                       COALESCE((SELECT r.cumulative_percent FROM pm_wbs_progress_report r
                                 WHERE r.tenant_id = w.tenant_id AND r.project_id = w.project_id
                                   AND r.wbs_id = w.id AND r.status = 'APPROVED'
                                 ORDER BY r.period_no DESC, r.approved_at DESC LIMIT 1), 0)
                           AS cumulative_percent
                FROM pm_wbs_node w
                WHERE w.tenant_id = ? AND w.project_id = ?
                  AND NOT EXISTS (SELECT 1 FROM pm_wbs_node c
                                  WHERE c.tenant_id = w.tenant_id AND c.parent_id = w.id)
                """, tenantId, projectId);
        BigDecimal weighted = BigDecimal.ZERO;
        BigDecimal totalWeight = BigDecimal.ZERO;
        for (Map<String, Object> leaf : leaves) {
            BigDecimal weight = decimal(leaf.get("weight"));
            BigDecimal progress = decimal(leaf.get("cumulative_percent"));
            weighted = weighted.add(weight.multiply(progress));
            totalWeight = totalWeight.add(weight);
        }
        if (totalWeight.signum() <= 0) {
            return BigDecimal.ZERO.setScale(4, RoundingMode.HALF_UP);
        }
        return weighted.divide(totalWeight, 4, RoundingMode.HALF_UP);
    }

    /** 形象进度：取最新已确认计量期的节点实际进度平均值，返回 0-1 小数。 */
    BigDecimal visualProgressPercent(String tenantId, String projectId) {
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(AVG(actual_percent), 0) FROM pm_visual_progress
                WHERE tenant_id = ? AND project_id = ? AND status = 'CONFIRMED'
                  AND period_no = (SELECT MAX(period_no) FROM pm_visual_progress
                                   WHERE tenant_id = ? AND project_id = ? AND status = 'CONFIRMED')
                """, BigDecimal.class, tenantId, projectId, tenantId, projectId);
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    // ---------------------------------------------------------------- 内部方法

    private WbsRow requireWbs(String tenantId, String projectId, String wbsId) {
        return jdbc.query("""
                        SELECT id, tenant_id, project_id, parent_id, code, name, wbs_level, sort_order, weight,
                               description, created_at, updated_at FROM pm_wbs_node
                        WHERE tenant_id = ? AND project_id = ? AND id = ?
                        """, PmRepository.WBS_MAPPER, tenantId, projectId, wbsId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.badRequest("WBS 节点不属于该项目：" + wbsId));
    }

    private BigDecimal approvedPercent(String tenantId, String projectId, String wbsId,
                                       String excludeId) {
        String suffix = excludeId == null ? "" : " AND id <> ?";
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        args.add(projectId);
        args.add(wbsId);
        if (excludeId != null) {
            args.add(excludeId);
        }
        BigDecimal value = jdbc.queryForObject("""
                SELECT COALESCE(SUM(reported_percent), 0) FROM pm_wbs_progress_report
                WHERE tenant_id = ? AND project_id = ? AND wbs_id = ? AND status = 'APPROVED'
                """ + suffix, BigDecimal.class, args.toArray());
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    private WbsProgressRow requireWbsReportRow(String tenantId, String reportId) {
        return jdbc.query("""
                        SELECT r.*, w.code AS wbs_code, w.name AS wbs_name
                        FROM pm_wbs_progress_report r
                        LEFT JOIN pm_wbs_node w
                          ON w.tenant_id = r.tenant_id AND w.id = r.wbs_id
                        WHERE r.tenant_id = ? AND r.id = ?
                        """, PmConstructionRepository.WBS_PROGRESS_MAPPER, tenantId, reportId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("进度填报不存在：" + reportId));
    }

    private WbsProgress requireWbsReport(String tenantId, String reportId) {
        return toWbsProgress(requireWbsReportRow(tenantId, reportId));
    }

    private VisualProgressRow requireVisualProgressRow(String tenantId, String progressId) {
        return jdbc.query("SELECT id, tenant_id, project_id, period_no, milestone_id, node_name, planned_percent, "
                + "actual_percent, description, status, reporter_id, reporter_name, confirmed_by, confirmed_at, "
                + "created_at, updated_at FROM pm_visual_progress WHERE tenant_id = ? AND id = ?",
                        PmConstructionRepository.VISUAL_PROGRESS_MAPPER, tenantId, progressId)
                .stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("形象进度不存在：" + progressId));
    }

    private VisualProgress requireVisualProgress(String tenantId, String progressId) {
        return toVisualProgress(requireVisualProgressRow(tenantId, progressId));
    }

    private void publishWbsProgress(String tenantId, WbsProgressRow row) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("projectId", row.projectId());
        payload.put("tenantId", tenantId);
        payload.put("wbsId", row.wbsId());
        payload.put("wbsCode", row.wbsCode());
        payload.put("period", row.period());
        payload.put("reportedPercent", row.reportedPercent());
        payload.put("cumulativePercent", row.cumulativePercent());
        payload.put("approvedBy", row.approver());
        payload.put("approvedAt", PmSupport.iso(row.approvedAt()));
        eventPublisher.publish(PmTopics.WBS_PROGRESS_APPROVED, PmTopics.WBS_PROGRESS_APPROVED,
                payload);
    }

    private WbsProgress toWbsProgress(WbsProgressRow row) {
        return new WbsProgress(row.id(), row.projectId(), row.wbsId(), row.wbsCode(),
                row.wbsName(), row.period(), row.reportedPercent(), row.cumulativePercent(),
                row.description(), row.status(),
                PmSupport.progressReportStatusLabel(row.status()), row.reporterId(),
                row.reporterName(), row.approver(), PmSupport.iso(row.submittedAt()),
                PmSupport.iso(row.approvedAt()), row.rejectReason(),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private VisualProgress toVisualProgress(VisualProgressRow row) {
        return new VisualProgress(row.id(), row.projectId(), row.period(), row.milestoneId(),
                row.nodeName(), row.plannedPercent(), row.actualPercent(), row.description(),
                row.status(), PmSupport.visualProgressStatusLabel(row.status()),
                row.reporterName(), row.confirmedBy(), PmSupport.iso(row.confirmedAt()),
                PmSupport.iso(row.createdAt()), PmSupport.iso(row.updatedAt()));
    }

    private static BigDecimal decimal(Object value) {
        if (value == null) {
            return BigDecimal.ZERO;
        }
        return new BigDecimal(String.valueOf(value));
    }

    private static String percentText(BigDecimal ratio) {
        return PmSupport.ratio(ratio, "比例").multiply(new BigDecimal("100"))
                .stripTrailingZeros().toPlainString() + "%";
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "pm_progress",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

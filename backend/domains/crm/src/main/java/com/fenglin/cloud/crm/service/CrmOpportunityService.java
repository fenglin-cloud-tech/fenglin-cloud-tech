package com.fenglin.cloud.crm.service;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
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
import com.fenglin.cloud.crm.dao.CrmRepository;
import com.fenglin.cloud.crm.dao.CrmRepository.AccountRow;
import com.fenglin.cloud.crm.dao.CrmRepository.OpportunityRow;
import com.fenglin.cloud.crm.dto.CrmDtos.LoseRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Opportunity;
import com.fenglin.cloud.crm.dto.CrmDtos.OpportunityPage;
import com.fenglin.cloud.crm.dto.CrmDtos.OpportunityRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.Pipeline;
import com.fenglin.cloud.crm.dto.CrmDtos.PipelineStage;
import com.fenglin.cloud.crm.dto.CrmDtos.StageRequest;
import com.fenglin.cloud.crm.dto.CrmDtos.WinRequest;
import com.fenglin.cloud.crm.event.CrmTopics;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 商机管理：阶段（资格/方案/谈判/赢单/输单）、金额、概率与预测金额、赢输原因、竞争对手。
 *
 * <p>状态机：{@code QUALIFICATION → SOLUTION → NEGOTIATION} 逐级推进；
 * 赢单只能从 {@code NEGOTIATION} 进入且必须记录赢单原因，输单可从任一进行中阶段进入并必须记录输单原因。
 * 赢单发布 {@code fl.crm.opportunity.won.v1}；重复赢单返回 409，不重复投递事件。</p>
 */
@Service
public class CrmOpportunityService {

    private final JdbcTemplate jdbc;
    private final CrmAccountService accountService;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public CrmOpportunityService(JdbcTemplate jdbc, CrmAccountService accountService,
                                 DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.jdbc = jdbc;
        this.accountService = accountService;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 查询

    public OpportunityPage opportunities(String keyword, String stage, String accountId,
                                         String ownerId, String page, String size) {
        String tenantId = CrmSupport.requireTenant();
        int currentPage = CrmSupport.page(page);
        int pageSize = CrmSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(opportunity_no) LIKE ? OR LOWER(name) LIKE ?"
                    + " OR LOWER(account_name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (stage != null && !stage.isBlank()) {
            where.append(" AND stage = ?");
            args.add(stage.trim().toUpperCase());
        }
        if (accountId != null && !accountId.isBlank()) {
            where.append(" AND account_id = ?");
            args.add(accountId.trim());
        }
        if (ownerId != null && !ownerId.isBlank()) {
            where.append(" AND owner_id = ?");
            args.add(ownerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM crm_opportunity" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<Opportunity> items = jdbc.query("SELECT id, tenant_id, opportunity_no, name, account_id, account_name, "
                + "lead_id, stage, amount, probability, forecast_amount, currency, expected_close_date, owner_id, "
                + "owner_name, competitor, win_reason, loss_reason, closed_at, remark, created_by, created_at, "
                + "updated_at FROM crm_opportunity" + where
                        + " ORDER BY opportunity_no DESC LIMIT ? OFFSET ?",
                CrmRepository.OPPORTUNITY_MAPPER, pageArgs.toArray()).stream()
                .map(this::toOpportunity).toList();
        return new OpportunityPage(items, total == null ? 0 : total, currentPage, pageSize,
                stageCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为opportunityId 入参。
     *
     * @param opportunityId opportunityId 入参
     *
     * @return 明细
     */
    public Opportunity detail(String opportunityId) {
        String tenantId = CrmSupport.requireTenant();
        return toOpportunity(requireOpportunity(tenantId, opportunityId));
    }

    /**
     * 商机漏斗：按阶段汇总数量、金额与预测金额；total 口径只统计进行中商机。
     */
    public Pipeline pipeline(String ownerId) {
        String tenantId = CrmSupport.requireTenant();
        Map<String, PipelineStage> stages = new LinkedHashMap<>();
        for (String stage : List.of("QUALIFICATION", "SOLUTION", "NEGOTIATION", "WON", "LOST")) {
            stages.put(stage, new PipelineStage(stage, CrmSupport.opportunityStageLabel(stage), 0,
                    CrmSupport.ZERO_AMOUNT, CrmSupport.ZERO_AMOUNT));
        }
        String ownerFilter = ownerId == null || ownerId.isBlank() ? "" : " AND owner_id = ?";
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (!ownerFilter.isEmpty()) {
            args.add(ownerId.trim());
        }
        BigDecimal totalAmount = CrmSupport.ZERO_AMOUNT;
        BigDecimal totalForecast = CrmSupport.ZERO_AMOUNT;
        int openCount = 0;
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT stage, COUNT(*) AS total, COALESCE(SUM(amount), 0) AS amount,
                       COALESCE(SUM(forecast_amount), 0) AS forecast
                FROM crm_opportunity WHERE tenant_id = ?""" + ownerFilter + " GROUP BY stage",
                args.toArray());
        for (Map<String, Object> row : rows) {
            String stage = String.valueOf(row.get("stage"));
            int count = ((Number) row.get("total")).intValue();
            BigDecimal amount = CrmSupport.amount((BigDecimal) row.get("amount"));
            BigDecimal forecast = CrmSupport.amount((BigDecimal) row.get("forecast"));
            stages.put(stage, new PipelineStage(stage, CrmSupport.opportunityStageLabel(stage),
                    count, amount, forecast));
            if (!"WON".equals(stage) && !"LOST".equals(stage)) {
                totalAmount = totalAmount.add(amount);
                totalForecast = totalForecast.add(forecast);
                openCount += count;
            }
        }
        return new Pipeline(totalAmount, totalForecast, openCount, List.copyOf(stages.values()));
    }

    // ---------------------------------------------------------------- 建档与维护

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Opportunity create(OpportunityRequest request) {
        String tenantId = CrmSupport.requireTenant();
        AccountRow account = accountService.requireAccount(tenantId, request.accountId());
        String name = CrmSupport.requireText(request.name(), "商机名称");
        String leadId = CrmSupport.trimToNull(request.leadId());
        if (leadId != null) {
            requireLead(tenantId, leadId);
        }
        BigDecimal amount = CrmSupport.amount(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("商机金额不能为负数");
        }
        int probability = CrmSupport.probability(request.probability(),
                CrmSupport.defaultProbability("QUALIFICATION"), "赢率");
        String id = CrmSupport.id("opp");
        String opportunityNo = nextOpportunityNo(tenantId);
        Timestamp now = Timestamp.from(Instant.now());
        try {
            jdbc.update("""
                    INSERT INTO crm_opportunity (id, tenant_id, opportunity_no, name, account_id,
                        account_name, lead_id, stage, amount, probability, forecast_amount, currency,
                        expected_close_date, owner_id, owner_name, competitor, win_reason,
                        loss_reason, closed_at, remark, created_by, created_at, updated_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'QUALIFICATION', ?, ?, ?, ?, ?, ?, ?, ?, NULL, NULL,
                        NULL, ?, ?, ?, ?)
                    """, id, tenantId, opportunityNo, name, account.id(), account.name(), leadId,
                    amount, probability, CrmSupport.forecast(amount, probability),
                    CrmSupport.CURRENCY,
                    CrmSupport.date(request.expectedCloseDate(), "预计成交日期", null),
                    defaultIfBlank(request.ownerId(), CrmSupport.operatorId()),
                    defaultIfBlank(request.ownerName(), CrmSupport.operatorName()),
                    CrmSupport.trimToNull(request.competitor()),
                    CrmSupport.trimToNull(request.remark()), CrmSupport.operatorId(), now, now);
        } catch (DuplicateKeyException ex) {
            throw CrmSupport.conflict("商机编号已存在：" + opportunityNo);
        }
        audit(tenantId, "CRM_OPPORTUNITY_CREATE", id, "新建商机 " + opportunityNo + " " + name);
        return toOpportunity(requireOpportunity(tenantId, id));
    }

    /**
     * 更新相关数据，入参依次为opportunityId 入参、请求体。
     *
     * @param opportunityId opportunityId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public Opportunity update(String opportunityId, OpportunityRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OpportunityRow row = requireOpportunity(tenantId, opportunityId);
        requireOpen(row, "修改商机");
        AccountRow account = request.accountId() == null || request.accountId().isBlank()
                ? null : accountService.requireAccount(tenantId, request.accountId());
        String name = request.name() == null || request.name().isBlank() ? row.name()
                : request.name().trim();
        BigDecimal amount = request.amount() == null ? row.amount()
                : CrmSupport.amount(request.amount());
        if (amount.signum() < 0) {
            throw ApiException.badRequest("商机金额不能为负数");
        }
        int probability = request.probability() == null ? row.probability()
                : CrmSupport.probability(request.probability(), row.probability(), "赢率");
        jdbc.update("""
                UPDATE crm_opportunity SET name = ?, account_id = ?, account_name = ?, amount = ?,
                    probability = ?, forecast_amount = ?, expected_close_date = ?, owner_id = ?,
                    owner_name = ?, competitor = ?, remark = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ?
                """, name, account == null ? row.accountId() : account.id(),
                account == null ? row.accountName() : account.name(), amount, probability,
                CrmSupport.forecast(amount, probability),
                request.expectedCloseDate() == null ? row.expectedCloseDate()
                        : CrmSupport.date(request.expectedCloseDate(), "预计成交日期",
                        row.expectedCloseDate()),
                request.ownerId() == null ? row.ownerId()
                        : CrmSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? row.ownerName()
                        : CrmSupport.trimToNull(request.ownerName()),
                request.competitor() == null ? row.competitor()
                        : CrmSupport.trimToNull(request.competitor()),
                request.remark() == null ? row.remark() : CrmSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, opportunityId);
        audit(tenantId, "CRM_OPPORTUNITY_UPDATE", opportunityId, "修改商机 " + row.opportunityNo());
        return toOpportunity(requireOpportunity(tenantId, opportunityId));
    }

    // ---------------------------------------------------------------- 阶段状态机

    /**
     * 逐级推进阶段：资格 → 方案 → 谈判；终态必须通过 win / lose 接口并记录原因。
     */
    @Transactional
    public Opportunity advance(String opportunityId, StageRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OpportunityRow row = requireOpportunity(tenantId, opportunityId);
        String target = CrmSupport.enumValue(request == null ? null : request.stage(),
                CrmSupport.OPPORTUNITY_STAGES, "目标阶段", null);
        if ("WON".equals(target) || "LOST".equals(target)) {
            throw ApiException.badRequest("赢单/输单请调用 win / lose 接口并记录原因");
        }
        String next = switch (row.stage()) {
            case "QUALIFICATION" -> "SOLUTION";
            case "SOLUTION" -> "NEGOTIATION";
            case "NEGOTIATION" -> null;
            default -> null;
        };
        if (next == null || !next.equals(target)) {
            throw CrmSupport.conflict("商机阶段不允许从 "
                    + CrmSupport.opportunityStageLabel(row.stage()) + " 推进到 "
                    + CrmSupport.opportunityStageLabel(target));
        }
        int probability = CrmSupport.defaultProbability(target);
        int updated = jdbc.update("""
                UPDATE crm_opportunity SET stage = ?, probability = ?, forecast_amount = ?,
                    updated_at = ?
                WHERE tenant_id = ? AND id = ? AND stage = ?
                """, target, probability, CrmSupport.forecast(row.amount(), probability),
                Timestamp.from(Instant.now()), tenantId, opportunityId, row.stage());
        if (updated == 0) {
            throw CrmSupport.conflict("商机阶段已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_OPPORTUNITY_ADVANCE", opportunityId,
                "商机 " + row.opportunityNo() + " 阶段推进至 "
                        + CrmSupport.opportunityStageLabel(target));
        return toOpportunity(requireOpportunity(tenantId, opportunityId));
    }

    /**
     * 赢单：仅谈判阶段可以赢单，必须记录赢单原因；发布 {@code fl.crm.opportunity.won.v1}。
     */
    @Transactional
    public Opportunity win(String opportunityId, WinRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OpportunityRow row = requireOpportunity(tenantId, opportunityId);
        if (!"NEGOTIATION".equals(row.stage())) {
            throw CrmSupport.conflict("只有商务谈判阶段的商机可以赢单，当前阶段："
                    + CrmSupport.opportunityStageLabel(row.stage()));
        }
        String winReason = CrmSupport.requireText(request == null ? null : request.winReason(),
                "赢单原因");
        String competitor = request == null ? null : CrmSupport.trimToNull(request.competitor());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_opportunity SET stage = 'WON', probability = 100, forecast_amount = amount,
                    win_reason = ?, loss_reason = NULL, competitor = COALESCE(?, competitor),
                    closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND stage = 'NEGOTIATION'
                """, winReason, competitor, now, now, tenantId, opportunityId);
        if (updated == 0) {
            throw CrmSupport.conflict("商机阶段已变化，请刷新后重试");
        }
        OpportunityRow won = requireOpportunity(tenantId, opportunityId);
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("opportunityId", won.id());
        payload.put("opportunityNo", won.opportunityNo());
        payload.put("name", won.name());
        payload.put("accountId", won.accountId());
        payload.put("accountName", won.accountName());
        payload.put("tenantId", tenantId);
        payload.put("amount", CrmSupport.amount(won.amount()));
        payload.put("currency", won.currency());
        payload.put("probability", 100);
        payload.put("forecastAmount", CrmSupport.amount(won.amount()));
        payload.put("winReason", won.winReason());
        payload.put("competitor", won.competitor());
        payload.put("ownerName", won.ownerName());
        payload.put("wonBy", CrmSupport.operatorId());
        payload.put("wonAt", CrmSupport.iso(won.closedAt()));
        eventPublisher.publish(CrmTopics.OPPORTUNITY_WON, CrmTopics.OPPORTUNITY_WON, payload);
        audit(tenantId, "CRM_OPPORTUNITY_WIN", opportunityId,
                "商机赢单 " + won.opportunityNo() + "，原因：" + winReason);
        return toOpportunity(won);
    }

    /**
     * 输单：任一进行中阶段均可输单，必须记录输单原因。
     */
    @Transactional
    public Opportunity lose(String opportunityId, LoseRequest request) {
        String tenantId = CrmSupport.requireTenant();
        OpportunityRow row = requireOpportunity(tenantId, opportunityId);
        requireOpen(row, "输单");
        String lossReason = CrmSupport.requireText(request == null ? null : request.lossReason(),
                "输单原因");
        String competitor = request == null ? null : CrmSupport.trimToNull(request.competitor());
        Timestamp now = Timestamp.from(Instant.now());
        int updated = jdbc.update("""
                UPDATE crm_opportunity SET stage = 'LOST', probability = 0, forecast_amount = 0,
                    loss_reason = ?, win_reason = NULL, competitor = COALESCE(?, competitor),
                    closed_at = ?, updated_at = ?
                WHERE tenant_id = ? AND id = ? AND stage = ?
                """, lossReason, competitor, now, now, tenantId, opportunityId, row.stage());
        if (updated == 0) {
            throw CrmSupport.conflict("商机阶段已变化，请刷新后重试");
        }
        audit(tenantId, "CRM_OPPORTUNITY_LOSE", opportunityId,
                "商机输单 " + row.opportunityNo() + "，原因：" + lossReason);
        return toOpportunity(requireOpportunity(tenantId, opportunityId));
    }

    // ---------------------------------------------------------------- 内部方法

    OpportunityRow requireOpportunity(String tenantId, String opportunityId) {
        if (CrmSupport.trimToNull(opportunityId) == null) {
            throw ApiException.badRequest("商机 ID 不能为空");
        }
        return jdbc.query("SELECT id, tenant_id, opportunity_no, name, account_id, account_name, lead_id, stage, "
                + "amount, probability, forecast_amount, currency, expected_close_date, owner_id, owner_name, "
                + "competitor, win_reason, loss_reason, closed_at, remark, created_by, created_at, "
                + "updated_at FROM crm_opportunity WHERE tenant_id = ? AND id = ?",
                        CrmRepository.OPPORTUNITY_MAPPER, tenantId, opportunityId).stream()
                .findFirst()
                .orElseThrow(() -> ApiException.notFound("商机不存在：" + opportunityId));
    }

    private void requireLead(String tenantId, String leadId) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_lead WHERE tenant_id = ? AND id = ?", Integer.class,
                tenantId, leadId);
        if (count == null || count == 0) {
            throw ApiException.notFound("线索不存在：" + leadId);
        }
    }

    private void requireOpen(OpportunityRow row, String action) {
        if ("WON".equals(row.stage()) || "LOST".equals(row.stage())) {
            throw CrmSupport.conflict("商机已关闭（"
                    + CrmSupport.opportunityStageLabel(row.stage()) + "），不允许" + action);
        }
    }

    private String nextOpportunityNo(String tenantId) {
        Integer total = jdbc.queryForObject(
                "SELECT COUNT(*) FROM crm_opportunity WHERE tenant_id = ?", Integer.class, tenantId);
        int sequence = (total == null ? 0 : total) + 1;
        int year = LocalDate.now().getYear();
        String candidate = "OPP-" + year + "-" + String.format("%04d", sequence);
        int guard = 0;
        while (existsOpportunityNo(tenantId, candidate) && guard++ < 500) {
            sequence++;
            candidate = "OPP-" + year + "-" + String.format("%04d", sequence);
        }
        return candidate;
    }

    private boolean existsOpportunityNo(String tenantId, String opportunityNo) {
        Integer count = jdbc.queryForObject("SELECT COUNT(*) FROM crm_opportunity"
                + " WHERE tenant_id = ? AND opportunity_no = ?", Integer.class, tenantId,
                opportunityNo);
        return count != null && count > 0;
    }

    private Map<String, Integer> stageCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String stage : List.of("QUALIFICATION", "SOLUTION", "NEGOTIATION", "WON", "LOST")) {
            counts.put(stage, 0);
        }
        jdbc.query("SELECT stage, COUNT(*) total FROM crm_opportunity WHERE tenant_id = ?"
                + " GROUP BY stage", rs -> {
                    counts.put(rs.getString("stage"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    Opportunity toOpportunity(OpportunityRow row) {
        return new Opportunity(row.id(), row.opportunityNo(), row.name(), row.accountId(),
                row.accountName(), row.leadId(), row.stage(),
                CrmSupport.opportunityStageLabel(row.stage()), CrmSupport.amount(row.amount()),
                row.probability(), CrmSupport.amount(row.forecastAmount()), row.currency(),
                CrmSupport.dateText(row.expectedCloseDate()), row.ownerId(), row.ownerName(),
                row.competitor(), row.winReason(), row.lossReason(),
                CrmSupport.iso(row.closedAt()), row.remark(), CrmSupport.iso(row.createdAt()),
                CrmSupport.iso(row.updatedAt()));
    }

    private static String defaultIfBlank(String value, String fallback) {
        String trimmed = CrmSupport.trimToNull(value);
        return trimmed == null ? fallback : trimmed;
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "crm_opportunity",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

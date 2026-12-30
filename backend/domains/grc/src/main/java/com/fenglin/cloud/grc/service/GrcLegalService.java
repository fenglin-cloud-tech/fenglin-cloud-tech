package com.fenglin.cloud.grc.service;

import java.math.BigDecimal;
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
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CaseStage;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CaseStageRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CloseCaseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.ConsultationAnswerRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.CreateLegalCaseRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.IpAsset;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.IpAssetRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawFirm;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawFirmRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.Lawyer;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LawyerRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCase;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCaseDetail;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalCasePage;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalConsultation;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalConsultationRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalFee;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalFeeRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalOverview;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalOverviewTotals;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRecovery;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRecoveryRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRisk;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRiskRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalRiskStatusRequest;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalStageCount;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.LegalTypeCount;
import com.fenglin.cloud.grc.dto.GrcLegalAuditDtos.UpdateLegalCaseRequest;
import com.fenglin.cloud.grc.event.GrcTopics;

/**
 * 法务与诉讼（GRC-02）：案件登记与阶段（立案/审理/判决/执行/关闭）、外聘律所与律师、
 * 法律咨询工单、知识产权台账、法律风险台账、案件费用与回款。
 * 案件关闭写入案件阶段留痕并发布 {@code fl.grc.legal.case.closed.v1}。
 */
@Service
public class GrcLegalService {

    private static final String CASE_COLUMNS = """
            c.id, c.case_no, c.title, c.case_type, c.stage, c.court, c.cause, c.opposing_party,
            c.claim_amount, c.currency, c.department_id, c.department_name, c.owner_id,
            c.owner_name, c.law_firm_id, c.law_firm_name, c.lawyer_id, c.lawyer_name,
            c.filing_date, c.judgment_date, c.enforcement_date, c.closed_at, c.result, c.remark,
            c.created_at, c.updated_at,
            (SELECT COALESCE(SUM(f.amount), 0) FROM grc_legal_fee f
              WHERE f.tenant_id = c.tenant_id AND f.case_id = c.id) AS fee_total,
            (SELECT COALESCE(SUM(f.amount), 0) FROM grc_legal_fee f
              WHERE f.tenant_id = c.tenant_id AND f.case_id = c.id AND f.status = 'PAID')
              AS paid_fee_total,
            (SELECT COALESCE(SUM(r.amount), 0) FROM grc_legal_recovery r
              WHERE r.tenant_id = c.tenant_id AND r.case_id = c.id) AS recovery_total
            FROM grc_legal_case c
            """;

    private static final Set<String> CLOSABLE_STAGES = Set.of("JUDGMENT", "ENFORCEMENT");

    private final JdbcTemplate jdbc;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public GrcLegalService(JdbcTemplate jdbc, DomainEventPublisher eventPublisher,
                           AuditClient auditClient) {
        this.jdbc = jdbc;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    // ---------------------------------------------------------------- 案件

    public LegalCasePage cases(String keyword, String caseType, String stage, String ownerId,
                               String page, String size) {
        String tenantId = GrcSupport.requireTenant();
        int currentPage = GrcSupport.page(page);
        int pageSize = GrcSupport.size(size);
        StringBuilder where = new StringBuilder(" WHERE c.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(c.case_no) LIKE ? OR LOWER(c.title) LIKE ?"
                    + " OR LOWER(c.opposing_party) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (caseType != null && !caseType.isBlank()) {
            where.append(" AND c.case_type = ?");
            args.add(GrcSupport.enumValue(caseType, GrcLegalAuditSupport.CASE_TYPES, "案件类型",
                    "LITIGATION"));
        }
        if (stage != null && !stage.isBlank()) {
            where.append(" AND c.stage = ?");
            args.add(GrcSupport.enumValue(stage, Set.copyOf(GrcLegalAuditSupport.CASE_STAGES),
                    "案件阶段", "FILED"));
        }
        if (ownerId != null && !ownerId.isBlank()) {
            where.append(" AND c.owner_id = ?");
            args.add(ownerId.trim());
        }
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM grc_legal_case c" + where,
                Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageSize);
        pageArgs.add((currentPage - 1) * pageSize);
        List<LegalCase> items = jdbc.query("SELECT " + CASE_COLUMNS + where
                                + " ORDER BY c.case_no DESC LIMIT ? OFFSET ?",
                        this::mapCase, pageArgs.toArray());
        return new LegalCasePage(items, total == null ? 0 : total, currentPage, pageSize,
                stageCounts(tenantId));
    }

    /**
     * 处理明细，入参依次为caseId 入参。
     *
     * @param caseId caseId 入参
     *
     * @return 明细
     */
    public LegalCaseDetail detail(String caseId) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase legalCase = requireCase(tenantId, caseId);
        return new LegalCaseDetail(legalCase, stages(tenantId, caseId), fees(tenantId, caseId),
                recoveries(tenantId, caseId));
    }

    /**
     * 处理相关数据。
     *
     * @return 相关数据
     */
    public LegalOverview overview() {
        String tenantId = GrcSupport.requireTenant();
        int caseCount = count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = ?", tenantId);
        int openCount = count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = ?"
                + " AND stage <> 'CLOSED'", tenantId);
        int closedCount = count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = ?"
                + " AND stage = 'CLOSED'", tenantId);
        BigDecimal claim = amount("SELECT COALESCE(SUM(claim_amount), 0) FROM grc_legal_case"
                + " WHERE tenant_id = ?", tenantId);
        BigDecimal fee = amount("SELECT COALESCE(SUM(amount), 0) FROM grc_legal_fee"
                + " WHERE tenant_id = ?", tenantId);
        BigDecimal paidFee = amount("SELECT COALESCE(SUM(amount), 0) FROM grc_legal_fee"
                + " WHERE tenant_id = ? AND status = 'PAID'", tenantId);
        BigDecimal recovery = amount("SELECT COALESCE(SUM(amount), 0) FROM grc_legal_recovery"
                + " WHERE tenant_id = ?", tenantId);
        int highRisk = count("SELECT COUNT(*) FROM grc_legal_risk WHERE tenant_id = ?"
                + " AND level = 'HIGH' AND status <> 'CLOSED'", tenantId);
        int openConsultation = count("SELECT COUNT(*) FROM grc_legal_consultation"
                + " WHERE tenant_id = ? AND status = 'OPEN'", tenantId);
        int expiringIp = count("SELECT COUNT(*) FROM grc_legal_ip_asset WHERE tenant_id = ?"
                + " AND status = 'EXPIRING'", tenantId);
        LegalOverviewTotals totals = new LegalOverviewTotals(caseCount, openCount, closedCount,
                claim, fee, paidFee, recovery, highRisk, openConsultation, expiringIp);

        List<LegalStageCount> byStage = new ArrayList<>();
        for (String stage : GrcLegalAuditSupport.CASE_STAGES) {
            byStage.add(new LegalStageCount(stage, GrcLegalAuditSupport.caseStageLabel(stage),
                    count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = ? AND stage = ?",
                            tenantId, stage)));
        }
        List<LegalTypeCount> byType = jdbc.query("""
                        SELECT case_type, COUNT(*) AS total, COALESCE(SUM(claim_amount), 0) AS claim
                        FROM grc_legal_case WHERE tenant_id = ?
                        GROUP BY case_type ORDER BY total DESC, case_type
                        """,
                (rs, index) -> new LegalTypeCount(rs.getString("case_type"),
                        GrcLegalAuditSupport.caseTypeLabel(rs.getString("case_type")),
                        rs.getInt("total"), rs.getBigDecimal("claim")), tenantId);
        List<LegalRisk> highRisks = risks(null, "HIGH", null).stream().limit(5).toList();
        return new LegalOverview(totals, byStage, byType, highRisks);
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalCase createCase(CreateLegalCaseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String title = GrcSupport.requireText(request.title(), "案件标题");
        String caseType = GrcSupport.enumValue(request.caseType(),
                GrcLegalAuditSupport.CASE_TYPES, "案件类型", "LITIGATION");
        BigDecimal claimAmount = GrcSupport.money(request.claimAmount());
        if (claimAmount.signum() < 0) {
            throw ApiException.badRequest("涉案金额不能为负数");
        }
        String currency = GrcSupport.currency(request.currency());
        LocalDate filingDate = GrcSupport.date(request.filingDate(), "立案日期", LocalDate.now());
        String lawFirmId = GrcSupport.trimToNull(request.lawFirmId());
        String lawyerId = GrcSupport.trimToNull(request.lawyerId());
        String lawFirmName = null;
        String lawyerName = null;
        if (lawyerId != null) {
            Lawyer lawyer = requireLawyer(tenantId, lawyerId);
            lawyerName = lawyer.name();
            lawFirmId = lawFirmId == null ? lawyer.firmId() : lawFirmId;
        }
        if (lawFirmId != null) {
            lawFirmName = requireLawFirm(tenantId, lawFirmId).name();
        }
        String requestedNo = GrcSupport.trimToNull(request.caseNo());
        String caseNo = requestedNo == null ? nextNo(tenantId, "grc_legal_case", "case_no",
                "LGL-", filingDate.getYear(), 4) : requestedNo;
        if (count("SELECT COUNT(*) FROM grc_legal_case WHERE tenant_id = ? AND case_no = ?",
                tenantId, caseNo) > 0) {
            throw GrcSupport.conflict("案件编号已存在：" + caseNo);
        }
        String id = GrcSupport.id("lcs");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_case (id, tenant_id, case_no, title, case_type, stage,
                            court, cause, opposing_party, claim_amount, currency, department_id,
                            department_name, owner_id, owner_name, law_firm_id, law_firm_name,
                            lawyer_id, lawyer_name, filing_date, judgment_date, enforcement_date,
                            closed_at, result, remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, 'FILED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                            NULL, NULL, NULL, NULL, ?, ?, ?)
                        """,
                id, tenantId, caseNo, title, caseType,
                GrcSupport.trimToNull(request.court()), GrcSupport.trimToNull(request.cause()),
                GrcSupport.trimToNull(request.opposingParty()), claimAmount, currency,
                GrcSupport.trimToNull(request.departmentId()),
                GrcSupport.trimToNull(request.departmentName()),
                defaultOwnerId(request.ownerId()), defaultOwnerName(request.ownerName()),
                lawFirmId, lawFirmName, lawyerId, lawyerName, filingDate,
                GrcSupport.trimToNull(request.remark()), now, now);
        insertStage(tenantId, id, "FILED", now, "完成立案登记");
        audit(tenantId, "GRC_LEGAL_CASE_CREATE", id, "登记案件 " + caseNo + " " + title);
        return requireCase(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalCase updateCase(String caseId, UpdateLegalCaseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase current = requireCase(tenantId, caseId);
        if ("CLOSED".equals(current.stage())) {
            throw GrcSupport.conflict("已关闭的案件不允许修改");
        }
        BigDecimal claimAmount = request.claimAmount() == null ? current.claimAmount()
                : GrcSupport.money(request.claimAmount());
        if (claimAmount.signum() < 0) {
            throw ApiException.badRequest("涉案金额不能为负数");
        }
        String lawFirmId = request.lawFirmId() == null ? current.lawFirmId()
                : GrcSupport.trimToNull(request.lawFirmId());
        String lawyerId = request.lawyerId() == null ? current.lawyerId()
                : GrcSupport.trimToNull(request.lawyerId());
        String lawFirmName = current.lawFirmName();
        String lawyerName = current.lawyerName();
        if (lawyerId != null) {
            Lawyer lawyer = requireLawyer(tenantId, lawyerId);
            lawyerName = lawyer.name();
            lawFirmId = lawFirmId == null ? lawyer.firmId() : lawFirmId;
        }
        if (lawFirmId != null) {
            lawFirmName = requireLawFirm(tenantId, lawFirmId).name();
        }
        String result = request.result() == null || request.result().isBlank() ? current.result()
                : GrcSupport.enumValue(request.result(), GrcLegalAuditSupport.CASE_RESULTS,
                "案件结果", null);
        jdbc.update("""
                        UPDATE grc_legal_case SET title = ?, court = ?, cause = ?,
                            opposing_party = ?, claim_amount = ?, currency = ?, department_id = ?,
                            department_name = ?, owner_id = ?, owner_name = ?, law_firm_id = ?,
                            law_firm_name = ?, lawyer_id = ?, lawyer_name = ?, result = ?,
                            remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                request.title() == null || request.title().isBlank() ? current.title()
                        : request.title().trim(),
                request.court() == null ? current.court() : GrcSupport.trimToNull(request.court()),
                request.cause() == null ? current.cause() : GrcSupport.trimToNull(request.cause()),
                request.opposingParty() == null ? current.opposingParty()
                        : GrcSupport.trimToNull(request.opposingParty()),
                claimAmount,
                request.currency() == null || request.currency().isBlank() ? current.currency()
                        : GrcSupport.currency(request.currency()),
                request.departmentId() == null ? current.departmentId()
                        : GrcSupport.trimToNull(request.departmentId()),
                request.departmentName() == null ? current.departmentName()
                        : GrcSupport.trimToNull(request.departmentName()),
                request.ownerId() == null ? current.ownerId()
                        : GrcSupport.trimToNull(request.ownerId()),
                request.ownerName() == null ? current.ownerName()
                        : GrcSupport.trimToNull(request.ownerName()),
                lawFirmId, lawFirmName, lawyerId, lawyerName, result,
                request.remark() == null ? current.remark()
                        : GrcSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, caseId);
        audit(tenantId, "GRC_LEGAL_CASE_UPDATE", caseId, "修改案件 " + current.caseNo());
        return requireCase(tenantId, caseId);
    }

    /**
     * 处理相关数据，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalCase advanceStage(String caseId, CaseStageRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase current = requireCase(tenantId, caseId);
        if ("CLOSED".equals(current.stage())) {
            throw GrcSupport.conflict("案件已关闭，不能继续推进阶段");
        }
        String stage = GrcSupport.enumValue(request == null ? null : request.stage(),
                Set.copyOf(GrcLegalAuditSupport.CASE_STAGES), "案件阶段", null);
        if ("CLOSED".equals(stage)) {
            throw ApiException.badRequest("关闭案件请使用结案接口");
        }
        int currentIndex = GrcLegalAuditSupport.stageIndex(current.stage());
        int targetIndex = GrcLegalAuditSupport.stageIndex(stage);
        if (targetIndex <= currentIndex) {
            throw GrcSupport.conflict("案件阶段只能向前推进，当前："
                    + GrcLegalAuditSupport.caseStageLabel(current.stage()));
        }
        Timestamp now = Timestamp.from(Instant.now());
        String occurred = request == null ? null : request.occurredAt();
        Timestamp occurredAt = occurred == null || occurred.isBlank() ? now
                : Timestamp.from(GrcSupport.instant(occurred, Instant.now()));
        LocalDate occurredDate = occurredAt.toLocalDateTime().toLocalDate();
        LocalDate judgmentDate = "JUDGMENT".equals(stage) ? occurredDate
                : GrcSupport.date(current.judgmentDate(), "判决日期", null);
        LocalDate enforcementDate = "ENFORCEMENT".equals(stage) ? occurredDate
                : GrcSupport.date(current.enforcementDate(), "执行日期", null);
        jdbc.update("""
                        UPDATE grc_legal_case SET stage = ?, judgment_date = ?,
                            enforcement_date = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, stage, judgmentDate, enforcementDate, now, tenantId, caseId);
        insertStage(tenantId, caseId, stage, occurredAt,
                request == null ? null : GrcSupport.trimToNull(request.summary()));
        audit(tenantId, "GRC_LEGAL_CASE_STAGE", caseId, "案件 " + current.caseNo() + " 进入"
                + GrcLegalAuditSupport.caseStageLabel(stage));
        return requireCase(tenantId, caseId);
    }

    /**
     * 关闭相关数据，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalCase closeCase(String caseId, CloseCaseRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase current = requireCase(tenantId, caseId);
        if ("CLOSED".equals(current.stage())) {
            throw GrcSupport.conflict("案件已关闭，请勿重复结案");
        }
        if (!CLOSABLE_STAGES.contains(current.stage())) {
            throw GrcSupport.conflict("只有判决或执行阶段的案件可以结案，当前阶段："
                    + GrcLegalAuditSupport.caseStageLabel(current.stage()));
        }
        String result = request == null || request.result() == null || request.result().isBlank()
                ? current.result()
                : GrcSupport.enumValue(request.result(), GrcLegalAuditSupport.CASE_RESULTS,
                "案件结果", null);
        Instant closedAt = GrcSupport.instant(request == null ? null : request.closedAt(),
                Instant.now());
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_legal_case SET stage = 'CLOSED', result = ?, closed_at = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, result, Timestamp.from(closedAt), now, tenantId, caseId);
        insertStage(tenantId, caseId, "CLOSED", Timestamp.from(closedAt),
                request == null ? null : GrcSupport.trimToNull(request.summary()));
        LegalCase closed = requireCase(tenantId, caseId);
        publishCaseClosed(closed, closedAt);
        audit(tenantId, "GRC_LEGAL_CASE_CLOSE", caseId, "案件结案 " + current.caseNo());
        return closed;
    }

    // ---------------------------------------------------------------- 案件费用与回款

    /**
     * 新增相关数据，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalFee addFee(String caseId, LegalFeeRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase legalCase = requireCase(tenantId, caseId);
        String feeType = GrcSupport.enumValue(request == null ? null : request.feeType(),
                GrcLegalAuditSupport.FEE_TYPES, "费用类型", "AGENCY");
        BigDecimal amount = GrcSupport.money(request == null ? null : request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("费用金额必须大于 0");
        }
        String currency = GrcSupport.currency(request == null ? null : request.currency());
        LocalDate incurredDate = GrcSupport.date(request == null ? null : request.incurredDate(),
                "发生日期", LocalDate.now());
        String status = GrcSupport.enumValue(request == null ? null : request.status(),
                GrcLegalAuditSupport.FEE_STATUSES, "费用状态", "PENDING");
        Timestamp now = Timestamp.from(Instant.now());
        String feeNo = nextNo(tenantId, "grc_legal_fee", "fee_no", "LF-",
                incurredDate.getYear(), 4);
        String id = GrcSupport.id("lfe");
        jdbc.update("""
                        INSERT INTO grc_legal_fee (id, tenant_id, case_id, fee_no, fee_type, amount,
                            currency, incurred_date, payee, status, paid_at, invoice_no, remark,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, caseId, feeNo, feeType, amount, currency, incurredDate,
                request == null ? null : GrcSupport.trimToNull(request.payee()), status,
                "PAID".equals(status) ? now : null,
                request == null ? null : GrcSupport.trimToNull(request.invoiceNo()),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_LEGAL_FEE_CREATE", caseId, "登记案件费用 " + feeNo + "，案件 "
                + legalCase.caseNo());
        return requireFee(tenantId, id);
    }

    /**
     * 新增相关数据，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalRecovery addRecovery(String caseId, LegalRecoveryRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalCase legalCase = requireCase(tenantId, caseId);
        BigDecimal amount = GrcSupport.money(request == null ? null : request.amount());
        if (amount.signum() <= 0) {
            throw ApiException.badRequest("回款金额必须大于 0");
        }
        String currency = GrcSupport.currency(request == null ? null : request.currency());
        LocalDate receivedDate = GrcSupport.date(request == null ? null : request.receivedDate(),
                "回款日期", LocalDate.now());
        String method = GrcSupport.enumValue(request == null ? null : request.method(),
                GrcLegalAuditSupport.RECOVERY_METHODS, "回款方式", "BANK");
        String recoveryNo = nextNo(tenantId, "grc_legal_recovery", "recovery_no", "LR-",
                receivedDate.getYear(), 4);
        String id = GrcSupport.id("lre");
        jdbc.update("""
                        INSERT INTO grc_legal_recovery (id, tenant_id, case_id, recovery_no, amount,
                            currency, received_date, payer, method, remark, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, caseId, recoveryNo, amount, currency, receivedDate,
                request == null ? null : GrcSupport.trimToNull(request.payer()), method,
                request == null ? null : GrcSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()));
        audit(tenantId, "GRC_LEGAL_RECOVERY_CREATE", caseId, "登记案件回款 " + recoveryNo
                + "，案件 " + legalCase.caseNo());
        return requireRecovery(tenantId, id);
    }

    // ---------------------------------------------------------------- 律所与律师

    /**
     * 处理相关数据，入参依次为检索关键字、状态。
     *
     * @param keyword 检索关键字
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<LawFirm> lawFirms(String keyword, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE f.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(f.code) LIKE ? OR LOWER(f.name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND f.status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.LAW_FIRM_STATUSES,
                    "律所状态", "ACTIVE"));
        }
        return jdbc.query("""
                        SELECT f.id, f.code, f.name, f.grade, f.contact, f.phone, f.email,
                               f.address, f.status, f.remark,
                               (SELECT COUNT(*) FROM grc_legal_lawyer l
                                 WHERE l.tenant_id = f.tenant_id AND l.firm_id = f.id)
                                 AS lawyer_count
                        FROM grc_legal_law_firm f
                        """ + where + " ORDER BY f.code",
                (rs, index) -> new LawFirm(rs.getString("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("grade"), rs.getString("contact"),
                        rs.getString("phone"), rs.getString("email"), rs.getString("address"),
                        rs.getString("status"), rs.getString("remark"),
                        rs.getInt("lawyer_count")), args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LawFirm createLawFirm(LawFirmRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request == null ? null : request.code(), "律所编码");
        String name = GrcSupport.requireText(request == null ? null : request.name(), "律所名称");
        if (count("SELECT COUNT(*) FROM grc_legal_law_firm WHERE tenant_id = ? AND code = ?",
                tenantId, code) > 0) {
            throw GrcSupport.conflict("律所编码已存在：" + code);
        }
        String grade = GrcSupport.enumValue(request == null ? null : request.grade(),
                GrcLegalAuditSupport.LAW_FIRM_GRADES, "律所等级", "B");
        String status = GrcSupport.enumValue(request == null ? null : request.status(),
                GrcLegalAuditSupport.LAW_FIRM_STATUSES, "律所状态", "ACTIVE");
        String id = GrcSupport.id("lf");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_law_firm (id, tenant_id, code, name, grade, contact,
                            phone, email, address, status, remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, code, name, grade,
                request == null ? null : GrcSupport.trimToNull(request.contact()),
                request == null ? null : GrcSupport.trimToNull(request.phone()),
                request == null ? null : GrcSupport.trimToNull(request.email()),
                request == null ? null : GrcSupport.trimToNull(request.address()),
                status, request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_LEGAL_LAW_FIRM_CREATE", id, "登记律所 " + code + " " + name);
        return requireLawFirm(tenantId, id);
    }

    /**
     * 处理相关数据，入参依次为检索关键字、firmId 入参、状态。
     *
     * @param keyword 检索关键字
     *
     * @param firmId firmId 入参
     *
     * @param status 状态
     *
     * @return 相关数据
     */
    public List<Lawyer> lawyers(String keyword, String firmId, String status) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE l.tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(l.name) LIKE ? OR LOWER(l.license_no) LIKE ?"
                    + " OR LOWER(l.specialty) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
            args.add(pattern);
        }
        if (firmId != null && !firmId.isBlank()) {
            where.append(" AND l.firm_id = ?");
            args.add(firmId.trim());
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND l.status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.LAWYER_STATUSES,
                    "律师状态", "ACTIVE"));
        }
        return jdbc.query("""
                        SELECT l.id, l.code, l.firm_id, l.firm_name, l.name, l.license_no,
                               l.specialty, l.phone, l.email, l.hourly_rate, l.status, l.remark,
                               (SELECT COUNT(*) FROM grc_legal_case c
                                 WHERE c.tenant_id = l.tenant_id AND c.lawyer_id = l.id)
                                 AS case_count
                        FROM grc_legal_lawyer l
                        """ + where + " ORDER BY l.code",
                (rs, index) -> new Lawyer(rs.getString("id"), rs.getString("code"),
                        rs.getString("firm_id"), rs.getString("firm_name"), rs.getString("name"),
                        rs.getString("license_no"), rs.getString("specialty"),
                        rs.getString("phone"), rs.getString("email"), rs.getBigDecimal("hourly_rate"),
                        rs.getString("status"), rs.getString("remark"), rs.getInt("case_count")),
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
    public Lawyer createLawyer(LawyerRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String code = GrcSupport.requireText(request == null ? null : request.code(), "律师编码");
        String name = GrcSupport.requireText(request == null ? null : request.name(), "律师姓名");
        String licenseNo = GrcSupport.requireText(request == null ? null : request.licenseNo(),
                "执业证号");
        LawFirm firm = requireLawFirm(tenantId,
                GrcSupport.requireText(request == null ? null : request.firmId(), "所属律所"));
        if (count("SELECT COUNT(*) FROM grc_legal_lawyer WHERE tenant_id = ? AND code = ?",
                tenantId, code) > 0) {
            throw GrcSupport.conflict("律师编码已存在：" + code);
        }
        BigDecimal hourlyRate = GrcSupport.money(request == null ? null : request.hourlyRate());
        if (hourlyRate.signum() < 0) {
            throw ApiException.badRequest("小时费率不能为负数");
        }
        String status = GrcSupport.enumValue(request == null ? null : request.status(),
                GrcLegalAuditSupport.LAWYER_STATUSES, "律师状态", "ACTIVE");
        String id = GrcSupport.id("lw");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_lawyer (id, tenant_id, code, firm_id, firm_name, name,
                            license_no, specialty, phone, email, hourly_rate, status, remark,
                            created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, code, firm.id(), firm.name(), name, licenseNo,
                request == null ? null : GrcSupport.trimToNull(request.specialty()),
                request == null ? null : GrcSupport.trimToNull(request.phone()),
                request == null ? null : GrcSupport.trimToNull(request.email()), hourlyRate,
                status, request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_LEGAL_LAWYER_CREATE", id, "登记外聘律师 " + code + " " + name);
        return requireLawyer(tenantId, id);
    }

    // ---------------------------------------------------------------- 法律咨询工单

    /**
     * 处理相关数据，入参依次为状态、分类、priority 入参。
     *
     * @param status 状态
     *
     * @param category 分类
     *
     * @param priority priority 入参
     *
     * @return 相关数据
     */
    public List<LegalConsultation> consultations(String status, String category, String priority) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.CONSULTATION_STATUSES,
                    "工单状态", "OPEN"));
        }
        if (category != null && !category.isBlank()) {
            where.append(" AND category = ?");
            args.add(GrcSupport.enumValue(category, GrcLegalAuditSupport.CONSULTATION_CATEGORIES,
                    "咨询分类", "OTHER"));
        }
        if (priority != null && !priority.isBlank()) {
            where.append(" AND priority = ?");
            args.add(GrcSupport.enumValue(priority, GrcLegalAuditSupport.CONSULTATION_PRIORITIES,
                    "优先级", "MEDIUM"));
        }
        return jdbc.query("SELECT " + CONSULTATION_COLUMNS + " FROM grc_legal_consultation"
                        + where + " ORDER BY created_at DESC",
                this::mapConsultation, args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalConsultation createConsultation(LegalConsultationRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String subject = GrcSupport.requireText(request == null ? null : request.subject(),
                "咨询主题");
        String question = GrcSupport.requireText(request == null ? null : request.question(),
                "咨询内容");
        String category = GrcSupport.enumValue(request == null ? null : request.category(),
                GrcLegalAuditSupport.CONSULTATION_CATEGORIES, "咨询分类", "OTHER");
        String priority = GrcSupport.enumValue(request == null ? null : request.priority(),
                GrcLegalAuditSupport.CONSULTATION_PRIORITIES, "优先级", "MEDIUM");
        String ticketNo = nextNo(tenantId, "grc_legal_consultation", "ticket_no", "LC-",
                LocalDate.now().getYear(), 4);
        String id = GrcSupport.id("lq");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_consultation (id, tenant_id, ticket_no, subject,
                            category, priority, status, requester_id, requester_name,
                            department_name, question, assignee_id, assignee_name, answer,
                            answered_at, closed_at, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, 'OPEN', ?, ?, ?, ?, ?, ?, NULL, NULL, NULL, ?, ?)
                        """,
                id, tenantId, ticketNo, subject, category, priority,
                defaultOwnerId(request == null ? null : request.requesterId()),
                defaultOwnerName(request == null ? null : request.requesterName()),
                request == null ? null : GrcSupport.trimToNull(request.departmentName()),
                question,
                request == null ? null : GrcSupport.trimToNull(request.assigneeId()),
                request == null ? null : GrcSupport.trimToNull(request.assigneeName()), now, now);
        audit(tenantId, "GRC_LEGAL_CONSULTATION_CREATE", id, "创建法律咨询工单 " + ticketNo);
        return requireConsultation(tenantId, id);
    }

    @Transactional
    public LegalConsultation answerConsultation(String consultationId,
                                                ConsultationAnswerRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalConsultation current = requireConsultation(tenantId, consultationId);
        if ("CLOSED".equals(current.status())) {
            throw GrcSupport.conflict("工单已关闭，不能答复");
        }
        String answer = GrcSupport.requireText(request == null ? null : request.answer(),
                "答复内容");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_legal_consultation SET status = 'ANSWERED', answer = ?,
                            answered_at = ?, assignee_name = COALESCE(assignee_name, ?),
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, answer, now, GrcSupport.operatorName(), now, tenantId, consultationId);
        audit(tenantId, "GRC_LEGAL_CONSULTATION_ANSWER", consultationId,
                "答复工单 " + current.ticketNo());
        return requireConsultation(tenantId, consultationId);
    }

    /**
     * 关闭相关数据，入参依次为consultationId 入参。
     *
     * @param consultationId consultationId 入参
     *
     * @return 相关数据
     */
    @Transactional
    public LegalConsultation closeConsultation(String consultationId) {
        String tenantId = GrcSupport.requireTenant();
        LegalConsultation current = requireConsultation(tenantId, consultationId);
        if ("CLOSED".equals(current.status())) {
            throw GrcSupport.conflict("工单已关闭，请勿重复关闭");
        }
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        UPDATE grc_legal_consultation SET status = 'CLOSED', closed_at = ?,
                            updated_at = ? WHERE tenant_id = ? AND id = ?
                        """, now, now, tenantId, consultationId);
        audit(tenantId, "GRC_LEGAL_CONSULTATION_CLOSE", consultationId,
                "关闭工单 " + current.ticketNo());
        return requireConsultation(tenantId, consultationId);
    }

    // ---------------------------------------------------------------- 知识产权台账

    /**
     * 处理相关数据，入参依次为ipType 入参、状态、检索关键字。
     *
     * @param ipType ipType 入参
     *
     * @param status 状态
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<IpAsset> ipAssets(String ipType, String status, String keyword) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (ipType != null && !ipType.isBlank()) {
            where.append(" AND ip_type = ?");
            args.add(GrcSupport.enumValue(ipType, GrcLegalAuditSupport.IP_TYPES, "知识产权类型",
                    "TRADEMARK"));
        }
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.IP_STATUSES,
                    "知识产权状态", "REGISTERED"));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(ip_no) LIKE ? OR LOWER(name) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        return jdbc.query("SELECT " + IP_COLUMNS + " FROM grc_legal_ip_asset" + where
                        + " ORDER BY ip_no", this::mapIpAsset, args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public IpAsset createIpAsset(IpAssetRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String ipType = GrcSupport.enumValue(request == null ? null : request.ipType(),
                GrcLegalAuditSupport.IP_TYPES, "知识产权类型", "TRADEMARK");
        String name = GrcSupport.requireText(request == null ? null : request.name(), "知识产权名称");
        String applicant = GrcSupport.requireText(request == null ? null : request.applicant(),
                "申请人");
        String status = GrcSupport.enumValue(request == null ? null : request.status(),
                GrcLegalAuditSupport.IP_STATUSES, "知识产权状态", "APPLYING");
        LocalDate applyDate = GrcSupport.date(request == null ? null : request.applyDate(),
                "申请日期", LocalDate.now());
        String requestedNo = GrcSupport.trimToNull(request == null ? null : request.ipNo());
        String ipNo = requestedNo == null
                ? nextNo(tenantId, "grc_legal_ip_asset", "ip_no", "IP-", applyDate.getYear(), 4)
                : requestedNo;
        if (count("SELECT COUNT(*) FROM grc_legal_ip_asset WHERE tenant_id = ? AND ip_no = ?",
                tenantId, ipNo) > 0) {
            throw GrcSupport.conflict("知识产权编号已存在：" + ipNo);
        }
        String id = GrcSupport.id("lip");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_ip_asset (id, tenant_id, ip_no, ip_type, name,
                            applicant, owner_dept, status, apply_date, grant_date, expiry_date,
                            remark, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, ipNo, ipType, name, applicant,
                request == null ? null : GrcSupport.trimToNull(request.ownerDept()), status,
                applyDate, GrcSupport.date(request == null ? null : request.grantDate(),
                        "授权日期", null),
                GrcSupport.date(request == null ? null : request.expiryDate(), "到期日期", null),
                request == null ? null : GrcSupport.trimToNull(request.remark()), now, now);
        audit(tenantId, "GRC_LEGAL_IP_CREATE", id, "登记知识产权 " + ipNo + " " + name);
        return requireIpAsset(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为ipAssetId 入参、请求体。
     *
     * @param ipAssetId ipAssetId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public IpAsset updateIpAsset(String ipAssetId, IpAssetRequest request) {
        String tenantId = GrcSupport.requireTenant();
        IpAsset current = requireIpAsset(tenantId, ipAssetId);
        String status = request == null || request.status() == null || request.status().isBlank()
                ? current.status()
                : GrcSupport.enumValue(request.status(), GrcLegalAuditSupport.IP_STATUSES,
                "知识产权状态", null);
        jdbc.update("""
                        UPDATE grc_legal_ip_asset SET name = ?, applicant = ?, owner_dept = ?,
                            status = ?, grant_date = ?, expiry_date = ?, remark = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """,
                request == null || request.name() == null || request.name().isBlank()
                        ? current.name() : request.name().trim(),
                request == null || request.applicant() == null || request.applicant().isBlank()
                        ? current.applicant() : request.applicant().trim(),
                request == null || request.ownerDept() == null ? current.ownerDept()
                        : GrcSupport.trimToNull(request.ownerDept()),
                status,
                request == null || request.grantDate() == null ? current.grantDate()
                        : GrcSupport.date(request.grantDate(), "授权日期", null),
                request == null || request.expiryDate() == null ? current.expiryDate()
                        : GrcSupport.date(request.expiryDate(), "到期日期", null),
                request == null || request.remark() == null ? current.remark()
                        : GrcSupport.trimToNull(request.remark()),
                Timestamp.from(Instant.now()), tenantId, ipAssetId);
        audit(tenantId, "GRC_LEGAL_IP_UPDATE", ipAssetId, "更新知识产权 " + current.ipNo());
        return requireIpAsset(tenantId, ipAssetId);
    }

    // ---------------------------------------------------------------- 法律风险台账

    /**
     * 处理相关数据，入参依次为状态、level 入参、检索关键字。
     *
     * @param status 状态
     *
     * @param level level 入参
     *
     * @param keyword 检索关键字
     *
     * @return 相关数据
     */
    public List<LegalRisk> risks(String status, String level, String keyword) {
        String tenantId = GrcSupport.requireTenant();
        StringBuilder where = new StringBuilder(" WHERE tenant_id = ?");
        List<Object> args = new ArrayList<>();
        args.add(tenantId);
        if (status != null && !status.isBlank()) {
            where.append(" AND status = ?");
            args.add(GrcSupport.enumValue(status, GrcLegalAuditSupport.LEGAL_RISK_STATUSES,
                    "风险状态", "OPEN"));
        }
        if (level != null && !level.isBlank()) {
            where.append(" AND level = ?");
            args.add(GrcSupport.enumValue(level, GrcSupport.RISK_LEVELS, "风险等级", "MEDIUM"));
        }
        if (keyword != null && !keyword.isBlank()) {
            where.append(" AND (LOWER(risk_no) LIKE ? OR LOWER(title) LIKE ?)");
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            args.add(pattern);
            args.add(pattern);
        }
        return jdbc.query("SELECT " + RISK_COLUMNS + " FROM grc_legal_risk" + where
                        + " ORDER BY risk_no", this::mapLegalRisk, args.toArray());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalRisk createRisk(LegalRiskRequest request) {
        String tenantId = GrcSupport.requireTenant();
        String title = GrcSupport.requireText(request == null ? null : request.title(), "风险标题");
        String riskNo = nextNo(tenantId, "grc_legal_risk", "risk_no", "LRK-",
                LocalDate.now().getYear(), 4);
        String id = GrcSupport.id("lrg");
        Timestamp now = Timestamp.from(Instant.now());
        jdbc.update("""
                        INSERT INTO grc_legal_risk (id, tenant_id, risk_no, title, category, level,
                            probability, impact, status, owner_id, owner_name, department_name,
                            due_date, mitigation, source, related_case_id, created_at, updated_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                id, tenantId, riskNo, title,
                GrcSupport.enumValue(request == null ? null : request.category(),
                        GrcLegalAuditSupport.LEGAL_RISK_CATEGORIES, "风险分类", "OTHER"),
                GrcSupport.enumValue(request == null ? null : request.level(),
                        GrcSupport.RISK_LEVELS, "风险等级", "MEDIUM"),
                GrcSupport.enumValue(request == null ? null : request.probability(),
                        GrcSupport.RISK_LEVELS, "发生可能性", "MEDIUM"),
                GrcSupport.enumValue(request == null ? null : request.impact(),
                        GrcSupport.RISK_LEVELS, "影响程度", "MEDIUM"),
                GrcSupport.enumValue(request == null ? null : request.status(),
                        GrcLegalAuditSupport.LEGAL_RISK_STATUSES, "风险状态", "OPEN"),
                defaultOwnerId(request == null ? null : request.ownerId()),
                defaultOwnerName(request == null ? null : request.ownerName()),
                request == null ? null : GrcSupport.trimToNull(request.departmentName()),
                GrcSupport.date(request == null ? null : request.dueDate(), "处置期限", null),
                request == null ? null : GrcSupport.trimToNull(request.mitigation()),
                GrcSupport.enumValue(request == null ? null : request.source(),
                        GrcLegalAuditSupport.LEGAL_RISK_SOURCES, "风险来源", "OTHER"),
                request == null ? null : GrcSupport.trimToNull(request.relatedCaseId()),
                now, now);
        audit(tenantId, "GRC_LEGAL_RISK_CREATE", id, "登记法律风险 " + riskNo);
        return requireRisk(tenantId, id);
    }

    /**
     * 更新相关数据，入参依次为riskId 入参、请求体。
     *
     * @param riskId riskId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public LegalRisk updateRisk(String riskId, LegalRiskStatusRequest request) {
        String tenantId = GrcSupport.requireTenant();
        LegalRisk current = requireRisk(tenantId, riskId);
        String status = GrcSupport.enumValue(request == null ? null : request.status(),
                GrcLegalAuditSupport.LEGAL_RISK_STATUSES, "风险状态", current.status());
        jdbc.update("""
                        UPDATE grc_legal_risk SET status = ?, mitigation = ?, updated_at = ?
                        WHERE tenant_id = ? AND id = ?
                        """, status,
                request == null || request.mitigation() == null ? current.mitigation()
                        : GrcSupport.trimToNull(request.mitigation()),
                Timestamp.from(Instant.now()), tenantId, riskId);
        audit(tenantId, "GRC_LEGAL_RISK_UPDATE", riskId, "更新法律风险 " + current.riskNo()
                + " 为 " + status);
        return requireRisk(tenantId, riskId);
    }

    // ---------------------------------------------------------------- 内部查询与映射

    private static final String CONSULTATION_COLUMNS = """
            id, ticket_no, subject, category, priority, status, requester_id, requester_name,
            department_name, question, assignee_id, assignee_name, answer, answered_at,
            closed_at, created_at, updated_at
            """;

    private static final String IP_COLUMNS = """
            id, ip_no, ip_type, name, applicant, owner_dept, status, apply_date, grant_date,
            expiry_date, remark
            """;

    private static final String RISK_COLUMNS = """
            id, risk_no, title, category, level, probability, impact, status, owner_id,
            owner_name, department_name, due_date, mitigation, source, related_case_id,
            created_at, updated_at
            """;

    private LegalCase requireCase(String tenantId, String caseId) {
        return jdbc.query("SELECT " + CASE_COLUMNS + " WHERE c.tenant_id = ? AND c.id = ?",
                this::mapCase, tenantId, caseId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("案件不存在：" + caseId));
    }

    private LawFirm requireLawFirm(String tenantId, String firmId) {
        return jdbc.query("""
                        SELECT f.id, f.code, f.name, f.grade, f.contact, f.phone, f.email,
                               f.address, f.status, f.remark,
                               (SELECT COUNT(*) FROM grc_legal_lawyer l
                                 WHERE l.tenant_id = f.tenant_id AND l.firm_id = f.id)
                                 AS lawyer_count
                        FROM grc_legal_law_firm f WHERE f.tenant_id = ? AND f.id = ?
                        """, (rs, index) -> new LawFirm(rs.getString("id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("grade"), rs.getString("contact"),
                        rs.getString("phone"), rs.getString("email"), rs.getString("address"),
                        rs.getString("status"), rs.getString("remark"), rs.getInt("lawyer_count")),
                tenantId, firmId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("律所不存在：" + firmId));
    }

    private Lawyer requireLawyer(String tenantId, String lawyerId) {
        return jdbc.query("""
                        SELECT l.id, l.code, l.firm_id, l.firm_name, l.name, l.license_no,
                               l.specialty, l.phone, l.email, l.hourly_rate, l.status, l.remark,
                               (SELECT COUNT(*) FROM grc_legal_case c
                                 WHERE c.tenant_id = l.tenant_id AND c.lawyer_id = l.id)
                                 AS case_count
                        FROM grc_legal_lawyer l WHERE l.tenant_id = ? AND l.id = ?
                        """, (rs, index) -> new Lawyer(rs.getString("id"), rs.getString("code"),
                        rs.getString("firm_id"), rs.getString("firm_name"), rs.getString("name"),
                        rs.getString("license_no"), rs.getString("specialty"),
                        rs.getString("phone"), rs.getString("email"),
                        rs.getBigDecimal("hourly_rate"), rs.getString("status"),
                        rs.getString("remark"), rs.getInt("case_count")),
                tenantId, lawyerId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("律师不存在：" + lawyerId));
    }

    private LegalConsultation requireConsultation(String tenantId, String consultationId) {
        return jdbc.query("SELECT " + CONSULTATION_COLUMNS
                                + " FROM grc_legal_consultation WHERE tenant_id = ? AND id = ?",
                        this::mapConsultation, tenantId, consultationId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("咨询工单不存在：" + consultationId));
    }

    private IpAsset requireIpAsset(String tenantId, String ipAssetId) {
        return jdbc.query("SELECT " + IP_COLUMNS
                                + " FROM grc_legal_ip_asset WHERE tenant_id = ? AND id = ?",
                        this::mapIpAsset, tenantId, ipAssetId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("知识产权不存在：" + ipAssetId));
    }

    private LegalRisk requireRisk(String tenantId, String riskId) {
        return jdbc.query("SELECT " + RISK_COLUMNS
                                + " FROM grc_legal_risk WHERE tenant_id = ? AND id = ?",
                        this::mapLegalRisk, tenantId, riskId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("法律风险不存在：" + riskId));
    }

    private LegalFee requireFee(String tenantId, String feeId) {
        return jdbc.query("""
                        SELECT id, case_id, fee_no, fee_type, amount, currency, incurred_date,
                               payee, status, paid_at, invoice_no, remark
                        FROM grc_legal_fee WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new LegalFee(rs.getString("id"), rs.getString("case_id"),
                        rs.getString("fee_no"), rs.getString("fee_type"),
                        GrcLegalAuditSupport.feeTypeLabel(rs.getString("fee_type")),
                        rs.getBigDecimal("amount"), rs.getString("currency"),
                        localDate(rs, "incurred_date"), rs.getString("payee"),
                        rs.getString("status"),
                        GrcLegalAuditSupport.feeStatusLabel(rs.getString("status")),
                        iso(rs, "paid_at"), rs.getString("invoice_no"), rs.getString("remark")),
                tenantId, feeId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("案件费用不存在：" + feeId));
    }

    private LegalRecovery requireRecovery(String tenantId, String recoveryId) {
        return jdbc.query("""
                        SELECT id, case_id, recovery_no, amount, currency, received_date, payer,
                               method, remark FROM grc_legal_recovery
                        WHERE tenant_id = ? AND id = ?
                        """, (rs, index) -> new LegalRecovery(rs.getString("id"),
                        rs.getString("case_id"), rs.getString("recovery_no"),
                        rs.getBigDecimal("amount"), rs.getString("currency"),
                        localDate(rs, "received_date"), rs.getString("payer"),
                        rs.getString("method"), rs.getString("remark")),
                tenantId, recoveryId).stream().findFirst()
                .orElseThrow(() -> ApiException.notFound("案件回款不存在：" + recoveryId));
    }

    private List<CaseStage> stages(String tenantId, String caseId) {
        return jdbc.query("""
                        SELECT id, case_id, stage, occurred_at, operator, summary
                        FROM grc_legal_case_stage WHERE tenant_id = ? AND case_id = ?
                        ORDER BY occurred_at, id
                        """, (rs, index) -> new CaseStage(rs.getString("id"),
                        rs.getString("case_id"), rs.getString("stage"),
                        GrcLegalAuditSupport.caseStageLabel(rs.getString("stage")),
                        iso(rs, "occurred_at"), rs.getString("operator"),
                        rs.getString("summary")), tenantId, caseId);
    }

    private List<LegalFee> fees(String tenantId, String caseId) {
        return jdbc.query("""
                        SELECT id, case_id, fee_no, fee_type, amount, currency, incurred_date,
                               payee, status, paid_at, invoice_no, remark
                        FROM grc_legal_fee WHERE tenant_id = ? AND case_id = ?
                        ORDER BY fee_no
                        """, (rs, index) -> new LegalFee(rs.getString("id"), rs.getString("case_id"),
                        rs.getString("fee_no"), rs.getString("fee_type"),
                        GrcLegalAuditSupport.feeTypeLabel(rs.getString("fee_type")),
                        rs.getBigDecimal("amount"), rs.getString("currency"),
                        localDate(rs, "incurred_date"), rs.getString("payee"),
                        rs.getString("status"),
                        GrcLegalAuditSupport.feeStatusLabel(rs.getString("status")),
                        iso(rs, "paid_at"), rs.getString("invoice_no"), rs.getString("remark")),
                tenantId, caseId);
    }

    private List<LegalRecovery> recoveries(String tenantId, String caseId) {
        return jdbc.query("""
                        SELECT id, case_id, recovery_no, amount, currency, received_date, payer,
                               method, remark FROM grc_legal_recovery
                        WHERE tenant_id = ? AND case_id = ? ORDER BY recovery_no
                        """, (rs, index) -> new LegalRecovery(rs.getString("id"),
                        rs.getString("case_id"), rs.getString("recovery_no"),
                        rs.getBigDecimal("amount"), rs.getString("currency"),
                        localDate(rs, "received_date"), rs.getString("payer"),
                        rs.getString("method"), rs.getString("remark")), tenantId, caseId);
    }

    private LegalCase mapCase(ResultSet rs, int index) throws SQLException {
        String result = rs.getString("result");
        return new LegalCase(rs.getString("id"), rs.getString("case_no"), rs.getString("title"),
                rs.getString("case_type"),
                GrcLegalAuditSupport.caseTypeLabel(rs.getString("case_type")),
                rs.getString("stage"),
                GrcLegalAuditSupport.caseStageLabel(rs.getString("stage")),
                rs.getString("court"), rs.getString("cause"), rs.getString("opposing_party"),
                rs.getBigDecimal("claim_amount"), rs.getString("currency"),
                rs.getString("department_id"), rs.getString("department_name"),
                rs.getString("owner_id"), rs.getString("owner_name"),
                rs.getString("law_firm_id"), rs.getString("law_firm_name"),
                rs.getString("lawyer_id"), rs.getString("lawyer_name"),
                localDate(rs, "filing_date"), localDate(rs, "judgment_date"),
                localDate(rs, "enforcement_date"), iso(rs, "closed_at"), result,
                GrcLegalAuditSupport.caseResultLabel(result), rs.getString("remark"),
                rs.getBigDecimal("fee_total"), rs.getBigDecimal("paid_fee_total"),
                rs.getBigDecimal("recovery_total"), iso(rs, "created_at"),
                iso(rs, "updated_at"));
    }

    private LegalConsultation mapConsultation(ResultSet rs, int index) throws SQLException {
        return new LegalConsultation(rs.getString("id"), rs.getString("ticket_no"),
                rs.getString("subject"), rs.getString("category"), rs.getString("priority"),
                GrcLegalAuditSupport.priorityLabel(rs.getString("priority")),
                rs.getString("status"),
                GrcLegalAuditSupport.consultationStatusLabel(rs.getString("status")),
                rs.getString("requester_id"), rs.getString("requester_name"),
                rs.getString("department_name"), rs.getString("question"),
                rs.getString("assignee_id"), rs.getString("assignee_name"),
                rs.getString("answer"), iso(rs, "answered_at"), iso(rs, "closed_at"),
                iso(rs, "created_at"), iso(rs, "updated_at"));
    }

    private IpAsset mapIpAsset(ResultSet rs, int index) throws SQLException {
        return new IpAsset(rs.getString("id"), rs.getString("ip_no"), rs.getString("ip_type"),
                GrcLegalAuditSupport.ipTypeLabel(rs.getString("ip_type")), rs.getString("name"),
                rs.getString("applicant"), rs.getString("owner_dept"), rs.getString("status"),
                GrcLegalAuditSupport.ipStatusLabel(rs.getString("status")),
                localDate(rs, "apply_date"), localDate(rs, "grant_date"),
                localDate(rs, "expiry_date"), rs.getString("remark"));
    }

    private LegalRisk mapLegalRisk(ResultSet rs, int index) throws SQLException {
        return new LegalRisk(rs.getString("id"), rs.getString("risk_no"), rs.getString("title"),
                rs.getString("category"), rs.getString("level"),
                GrcSupport.riskLevelLabel(rs.getString("level")), rs.getString("probability"),
                rs.getString("impact"), rs.getString("status"),
                GrcLegalAuditSupport.legalRiskStatusLabel(rs.getString("status")),
                rs.getString("owner_id"), rs.getString("owner_name"),
                rs.getString("department_name"), localDate(rs, "due_date"),
                rs.getString("mitigation"), rs.getString("source"),
                rs.getString("related_case_id"), iso(rs, "created_at"),
                iso(rs, "updated_at"));
    }

    private Map<String, Integer> stageCounts(String tenantId) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (String stage : GrcLegalAuditSupport.CASE_STAGES) {
            counts.put(stage, 0);
        }
        jdbc.query("SELECT stage, COUNT(*) AS total FROM grc_legal_case WHERE tenant_id = ?"
                + " GROUP BY stage", rs -> {
                    counts.put(rs.getString("stage"), rs.getInt("total"));
                }, tenantId);
        return counts;
    }

    private void insertStage(String tenantId, String caseId, String stage, Timestamp occurredAt,
                             String summary) {
        jdbc.update("""
                        INSERT INTO grc_legal_case_stage (id, tenant_id, case_id, stage,
                            occurred_at, operator, summary, created_at)
                        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                        """, GrcSupport.id("lcs"), tenantId, caseId, stage, occurredAt,
                GrcSupport.operatorName(), summary, Timestamp.from(Instant.now()));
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

    private String defaultOwnerId(String value) {
        String trimmed = GrcSupport.trimToNull(value);
        return trimmed == null ? GrcSupport.operatorId() : trimmed;
    }

    private String defaultOwnerName(String value) {
        String trimmed = GrcSupport.trimToNull(value);
        return trimmed == null ? GrcSupport.operatorName() : trimmed;
    }

    private int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    private BigDecimal amount(String sql, Object... args) {
        BigDecimal value = jdbc.queryForObject(sql, BigDecimal.class, args);
        return value == null ? BigDecimal.ZERO : value;
    }

    private static String iso(ResultSet rs, String column) throws SQLException {
        Timestamp value = rs.getTimestamp(column);
        return value == null ? null : value.toInstant().toString();
    }

    private static String localDate(ResultSet rs, String column) throws SQLException {
        Date value = rs.getDate(column);
        return value == null ? null : value.toLocalDate().toString();
    }

    private void publishCaseClosed(LegalCase legalCase, Instant closedAt) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("caseId", legalCase.id());
        payload.put("caseNo", legalCase.caseNo());
        payload.put("title", legalCase.title());
        payload.put("tenantId", TenantContext.tenantId());
        payload.put("caseType", legalCase.caseType());
        payload.put("stage", legalCase.stage());
        payload.put("claimAmount", GrcSupport.money(legalCase.claimAmount()));
        payload.put("currency", legalCase.currency());
        payload.put("result", legalCase.result());
        payload.put("lawFirmName", legalCase.lawFirmName());
        payload.put("lawyerName", legalCase.lawyerName());
        payload.put("ownerName", legalCase.ownerName());
        payload.put("recoveredAmount", GrcSupport.money(legalCase.recoveryTotal()));
        payload.put("closedAt", closedAt.toString());
        payload.put("occurredAt", Instant.now().toString());
        eventPublisher.publish(GrcTopics.LEGAL_CASE_CLOSED, GrcTopics.LEGAL_CASE_CLOSED, payload);
    }

    private void audit(String tenantId, String action, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, tenantId, TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, "grc_legal_case",
                objectId, "SUCCESS", detail, null, null, Instant.now()));
    }
}

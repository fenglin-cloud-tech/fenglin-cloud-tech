package com.fenglin.cloud.ai.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fenglin.cloud.ai.dao.AiRepository;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCase;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCaseDetail;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCasePage;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewCaseRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewDecisionRequest;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewFinding;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewRule;
import com.fenglin.cloud.ai.dto.AiDtos.ReviewRuleRequest;
import com.fenglin.cloud.ai.event.AiTopics;
import com.fenglin.cloud.ai.inference.service.ReviewModelAdvisor;
import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.audit.AuditClient;
import com.fenglin.cloud.common.audit.AuditEvent;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.eventbus.event.DomainEventPublisher;

/**
 * 智能审单：报销、发票、合同三类单据的规则引擎 + 模型建议。
 * 只输出合规风险分与建议（重复票据、超标准、异常供应商、附件缺失），
 * 不自动过账；人工确认/驳回/上报结果与操作人写入审计留痕。
 */
@Service
public class AiAuditService {

    private static final List<BigDecimal> DEFAULT_TAX_RATES = List.of(new BigDecimal("0.01"),
            new BigDecimal("0.03"), new BigDecimal("0.06"), new BigDecimal("0.09"),
            new BigDecimal("0.13"));

    private final AiRepository repository;
    private final ReviewModelAdvisor advisor;
    private final DomainEventPublisher eventPublisher;
    private final AuditClient auditClient;

    public AiAuditService(AiRepository repository, ReviewModelAdvisor advisor,
                          DomainEventPublisher eventPublisher, AuditClient auditClient) {
        this.repository = repository;
        this.advisor = advisor;
        this.eventPublisher = eventPublisher;
        this.auditClient = auditClient;
    }

    /**
     * 处理相关数据，入参依次为docType 入参。
     *
     * @param docType docType 入参
     *
     * @return 相关数据
     */
    public List<ReviewRule> rules(String docType) {
        String tenantId = AiSupport.requireTenant();
        String resolved = AiSupport.optionalEnumValue(docType,
                Set.of("EXPENSE", "INVOICE", "CONTRACT"), "docType");
        return repository.findRules(tenantId, resolved);
    }

    /**
     * 更新相关数据，入参依次为ruleId 入参、请求体。
     *
     * @param ruleId ruleId 入参
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReviewRule updateRule(String ruleId, ReviewRuleRequest request) {
        String tenantId = AiSupport.requireTenant();
        ReviewRule existing = repository.findRule(tenantId, ruleId)
                .orElseThrow(() -> ApiException.notFound("审单规则不存在：" + ruleId));
        if (request == null) {
            throw ApiException.badRequest("规则配置不能为空");
        }
        ReviewRule updated = new ReviewRule(existing.id(), existing.code(), existing.name(),
                existing.docType(), existing.ruleType(),
                AiSupport.enumValue(request.severity(), AiSupport.RISK_LEVELS, "severity",
                        existing.severity()),
                request.thresholdValue() == null ? existing.thresholdValue()
                        : request.thresholdValue(),
                AiSupport.trimToNull(request.thresholdText()) == null ? existing.thresholdText()
                        : request.thresholdText().trim(),
                AiSupport.trimToNull(request.suggestion()) == null ? existing.suggestion()
                        : request.suggestion().trim(),
                AiSupport.enumValue(request.status(), AiSupport.MODEL_STATUSES, "status",
                        existing.status()),
                AiSupport.trimToNull(request.description()) == null ? existing.description()
                        : request.description().trim(),
                AiSupport.operatorId(), Instant.now().toString());
        repository.updateRule(tenantId, updated);
        audit("AI_AUDIT_RULE_UPDATE", "ai_review_rule", updated.id(),
                "更新审单规则「" + updated.name() + "」严重程度 " + updated.severity());
        return repository.findRule(tenantId, ruleId).orElse(updated);
    }

    public ReviewCasePage cases(String docType, String status, String riskLevel, String page,
                                String size) {
        String tenantId = AiSupport.requireTenant();
        String resolvedDoc = AiSupport.optionalEnumValue(docType,
                Set.of("EXPENSE", "INVOICE", "CONTRACT"), "docType");
        String resolvedStatus = AiSupport.optionalEnumValue(status, AiSupport.CASE_STATUSES,
                "status");
        String resolvedLevel = AiSupport.optionalEnumValue(riskLevel, AiSupport.RISK_LEVELS,
                "riskLevel");
        int pageNo = AiSupport.page(page);
        int pageSize = AiSupport.size(size);
        List<ReviewCase> items = repository.findCases(tenantId, resolvedDoc, resolvedStatus,
                resolvedLevel, pageSize, (pageNo - 1) * pageSize);
        int total = repository.countCases(tenantId, resolvedDoc, resolvedStatus, resolvedLevel);
        return new ReviewCasePage(items, total, pageNo, pageSize);
    }

    /**
     * 处理审阅，入参依次为caseId 入参。
     *
     * @param caseId caseId 入参
     *
     * @return 审阅
     */
    public ReviewCaseDetail reviewCase(String caseId) {
        String tenantId = AiSupport.requireTenant();
        ReviewCase reviewCase = repository.findCase(tenantId, caseId)
                .orElseThrow(() -> ApiException.notFound("审单批次不存在：" + caseId));
        return new ReviewCaseDetail(reviewCase, repository.findFindings(tenantId, caseId));
    }

    /**
     * 提交相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @Transactional
    public ReviewCaseDetail submit(ReviewCaseRequest request) {
        String tenantId = AiSupport.requireTenant();
        if (request == null) {
            throw ApiException.badRequest("单据信息不能为空");
        }
        String docType = AiSupport.enumValue(request.docType(),
                Set.of("EXPENSE", "INVOICE", "CONTRACT"), "docType", null);
        String docId = AiSupport.requireText(request.docId(), "docId");
        String docNo = AiSupport.requireText(request.docNo(), "docNo");
        if (repository.findCaseByDoc(tenantId, docType, docId).isPresent()) {
            throw AiSupport.conflict("该单据已提交智能审单：" + docNo);
        }
        BigDecimal amount = request.amount();
        if (amount == null || amount.signum() <= 0) {
            throw ApiException.badRequest("单据金额必须大于 0");
        }
        int attachmentCount = AiSupport.intValue(request.attachmentCount(), 0,
                "attachmentCount", 0, 1000);
        Timestamp submittedAt = parseInstant(request.submittedAt());
        String vendorRiskLevel = AiSupport.enumValue(request.vendorRiskLevel(),
                Set.of("NORMAL", "WATCH", "HIGH"), "vendorRiskLevel", "NORMAL");
        String caseId = AiSupport.id("case");
        String caseNo = nextCaseNo(tenantId);

        List<ReviewRule> rules = repository.findRules(tenantId, docType);
        List<ReviewFinding> findings = new ArrayList<>();
        List<ReviewModelAdvisor.RuleHit> hits = new ArrayList<>();
        for (ReviewRule rule : rules) {
            if (!"ACTIVE".equals(rule.status())) {
                continue;
            }
            ReviewFinding finding = evaluate(tenantId, rule, docType, docId, docNo,
                    AiSupport.trimToNull(request.vendorName()), amount, vendorRiskLevel,
                    attachmentCount, request.taxRate(), submittedAt);
            if (finding != null) {
                findings.add(finding);
                hits.add(new ReviewModelAdvisor.RuleHit(rule.code(), finding.findingType(),
                        finding.severity()));
            }
        }
        ReviewModelAdvisor.ReviewAdvice advice = advisor.advise(
                new ReviewModelAdvisor.ReviewInput(docType, amount, vendorRiskLevel,
                        attachmentCount, request.taxRate()), hits);
        for (ReviewModelAdvisor.AdvisorFinding item : advice.findings()) {
            findings.add(new ReviewFinding(AiSupport.id("find"), item.code(), item.findingType(),
                    item.severity(), item.message(), item.suggestion(), item.evidenceJson(),
                    "MODEL", Instant.now().toString()));
        }
        ReviewCase reviewCase = new ReviewCase(caseId, caseNo, docType, docId, docNo,
                AiSupport.trimToNull(request.title()), AiSupport.trimToNull(request.applicantId()),
                AiSupport.trimToNull(request.applicantName()),
                AiSupport.trimToNull(request.department()), amount,
                AiSupport.trimToNull(request.currency()) == null ? "CNY"
                        : request.currency().trim().toUpperCase(),
                AiSupport.trimToNull(request.vendorId()), AiSupport.trimToNull(request.vendorName()),
                vendorRiskLevel, attachmentCount, request.taxRate(), "PENDING",
                advice.riskScore(), advice.riskLevel(), advisor.code(), advice.recommendation(),
                submittedAt.toInstant().toString(), null, null, null, null, null,
                Instant.now().toString(), Instant.now().toString());
        repository.insertCase(tenantId, reviewCase);
        for (ReviewFinding finding : findings) {
            repository.insertFinding(tenantId, caseId, finding);
        }
        audit("AI_AUDIT_SUGGEST", "ai_review_case", caseId,
                "生成审单建议 " + caseNo + "，风险分 " + advice.riskScore() + "（"
                        + advice.riskLevel() + "），命中 " + findings.size() + " 项");
        publishSuggested(tenantId, reviewCase, findings);
        return new ReviewCaseDetail(reviewCase, repository.findFindings(tenantId, caseId));
    }

    /**
     * 处理审阅，入参依次为caseId 入参、请求体。
     *
     * @param caseId caseId 入参
     *
     * @param request 请求体
     *
     * @return 审阅
     */
    @Transactional
    public ReviewCaseDetail review(String caseId, ReviewDecisionRequest request) {
        String tenantId = AiSupport.requireTenant();
        ReviewCase existing = repository.findCase(tenantId, caseId)
                .orElseThrow(() -> ApiException.notFound("审单批次不存在：" + caseId));
        if (!"PENDING".equals(existing.status())) {
            throw AiSupport.conflict("该单据已完成人工处理：" + existing.caseNo());
        }
        if (request == null) {
            throw ApiException.badRequest("人工确认内容不能为空");
        }
        String decision = AiSupport.enumValue(request.decision(), AiSupport.DECISIONS,
                "decision", null);
        String comment = AiSupport.trimToNull(request.comment());
        if (!"CONFIRM".equals(decision) && comment == null) {
            throw ApiException.badRequest("驳回或上报必须填写处理意见");
        }
        String status = switch (decision) {
            case "CONFIRM" -> "CONFIRMED";
            case "REJECT" -> "REJECTED";
            default -> "ESCALATED";
        };
        repository.updateCaseReview(tenantId, caseId, status, decision, comment,
                AiSupport.operatorId(), AiSupport.operatorName(), AiSupport.now());
        ReviewCase updated = repository.findCase(tenantId, caseId).orElse(existing);
        audit("AI_AUDIT_" + decision, "ai_review_case", caseId,
                "人工" + decisionLabel(decision) + "审单批次 " + updated.caseNo() + "，意见："
                        + (comment == null ? "无" : comment) + "；未触发自动过账");
        publishConfirmed(tenantId, updated, comment);
        return new ReviewCaseDetail(updated, repository.findFindings(tenantId, caseId));
    }

    private ReviewFinding evaluate(String tenantId, ReviewRule rule, String docType, String docId,
                                   String docNo, String vendorName, BigDecimal amount,
                                   String vendorRiskLevel, int attachmentCount, BigDecimal taxRate,
                                   Timestamp submittedAt) {
        return switch (rule.ruleType()) {
            case "LIMIT" -> limitFinding(rule, docType, amount);
            case "EVIDENCE" -> evidenceFinding(rule, attachmentCount);
            case "DUPLICATE" -> duplicateFinding(tenantId, rule, docType, docNo, vendorName, amount,
                    submittedAt);
            case "COMPLIANCE" -> complianceFinding(rule, docType, taxRate);
            case "VENDOR" -> vendorFinding(rule, vendorRiskLevel);
            default -> null;
        };
    }

    private ReviewFinding limitFinding(ReviewRule rule, String docType, BigDecimal amount) {
        BigDecimal threshold = rule.thresholdValue();
        if (threshold == null || amount.compareTo(threshold) <= 0) {
            return null;
        }
        String label = switch (docType) {
            case "EXPENSE" -> "报销金额";
            case "CONTRACT" -> "合同金额";
            default -> "单据金额";
        };
        BigDecimal ratio = amount.divide(threshold, 2, RoundingMode.HALF_UP);
        return finding(rule, label + " " + AiSupport.formatAmount(amount) + " 元超过标准 "
                        + AiSupport.formatAmount(threshold) + " 元",
                "{\"amount\":" + amount.toPlainString() + ",\"threshold\":"
                        + threshold.toPlainString() + ",\"ratio\":" + ratio.toPlainString() + "}");
    }

    private ReviewFinding evidenceFinding(ReviewRule rule, int attachmentCount) {
        BigDecimal required = rule.thresholdValue() == null ? BigDecimal.ONE : rule.thresholdValue();
        if (BigDecimal.valueOf(attachmentCount).compareTo(required) >= 0) {
            return null;
        }
        return finding(rule, "附件数量 " + attachmentCount + " 个，低于要求 "
                        + required.stripTrailingZeros().toPlainString() + " 个",
                "{\"attachmentCount\":" + attachmentCount + ",\"required\":"
                        + required.toPlainString() + "}");
    }

    private ReviewFinding duplicateFinding(String tenantId, ReviewRule rule, String docType,
                                           String docNo, String vendorName, BigDecimal amount,
                                           Timestamp submittedAt) {
        String vendor = vendorName == null ? "" : vendorName;
        Optional<ReviewCase> candidate = repository.findDuplicateCandidate(tenantId,
                docType, vendor, amount, submittedAt, "");
        if (candidate.isEmpty()) {
            return null;
        }
        ReviewCase other = candidate.get();
        if (other.docNo().equalsIgnoreCase(docNo)) {
            return null;
        }
        return finding(rule, "与 " + other.submittedAt().substring(0, 10) + " 提交的 "
                        + other.docNo() + " 同供应商同金额（" + AiSupport.formatAmount(amount)
                        + " 元），疑似重复票据",
                "{\"duplicateDocNo\":\"" + other.docNo() + "\",\"vendorName\":\"" + vendor
                        + "\",\"amount\":" + amount.toPlainString() + "}");
    }

    private ReviewFinding complianceFinding(ReviewRule rule, String docType, BigDecimal taxRate) {
        if (!"INVOICE".equals(docType)) {
            return null;
        }
        List<BigDecimal> allowed = parseTaxRates(rule.thresholdText());
        if (taxRate == null) {
            return finding(rule, "未填写发票税率，无法完成合规校验",
                    "{\"taxRate\":null}");
        }
        boolean matched = allowed.stream().anyMatch(item -> item.compareTo(taxRate) == 0);
        if (matched) {
            return null;
        }
        return finding(rule, "发票税率 " + taxRate.movePointRight(2).setScale(2,
                        RoundingMode.HALF_UP) + "% 不在允许范围（1%/3%/6%/9%/13%）",
                "{\"taxRate\":" + taxRate.toPlainString() + ",\"allowed\":[0.01,0.03,0.06,0.09,0.13]}");
    }

    private ReviewFinding vendorFinding(ReviewRule rule, String vendorRiskLevel) {
        List<String> levels = AiSupport.splitCsv(rule.thresholdText());
        if (levels.isEmpty() || !levels.contains(vendorRiskLevel)) {
            return null;
        }
        return finding(rule, "供应商风险等级为 " + vendorRiskLevel + "，需重点核验",
                "{\"vendorRiskLevel\":\"" + vendorRiskLevel + "\"}");
    }

    private ReviewFinding finding(ReviewRule rule, String message, String evidence) {
        return new ReviewFinding(AiSupport.id("find"), rule.code(), rule.ruleType(),
                rule.severity(), message, rule.suggestion(), evidence, "RULE",
                Instant.now().toString());
    }

    private List<BigDecimal> parseTaxRates(String text) {
        if (text == null || text.isBlank()) {
            return DEFAULT_TAX_RATES;
        }
        List<BigDecimal> values = new ArrayList<>();
        for (String item : AiSupport.splitCsv(text)) {
            try {
                values.add(new BigDecimal(item));
            } catch (NumberFormatException ex) {
                return DEFAULT_TAX_RATES;
            }
        }
        return values.isEmpty() ? DEFAULT_TAX_RATES : values;
    }

    private Timestamp parseInstant(String value) {
        if (value == null || value.isBlank()) {
            return AiSupport.now();
        }
        try {
            return Timestamp.from(Instant.parse(value));
        } catch (RuntimeException ex) {
            throw ApiException.badRequest("submittedAt 必须为 ISO-8601 时间：" + value);
        }
    }

    private String nextCaseNo(String tenantId) {
        String prefix = AiSupport.numberPrefix("AIC");
        return prefix + String.format("%04d", repository.countCasesWithPrefix(tenantId, prefix) + 1);
    }

    private String decisionLabel(String decision) {
        return switch (decision) {
            case "CONFIRM" -> "确认";
            case "REJECT" -> "驳回";
            default -> "上报";
        };
    }

    private void publishSuggested(String tenantId, ReviewCase reviewCase,
                                  List<ReviewFinding> findings) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("caseId", reviewCase.id());
        payload.put("caseNo", reviewCase.caseNo());
        payload.put("docType", reviewCase.docType());
        payload.put("docId", reviewCase.docId());
        payload.put("docNo", reviewCase.docNo());
        payload.put("amount", reviewCase.amount());
        payload.put("riskScore", reviewCase.riskScore());
        payload.put("riskLevel", reviewCase.riskLevel());
        payload.put("recommendation", reviewCase.recommendation());
        payload.put("findingCount", findings.size());
        payload.put("ruleCodes", findings.stream().map(ReviewFinding::ruleCode).toList());
        payload.put("autoPosted", false);
        payload.put("suggestedAt", Instant.now().toString());
        payload.put("operator", AiSupport.operatorId());
        eventPublisher.publish(AiTopics.REVIEW_SUGGESTED, AiTopics.REVIEW_SUGGESTED, payload);
    }

    private void publishConfirmed(String tenantId, ReviewCase reviewCase, String comment) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("caseId", reviewCase.id());
        payload.put("caseNo", reviewCase.caseNo());
        payload.put("docType", reviewCase.docType());
        payload.put("docNo", reviewCase.docNo());
        payload.put("decision", reviewCase.decision());
        payload.put("status", reviewCase.status());
        payload.put("riskScore", reviewCase.riskScore());
        payload.put("riskLevel", reviewCase.riskLevel());
        payload.put("reviewerId", reviewCase.reviewerId());
        payload.put("reviewerName", reviewCase.reviewerName());
        payload.put("comment", comment);
        payload.put("autoPosted", false);
        payload.put("reviewedAt", reviewCase.reviewedAt());
        eventPublisher.publish(AiTopics.REVIEW_CONFIRMED, AiTopics.REVIEW_CONFIRMED, payload);
    }

    private void audit(String action, String objectType, String objectId, String detail) {
        auditClient.record(new AuditEvent(null, TenantContext.tenantId(), TenantContext.userId(),
                TenantContext.userName(), TenantContext.clientId(), action, objectType, objectId,
                "SUCCESS", detail, null, null, Instant.now()));
    }
}

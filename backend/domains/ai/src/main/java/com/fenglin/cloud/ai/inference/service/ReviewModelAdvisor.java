package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 审单模型建议适配层：在规则命中结果之上给出合规风险分与处理建议。
 * 只输出建议，不产生任何过账动作；是否采信由人工确认。
 */
public interface ReviewModelAdvisor {

    String code();

    ReviewAdvice advise(ReviewInput input, List<RuleHit> ruleHits);

    record ReviewInput(String docType, BigDecimal amount, String vendorRiskLevel,
                       int attachmentCount, BigDecimal taxRate) {
    }

    record RuleHit(String ruleCode, String findingType, String severity) {
    }

    record AdvisorFinding(String code, String findingType, String severity, String message,
                          String suggestion, String evidenceJson) {
    }

    record ReviewAdvice(BigDecimal riskScore, String riskLevel, String recommendation,
                        List<AdvisorFinding> findings) {
    }
}

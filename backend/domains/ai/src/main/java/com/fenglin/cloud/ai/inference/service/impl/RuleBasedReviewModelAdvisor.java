package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.ReviewModelAdvisor;

/**
 * 规则加权建议基线：按命中项严重程度折算合规风险分（高 40 / 中 20 / 低 8，上限 100），
 * 并对未命中规则但供应商为高风险的情形补充模型建议。
 */
@Component
public class RuleBasedReviewModelAdvisor implements ReviewModelAdvisor {

    private static final BigDecimal HIGH_WEIGHT = BigDecimal.valueOf(40);
    private static final BigDecimal MEDIUM_WEIGHT = BigDecimal.valueOf(20);
    private static final BigDecimal LOW_WEIGHT = BigDecimal.valueOf(8);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Override
    public String code() {
        return "rule_model_v1";
    }

    @Override
    public ReviewAdvice advise(ReviewInput input, List<RuleHit> ruleHits) {
        List<AdvisorFinding> findings = new ArrayList<>();
        BigDecimal score = BigDecimal.ZERO;
        boolean vendorHit = false;
        boolean duplicateHit = false;
        for (RuleHit hit : ruleHits) {
            score = score.add(weight(hit.severity()));
            if ("VENDOR".equals(hit.findingType())) {
                vendorHit = true;
            }
            if ("DUPLICATE".equals(hit.findingType())) {
                duplicateHit = true;
            }
        }
        if (!vendorHit && "HIGH".equals(input.vendorRiskLevel())) {
            score = score.add(MEDIUM_WEIGHT);
            findings.add(new AdvisorFinding("model_vendor_risk", "VENDOR", "MEDIUM",
                    "供应商风险等级为 HIGH，规则未命中但模型建议重点核验",
                    "核验供应商资质与历史交易记录，必要时暂缓确认",
                    "{\"vendorRiskLevel\":\"HIGH\",\"source\":\"MODEL\"}"));
        }
        BigDecimal capped = score.min(HUNDRED).setScale(2, RoundingMode.HALF_UP);
        String level = capped.compareTo(BigDecimal.valueOf(60)) >= 0 ? "HIGH"
                : capped.compareTo(BigDecimal.valueOf(30)) >= 0 ? "MEDIUM" : "LOW";
        String recommendation;
        if (duplicateHit) {
            recommendation = "建议暂缓确认并核对原始票据是否重复报销";
        } else if ("HIGH".equals(level)) {
            recommendation = "建议退回补正或上报审批，人工确认前不予过账";
        } else if ("MEDIUM".equals(level)) {
            recommendation = "建议人工复核重点风险项后确认，确认前不予过账";
        } else {
            recommendation = "未发现重大合规风险，可按常规流程人工确认";
        }
        return new ReviewAdvice(capped, level, recommendation, findings);
    }

    private BigDecimal weight(String severity) {
        return switch (severity == null ? "LOW" : severity) {
            case "HIGH" -> HIGH_WEIGHT;
            case "MEDIUM" -> MEDIUM_WEIGHT;
            default -> LOW_WEIGHT;
        };
    }
}

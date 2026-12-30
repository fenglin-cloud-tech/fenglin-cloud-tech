package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 客户流失评分适配层：特征输入 → 各维度风险分、加权贡献与分层。
 * 权重与阈值来自租户可配置的风险模型（ai_risk_model），实现可替换为其他评分器。
 */
public interface ChurnScoringModel {

    String code();

    ChurnOutcome score(ChurnInput input, ChurnConfig config);

    record ChurnInput(String customerId, String customerName, String region, String lastOrderPeriod,
                      int monthsSinceLastOrder, int orderCountRecent, int orderCountPrevious,
                      BigDecimal amountRecent, BigDecimal amountPrevious, int complaintCount,
                      int ticketCount) {
    }

    record ChurnConfig(Map<String, BigDecimal> weights, BigDecimal highThreshold,
                       BigDecimal mediumThreshold, List<Integer> activityByMonths,
                       int complaintWeight, int ticketWeight) {
    }

    record ChurnContribution(String code, String label, BigDecimal weight,
                             BigDecimal dimensionScore, BigDecimal contribution, String detail) {
    }

    record ChurnOutcome(BigDecimal activityScore, BigDecimal frequencyScore,
                        BigDecimal declineScore, BigDecimal complaintScore, BigDecimal score,
                        String level, List<ChurnContribution> contributions) {
    }
}

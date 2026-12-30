package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.ChurnScoringModel;

/**
 * 加权规则评分基线：活跃度、订单频次、金额下滑、投诉工单四维加权。
 * 每个维度输出 0-100 的风险分，按可配置权重折算贡献，得分越高流失风险越高。
 */
@Component
public class WeightedChurnScoringModel implements ChurnScoringModel {

    private static final MathContext MC = new MathContext(10, RoundingMode.HALF_UP);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    @Override
    public String code() {
        return "risk_churn_v1";
    }

    @Override
    public ChurnOutcome score(ChurnInput input, ChurnConfig config) {
        BigDecimal activity = activityRisk(input.monthsSinceLastOrder(), config.activityByMonths());
        BigDecimal frequency = declineRate(input.orderCountPrevious(), input.orderCountRecent());
        BigDecimal decline = declineRate(input.amountPrevious(), input.amountRecent());
        BigDecimal complaint = complaintRisk(input.complaintCount(), input.ticketCount(), config);

        List<ChurnContribution> contributions = new ArrayList<>();
        BigDecimal score = BigDecimal.ZERO;
        score = score.add(addContribution(contributions, "activity", "活跃度",
                config.weights().get("activity"), activity,
                "距最近成交 " + input.monthsSinceLastOrder() + " 个月"));
        score = score.add(addContribution(contributions, "frequency", "订单频次",
                config.weights().get("frequency"), frequency,
                "近 3 月 " + input.orderCountRecent() + " 单 / 前 3 月 "
                        + input.orderCountPrevious() + " 单"));
        score = score.add(addContribution(contributions, "decline", "金额下滑",
                config.weights().get("decline"), decline,
                "近期 " + AiFormat.amount(input.amountRecent()) + " / 前期 "
                        + AiFormat.amount(input.amountPrevious())));
        score = score.add(addContribution(contributions, "complaint", "投诉工单",
                config.weights().get("complaint"), complaint,
                "投诉 " + input.complaintCount() + " 次 / 工单 " + input.ticketCount() + " 单"));

        BigDecimal total = score.setScale(2, RoundingMode.HALF_UP);
        String level = total.compareTo(config.highThreshold()) >= 0 ? "HIGH"
                : total.compareTo(config.mediumThreshold()) >= 0 ? "MEDIUM" : "LOW";
        return new ChurnOutcome(activity, frequency, decline, complaint, total, level, contributions);
    }

    private BigDecimal addContribution(List<ChurnContribution> contributions, String code,
                                       String label, BigDecimal weight, BigDecimal dimension,
                                       String detail) {
        BigDecimal resolvedWeight = weight == null ? BigDecimal.ZERO : weight;
        BigDecimal contribution = resolvedWeight.multiply(dimension, MC)
                .setScale(2, RoundingMode.HALF_UP);
        contributions.add(new ChurnContribution(code, label, resolvedWeight, dimension,
                contribution, detail));
        return contribution;
    }

    private BigDecimal activityRisk(int months, List<Integer> steps) {
        if (steps == null || steps.isEmpty()) {
            return BigDecimal.ZERO;
        }
        int index = Math.max(0, Math.min(months, steps.size() - 1));
        return BigDecimal.valueOf(steps.get(index)).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal declineRate(BigDecimal previous, BigDecimal recent) {
        if (previous == null || previous.signum() <= 0) {
            return recent == null || recent.signum() <= 0 ? HUNDRED : BigDecimal.ZERO;
        }
        BigDecimal rate = previous.subtract(recent == null ? BigDecimal.ZERO : recent)
                .divide(previous, 6, RoundingMode.HALF_UP)
                .multiply(HUNDRED);
        return clamp(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal declineRate(int previous, int recent) {
        if (previous <= 0) {
            return recent <= 0 ? HUNDRED : BigDecimal.ZERO;
        }
        BigDecimal rate = BigDecimal.valueOf(previous - recent)
                .divide(BigDecimal.valueOf(previous), 6, RoundingMode.HALF_UP)
                .multiply(HUNDRED);
        return clamp(rate).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal complaintRisk(int complaints, int tickets, ChurnConfig config) {
        BigDecimal value = BigDecimal.valueOf((long) complaints * config.complaintWeight()
                + (long) tickets * config.ticketWeight());
        return clamp(value).setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal clamp(BigDecimal value) {
        if (value.signum() < 0) {
            return BigDecimal.ZERO;
        }
        return value.compareTo(HUNDRED) > 0 ? HUNDRED : value;
    }

    /** 金额展示工具：保留两位小数并加千分位。 */
    static final class AiFormat {

        private AiFormat() {
        }

        static String amount(BigDecimal value) {
            BigDecimal scaled = (value == null ? BigDecimal.ZERO : value)
                    .setScale(2, RoundingMode.HALF_UP);
            return String.format("%,.2f", scaled.doubleValue());
        }
    }
}

package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.AssistantReasoner;

/**
 * 规则基线问答编排：关键词识别意图 + 固定模板填充已检索事实。
 * 答案中的数值与口径全部来自租户内查询结果，模板不补写任何未经检索的内容。
 */
@Component
public class RuleBasedAssistantReasoner implements AssistantReasoner {

    @Override
    public String code() {
        return "rule_based_assistant_v1";
    }

    @Override
    public String classify(String question) {
        String text = question == null ? "" : question.toLowerCase();
        if (containsAny(text, "审单", "报销", "发票", "合同", "合规")) {
            return "REVIEW";
        }
        if (containsAny(text, "流失", "客户风险", "churn")) {
            return "CHURN";
        }
        if (containsAny(text, "异常", "离群", "异动")) {
            return "ANOMALY";
        }
        if (containsAny(text, "预测", "forecast", "下季度", "下月")) {
            return "FORECAST";
        }
        if (containsAny(text, "收入", "营收", "毛利", "应收", "逾期", "回款", "指标")) {
            return "METRIC";
        }
        return "UNKNOWN";
    }

    @Override
    public String forecastAnswer(Map<String, Object> facts) {
        return "根据%s%s预测（算法 %s，批次 %s）：%s；回测 MAPE %s%%、偏差率 %s%%、准确率 %s%%。"
                .formatted(text(facts, "subjectName"), text(facts, "targetLabel"),
                        text(facts, "algorithmLabel"), text(facts, "runNo"),
                        text(facts, "summary"), text(facts, "mape"),
                        text(facts, "biasRate"), text(facts, "accuracyRate"))
                + "以上为租户内历史序列的统计基线预测，不构成经营承诺。";
    }

    @Override
    public String metricAnswer(Map<String, Object> facts) {
        return "%s（指标编码 %s，口径版本 v%s）：%s 取值为 %s%s。口径：%s。"
                .formatted(text(facts, "metricName"), text(facts, "metricCode"),
                        text(facts, "version"), text(facts, "latestPeriod"),
                        text(facts, "latestValue"), text(facts, "unit"),
                        text(facts, "caliber"));
    }

    @Override
    public String churnAnswer(Map<String, Object> facts) {
        return "当前租户客户流失评分共 %s 家：高风险 %s 家、中风险 %s 家、低风险 %s 家；高风险客户：%s。"
                .formatted(text(facts, "total"), text(facts, "high"), text(facts, "medium"),
                        text(facts, "low"), text(facts, "highNames"))
                + "评分口径：活跃度、订单频次、金额下滑、投诉工单四类特征加权，权重与阈值可配置。";
    }

    @Override
    public String anomalyAnswer(Map<String, Object> facts) {
        return "经营异常检测共 %s 个离群点（高 %s、中 %s）；最近异常：%s。"
                .formatted(text(facts, "total"), text(facts, "high"), text(facts, "medium"),
                        text(facts, "latestSummary"))
                + "检测口径：滚动窗口 Z 分数离群点，覆盖收入、成本、库存与回款序列。";
    }

    @Override
    public String reviewAnswer(Map<String, Object> facts) {
        return "当前待人工确认单据 %s 张，其中高风险 %s 张。示例：%s 风险分 %s（%s），命中：%s。"
                .formatted(text(facts, "pending"), text(facts, "high"),
                        text(facts, "sampleCaseNo"), text(facts, "sampleScore"),
                        text(facts, "sampleRiskLevel"), text(facts, "sampleFindings"))
                + "审单仅提供建议，不会自动过账；人工确认结果与操作人保留审计留痕。";
    }

    @Override
    public String noDataAnswer(String question) {
        return "当前租户数据中没有与「%s」匹配的指标口径或业务数据，无法给出结论。"
                .formatted(question == null ? "" : question)
                + "请补充指标名称（如营业收入、毛利率）或统计期间。";
    }

    @Override
    public BigDecimal confidence(String intent, int sourceCount) {
        if ("UNKNOWN".equals(intent) || sourceCount == 0) {
            return BigDecimal.ZERO.setScale(4);
        }
        BigDecimal base = switch (intent) {
            case "METRIC" -> new BigDecimal("0.95");
            case "FORECAST" -> new BigDecimal("0.92");
            case "CHURN", "ANOMALY" -> new BigDecimal("0.90");
            case "REVIEW" -> new BigDecimal("0.88");
            default -> new BigDecimal("0.50");
        };
        return sourceCount >= 2 ? base.setScale(4) : base.subtract(new BigDecimal("0.08")).setScale(4);
    }

    private static boolean containsAny(String text, String... keywords) {
        for (String keyword : keywords) {
            if (text.contains(keyword)) {
                return true;
            }
        }
        return false;
    }

    private static String text(Map<String, Object> facts, String key) {
        Object value = facts.get(key);
        return value == null ? "—" : String.valueOf(value);
    }
}

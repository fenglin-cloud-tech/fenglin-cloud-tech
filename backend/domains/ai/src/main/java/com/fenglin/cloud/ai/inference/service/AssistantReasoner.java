package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 受限问答适配层：意图识别与答案编排。默认实现为规则 + 模板基线，
 * 只允许基于本租户检索到的口径与查询结果作答，不生成无来源内容。
 */
public interface AssistantReasoner {

    String code();

    /** 返回 FORECAST/METRIC/CHURN/ANOMALY/REVIEW/UNKNOWN。 */
    String classify(String question);

    String forecastAnswer(Map<String, Object> facts);

    String metricAnswer(Map<String, Object> facts);

    String churnAnswer(Map<String, Object> facts);

    String anomalyAnswer(Map<String, Object> facts);

    String reviewAnswer(Map<String, Object> facts);

    String noDataAnswer(String question);

    BigDecimal confidence(String intent, int sourceCount);
}

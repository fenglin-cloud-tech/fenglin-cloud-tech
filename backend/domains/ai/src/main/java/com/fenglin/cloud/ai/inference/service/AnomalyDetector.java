package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 经营异常检测适配层：对收入/成本/库存/回款等序列做滚动窗口离群点识别。
 * 默认实现为 Z 分数基线，阈值可配置；可替换为其他统计或模型实现。
 */
public interface AnomalyDetector {

    String code();

    List<AnomalyFinding> detect(List<ForecastAlgorithm.ForecastSample> series, AnomalyConfig config);

    record AnomalyConfig(int window, int minPoints, BigDecimal zscoreThreshold,
                         BigDecimal highDeviation, BigDecimal mediumDeviation) {
    }

    /** 单个异常点：expected 为滚动窗口均值，deviationRate 为相对偏离。 */
    record AnomalyFinding(String period, BigDecimal actual, BigDecimal expected,
                          BigDecimal deviationRate, BigDecimal zscore, String direction,
                          String severity) {
    }
}

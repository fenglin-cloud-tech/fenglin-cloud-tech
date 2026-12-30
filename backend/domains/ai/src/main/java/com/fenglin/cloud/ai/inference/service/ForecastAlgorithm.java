package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 预测算法适配层：本地统计基线实现，可按 algorithm 编码替换为其他推理实现。
 * 输入为按期间升序的历史序列，输出逐期预测值、置信区间与残差标准差。
 */
public interface ForecastAlgorithm {

    String code();

    ForecastOutput forecast(List<ForecastSample> history, int horizon, ForecastConfig config);

    /** 历史序列点，period 为 yyyy-MM。 */
    record ForecastSample(String period, BigDecimal value) {
    }

    /** 模型参数：滑动窗口、平滑系数与置信水平。 */
    record ForecastConfig(int windowSize, BigDecimal alpha, BigDecimal confidenceLevel) {
    }

    /** 预测输出：values/lower/upper 与 horizon 等长。 */
    record ForecastOutput(List<BigDecimal> values, List<BigDecimal> lower, List<BigDecimal> upper,
                          BigDecimal sigma) {
    }
}

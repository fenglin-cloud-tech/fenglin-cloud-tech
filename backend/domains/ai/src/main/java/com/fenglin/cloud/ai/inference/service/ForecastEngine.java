package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 预测引擎：按算法编码选择适配实现，统一提供预测与回测（MAPE、偏差率、准确率）。
 * 新增算法只需实现 {@link ForecastAlgorithm} 并注册为 Bean，无需改动调用方。
 */
@Component
public class ForecastEngine {

    private final Map<String, ForecastAlgorithm> algorithms = new LinkedHashMap<>();

    public ForecastEngine(List<ForecastAlgorithm> beans) {
        for (ForecastAlgorithm algorithm : beans) {
            algorithms.put(algorithm.code(), algorithm);
        }
    }

    public List<String> supportedAlgorithms() {
        return List.copyOf(algorithms.keySet());
    }

    /**
     * 处理相关数据，入参依次为编码。
     *
     * @param code 编码
     *
     * @return 相关数据
     */
    public ForecastAlgorithm algorithm(String code) {
        ForecastAlgorithm algorithm = algorithms.get(code);
        if (algorithm == null) {
            throw ApiException.badRequest("不支持的预测算法：" + code);
        }
        return algorithm;
    }

    public ForecastAlgorithm.ForecastOutput forecast(List<ForecastAlgorithm.ForecastSample> history,
                                                     int horizon, String algorithmCode,
                                                     ForecastAlgorithm.ForecastConfig config) {
        requireHistory(history);
        if (horizon < 1 || horizon > 12) {
            throw ApiException.badRequest("预测期数取值范围为 1-12");
        }
        return algorithm(algorithmCode).forecast(history, horizon, config);
    }

    public BacktestOutcome backtest(List<ForecastAlgorithm.ForecastSample> history,
                                    int backtestPoints, String algorithmCode,
                                    ForecastAlgorithm.ForecastConfig config) {
        requireHistory(history);
        int points = Math.min(Math.max(1, backtestPoints), history.size() - 2);
        List<ForecastAlgorithm.ForecastSample> train = history.subList(0, history.size() - points);
        List<ForecastAlgorithm.ForecastSample> holdout = history.subList(history.size() - points,
                history.size());
        ForecastAlgorithm.ForecastOutput output = algorithm(algorithmCode)
                .forecast(train, points, config);
        List<BacktestPrediction> samples = new ArrayList<>();
        BigDecimal errorSum = BigDecimal.ZERO;
        BigDecimal biasSum = BigDecimal.ZERO;
        int counted = 0;
        for (int index = 0; index < points; index++) {
            BigDecimal actual = holdout.get(index).value();
            BigDecimal predicted = output.values().get(index);
            BigDecimal errorRate = BigDecimal.ZERO;
            BigDecimal bias = BigDecimal.ZERO;
            if (actual.signum() != 0) {
                errorRate = actual.subtract(predicted).abs()
                        .divide(actual.abs(), 6, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100));
                bias = predicted.subtract(actual)
                        .divide(actual.abs(), 6, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100));
                errorSum = errorSum.add(errorRate);
                biasSum = biasSum.add(bias);
                counted++;
            }
            samples.add(new BacktestPrediction(holdout.get(index).period(),
                    actual.setScale(2, RoundingMode.HALF_UP),
                    predicted.setScale(2, RoundingMode.HALF_UP),
                    errorRate.setScale(2, RoundingMode.HALF_UP)));
        }
        BigDecimal mape = counted == 0 ? BigDecimal.ZERO
                : errorSum.divide(BigDecimal.valueOf(counted), 4, RoundingMode.HALF_UP);
        BigDecimal biasRate = counted == 0 ? BigDecimal.ZERO
                : biasSum.divide(BigDecimal.valueOf(counted), 4, RoundingMode.HALF_UP);
        BigDecimal accuracy = BigDecimal.valueOf(100).subtract(mape).max(BigDecimal.ZERO)
                .setScale(4, RoundingMode.HALF_UP);
        return new BacktestOutcome(samples, mape, biasRate, accuracy);
    }

    private void requireHistory(List<ForecastAlgorithm.ForecastSample> history) {
        if (history == null || history.size() < 3) {
            throw ApiException.badRequest("历史序列至少需要 3 期数据");
        }
    }

    /** 回测明细：errorRate 为绝对百分比误差。 */
    public record BacktestPrediction(String period, BigDecimal actual, BigDecimal predicted,
                                     BigDecimal errorRate) {
    }

    /** 回测结果：mape/biasRate/accuracyRate 单位均为百分比。 */
    public record BacktestOutcome(List<BacktestPrediction> samples, BigDecimal mape,
                                  BigDecimal biasRate, BigDecimal accuracyRate) {
    }
}

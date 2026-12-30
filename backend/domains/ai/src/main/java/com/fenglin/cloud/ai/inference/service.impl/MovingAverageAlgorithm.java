package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.Statistics;

/**
 * 移动平均基线：以最近 windowSize 期均值外推；残差样本标准差用于置信区间。
 */
@Component
public class MovingAverageAlgorithm implements ForecastAlgorithm {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_UP);

    @Override
    public String code() {
        return "MOVING_AVERAGE";
    }

    @Override
    public ForecastOutput forecast(List<ForecastSample> history, int horizon, ForecastConfig config) {
        int window = Math.max(1, Math.min(config.windowSize(), history.size()));
        List<BigDecimal> values = new ArrayList<>();
        for (ForecastSample sample : history) {
            values.add(sample.value());
        }
        List<BigDecimal> residuals = new ArrayList<>();
        for (int index = window; index < values.size(); index++) {
            BigDecimal predicted = Statistics.mean(values.subList(index - window, index));
            residuals.add(values.get(index).subtract(predicted));
        }
        BigDecimal sigma = Statistics.stddev(residuals, Statistics.mean(residuals));
        BigDecimal z = Statistics.zValue(config.confidenceLevel());

        List<BigDecimal> working = new ArrayList<>(values);
        List<BigDecimal> forecasts = new ArrayList<>();
        List<BigDecimal> lower = new ArrayList<>();
        List<BigDecimal> upper = new ArrayList<>();
        for (int step = 1; step <= horizon; step++) {
            BigDecimal predicted = Statistics.mean(working.subList(working.size() - window,
                    working.size()));
            BigDecimal spread = z.multiply(sigma).multiply(Statistics.sqrt(BigDecimal.valueOf(step)), MC);
            forecasts.add(scale(predicted));
            lower.add(scale(predicted.subtract(spread)));
            upper.add(scale(predicted.add(spread)));
            working.add(predicted);
        }
        return new ForecastOutput(forecasts, lower, upper, scale(sigma));
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}

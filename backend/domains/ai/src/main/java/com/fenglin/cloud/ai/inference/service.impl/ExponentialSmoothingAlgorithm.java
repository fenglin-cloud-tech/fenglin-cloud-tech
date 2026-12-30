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
 * 一次指数平滑基线：level_t = alpha * y_t + (1 - alpha) * level_{t-1}。
 * 对近期变化更敏感，适合现金流这类波动序列。
 */
@Component
public class ExponentialSmoothingAlgorithm implements ForecastAlgorithm {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_UP);

    @Override
    public String code() {
        return "EXPONENTIAL_SMOOTHING";
    }

    @Override
    public ForecastOutput forecast(List<ForecastSample> history, int horizon, ForecastConfig config) {
        BigDecimal alpha = config.alpha() == null ? new BigDecimal("0.4") : config.alpha();
        List<BigDecimal> values = new ArrayList<>();
        for (ForecastSample sample : history) {
            values.add(sample.value());
        }
        BigDecimal level = values.get(0);
        List<BigDecimal> residuals = new ArrayList<>();
        for (int index = 1; index < values.size(); index++) {
            BigDecimal actual = values.get(index);
            residuals.add(actual.subtract(level));
            level = alpha.multiply(actual, MC)
                    .add(BigDecimal.ONE.subtract(alpha).multiply(level, MC), MC);
        }
        BigDecimal sigma = Statistics.stddev(residuals, Statistics.mean(residuals));
        BigDecimal z = Statistics.zValue(config.confidenceLevel());

        List<BigDecimal> forecasts = new ArrayList<>();
        List<BigDecimal> lower = new ArrayList<>();
        List<BigDecimal> upper = new ArrayList<>();
        for (int step = 1; step <= horizon; step++) {
            BigDecimal spread = z.multiply(sigma).multiply(Statistics.sqrt(BigDecimal.valueOf(step)), MC);
            forecasts.add(scale(level));
            lower.add(scale(level.subtract(spread)));
            upper.add(scale(level.add(spread)));
        }
        return new ForecastOutput(forecasts, lower, upper, scale(sigma));
    }

    private static BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}

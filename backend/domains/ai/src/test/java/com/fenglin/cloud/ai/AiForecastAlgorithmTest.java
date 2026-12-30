package com.fenglin.cloud.ai;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.ForecastEngine;
import com.fenglin.cloud.ai.inference.service.impl.ExponentialSmoothingAlgorithm;
import com.fenglin.cloud.ai.inference.service.impl.LinearRegressionAlgorithm;
import com.fenglin.cloud.ai.inference.service.impl.MovingAverageAlgorithm;
import com.fenglin.cloud.common.api.ApiException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 预测算法适配层单元测试：移动平均、指数平滑、线性回归与回测误差口径。
 */
class AiForecastAlgorithmTest {

    private final ForecastEngine engine = new ForecastEngine(List.of(
            new MovingAverageAlgorithm(), new ExponentialSmoothingAlgorithm(),
            new LinearRegressionAlgorithm()));
    private final ForecastAlgorithm.ForecastConfig config =
            new ForecastAlgorithm.ForecastConfig(3, new BigDecimal("0.4000"),
                    new BigDecimal("0.9500"));

    @Test
    void movingAverageRepeatsFlatSeries() {
        ForecastAlgorithm.ForecastOutput output = engine.forecast(
                series(100, 100, 100, 100, 100, 100, 100, 100), 2, "MOVING_AVERAGE", config);
        assertEquals(0, output.values().get(0).compareTo(new BigDecimal("100.00")));
        assertEquals(0, output.lower().get(0).compareTo(new BigDecimal("100.00")));
        assertEquals(0, output.sigma().compareTo(BigDecimal.ZERO));
    }

    @Test
    void exponentialSmoothingFollowsRecentLevel() {
        ForecastAlgorithm.ForecastOutput output = engine.forecast(
                series(100, 100, 100, 100, 200), 1, "EXPONENTIAL_SMOOTHING", config);
        // alpha=0.4：level = 100 + 0.4 * (200 - 100) = 140
        assertEquals(0, output.values().get(0).compareTo(new BigDecimal("140.00")));
    }

    @Test
    void linearRegressionExtrapolatesTrend() {
        ForecastAlgorithm.ForecastOutput output = engine.forecast(
                series(100, 200, 300, 400, 500, 600, 700, 800), 2, "LINEAR_REGRESSION", config);
        assertEquals(0, output.values().get(0).compareTo(new BigDecimal("900.00")));
        assertEquals(0, output.values().get(1).compareTo(new BigDecimal("1000.00")));
        assertTrue(output.upper().get(0).compareTo(output.values().get(0)) >= 0);
    }

    @Test
    void backtestOnPerfectTrendHasZeroError() {
        ForecastEngine.BacktestOutcome outcome = engine.backtest(
                series(100, 200, 300, 400, 500, 600, 700, 800), 3, "LINEAR_REGRESSION", config);
        assertEquals(3, outcome.samples().size());
        assertEquals(0, outcome.mape().compareTo(BigDecimal.ZERO));
        assertEquals(0, outcome.biasRate().compareTo(BigDecimal.ZERO));
        assertEquals(0, outcome.accuracyRate().compareTo(new BigDecimal("100.0000")));
    }

    @Test
    void unknownAlgorithmIsRejected() {
        assertThrows(ApiException.class, () -> engine.forecast(series(1, 2, 3, 4), 1,
                "GRADIENT_BOOSTING", config));
    }

    private List<ForecastAlgorithm.ForecastSample> series(double... values) {
        List<ForecastAlgorithm.ForecastSample> samples = new ArrayList<>();
        for (int index = 0; index < values.length; index++) {
            samples.add(new ForecastAlgorithm.ForecastSample("2026-" + String.format("%02d", index + 1),
                    BigDecimal.valueOf(values[index])));
        }
        return samples;
    }
}

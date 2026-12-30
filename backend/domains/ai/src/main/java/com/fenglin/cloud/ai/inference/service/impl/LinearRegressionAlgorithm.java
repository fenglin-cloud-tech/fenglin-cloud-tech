package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.Statistics;

/**
 * 一元线性回归基线：最小二乘拟合期间趋势并外推。
 * 置信区间按预测点标准误 1 + 1/n + (x - x̄)² / Sxx 计算。
 */
@Component
public class LinearRegressionAlgorithm implements ForecastAlgorithm {

    @Override
    public String code() {
        return "LINEAR_REGRESSION";
    }

    @Override
    public ForecastOutput forecast(List<ForecastSample> history, int horizon, ForecastConfig config) {
        int n = history.size();
        double[] y = new double[n];
        for (int index = 0; index < n; index++) {
            y[index] = history.get(index).value().doubleValue();
        }
        double meanX = (n + 1) / 2.0;
        double meanY = 0;
        for (double value : y) {
            meanY += value;
        }
        meanY /= n;
        double sxx = 0;
        double sxy = 0;
        for (int index = 0; index < n; index++) {
            double x = index + 1.0;
            sxx += (x - meanX) * (x - meanX);
            sxy += (x - meanX) * (y[index] - meanY);
        }
        double slope = sxx == 0 ? 0 : sxy / sxx;
        double intercept = meanY - slope * meanX;

        double residualSum = 0;
        for (int index = 0; index < n; index++) {
            double fitted = intercept + slope * (index + 1.0);
            residualSum += (y[index] - fitted) * (y[index] - fitted);
        }
        double sigma = n > 2 ? Math.sqrt(residualSum / (n - 2)) : 0;
        double z = Statistics.zValue(config.confidenceLevel()).doubleValue();

        List<BigDecimal> forecasts = new ArrayList<>();
        List<BigDecimal> lower = new ArrayList<>();
        List<BigDecimal> upper = new ArrayList<>();
        for (int step = 1; step <= horizon; step++) {
            double x = n + step;
            double predicted = intercept + slope * x;
            double standardError = sxx == 0 ? sigma
                    : sigma * Math.sqrt(1 + 1.0 / n + Math.pow(x - meanX, 2) / sxx);
            forecasts.add(scale(predicted));
            lower.add(scale(predicted - z * standardError));
            upper.add(scale(predicted + z * standardError));
        }
        return new ForecastOutput(forecasts, lower, upper, scale(sigma));
    }

    private static BigDecimal scale(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }
}

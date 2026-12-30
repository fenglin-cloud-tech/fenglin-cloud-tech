package com.fenglin.cloud.ai.inference.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.fenglin.cloud.ai.inference.service.AnomalyDetector;
import com.fenglin.cloud.ai.inference.service.ForecastAlgorithm;
import com.fenglin.cloud.ai.inference.service.Statistics;

/**
 * Z 分数离群点检测基线：以每期前 window 期为参照窗口，计算均值与样本标准差，
 * |Z| 超过阈值即判定异常；严重程度按相对偏离幅度分层（HIGH/MEDIUM/LOW）。
 */
@Component
public class ZScoreAnomalyDetector implements AnomalyDetector {

    @Override
    public String code() {
        return "ZSCORE";
    }

    @Override
    public List<AnomalyFinding> detect(List<ForecastAlgorithm.ForecastSample> series,
                                       AnomalyConfig config) {
        List<AnomalyFinding> findings = new ArrayList<>();
        if (series == null || series.size() <= config.minPoints()) {
            return findings;
        }
        for (int index = config.minPoints(); index < series.size(); index++) {
            int from = Math.max(0, index - config.window());
            List<BigDecimal> window = new ArrayList<>();
            for (int cursor = from; cursor < index; cursor++) {
                window.add(series.get(cursor).value());
            }
            BigDecimal mean = Statistics.mean(window);
            BigDecimal sigma = Statistics.stddev(window, mean);
            if (sigma.signum() == 0) {
                continue;
            }
            BigDecimal actual = series.get(index).value();
            BigDecimal zscore = actual.subtract(mean).divide(sigma, 4, RoundingMode.HALF_UP);
            if (zscore.abs().compareTo(config.zscoreThreshold()) < 0) {
                continue;
            }
            BigDecimal deviation = mean.signum() == 0 ? BigDecimal.ZERO
                    : actual.subtract(mean).divide(mean, 6, RoundingMode.HALF_UP);
            BigDecimal deviationRate = deviation.setScale(4, RoundingMode.HALF_UP);
            BigDecimal absRate = deviationRate.abs();
            String severity = absRate.compareTo(config.highDeviation()) >= 0 ? "HIGH"
                    : absRate.compareTo(config.mediumDeviation()) >= 0 ? "MEDIUM" : "LOW";
            findings.add(new AnomalyFinding(series.get(index).period(),
                    actual.setScale(2, RoundingMode.HALF_UP),
                    mean.setScale(2, RoundingMode.HALF_UP),
                    deviationRate, zscore,
                    zscore.signum() >= 0 ? "HIGH" : "LOW", severity));
        }
        return findings;
    }
}

package com.fenglin.cloud.ai.inference.service;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.List;

/**
 * 统计工具：均值、样本标准差、置信水平对应的 Z 值。
 * 仅使用 JDK 数学能力，不引入外部推理依赖。
 */
public final class Statistics {

    private static final MathContext MC = new MathContext(12, RoundingMode.HALF_UP);

    private Statistics() {
    }

    /**
     * 处理相关数据，入参依次为values 入参。
     *
     * @param values values 入参
     *
     * @return 相关数据
     */
    public static BigDecimal mean(List<BigDecimal> values) {
        if (values == null || values.isEmpty()) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            sum = sum.add(value);
        }
        return sum.divide(BigDecimal.valueOf(values.size()), MC);
    }

    /** 样本标准差（n-1 分母）；样本不足 2 个返回 0。 */
    public static BigDecimal stddev(List<BigDecimal> values, BigDecimal mean) {
        if (values == null || values.size() < 2) {
            return BigDecimal.ZERO;
        }
        BigDecimal sum = BigDecimal.ZERO;
        for (BigDecimal value : values) {
            BigDecimal diff = value.subtract(mean);
            sum = sum.add(diff.multiply(diff));
        }
        return sqrt(sum.divide(BigDecimal.valueOf(values.size() - 1L), MC));
    }

    /**
     * 处理相关数据，入参依次为value 入参。
     *
     * @param value value 入参
     *
     * @return 相关数据
     */
    public static BigDecimal sqrt(BigDecimal value) {
        if (value.signum() <= 0) {
            return BigDecimal.ZERO;
        }
        return value.sqrt(MC);
    }

    /** 双侧置信水平对应 Z 值，未覆盖的置信水平按 1.96 处理。 */
    public static BigDecimal zValue(BigDecimal confidenceLevel) {
        BigDecimal level = confidenceLevel == null ? new BigDecimal("0.95") : confidenceLevel;
        if (level.compareTo(new BigDecimal("0.90")) >= 0 && level.compareTo(new BigDecimal("0.95")) < 0) {
            return new BigDecimal("1.645");
        }
        if (level.compareTo(new BigDecimal("0.95")) >= 0 && level.compareTo(new BigDecimal("0.99")) < 0) {
            return new BigDecimal("1.960");
        }
        if (level.compareTo(new BigDecimal("0.99")) >= 0) {
            return new BigDecimal("2.576");
        }
        if (level.compareTo(new BigDecimal("0.80")) >= 0) {
            return new BigDecimal("1.282");
        }
        return new BigDecimal("1.960");
    }
}

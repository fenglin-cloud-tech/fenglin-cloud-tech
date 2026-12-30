package com.fenglin.cloud.billing.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 按量计价：先扣除套餐包含量，再对超额部分按阶梯价逐档累进计价。
 *
 * <pre>
 * 例：tiers = [0,1000) × 0.10，[1000,∞) × 0.05，用量 2500、包含 500
 *     超额 2000 → 1000×0.10 + 1000×0.05 = 150.0000
 * </pre>
 *
 * <p>阶梯按「超额量」从 0 开始累计；未配置阶梯时退化为 {@code overagePrice} 单一单价。
 * 金额一律 DECIMAL(20,4)、HALF_UP；数量 DECIMAL(20,6)。</p>
 */
public final class UsagePricing {

    private UsagePricing() {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record Tier(BigDecimal fromQty, BigDecimal toQty, BigDecimal unitPrice) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record Result(BigDecimal overageQty, BigDecimal amount) {
    }

    /**
     * 构造用量计费结果。
     *
     * @param quantity    账期累计用量
     * @param includedQty 套餐包含量（不计费）
     * @param overagePrice 单一超额单价（未配置阶梯时使用）
     * @param tiers       阶梯价（可为空）
     */
    public static Result price(BigDecimal quantity, BigDecimal includedQty, BigDecimal overagePrice,
                               List<Tier> tiers) {
        BigDecimal total = quantity == null ? BigDecimal.ZERO : quantity.max(BigDecimal.ZERO);
        BigDecimal included = includedQty == null ? BigDecimal.ZERO : includedQty.max(BigDecimal.ZERO);
        BigDecimal overage = total.subtract(included).max(BigDecimal.ZERO);
        if (overage.signum() == 0) {
            return new Result(BigDecimal.ZERO, BigDecimal.ZERO);
        }
        if (tiers == null || tiers.isEmpty()) {
            BigDecimal price = overagePrice == null ? BigDecimal.ZERO : overagePrice;
            return new Result(overage, overage.multiply(price).setScale(4, RoundingMode.HALF_UP));
        }
        BigDecimal remaining = overage;
        BigDecimal amount = BigDecimal.ZERO;
        for (Tier tier : tiers) {
            if (remaining.signum() <= 0) {
                break;
            }
            BigDecimal from = tier.fromQty() == null ? BigDecimal.ZERO : tier.fromQty();
            BigDecimal upper = tier.toQty();
            BigDecimal capacity = upper == null ? remaining
                    : upper.subtract(from).max(BigDecimal.ZERO);
            BigDecimal take = capacity.min(remaining);
            if (take.signum() <= 0) {
                continue;
            }
            amount = amount.add(take.multiply(tier.unitPrice() == null
                    ? BigDecimal.ZERO : tier.unitPrice()));
            remaining = remaining.subtract(take);
        }
        return new Result(overage, amount.setScale(4, RoundingMode.HALF_UP));
    }
}

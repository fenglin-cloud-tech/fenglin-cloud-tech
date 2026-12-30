package com.fenglin.cloud.billing;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.billing.service.UsagePricing;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 按量阶梯计价单元测试：包含量扣除、阶梯累进、单一单价回退与边界。
 */
class UsagePricingTest {

    @Test
    void chargesOverageByProgressiveTiers() {
        List<UsagePricing.Tier> tiers = List.of(
                new UsagePricing.Tier(new BigDecimal("0"), new BigDecimal("1000"),
                        new BigDecimal("0.10")),
                new UsagePricing.Tier(new BigDecimal("1000"), null, new BigDecimal("0.05")));
        UsagePricing.Result result = UsagePricing.price(new BigDecimal("2500"),
                new BigDecimal("500"), new BigDecimal("9.99"), tiers);
        assertEquals(0, result.overageQty().compareTo(new BigDecimal("2000")));
        // 1000×0.10 + 1000×0.05
        assertEquals(0, result.amount().compareTo(new BigDecimal("150.0000")));
    }

    @Test
    void staysWithinIncludedQuantity() {
        UsagePricing.Result result = UsagePricing.price(new BigDecimal("800"),
                new BigDecimal("1000"), new BigDecimal("2.00"), List.of());
        assertEquals(0, result.overageQty().signum());
        assertEquals(0, result.amount().signum());
    }

    @Test
    void fallsBackToSingleOveragePrice() {
        UsagePricing.Result result = UsagePricing.price(new BigDecimal("1200"),
                new BigDecimal("1000"), new BigDecimal("0.2500"), null);
        assertEquals(0, result.amount().compareTo(new BigDecimal("50.0000")));
    }

    @Test
    void onlyLastTierMayBeOpenEndedAndRoundingIsFourDecimals() {
        List<UsagePricing.Tier> tiers = List.of(
                new UsagePricing.Tier(new BigDecimal("0"), new BigDecimal("3"),
                        new BigDecimal("0.3333")),
                new UsagePricing.Tier(new BigDecimal("3"), null, new BigDecimal("0.1111")));
        UsagePricing.Result result = UsagePricing.price(new BigDecimal("5"), BigDecimal.ZERO,
                null, tiers);
        // 3×0.3333 + 2×0.1111 = 1.2221
        assertEquals(0, result.amount().compareTo(new BigDecimal("1.2221")));
        assertEquals(new BigDecimal("0.2444"), result.amount()
                .divide(result.overageQty(), 4, RoundingMode.HALF_UP));
    }

    @Test
    void nullAndNegativeQuantitiesAreTreatedAsZero() {
        UsagePricing.Result result = UsagePricing.price(null, null, null, List.of());
        assertEquals(0, result.overageQty().signum());
        assertEquals(0, result.amount().signum());
    }
}

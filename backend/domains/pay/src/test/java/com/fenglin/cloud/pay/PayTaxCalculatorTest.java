package com.fenglin.cloud.pay;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

import com.fenglin.cloud.pay.service.PayTaxCalculator;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 中国个人所得税累计预扣：七级累进税率与速算扣除数边界。
 */
class PayTaxCalculatorTest {

    @Test
    void usesSevenBracketCumulativeRates() {
        assertBracket("30000", "0.03", "0");
        assertBracket("36000", "0.03", "0");
        assertBracket("36000.01", "0.10", "2520");
        assertBracket("144000", "0.10", "2520");
        assertBracket("144000.01", "0.20", "16920");
        assertBracket("300000", "0.20", "16920");
        assertBracket("300000.01", "0.25", "31920");
        assertBracket("420000", "0.25", "31920");
        assertBracket("420000.01", "0.30", "52920");
        assertBracket("660000", "0.30", "52920");
        assertBracket("660000.01", "0.35", "85920");
        assertBracket("960000", "0.35", "85920");
        assertBracket("960000.01", "0.45", "181920");
    }

    @Test
    void currentMonthTaxIsCumulativeTaxMinusWithheld() {
        PayTaxCalculator.Result first = PayTaxCalculator.compute(new BigDecimal("21100.00"),
                BigDecimal.ZERO);
        assertAmount("633.00", first.cumulativeTax());
        assertAmount("633.00", first.periodTax());

        // 第二个月累计应纳税所得额 42200，累计应纳税额 1700，扣除首月已预扣 633
        PayTaxCalculator.Result second = PayTaxCalculator.compute(new BigDecimal("42200.00"),
                new BigDecimal("633.00"));
        assertAmount("1700.00", second.cumulativeTax());
        assertAmount("1067.00", second.periodTax());

        // 累计税额小于已预扣时不退税，本月税额为 0
        PayTaxCalculator.Result third = PayTaxCalculator.compute(new BigDecimal("40000.00"),
                new BigDecimal("1700.00"));
        assertAmount("0.00", third.periodTax());
    }

    private void assertBracket(String taxable, String rate, String quick) {
        PayTaxCalculator.Bracket bracket =
                PayTaxCalculator.bracket(new BigDecimal(taxable));
        assertEquals(new BigDecimal(rate), bracket.rate(), taxable);
        assertEquals(new BigDecimal(quick), bracket.quickDeduction(), taxable);
    }

    private void assertAmount(String expected, BigDecimal actual) {
        assertEquals(0, new BigDecimal(expected).compareTo(actual),
                "期望 " + expected + "，实际 " + actual);
    }
}

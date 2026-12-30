package com.fenglin.cloud.pay.service;

import java.math.BigDecimal;
import java.util.List;

/**
 * 中国个人所得税累计预扣法：按累计应纳税所得额套用七级超额累进税率，
 * 本月应纳税额 = 累计应纳税额 − 本年已预扣税额（不为负）。
 */
public final class PayTaxCalculator {

    private PayTaxCalculator() {
    }

    /**
     * 税率档位：累计应纳税所得额上限、适用税率与速算扣除数。
     *
     * @param upTo 累计应纳税所得额上限，null 表示最高档无上限
     * @param rate 适用税率
     * @param quickDeduction 速算扣除数
     */
    public record Bracket(BigDecimal upTo, BigDecimal rate, BigDecimal quickDeduction) {
    }

    /**
     * 个税计算结果：累计口径与本期口径。
     *
     * @param cumulativeTaxable 累计应纳税所得额
     * @param rate 适用税率
     * @param quickDeduction 速算扣除数
     * @param cumulativeTax 累计应纳税额
     * @param periodTax 本期应纳税额
     */
    public record Result(BigDecimal cumulativeTaxable, BigDecimal rate, BigDecimal quickDeduction,
                  BigDecimal cumulativeTax, BigDecimal periodTax) {
    }

    public static final List<Bracket> BRACKETS = List.of(
            new Bracket(new BigDecimal("36000"), new BigDecimal("0.03"), new BigDecimal("0")),
            new Bracket(new BigDecimal("144000"), new BigDecimal("0.10"), new BigDecimal("2520")),
            new Bracket(new BigDecimal("300000"), new BigDecimal("0.20"), new BigDecimal("16920")),
            new Bracket(new BigDecimal("420000"), new BigDecimal("0.25"), new BigDecimal("31920")),
            new Bracket(new BigDecimal("660000"), new BigDecimal("0.30"), new BigDecimal("52920")),
            new Bracket(new BigDecimal("960000"), new BigDecimal("0.35"), new BigDecimal("85920")),
            new Bracket(null, new BigDecimal("0.45"), new BigDecimal("181920")));

    /**
     * 按累计应纳税所得额匹配适用税率档位。
     *
     * @param cumulativeTaxable 累计应纳税所得额，null 视为 0
     * @return 命中的税率档位
     */
    public static Bracket bracket(BigDecimal cumulativeTaxable) {
        BigDecimal taxable = cumulativeTaxable == null ? BigDecimal.ZERO : cumulativeTaxable;
        for (Bracket bracket : BRACKETS) {
            if (bracket.upTo() == null || taxable.compareTo(bracket.upTo()) <= 0) {
                return bracket;
            }
        }
        return BRACKETS.get(BRACKETS.size() - 1);
    }

    /**
     * 按累计预扣法计算累计应纳税额与本期应纳税额。
     *
     * @param cumulativeTaxable 累计应纳税所得额（收入 − 累计减除费用 − 累计专项扣除）
     * @param priorCumulativeTax 本年此前月份已预扣税额合计
     */
    public static Result compute(BigDecimal cumulativeTaxable, BigDecimal priorCumulativeTax) {
        BigDecimal taxable = PaySupport.maxZero(cumulativeTaxable);
        Bracket bracket = bracket(taxable);
        BigDecimal cumulativeTax = PaySupport.maxZero(
                taxable.multiply(bracket.rate()).subtract(bracket.quickDeduction()));
        BigDecimal periodTax = PaySupport.maxZero(cumulativeTax.subtract(
                priorCumulativeTax == null ? BigDecimal.ZERO : priorCumulativeTax));
        return new Result(taxable, bracket.rate(), bracket.quickDeduction(), cumulativeTax, periodTax);
    }

    static String bracketLabels() {
        return "不超过36000元:3%; 36000-144000元:10%; 144000-300000元:20%; "
                + "300000-420000元:25%; 420000-660000元:30%; 660000-960000元:35%; 超过960000元:45%";
    }
}

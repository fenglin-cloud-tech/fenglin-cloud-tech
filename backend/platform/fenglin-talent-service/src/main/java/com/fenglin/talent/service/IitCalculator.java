package com.fenglin.talent.service;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 居民个人工资薪金个人所得税累计预扣法（本地计算，不依赖外部税务服务）。
 *
 * <p>累计预扣法：累计应纳税所得额 = 累计应税收入 - 累计减除费用（5000 元/月）；
 * 累计应纳税额 = 累计应纳税所得额 × 预扣率 - 速算扣除数；本期应预扣税额 =
 * 累计应纳税额 - 累计已预扣税额，负数按 0 处理（年度汇算时再处理退税）。</p>
 */
@Component
public class IitCalculator {

    private static final BigDecimal MONTHLY_BASIC_DEDUCTION = new BigDecimal("5000");

    /** {累计应纳税所得额上限, 预扣率, 速算扣除数}，上限为 null 表示最后一档。 */
    private static final BigDecimal[][] BRACKETS = {
            {new BigDecimal("36000"), new BigDecimal("0.03"), new BigDecimal("0")},
            {new BigDecimal("144000"), new BigDecimal("0.10"), new BigDecimal("2520")},
            {new BigDecimal("300000"), new BigDecimal("0.20"), new BigDecimal("16920")},
            {new BigDecimal("420000"), new BigDecimal("0.25"), new BigDecimal("31920")},
            {new BigDecimal("660000"), new BigDecimal("0.30"), new BigDecimal("52920")},
            {new BigDecimal("960000"), new BigDecimal("0.35"), new BigDecimal("85920")},
            {null, new BigDecimal("0.45"), new BigDecimal("181920")}};

    public record Calc(BigDecimal taxableIncome, BigDecimal cumulativeTaxableIncome,
                       BigDecimal basicDeduction, int deductionMonths, BigDecimal rate,
                       BigDecimal quickDeduction, BigDecimal cumulativeTax, BigDecimal priorTax,
                       BigDecimal tax) {
    }

    /**
     * @param currentTaxable          本期应税收入
     * @param priorCumulativeTaxable  本纳税年度此前累计应税收入
     * @param priorTax                本纳税年度此前累计已预扣税额
     * @param deductionMonths         本纳税年度截至本期的减除费用月数
     */
    public Calc compute(BigDecimal currentTaxable, BigDecimal priorCumulativeTaxable,
                        BigDecimal priorTax, int deductionMonths) {
        BigDecimal current = money(currentTaxable);
        BigDecimal priorIncome = money(priorCumulativeTaxable);
        BigDecimal prior = money(priorTax);
        int months = Math.max(deductionMonths, 0);
        BigDecimal basicDeduction = MONTHLY_BASIC_DEDUCTION.multiply(BigDecimal.valueOf(months));
        BigDecimal cumulativeTaxable = current.add(priorIncome).subtract(basicDeduction);
        if (cumulativeTaxable.signum() < 0) {
            cumulativeTaxable = BigDecimal.ZERO;
        }
        BigDecimal[] bracket = bracket(cumulativeTaxable);
        BigDecimal cumulativeTax = money(cumulativeTaxable.multiply(bracket[1]).subtract(bracket[2]));
        if (cumulativeTax.signum() < 0) {
            cumulativeTax = BigDecimal.ZERO;
        }
        BigDecimal tax = cumulativeTax.subtract(prior);
        if (tax.signum() < 0) {
            tax = BigDecimal.ZERO;
        }
        return new Calc(current, cumulativeTaxable, basicDeduction, months, bracket[1], bracket[2],
                cumulativeTax, prior, money(tax));
    }

    private static BigDecimal[] bracket(BigDecimal cumulativeTaxable) {
        for (BigDecimal[] bracket : BRACKETS) {
            if (bracket[0] == null || cumulativeTaxable.compareTo(bracket[0]) <= 0) {
                return bracket;
            }
        }
        return BRACKETS[BRACKETS.length - 1];
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}

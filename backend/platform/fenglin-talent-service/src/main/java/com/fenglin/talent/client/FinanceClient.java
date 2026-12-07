package com.fenglin.talent.client;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 财务域客户端：薪资发放批次生成凭证草稿（内部接口，不绕过账套与期间校验）。
 */
public interface FinanceClient {

    VoucherDraftResult createPayrollVoucherDraft(long tenantId, long userId, LocalDate voucherDate,
                                                 String summary, String sourceType, Long sourceBizId,
                                                 List<VoucherEntry> entries);

    record VoucherEntry(String summary, String subjectCode, String direction, BigDecimal amount) {
    }

    record VoucherDraftResult(long ledgerId, long voucherId, String voucherNo, String status) {
    }
}

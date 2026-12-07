package com.fenglin.finance.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.finance.FinanceErrorCode;
import com.fenglin.finance.mapper.LedgerMapper;
import com.fenglin.finance.service.TenantFinanceInitService;
import com.fenglin.finance.service.VoucherService;
import com.fenglin.finance.service.VoucherService.EntryDraft;
import com.fenglin.finance.support.Rows;
import com.fenglin.finance.web.dto.FinanceDtos.TenantInitView;
import com.fenglin.finance.web.dto.FinanceDtos.VoucherView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 服务间内部接口，仅供 tenant-service 开通/补齐租户时调用。
 *
 * <p>不经过网关对外暴露，用共享内部令牌校验；账套类接口的用户态权限不适用。</p>
 */
@RestController
@RequestMapping("/api/finance/v1/internal")
public class FinanceInternalController {

    private final TenantFinanceInitService initService;
    private final VoucherService voucherService;
    private final LedgerMapper ledgerMapper;
    private final String internalToken;

    public FinanceInternalController(TenantFinanceInitService initService, VoucherService voucherService,
                                     LedgerMapper ledgerMapper,
                                     @Value("${fenglin.internal.token:fenglin-internal-dev}") String internalToken) {
        this.initService = initService;
        this.voucherService = voucherService;
        this.ledgerMapper = ledgerMapper;
        this.internalToken = internalToken;
    }

    @PostMapping("/tenants/{tenantId}/finance-init")
    public ApiResponse<TenantInitView> initTenant(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @PathVariable("tenantId") long tenantId,
            @RequestBody(required = false) InitRequest request) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(CommonErrorCode.FORBIDDEN);
        }
        String tenantName = request == null ? null : request.tenantName();
        return ApiResponse.success(initService.initialize(tenantId, tenantName));
    }

    public record InitRequest(String tenantName) {
    }

    /**
     * TAL-14：薪资发放批次生成凭证草稿。只建 DRAFT，不审核、不过账；
     * 仍走财务域账套、科目与期间校验，不因内部调用放宽。
     */
    @PostMapping("/payroll-voucher-draft")
    @Transactional
    public ApiResponse<PayrollVoucherDraftView> payrollVoucherDraft(
            @RequestHeader(value = "X-Internal-Token", required = false) String token,
            @RequestBody PayrollVoucherDraftRequest request) {
        if (token == null || !token.equals(internalToken)) {
            throw new BizException(CommonErrorCode.FORBIDDEN);
        }
        if (request == null || request.tenantId() <= 0 || request.entries() == null
                || request.entries().isEmpty()) {
            throw new BizException(FinanceErrorCode.PARAM_INVALID);
        }
        long tenantId = request.tenantId();
        long userId = request.userId() == null ? 0L : request.userId();
        TenantContext.Snapshot previous = TenantContext.get();
        TenantContext.set(tenantId, userId, "SYSTEM", null, true);
        try {
            Long ledgerId = ledgerMapper.findLedgerIdByCode(tenantId, "DEFAULT");
            if (ledgerId == null) {
                List<Map<String, Object>> ledgers = ledgerMapper.listLedgers(tenantId);
                if (ledgers.isEmpty()) {
                    throw new BizException(FinanceErrorCode.RESOURCE_NOT_FOUND);
                }
                ledgerId = Rows.lngVal(ledgers.get(0), "id");
            }
            List<EntryDraft> drafts = new ArrayList<>();
            for (PayrollVoucherEntry entry : request.entries()) {
                if (entry == null || blank(entry.subjectCode()) || blank(entry.direction())
                        || entry.amount() == null) {
                    throw new BizException(FinanceErrorCode.PARAM_INVALID);
                }
                drafts.add(new EntryDraft(entry.summary(), entry.subjectCode(), entry.direction(),
                        entry.amount()));
            }
            LocalDate voucherDate = blank(request.voucherDate()) ? LocalDate.now()
                    : LocalDate.parse(request.voucherDate());
            String sourceType = blank(request.sourceType()) ? "PAYROLL_BATCH" : request.sourceType();
            String summary = blank(request.summary()) ? "工资发放" : request.summary();
            long voucherId = voucherService.createSystem(ledgerId, voucherDate, summary, sourceType,
                    request.sourceBizId(), "DRAFT", "CNY", drafts);
            VoucherView voucher = voucherService.detail(voucherId);
            return ApiResponse.success(new PayrollVoucherDraftView(tenantId, ledgerId, voucherId,
                    voucher.voucherNo(), voucher.status()));
        } finally {
            if (previous != null) {
                TenantContext.set(previous.tenantId(), previous.userId(), previous.clientType(),
                        previous.requestId(), previous.crossTenant());
            } else {
                TenantContext.clear();
            }
        }
    }

    public record PayrollVoucherEntry(String summary, String subjectCode, String direction,
                                      BigDecimal amount) {
    }

    public record PayrollVoucherDraftRequest(long tenantId, Long userId, String voucherDate,
                                             String summary, String sourceType, Long sourceBizId,
                                             List<PayrollVoucherEntry> entries) {
    }

    public record PayrollVoucherDraftView(long tenantId, long ledgerId, long voucherId, String voucherNo,
                                          String status) {
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }
}

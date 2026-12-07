package com.fenglin.talent.client;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 财务域内部接口客户端。仅用于薪资发放批次生成凭证草稿，凭证仍走财务账套、科目与期间校验。
 */
@Component
public class HttpFinanceClient implements FinanceClient {

    private final RestClient restClient;
    private final String serviceUrl;
    private final String internalToken;

    public HttpFinanceClient(@Value("${fenglin.talent.finance-service-url:http://localhost:18098}") String serviceUrl,
                             @Value("${fenglin.internal.token:fenglin-internal-dev}") String internalToken) {
        this.serviceUrl = serviceUrl.endsWith("/") ? serviceUrl.substring(0, serviceUrl.length() - 1) : serviceUrl;
        this.internalToken = internalToken;
        this.restClient = RestClient.create();
    }

    @Override
    @SuppressWarnings("unchecked")
    public VoucherDraftResult createPayrollVoucherDraft(long tenantId, long userId, LocalDate voucherDate,
                                                        String summary, String sourceType, Long sourceBizId,
                                                        List<VoucherEntry> entries) {
        List<Map<String, Object>> bodyEntries = new ArrayList<>();
        for (VoucherEntry entry : entries) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("summary", entry.summary());
            item.put("subject_code", entry.subjectCode());
            item.put("direction", entry.direction());
            item.put("amount", entry.amount());
            bodyEntries.add(item);
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("tenant_id", tenantId);
        body.put("user_id", userId);
        body.put("voucher_date", voucherDate == null ? null : voucherDate.toString());
        body.put("summary", summary);
        body.put("source_type", sourceType);
        body.put("source_biz_id", sourceBizId);
        body.put("entries", bodyEntries);
        try {
            Map<String, Object> response = restClient.post()
                    .uri(serviceUrl + "/api/finance/v1/internal/payroll-voucher-draft")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("X-Internal-Token", internalToken)
                    .header("X-Tenant-Id", String.valueOf(tenantId))
                    .header("X-User-Id", String.valueOf(userId))
                    .body(body)
                    .retrieve()
                    .body(Map.class);
            Object data = response == null ? null : response.get("data");
            if (data instanceof Map<?, ?> map) {
                long ledgerId = number(map.get("ledger_id"));
                long voucherId = number(map.get("voucher_id"));
                Object no = map.get("voucher_no");
                Object status = map.get("status");
                return new VoucherDraftResult(ledgerId, voucherId, no == null ? null : String.valueOf(no),
                        status == null ? null : String.valueOf(status));
            }
            throw new IllegalStateException("财务凭证草稿响应缺少 data");
        } catch (RuntimeException ex) {
            throw new IllegalStateException("生成薪资凭证草稿失败：" + ex.getMessage(), ex);
        }
    }

    private static long number(Object value) {
        if (value instanceof Number number) {
            return number.longValue();
        }
        return value == null ? 0L : Long.parseLong(String.valueOf(value));
    }
}

package com.fenglin.crm.web;

import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.security.PermissionGuard;
import com.fenglin.common.tenant.TenantContext;
import com.fenglin.crm.service.QuotationService;
import com.fenglin.crm.web.dto.CrmDtos.ApprovalResultRequest;
import com.fenglin.crm.web.dto.CrmDtos.QuotationView;
import com.fenglin.crm.web.dto.CrmDtos.WorkflowApprovalCallbackRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 扩展：内部审批结果回调。工作流中心审批完成后回写报价状态（下一批可改为 MQ 订阅）。
 */
@RestController
public class CrmInternalController {

    private final QuotationService quotationService;
    /** 回调凭据 -> 租户：租户上下文只能由凭据解析得出，不能采信请求体。 */
    private final Map<String, Long> callbackTenants;

    public CrmInternalController(QuotationService quotationService,
                                 @Value("${fenglin.crm.workflow-callback-tokens:}") String callbackTokens) {
        this.quotationService = quotationService;
        this.callbackTenants = parseTokens(callbackTokens);
        if (callbackTenants.isEmpty()) {
            throw new IllegalStateException("未配置 fenglin.crm.workflow-callback-tokens"
                    + "（格式 tenantId:token[,tenantId:token]），工作流回调无法校验租户凭据，服务拒绝启动");
        }
    }

    @PostMapping("/api/crm/v1/internal/quotations/{id}/approval")
    public ApiResponse<QuotationView> approval(
            @RequestHeader(value = "X-Permissions", required = false) String permissions,
            @PathVariable("id") long id,
            @RequestBody ApprovalResultRequest request) {
        PermissionGuard.require(permissions, "crm:quotation:approve");
        return ApiResponse.success(quotationService.handleApproval(id, request.result(), request.comment()));
    }

    /**
     * CRM-09 方案 A：工作流实例结束回调（hub_wf_callback 直接投递到本服务，不经网关）。
     * 凭据按租户签发：命中凭据后以凭据所属租户建立上下文；请求体 tenant_id 只用于一致性校验，
     * 与凭据不一致直接拒绝，避免跨租户改写。重复投递在状态机内幂等。
     */
    @PostMapping("/api/crm/v1/internal/quotations/approval/callback")
    public ApiResponse<QuotationView> workflowCallback(
            @RequestHeader(value = "X-Callback-Token", required = false) String token,
            @RequestBody WorkflowApprovalCallbackRequest request) {
        Long tenantId = resolveTenant(token);
        if (tenantId == null) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "回调令牌无效");
        }
        if (request == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "回调请求体不能为空");
        }
        if (request.tenantId() != null && !tenantId.equals(request.tenantId())) {
            throw new BizException(CommonErrorCode.FORBIDDEN, "回调令牌与 tenant_id 不匹配");
        }
        TenantContext.set(tenantId, request.operatorId() == null ? 0L : request.operatorId(),
                "SYSTEM", null, false);
        return ApiResponse.success(quotationService.handleWorkflowCallback(request));
    }

    private Long resolveTenant(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        byte[] presented = token.getBytes(StandardCharsets.UTF_8);
        Long matched = null;
        for (Map.Entry<String, Long> entry : callbackTenants.entrySet()) {
            if (MessageDigest.isEqual(presented, entry.getKey().getBytes(StandardCharsets.UTF_8))) {
                matched = entry.getValue();
            }
        }
        return matched;
    }

    private static Map<String, Long> parseTokens(String raw) {
        Map<String, Long> tokens = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            return tokens;
        }
        for (String item : raw.split(",")) {
            String entry = item.trim();
            if (entry.isEmpty()) {
                continue;
            }
            int separator = entry.indexOf(':');
            if (separator <= 0 || separator == entry.length() - 1) {
                throw new IllegalStateException("工作流回调令牌配置格式非法：" + entry
                        + "，应为 tenantId:token");
            }
            String tenant = entry.substring(0, separator).trim();
            String token = entry.substring(separator + 1).trim();
            try {
                tokens.put(token, Long.parseLong(tenant));
            } catch (NumberFormatException ex) {
                throw new IllegalStateException("工作流回调令牌租户 ID 非法：" + tenant, ex);
            }
        }
        return tokens;
    }
}

package com.fenglin.ai.web;

import com.fenglin.ai.service.AiGovernanceService;
import com.fenglin.ai.web.dto.AiDtos.EmbeddingMeteringRequest;
import com.fenglin.ai.web.dto.AiDtos.EmbeddingMeteringResult;
import com.fenglin.common.core.ApiResponse;
import com.fenglin.common.core.BizException;
import com.fenglin.common.core.CommonErrorCode;
import com.fenglin.common.tenant.TenantContext;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * AI-15 内部计量入口：供 search-service 的 EmbeddingProvider 上报向量化用量。
 * 仅内网可达（网关只路由 /api/**），租户由网关注入的 X-Tenant-Id 头确定。
 */
@RestController
public class InternalAiMeteringController {

    private final AiGovernanceService governanceService;

    public InternalAiMeteringController(AiGovernanceService governanceService) {
        this.governanceService = governanceService;
    }

    @PostMapping("/internal/ai/metering/embedding")
    public ApiResponse<EmbeddingMeteringResult> embedding(
            @RequestHeader(value = "X-User-Id", required = false) Long userId,
            @RequestBody EmbeddingMeteringRequest request) {
        if (request == null) {
            throw new BizException(CommonErrorCode.BAD_REQUEST, "请求体不能为空");
        }
        long tenantId = TenantContext.requireTenantId();
        long tokenIn = request.tokenIn() == null ? 0L : request.tokenIn();
        return ApiResponse.success(governanceService.recordEmbeddingUsage(
                tenantId, request.model(), tokenIn, request.tokenSource(), userId));
    }
}

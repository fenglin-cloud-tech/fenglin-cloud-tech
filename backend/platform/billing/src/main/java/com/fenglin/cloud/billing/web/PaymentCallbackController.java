package com.fenglin.cloud.billing.web;

import java.util.Map;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.billing.api.BillingDtos;
import com.fenglin.cloud.billing.service.payment.PaymentGatewayService;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.PublicEndpoint;

/**
 * 支付渠道异步回调（公开端点，无用户上下文）：安全边界是渠道签名验签 + 时间窗 +
 * 回调号唯一幂等。网关与计费服务对该前缀豁免身份校验，切勿在此信任任何租户头。
 */
@Tag(name = "计费 · PaymentCallback")
@RestController
@PublicEndpoint
@RequestMapping({"/api/v1/billing/payments/callback", "/api/billing/payments/callback"})
public class PaymentCallbackController {

    private final PaymentGatewayService gateway;

    public PaymentCallbackController(PaymentGatewayService gateway) {
        this.gateway = gateway;
    }

    @PostMapping("/{channel}")
    public ApiResponse<BillingDtos.PaymentCallbackResult> callback(
            @PathVariable String channel,
            @RequestHeader Map<String, String> headers,
            @Valid @RequestBody String body) {
        return ApiResponse.ok(gateway.handleCallback(channel, headers, body));
    }
}

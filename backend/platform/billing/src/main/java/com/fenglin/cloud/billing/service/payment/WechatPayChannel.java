package com.fenglin.cloud.billing.service.payment;

import java.time.Clock;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.config.BillingProperties;

/** 微信支付渠道：沙箱 HMAC 验签；生产使用微信支付平台证书（SHA256-RSA）验签。 */
@Component
public class WechatPayChannel extends AbstractSignedPaymentChannel {

    public WechatPayChannel(BillingProperties properties, ObjectMapper objectMapper, Clock clock) {
        super(properties, objectMapper, clock);
    }

    @Override
    public String code() {
        return "WECHAT";
    }
}

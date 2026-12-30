package com.fenglin.cloud.billing.service.payment;

import java.time.Clock;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.config.BillingProperties;

/** 支付宝渠道：沙箱 HMAC 验签；生产 RSA2 验签，下单接口待接入官方网关。 */
@Component
public class AlipayChannel extends AbstractSignedPaymentChannel {

    public AlipayChannel(BillingProperties properties, ObjectMapper objectMapper, Clock clock) {
        super(properties, objectMapper, clock);
    }

    @Override
    public String code() {
        return "ALIPAY";
    }
}

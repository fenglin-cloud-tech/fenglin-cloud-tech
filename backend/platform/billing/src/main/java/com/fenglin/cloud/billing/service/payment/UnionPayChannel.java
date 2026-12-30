package com.fenglin.cloud.billing.service.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fenglin.cloud.billing.BillingProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** 银联渠道：沙箱 HMAC 验签；生产使用银联平台证书（SHA256-RSA）验签。 */
@Component
public class UnionPayChannel extends AbstractSignedPaymentChannel {

    public UnionPayChannel(BillingProperties properties, ObjectMapper objectMapper, Clock clock) {
        super(properties, objectMapper, clock);
    }

    @Override
    public String code() {
        return "UNIONPAY";
    }
}

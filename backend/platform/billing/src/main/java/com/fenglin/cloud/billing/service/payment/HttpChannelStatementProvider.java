package com.fenglin.cloud.billing.service.payment;

import java.time.LocalDate;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.service.BillingErrors;

/**
 * 生产对账适配留桩：需接入支付宝/微信/银联对账文件下载与解析，
 * 未接入前显式失败，避免产生「对账已平」的假象。
 */
@Component
@ConditionalOnProperty(name = "fl.billing.payment.sandbox", havingValue = "false")
public class HttpChannelStatementProvider implements ChannelStatementProvider {

    @Override
    public List<Line> fetch(String channel, LocalDate billDate) {
        throw BillingErrors.gatewayUnavailable(
                channel + " 生产对账文件接口尚未接入，日期 " + billDate);
    }
}

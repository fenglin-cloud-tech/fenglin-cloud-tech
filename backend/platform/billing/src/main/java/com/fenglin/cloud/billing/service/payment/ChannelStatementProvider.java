package com.fenglin.cloud.billing.service.payment;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * 渠道对账单提供方：沙箱用本地支付单生成对账明细；生产从渠道下载对账文件。
 */
public interface ChannelStatementProvider {

    List<Line> fetch(String channel, LocalDate billDate);

    record Line(String transactionId, String orderId, BigDecimal amount) {
    }
}

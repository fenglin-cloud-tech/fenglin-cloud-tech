package com.fenglin.cloud.billing.service.payment;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.billing.repository.PaymentChannelRepository;

/**
 * 沙箱对账：以本地已支付订单为渠道流水，保证联调可完整走通对账流程。
 */
@Component
@ConditionalOnProperty(name = "fl.billing.payment.sandbox", havingValue = "true",
        matchIfMissing = true)
/**
 * 计费域渠道提供者组件。
 */
public class SandboxChannelStatementProvider implements ChannelStatementProvider {

    private final PaymentChannelRepository orders;

    public SandboxChannelStatementProvider(PaymentChannelRepository orders) {
        this.orders = orders;
    }

    @Override
    public List<Line> fetch(String channel, LocalDate billDate) {
        Instant from = billDate.atStartOfDay().toInstant(ZoneOffset.UTC);
        Instant to = billDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
        return orders.paid(channel, from, to).stream()
                .map(order -> new Line(
                        order.prepayRef() == null ? order.orderId() : order.prepayRef(),
                        order.orderId(), order.amount()))
                .toList();
    }
}

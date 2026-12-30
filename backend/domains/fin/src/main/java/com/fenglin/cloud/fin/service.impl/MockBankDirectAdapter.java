package com.fenglin.cloud.fin.service.impl;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.fin.dto.BankTransferCommand;
import com.fenglin.cloud.fin.dto.BankTransferResult;
import com.fenglin.cloud.fin.service.BankDirectAdapter;

/**
 * mock 银企直联适配器：按银行报文结构返回固定格式的成功/失败结果，不访问外部网络。
 * 对手方名称包含「失败」或「FAIL」时模拟银行退票，便于联调失败分支。
 */
@Component
@ConditionalOnProperty(name = "fl.fin.treasury.bank-adapter", havingValue = "mock",
        matchIfMissing = true)
/**
 * MockBankDirectAdapter：沙箱/本地实现，用于无外部通道时的联调与自动化测试。
 */
public class MockBankDirectAdapter implements BankDirectAdapter {

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public BankTransferResult execute(BankTransferCommand command) {
        String counterpart = command.counterpartName() == null ? "" : command.counterpartName();
        boolean rejected = counterpart.contains("失败") || counterpart.toUpperCase()
                .contains("FAIL") || command.amount() == null
                || command.amount().compareTo(BigDecimal.ZERO) <= 0;
        Instant now = Instant.now();
        if (rejected) {
            return new BankTransferResult(false, null,
                    "<PaymentResult><Status>RJ</Status><Code>E9001</Code><Message>银行退票："
                            + "对手方账户状态异常</Message><Timestamp>" + now + "</Timestamp>"
                            + "</PaymentResult>",
                    "银行退票：对手方账户状态异常");
        }
        String bankRef = "BK" + now.toString().replaceAll("[^0-9]", "").substring(0, 14)
                + command.instructionNo().replaceAll("[^0-9]", "");
        return new BankTransferResult(true, bankRef,
                "<PaymentResult><Status>S</Status><Code>0000</Code><BankFlowNo>" + bankRef
                        + "</BankFlowNo><Currency>" + command.currency() + "</Currency>"
                        + "<Amount>" + command.amount().toPlainString() + "</Amount>"
                        + "<Timestamp>" + now + "</Timestamp></PaymentResult>",
                null);
    }
}

package com.fenglin.cloud.fin.service;

import com.fenglin.cloud.fin.dto.BankTransferCommand;
import com.fenglin.cloud.fin.dto.BankTransferResult;
import com.fenglin.cloud.fin.service.impl.MockBankDirectAdapter;


/**
 * 银企直联适配器：把收付款指令转换为银行报文并返回执行结果。
 *
 * <p>当前仅提供 mock 实现（{@link MockBankDirectAdapter}），通过
 * {@code fl.fin.treasury.bank-adapter=mock} 选择；接入真实银企直联（工行/建行/招行前置机）时
 * 新增实现并在配置中切换，业务层不感知银行报文格式。</p>
 */
public interface BankDirectAdapter {

    String name();

    BankTransferResult execute(BankTransferCommand command);
}

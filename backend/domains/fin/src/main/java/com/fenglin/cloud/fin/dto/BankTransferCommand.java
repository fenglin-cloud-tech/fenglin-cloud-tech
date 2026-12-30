package com.fenglin.cloud.fin.dto;

import java.math.BigDecimal;

/**
 * 银企直联报文字段：指令号、收付方向、账号、对手方、金额与结算方式。
 */
public record BankTransferCommand(String instructionNo, String direction, String accountNo,
                                  String bankCode, String counterpartName, BigDecimal amount,
                                  String currency, String method) {
}

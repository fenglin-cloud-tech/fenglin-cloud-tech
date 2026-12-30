package com.fenglin.cloud.fin.dto;

/**
 * 银企直联执行结果：成功标记、银行流水号、mock 报文与失败原因。
 */
public record BankTransferResult(boolean success, String bankRef, String message, String failReason) {
}

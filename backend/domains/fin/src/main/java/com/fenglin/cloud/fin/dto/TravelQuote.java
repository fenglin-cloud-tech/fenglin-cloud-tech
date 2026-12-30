package com.fenglin.cloud.fin.dto;

import java.math.BigDecimal;

/**
 * 协议价报价结果：协议价标记、协议单价、币种与供应商名称。
 */
public record TravelQuote(String supplierCode, String supplierName, boolean agreementPrice,
                          BigDecimal unitPrice, String currency) {
}

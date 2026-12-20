package com.fenglin.cloud.fin;

import java.math.BigDecimal;

/**
 * 协议价报价请求：产品类型 FLIGHT/HOTEL/CAR，城市、职级与数量。
 */
record TravelQuoteRequest(String productType, String supplierCode, String city, String grade,
                          BigDecimal quantity) {
}

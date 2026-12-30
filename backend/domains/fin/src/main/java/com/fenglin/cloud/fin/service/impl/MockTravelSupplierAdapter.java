package com.fenglin.cloud.fin.service.impl;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.fin.dto.TravelQuote;
import com.fenglin.cloud.fin.dto.TravelQuoteRequest;
import com.fenglin.cloud.fin.service.TravelSupplierAdapter;

/**
 * mock 商旅供应商适配器：内置一份协议价库（航空/酒店/用车 × 城市 × 职级），
 * 不访问外部网络。接入真实 TMC 时以同名接口的其它实现替换。
 */
@Component
@ConditionalOnProperty(name = "fl.fin.travel.supplier-adapter", havingValue = "mock",
        matchIfMissing = true)
/**
 * 财务域模拟差旅供应商适配器组件。
 */
public class MockTravelSupplierAdapter implements TravelSupplierAdapter {

    private record Agreement(String supplierCode, String supplierName, BigDecimal price) {
    }

    private static final Map<String, Agreement> AGREEMENTS = new LinkedHashMap<>();

    static {
        put("FLIGHT", "BI", "P6", "SUP-AIR-01", "中国国际航空股份有限公司", 1200);
        put("FLIGHT", "SH", "P6", "SUP-AIR-01", "中国国际航空股份有限公司", 980);
        put("FLIGHT", "GZ", "P6", "SUP-AIR-02", "中国南方航空股份有限公司", 1100);
        put("FLIGHT", "BI", "P7", "SUP-AIR-01", "中国国际航空股份有限公司", 1800);
        put("FLIGHT", "BI", "M3", "SUP-AIR-01", "中国国际航空股份有限公司", 3200);
        put("HOTEL", "BI", "P6", "SUP-HTL-01", "华住会酒店管理有限公司", 600);
        put("HOTEL", "SH", "P6", "SUP-HTL-01", "华住会酒店管理有限公司", 520);
        put("HOTEL", "GZ", "P6", "SUP-HTL-02", "锦江国际酒店管理有限公司", 480);
        put("HOTEL", "BI", "P7", "SUP-HTL-01", "华住会酒店管理有限公司", 800);
        put("CAR", "BI", "P6", "SUP-CAR-01", "神州租车有限公司", 350);
        put("CAR", "SH", "P6", "SUP-CAR-01", "神州租车有限公司", 320);
    }

    private static void put(String productType, String city, String grade, String supplierCode,
                            String supplierName, double price) {
        AGREEMENTS.put(key(productType, city, grade),
                new Agreement(supplierCode, supplierName, BigDecimal.valueOf(price)));
    }

    private static String key(String productType, String city, String grade) {
        return productType + "|" + city + "|" + grade;
    }

    @Override
    public String name() {
        return "mock";
    }

    @Override
    public TravelQuote quote(TravelQuoteRequest request) {
        String productType = request.productType().trim().toUpperCase();
        String city = request.city() == null || request.city().isBlank() ? "BI"
                : cityCode(request.city());
        String grade = request.grade() == null || request.grade().isBlank() ? "P6"
                : request.grade().trim().toUpperCase();
        Agreement agreement = AGREEMENTS.get(key(productType, city, grade));
        if (agreement == null) {
            agreement = AGREEMENTS.get(key(productType, "BI", "P6"));
        }
        if (agreement == null) {
            throw ApiException.unprocessable("供应商协议价库没有匹配的报价：" + productType
                    + "/" + city + "/" + grade);
        }
        String supplierCode = request.supplierCode() == null || request.supplierCode().isBlank()
                ? agreement.supplierCode() : request.supplierCode().trim().toUpperCase();
        return new TravelQuote(supplierCode, agreement.supplierName(), true, agreement.price(),
                "CNY");
    }

    @Override
    public String submit(String bookingNo, TravelQuote quote, BigDecimal quantity, String city) {
        String prefix = switch (quote.supplierCode() == null ? "" : quote.supplierCode()) {
            case "SUP-HTL-01", "SUP-HTL-02" -> "MOCK-HTL";
            case "SUP-CAR-01" -> "MOCK-CAR";
            default -> "MOCK-AIR";
        };
        return prefix + "-" + bookingNo.substring(Math.max(0, bookingNo.length() - 12)) + "-"
                + UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
    }

    private static String cityCode(String city) {
        return switch (city.trim()) {
            case "北京", "北京市" -> "BI";
            case "上海", "上海市" -> "SH";
            case "广州", "广州市" -> "GZ";
            default -> city.trim().toUpperCase();
        };
    }
}

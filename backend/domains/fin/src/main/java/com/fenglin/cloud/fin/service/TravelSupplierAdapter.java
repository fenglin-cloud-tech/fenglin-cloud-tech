package com.fenglin.cloud.fin.service;

import java.math.BigDecimal;

import com.fenglin.cloud.fin.dto.TravelQuote;
import com.fenglin.cloud.fin.dto.TravelQuoteRequest;
import com.fenglin.cloud.fin.service.impl.MockTravelSupplierAdapter;

/**
 * 商旅供应商适配器：机票/酒店/用车的协议价报价与订单提交。
 *
 * <p>当前仅提供 mock 实现（{@link MockTravelSupplierAdapter}），通过
 * {@code fl.fin.travel.supplier-adapter=mock} 选择；接入真实 TMC（如携程商旅、同程商旅）时
 * 新增实现并在配置中切换，业务层不感知供应商报文差异。</p>
 */
public interface TravelSupplierAdapter {

    String name();

    /**
     * 协议价报价：按产品类型 + 城市 + 职级给出协议单价与供应商名称。
     */
    TravelQuote quote(TravelQuoteRequest request);

    /**
     * 提交预订，返回供应商侧订单号（外部单号）。
     */
    String submit(String bookingNo, TravelQuote quote, BigDecimal quantity, String city);
}

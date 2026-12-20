package com.fenglin.cloud.scm;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 物流运输与零售 POS 依赖的 SCM 主数据接口对象：
 * 字段与 ecosystem/contracts/openapi/scm.yaml 的 TMS 主数据与商品章节一一对应，
 * 同时兼容 web/tms（司机/承运商）与 web/pos（商品含售价）的现有取值别名。
 */
public final class ScmMasterDataDtos {

    private ScmMasterDataDtos() {
    }

    /** 司机主数据：web/tms 读取 id/name/phone/driverLicenseType/qualificationValidTo/siteId。 */
    public record TmsDriver(String id, String driverNo, String name, String phone,
                            String driverLicenseNo, String driverLicenseType,
                            String qualificationValidTo, String siteId, String carrierId,
                            String status, String remark, String createdAt, String updatedAt) {
    }

    /**
     * 商品主数据（含售价）：web/pos 读取 skuCode/skuName/unit/category/barcode 与
     * salePrice|retailPrice|unitPrice|price 任一价格字段，故同时给出 salePrice 与 price。
     */
    public record ScmProduct(String id, String productCode, String skuCode, String skuName,
                             String name, String spec, String unit, String category,
                             String barcode, BigDecimal salePrice, BigDecimal price,
                             String currency, String status, String priceSource,
                             String effectiveFrom, String updatedAt) {
    }

    public record ScmProductPage(List<ScmProduct> items, int total, int page, int size,
                                 int pages) {
    }

    /** 主数据聚合：TMS 页面一次取齐承运商与司机，减少首屏串行请求。 */
    public record TmsMeta(Map<String, Object> carriers, List<TmsDriver> drivers) {
    }
}

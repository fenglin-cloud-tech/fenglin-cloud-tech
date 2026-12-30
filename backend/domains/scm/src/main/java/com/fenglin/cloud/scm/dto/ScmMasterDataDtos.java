package com.fenglin.cloud.scm.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * 物流运输与零售 POS 依赖的 SCM 主数据接口对象：
 * 字段与 ecosystem/contracts/openapi/scm.yaml 的 TMS 主数据与商品章节一一对应，
 * 同时兼容 web/tms（司机/承运商）与 web/pos（商品含售价）的现有取值别名。
 */
public final class ScmMasterDataDtos {

    private ScmMasterDataDtos() {
    }

    /**
     * 司机主数据：web/tms 读取 id/name/phone/driverLicenseType/qualificationValidTo/siteId，
     * 并读取 licenseClass（准驾车型 A1/A2/B1/B2/C1…）与 licenseValidTo（驾驶证有效期）——班次与派车
     * 表单据此带出默认资质，避免班次行留空导致派车被「准驾车型未登记」拦截（DEF-05）。
     */
    public record TmsDriver(String id, String driverNo, String name, String phone,
                            String driverLicenseNo, String driverLicenseType,
                            String qualificationValidTo, String siteId, String carrierId,
                            String status, String remark, String createdAt, String updatedAt,
                            String licenseClass, String licenseValidTo) {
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

    /**
     * 供应链分页记录，作为供应链域内部传递的数据载体。
     */
    public record ScmProductPage(List<ScmProduct> items, int total, int page, int size,
                                 int pages) {
    }

    /**
     * 网点主数据：TMS 派车与运单按网点归属，前端读取 id/code/name/city/address，
     * 建单选择网点时按 lat/lng 带出提货/送达坐标（缺城市或坐标会阻断建单，DEF-06）。
     */
    public record TmsSite(String id, String code, String name, String city, String address,
                          Double lat, Double lng) {
    }

    /** 客户主数据：运单当前按 customer_id + 客户名称快照落库，这里聚合成可选项。 */
    public record TmsCustomer(String id, String code, String name, String contactName,
                              String contactPhone, String city) {
    }

    /**
     * TMS 主数据聚合：一次返回网点、客户、承运商、车辆、司机、线路、班次，
     * 供 web/tms 首屏与建单/派车表单联动；原有 /meta/drivers、/meta/carriers 保持不变。
     */
    public record TmsMeta(List<TmsSite> sites, List<TmsCustomer> customers,
                          List<ScmLogisticsDtos.Carrier> carriers,
                          List<ScmLogisticsDtos.CarrierLane> lanes,
                          List<ScmTmsDtos.TmsVehicle> vehicles, List<TmsDriver> drivers,
                          List<ScmTmsDtos.TmsDriverShift> shifts) {
    }
}

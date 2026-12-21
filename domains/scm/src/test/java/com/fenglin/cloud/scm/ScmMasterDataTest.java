package com.fenglin.cloud.scm;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SCM 主数据补口：TMS 司机/承运商与 POS 商品目录（含售价）。
 *
 * <p>覆盖：权限点任一命中、租户隔离、跨租户不可见、网点过滤、分页边界与空结果。</p>
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:scm_master;MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
        "fl.audit.base-url="
})
@AutoConfigureMockMvc
class ScmMasterDataTest {

    private static final String TENANT = "tnt_demo";
    private static final String OTHER_TENANT = "tnt_second";
    private static final String TMS_USER = "u_tms_dispatch";

    @Autowired
    private MockMvc mockMvc;

    @Test
    void tmsMetaAggregatesSitesCustomersCarriersLanesVehiclesDriversShifts() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta"), TENANT, TMS_USER,
                        "TMS_DISPATCHER", "scm:tms:order:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sites").isArray())
                .andExpect(jsonPath("$.data.customers").isArray())
                // 客户主数据（CRM 来源优先）：新租户没有历史运单也能选出客户
                .andExpect(jsonPath("$.data.customers.length()").value(3))
                .andExpect(jsonPath("$.data.customers[0].id").value("cus_demo_001"))
                .andExpect(jsonPath("$.data.customers[0].name").value("丰麟回归客户"))
                .andExpect(jsonPath("$.data.carriers").isArray())
                .andExpect(jsonPath("$.data.carriers.length()").value(3))
                .andExpect(jsonPath("$.data.lanes").isArray())
                .andExpect(jsonPath("$.data.vehicles").isArray())
                .andExpect(jsonPath("$.data.drivers.length()").value(3))
                .andExpect(jsonPath("$.data.drivers[0].id").value("drv_demo_001"))
                // DEF-05：准驾车型与驾驶证有效期随详情返回，派车/班次表单据此带出
                .andExpect(jsonPath("$.data.drivers[0].licenseClass").value("A2"))
                .andExpect(jsonPath("$.data.drivers[0].licenseValidTo").value("2029-12-31"))
                .andExpect(jsonPath("$.data.shifts").isArray())
                // DEF-06：网点带城市与经纬度，建单可直接带出提货地址坐标
                .andExpect(jsonPath("$.data.sites[0].city").value("上海"))
                .andExpect(jsonPath("$.data.sites[0].lat").value(31.2304))
                .andExpect(jsonPath("$.data.sites[0].lng").value(121.4737));
    }

    @Test
    void driversListAlignedWithTmsPageContract() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/drivers"), TENANT, TMS_USER,
                        "TMS_DISPATCHER", "scm:tms:dispatch:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].id").value("drv_demo_001"))
                .andExpect(jsonPath("$.data[0].driverNo").value("DRV-0001"))
                .andExpect(jsonPath("$.data[0].name").value("张建国"))
                .andExpect(jsonPath("$.data[0].phone").value("13800001001"))
                .andExpect(jsonPath("$.data[0].driverLicenseType").value("A2"))
                .andExpect(jsonPath("$.data[0].licenseClass").value("A2"))
                .andExpect(jsonPath("$.data[0].licenseValidTo").value("2029-12-31"))
                .andExpect(jsonPath("$.data[0].qualificationValidTo").value("2027-12-31"))
                .andExpect(jsonPath("$.data[0].siteId").value("site_sh_01"))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"));
    }

    @Test
    void driversAreTenantAndSiteScoped() throws Exception {
        // 关键词过滤 + 网点过滤
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/drivers")
                                .param("keyword", "王瑞").param("siteId", "site_sz_01"), TENANT,
                        TMS_USER, "FLEET_MANAGER", "scm:tms:vehicle:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value("drv_demo_003"));

        // 跨租户不可见：tnt_second 只看到自己的司机
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/drivers"), OTHER_TENANT,
                        "u_other", "FLEET_MANAGER", "scm:tms:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value("drv_second_001"));

        // 空结果
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/drivers")
                                .param("keyword", "不存在的司机"), TENANT, TMS_USER,
                        "TMS_DISPATCHER", "scm:tms:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(0));
    }

    @Test
    void driversRejectRoleWithoutTmsPermission() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/drivers"), TENANT, "u_wh",
                        "WAREHOUSE_KEEPER", "scm:inventory:read"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FL100403"));
    }

    @Test
    void carriersReadableByTmsRoleButNotWarehouseRole() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/carriers"), TENANT, TMS_USER,
                        "TMS_DISPATCHER", "scm:tms:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(3))
                .andExpect(jsonPath("$.data[0].code").value("CAR-0001"))
                .andExpect(jsonPath("$.data[0].name").value("顺达快运有限公司"))
                .andExpect(jsonPath("$.data[0].carrierType").value("TRUCK"))
                .andExpect(jsonPath("$.data[0].status").value("ACTIVE"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/tms/meta/carriers"), TENANT, "u_wh",
                        "WAREHOUSE_KEEPER", "scm:inventory:read"))
                .andExpect(status().isForbidden());
    }

    @Test
    void productsExposePricingForPos() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products").param("size", "200"), TENANT,
                        "u_pos_cashier", "POS_CASHIER", "crm:pos:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.items.length()").value(5))
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.size").value(200))
                .andExpect(jsonPath("$.data.items[0].skuCode").value("SKU-IT-001"))
                .andExpect(jsonPath("$.data.items[0].skuName").value("工业交换机"))
                .andExpect(jsonPath("$.data.items[0].salePrice").value(1500.0))
                .andExpect(jsonPath("$.data.items[0].price").value(1500.0))
                .andExpect(jsonPath("$.data.items[0].currency").value("CNY"))
                .andExpect(jsonPath("$.data.items[0].unit").value("台"));
    }

    @Test
    void productsSupportPaginationAndEmptyKeyword() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products")
                                .param("page", "2").param("size", "1"), TENANT, "u_buyer",
                        "BUYER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.page").value(2))
                .andExpect(jsonPath("$.data.size").value(1))
                .andExpect(jsonPath("$.data.total").value(5))
                .andExpect(jsonPath("$.data.pages").value(5))
                .andExpect(jsonPath("$.data.items.length()").value(1))
                .andExpect(jsonPath("$.data.items[0].skuCode").value("SKU-OFF-001"));

        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products")
                                .param("keyword", "无此商品"), TENANT, "u_buyer",
                        "BUYER", "scm:purchase:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0))
                .andExpect(jsonPath("$.data.items.length()").value(0));
    }

    @Test
    void productsRejectOversizedPageAndTenantIsolation() throws Exception {
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products").param("size", "201"), TENANT,
                        "u_pos_cashier", "POS_CASHIER", "crm:pos:read"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("FL230101"));

        // tnt_second 只能看到自己的 1 个 SKU，看不到 tnt_demo 的商品与价格
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products"), OTHER_TENANT, "u_other",
                        "BUYER", "scm:inventory:read"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.items[0].skuCode").value("SKU-MFG-001"))
                .andExpect(jsonPath("$.data.items[1].skuCode").value("SKU-MFG-002"));

        // 无任何相关权限
        mockMvc.perform(ScmTestSupport.as(get("/api/scm/products"), TENANT, "u_none",
                        "VIEWER"))
                .andExpect(status().isForbidden());
    }
}

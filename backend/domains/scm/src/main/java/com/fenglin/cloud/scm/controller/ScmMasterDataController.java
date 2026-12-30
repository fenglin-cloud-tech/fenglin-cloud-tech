package com.fenglin.cloud.scm.controller;

import java.util.List;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.scm.dto.ScmLogisticsDtos.Carrier;
import com.fenglin.cloud.scm.dto.ScmMasterDataDtos.ScmProductPage;
import com.fenglin.cloud.scm.dto.ScmMasterDataDtos.TmsDriver;
import com.fenglin.cloud.scm.dto.ScmMasterDataDtos.TmsMeta;
import com.fenglin.cloud.scm.service.ScmMasterDataService;

/**
 * SCM 主数据接口（补齐 TMS/POS 前端契约缺口）。
 *
 * <ul>
 *   <li>{@code GET /api/scm/tms/meta/drivers}：司机档案，供调度派车与班次选择；</li>
 *   <li>{@code GET /api/scm/tms/meta/carriers}：承运商，与 {@code /api/scm/carriers} 同源但
 *       走 TMS 权限点，避免 TMS 页面因缺少 scm:logistics:read 而空白；</li>
 *   <li>{@code GET /api/scm/products}：商品主数据（含最新有效售价），供零售 POS 定价。</li>
 * </ul>
 *
 * 权限采用「任一命中」：TMS 角色持有 scm:tms:*，仓配角色持有 scm:inventory:read，
 * POS 收银角色持有 crm:pos:read，三类角色都能按自身职责读取所需主数据。
 */
@Tag(name = "供应链 · ScmMasterData")
@RestController
@RequestMapping({"/api/v1/scm", "/api/scm"})
public class ScmMasterDataController {

    private final ScmMasterDataService masterDataService;

    public ScmMasterDataController(ScmMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    @GetMapping("/tms/meta")
    @RequirePermission({"scm:tms:read", "scm:tms:order:read", "scm:tms:dispatch:read",
            "scm:tms:vehicle:read", "scm:tms:shift:read"})
    public ApiResponse<TmsMeta> meta() {
        return ApiResponse.ok(masterDataService.meta());
    }

    @GetMapping("/tms/meta/drivers")
    @RequirePermission({"scm:tms:read", "scm:tms:dispatch:read", "scm:tms:shift:read",
            "scm:tms:vehicle:read"})
    public ApiResponse<List<TmsDriver>> drivers(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String siteId,
                                                @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.drivers(keyword, siteId, status));
    }

    @GetMapping("/tms/meta/carriers")
    @RequirePermission({"scm:tms:read", "scm:tms:dispatch:read", "scm:logistics:read"})
    public ApiResponse<List<Carrier>> carriers(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status) {
        return ApiResponse.ok(masterDataService.carriers(keyword, status));
    }

    @GetMapping("/products")
    @RequirePermission({"scm:inventory:read", "scm:purchase:read", "scm:tms:read",
            "crm:pos:read"})
    public ApiResponse<ScmProductPage> products(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) String category,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(masterDataService.products(keyword, category, status, page, size));
    }
}

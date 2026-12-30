package com.fenglin.cloud.cln.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.cln.service.ClnOrgService;
import com.fenglin.cloud.cln.service.ClnOrgService.OrgOptions;
import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;

/**
 * 门诊组织字典接口：/api/cln/org/options。
 *
 * <p>供号源生成、挂号与叫号页面渲染院区/科室/医生下拉，避免手填科室标识
 * （如 {@code D001}）导致列表联表查不到中文名。</p>
 */
@Tag(name = "连锁医疗 · ClnOrg")
@RestController
@RequestMapping({"/api/v1/cln", "/api/cln"})
public class ClnOrgController {

    private final ClnOrgService orgService;

    ClnOrgController(ClnOrgService orgService) {
        this.orgService = orgService;
    }

    @GetMapping("/org/options")
    @RequirePermission({"cln:schedule:read", "cln:registration:read", "cln:patient:read"})
    public ApiResponse<OrgOptions> options() {
        return ApiResponse.ok(orgService.options());
    }
}

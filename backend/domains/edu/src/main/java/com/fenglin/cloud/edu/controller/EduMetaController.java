package com.fenglin.cloud.edu.controller;

import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.edu.dto.EduMasterDtos.MetaOptions;
import com.fenglin.cloud.edu.service.EduMasterDataService;

/**
 * 教育主数据字典聚合：前端表单一次取齐校区、院系、专业、年级、学期。
 *
 * <p>与只读的 {@link EduMasterDataController}（{@code /api/edu/master/**} 分页列表）并存：
 * 列表页用 master 接口分页浏览，表单联动用本接口聚合选项，避免前端串行多次请求。
 * 权限沿用「招生/学籍/教务任一读权限即可」，与 master 接口口径一致。</p>
 */
@Tag(name = "教育 · EduMeta")
@RestController
@RequestMapping({"/api/v1/edu", "/api/edu"})
public class EduMetaController {

    private final EduMasterDataService masterDataService;

    EduMetaController(EduMasterDataService masterDataService) {
        this.masterDataService = masterDataService;
    }

    @GetMapping("/meta/options")
    @RequirePermission({"edu:academic:read", "edu:admission:read", "edu:student:read"})
    public ApiResponse<MetaOptions> options() {
        return ApiResponse.ok(masterDataService.metaOptions());
    }
}

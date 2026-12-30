package com.fenglin.cloud.fin;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.fenglin.cloud.common.api.ApiResponse;
import com.fenglin.cloud.common.security.RequirePermission;
import com.fenglin.cloud.fin.FinArapDtos.CreatePartnerRequest;
import com.fenglin.cloud.fin.FinArapDtos.Partner;
import com.fenglin.cloud.fin.FinArapDtos.PartnerPage;
import com.fenglin.cloud.fin.FinArapDtos.UpdatePartnerRequest;

/**
 * 往来单位主数据接口（P1 财务侧客户/供应商）。
 */
@Tag(name = "财务 · FinParty")
@RestController
@RequestMapping({"/api/v1/fin/partners", "/api/fin/partners"})
public class FinPartyController {

    private final FinPartyService partyService;

    public FinPartyController(FinPartyService partyService) {
        this.partyService = partyService;
    }

    @GetMapping
    @RequirePermission({"fin:ar:read", "fin:ap:read"})
    public ApiResponse<PartnerPage> list(@RequestParam(required = false) String type,
                                         @RequestParam(required = false) String keyword,
                                         @RequestParam(required = false) String status,
                                         @RequestParam(required = false) String page,
                                         @RequestParam(required = false) String size) {
        return ApiResponse.ok(partyService.list(type, keyword, status, page, size));
    }

    @GetMapping("/{partnerId}")
    @RequirePermission({"fin:ar:read", "fin:ap:read"})
    public ApiResponse<Partner> detail(@PathVariable String partnerId) {
        return ApiResponse.ok(partyService.detail(partnerId));
    }

    @PostMapping
    @RequirePermission({"fin:ar:write", "fin:ap:write"})
    public ApiResponse<Partner> create(@Valid @RequestBody CreatePartnerRequest request) {
        return ApiResponse.ok(partyService.create(request));
    }

    @PutMapping("/{partnerId}")
    @RequirePermission({"fin:ar:write", "fin:ap:write"})
    public ApiResponse<Partner> update(@PathVariable String partnerId,
                                       @Valid @RequestBody UpdatePartnerRequest request) {
        return ApiResponse.ok(partyService.update(partnerId, request));
    }
}

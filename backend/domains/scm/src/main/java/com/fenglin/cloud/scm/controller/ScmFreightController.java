package com.fenglin.cloud.scm.controller;

import java.util.List;
import java.util.Map;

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
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightAdjustRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightCalcRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightConfirmRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRate;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRateInput;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconPage;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightReconRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightResolveRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRule;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRuleDetail;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightRuleRequest;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightSurcharge;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightSurchargeInput;
import com.fenglin.cloud.scm.dto.ScmTmsDtos.FreightVoidRequest;
import com.fenglin.cloud.scm.service.ScmFreightService;

/** SCM-V03 运费计费与对账接口。 */
@Tag(name = "供应链 · ScmFreight")
@RestController
@RequestMapping({"/api/v1/scm/freight", "/api/scm/freight"})
public class ScmFreightController {

    private final ScmFreightService freightService;

    public ScmFreightController(ScmFreightService freightService) {
        this.freightService = freightService;
    }

    // ---------------------------------------------------------------- 规则

    @GetMapping("/rules")
    @RequirePermission({"scm:freight:rule:read"})
    public ApiResponse<List<FreightRule>> rules(@RequestParam(required = false) String direction,
                                                @RequestParam(required = false) String partyId,
                                                @RequestParam(required = false) String status) {
        return ApiResponse.ok(freightService.rules(direction, partyId, status));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/rules")
    @RequirePermission({"scm:freight:rule:write"})
    public ApiResponse<FreightRuleDetail> createRule(@Valid @RequestBody FreightRuleRequest request) {
        return ApiResponse.ok(freightService.createRule(request));
    }

    /**
     * 处理相关数据，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/rules/{ruleId}")
    @RequirePermission({"scm:freight:rule:read"})
    public ApiResponse<FreightRuleDetail> rule(@PathVariable String ruleId) {
        return ApiResponse.ok(freightService.ruleDetail(ruleId));
    }

    @PutMapping("/rules/{ruleId}")
    @RequirePermission({"scm:freight:rule:write"})
    public ApiResponse<FreightRuleDetail> updateRule(@PathVariable String ruleId,
                                                     @RequestParam(required = false) Integer version,
                                                     @Valid @RequestBody FreightRuleRequest request) {
        return ApiResponse.ok(freightService.updateRule(ruleId, request, version));
    }

    @PutMapping("/rules/{ruleId}/rates")
    @RequirePermission({"scm:freight:rule:write"})
    public ApiResponse<List<FreightRate>> replaceRates(@PathVariable String ruleId,
                                                       @Valid @RequestBody List<FreightRateInput> rates) {
        return ApiResponse.ok(freightService.replaceRates(ruleId, rates));
    }

    @PutMapping("/rules/{ruleId}/surcharges")
    @RequirePermission({"scm:freight:rule:write"})
    public ApiResponse<List<FreightSurcharge>> replaceSurcharges(
            @PathVariable String ruleId, @Valid @RequestBody List<FreightSurchargeInput> surcharges) {
        return ApiResponse.ok(freightService.replaceSurcharges(ruleId, surcharges));
    }

    /**
     * 发布相关数据，入参依次为ruleId 入参。
     *
     * @param ruleId ruleId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/rules/{ruleId}/publish")
    @RequirePermission({"scm:freight:rule:publish"})
    public ApiResponse<FreightRuleDetail> publish(@PathVariable String ruleId) {
        return ApiResponse.ok(freightService.publish(ruleId));
    }

    @PostMapping("/rules/{ruleId}/supersede")
    @RequirePermission({"scm:freight:rule:publish"})
    public ApiResponse<FreightRuleDetail> supersede(@PathVariable String ruleId,
                                                    @Valid @RequestBody Map<String, String> request) {
        return ApiResponse.ok(freightService.supersede(ruleId,
                request == null ? null : request.get("replacedByRuleId")));
    }

    // ---------------------------------------------------------------- 计费

    /**
     * 计算相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/calculate")
    @RequirePermission({"scm:freight:calc:write"})
    public ApiResponse<FreightCalcDetail> calculate(@Valid @RequestBody FreightCalcRequest request) {
        return ApiResponse.ok(freightService.calculate(request));
    }

    /**
     * 处理批次，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 批次
     */
    @PostMapping("/batch")
    @RequirePermission({"scm:freight:calc:write"})
    public ApiResponse<Map<String, Object>> batch(@Valid @RequestBody Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        List<String> shipmentIds = request == null ? null
                : (List<String>) request.get("shipmentIds");
        String direction = request == null || request.get("direction") == null ? null
                : String.valueOf(request.get("direction"));
        String billDate = request == null || request.get("billDate") == null ? null
                : String.valueOf(request.get("billDate"));
        return ApiResponse.ok(freightService.batchCalculate(shipmentIds, direction, billDate));
    }

    @GetMapping("/calcs")
    @RequirePermission({"scm:freight:calc:read"})
    public ApiResponse<FreightCalcPage> calcs(@RequestParam(required = false) String billFrom,
                                              @RequestParam(required = false) String billTo,
                                              @RequestParam(required = false) String partyId,
                                              @RequestParam(required = false) String status,
                                              @RequestParam(required = false) String page,
                                              @RequestParam(required = false) String size) {
        return ApiResponse.ok(freightService.calcs(billFrom, billTo, partyId, status, page, size));
    }

    /**
     * 计算相关数据，入参依次为calcId 入参。
     *
     * @param calcId calcId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/calcs/{calcId}")
    @RequirePermission({"scm:freight:calc:read"})
    public ApiResponse<FreightCalcDetail> calc(@PathVariable String calcId) {
        return ApiResponse.ok(freightService.calcDetail(calcId));
    }

    /**
     * 确认相关数据，入参依次为calcId 入参。
     *
     * @param calcId calcId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/calcs/{calcId}/confirm")
    @RequirePermission({"scm:freight:calc:confirm"})
    public ApiResponse<FreightCalcDetail> confirmCalc(@PathVariable String calcId) {
        return ApiResponse.ok(freightService.confirmCalc(calcId));
    }

    @PostMapping("/calcs/{calcId}/adjust")
    @RequirePermission({"scm:freight:calc:write"})
    public ApiResponse<FreightCalcDetail> adjustCalc(@PathVariable String calcId,
                                                     @Valid @RequestBody FreightAdjustRequest request) {
        return ApiResponse.ok(freightService.adjustCalc(calcId,
                request == null ? null : request.adjustAmount(),
                request == null ? null : request.reason()));
    }

    @PostMapping("/calcs/{calcId}/void")
    @RequirePermission({"scm:freight:calc:write"})
    public ApiResponse<FreightCalcDetail> voidCalc(@PathVariable String calcId,
                                                   @Valid @RequestBody(required = false)
                                                   FreightVoidRequest request) {
        return ApiResponse.ok(freightService.voidCalc(calcId,
                request == null ? null : request.reason()));
    }

    // ---------------------------------------------------------------- 对账

    @GetMapping("/reconciliations")
    @RequirePermission({"scm:freight:recon:read"})
    public ApiResponse<FreightReconPage> recons(@RequestParam(required = false) String direction,
                                                @RequestParam(required = false) String partyId,
                                                @RequestParam(required = false) String status,
                                                @RequestParam(required = false) String page,
                                                @RequestParam(required = false) String size) {
        return ApiResponse.ok(freightService.recons(direction, partyId, status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/reconciliations")
    @RequirePermission({"scm:freight:recon:write"})
    public ApiResponse<FreightReconDetail> createRecon(@Valid @RequestBody FreightReconRequest request) {
        return ApiResponse.ok(freightService.createRecon(request));
    }

    /**
     * 处理相关数据，入参依次为reconId 入参。
     *
     * @param reconId reconId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/reconciliations/{reconId}")
    @RequirePermission({"scm:freight:recon:read"})
    public ApiResponse<FreightReconDetail> recon(@PathVariable String reconId) {
        return ApiResponse.ok(freightService.reconDetail(reconId));
    }

    @PostMapping("/reconciliations/{reconId}/lines/{lineId}/resolve")
    @RequirePermission({"scm:freight:recon:write"})
    public ApiResponse<FreightReconDetail> resolve(@PathVariable String reconId,
                                                   @PathVariable String lineId,
                                                   @Valid @RequestBody FreightResolveRequest request) {
        return ApiResponse.ok(freightService.resolveLine(reconId, lineId,
                request == null ? null : request.resolution(),
                request == null ? null : request.note(),
                request == null ? null : request.attachmentRefs()));
    }

    @PostMapping("/reconciliations/{reconId}/confirm")
    @RequirePermission({"scm:freight:recon:confirm"})
    public ApiResponse<FreightReconDetail> confirmRecon(@PathVariable String reconId,
                                                        @Valid @RequestBody(required = false)
                                                        FreightConfirmRequest request) {
        return ApiResponse.ok(freightService.confirmRecon(reconId,
                request == null ? null : request.confirmNote(),
                request == null ? null : request.postToFinance(),
                request == null ? null : request.version()));
    }
}

package com.fenglin.cloud.crm.controller;

import java.util.List;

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
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Campaign;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMember;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMemberRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignMetric;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CampaignRoi;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Coupon;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CouponPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.CouponRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.LevelRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MarketingEvent;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MarketingEventRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Member;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberLevel;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberPage;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MemberRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.MetricRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.PointsLedgerEntry;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.PointsRequest;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.Segment;
import com.fenglin.cloud.crm.dto.CrmMarketingDtos.SegmentRequest;
import com.fenglin.cloud.crm.service.CrmCampaignService;
import com.fenglin.cloud.crm.service.CrmMemberService;

/**
 * 会员与营销对外接口，契约见 ecosystem/contracts/openapi/crm.yaml。
 * 权限点：crm:member:read/write、crm:campaign:read/write。
 */
@Tag(name = "客户关系 · CrmMarketing")
@RestController
@RequestMapping({"/api/v1/crm", "/api/crm"})
public class CrmMarketingController {

    private final CrmMemberService memberService;
    private final CrmCampaignService campaignService;

    public CrmMarketingController(CrmMemberService memberService,
                                  CrmCampaignService campaignService) {
        this.memberService = memberService;
        this.campaignService = campaignService;
    }

    // ---------------------------------------------------------------- 会员

    @GetMapping("/member-levels")
    @RequirePermission({"crm:member:read"})
    public ApiResponse<List<MemberLevel>> memberLevels() {
        return ApiResponse.ok(memberService.levels());
    }

    @GetMapping("/members")
    @RequirePermission({"crm:member:read"})
    public ApiResponse<MemberPage> members(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String levelCode,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(memberService.members(keyword, levelCode, status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/members")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Member> createMember(@Valid @RequestBody MemberRequest request) {
        return ApiResponse.ok(memberService.create(request));
    }

    /**
     * 处理相关数据，入参依次为memberId 入参。
     *
     * @param memberId memberId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/members/{memberId}")
    @RequirePermission({"crm:member:read"})
    public ApiResponse<Member> member(@PathVariable String memberId) {
        return ApiResponse.ok(memberService.detail(memberId));
    }

    @PutMapping("/members/{memberId}")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Member> updateMember(@PathVariable String memberId,
                                            @Valid @RequestBody MemberRequest request) {
        return ApiResponse.ok(memberService.update(memberId, request));
    }

    @PostMapping("/members/{memberId}/points")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Member> adjustPoints(@PathVariable String memberId,
                                            @Valid @RequestBody PointsRequest request) {
        return ApiResponse.ok(memberService.adjustPoints(memberId, request));
    }

    @GetMapping("/members/{memberId}/points/ledger")
    @RequirePermission({"crm:member:read"})
    public ApiResponse<List<PointsLedgerEntry>> pointsLedger(@PathVariable String memberId,
                                                             @RequestParam(required = false)
                                                             String limit) {
        return ApiResponse.ok(memberService.pointsLedger(memberId, limit));
    }

    @PostMapping("/members/{memberId}/level")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Member> changeLevel(@PathVariable String memberId,
                                           @Valid @RequestBody LevelRequest request) {
        return ApiResponse.ok(memberService.changeLevel(memberId, request));
    }

    // ---------------------------------------------------------------- 优惠券

    @GetMapping("/coupons")
    @RequirePermission({"crm:member:read"})
    public ApiResponse<CouponPage> coupons(@RequestParam(required = false) String keyword,
                                           @RequestParam(required = false) String status,
                                           @RequestParam(required = false) String memberId,
                                           @RequestParam(required = false) String page,
                                           @RequestParam(required = false) String size) {
        return ApiResponse.ok(memberService.coupons(keyword, status, memberId, page, size));
    }

    /**
     * 处理相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/coupons")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Coupon> issueCoupon(@Valid @RequestBody CouponRequest request) {
        return ApiResponse.ok(memberService.issueCoupon(request));
    }

    /**
     * 处理相关数据，入参依次为couponId 入参。
     *
     * @param couponId couponId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/coupons/{couponId}/redeem")
    @RequirePermission({"crm:member:write"})
    public ApiResponse<Coupon> redeemCoupon(@PathVariable String couponId) {
        return ApiResponse.ok(memberService.redeemCoupon(couponId));
    }

    // ---------------------------------------------------------------- 客群与活动

    @GetMapping("/segments")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<List<Segment>> segments() {
        return ApiResponse.ok(campaignService.segments());
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/segments")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<Segment> createSegment(@Valid @RequestBody SegmentRequest request) {
        return ApiResponse.ok(campaignService.createSegment(request));
    }

    @GetMapping("/campaigns")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<CampaignPage> campaigns(@RequestParam(required = false) String keyword,
                                               @RequestParam(required = false) String status,
                                               @RequestParam(required = false) String page,
                                               @RequestParam(required = false) String size) {
        return ApiResponse.ok(campaignService.campaigns(keyword, status, page, size));
    }

    /**
     * 创建相关数据，入参依次为请求体。
     *
     * @param request 请求体
     *
     * @return 相关数据
     */
    @PostMapping("/campaigns")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<Campaign> createCampaign(@Valid @RequestBody CampaignRequest request) {
        return ApiResponse.ok(campaignService.create(request));
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/campaigns/{campaignId}")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<Campaign> campaign(@PathVariable String campaignId) {
        return ApiResponse.ok(campaignService.detail(campaignId));
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    @PostMapping("/campaigns/{campaignId}/launch")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<Campaign> launchCampaign(@PathVariable String campaignId) {
        return ApiResponse.ok(campaignService.launch(campaignId));
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/campaigns/{campaignId}/members")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<List<CampaignMember>> campaignMembers(@PathVariable String campaignId) {
        return ApiResponse.ok(campaignService.campaignMembers(campaignId));
    }

    @PostMapping("/campaigns/{campaignId}/members")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<CampaignMember> addCampaignMember(@PathVariable String campaignId,
                                                         @Valid @RequestBody CampaignMemberRequest request) {
        return ApiResponse.ok(campaignService.addMember(campaignId, request));
    }

    @PostMapping("/campaigns/{campaignId}/metrics")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<CampaignMetric> recordMetric(@PathVariable String campaignId,
                                                    @Valid @RequestBody MetricRequest request) {
        return ApiResponse.ok(campaignService.recordMetric(campaignId, request));
    }

    /**
     * 处理相关数据，入参依次为campaignId 入参。
     *
     * @param campaignId campaignId 入参
     *
     * @return 相关数据
     */
    @GetMapping("/campaigns/{campaignId}/roi")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<CampaignRoi> campaignRoi(@PathVariable String campaignId) {
        return ApiResponse.ok(campaignService.roi(campaignId));
    }

    @GetMapping("/marketing-events")
    @RequirePermission({"crm:campaign:read"})
    public ApiResponse<List<MarketingEvent>> marketingEvents(
            @RequestParam(required = false) String campaignId,
            @RequestParam(required = false) String memberId,
            @RequestParam(required = false) String limit) {
        return ApiResponse.ok(campaignService.marketingEvents(campaignId, memberId, limit));
    }

    @PostMapping("/marketing-events")
    @RequirePermission({"crm:campaign:write"})
    public ApiResponse<MarketingEvent> recordMarketingEvent(
            @Valid @RequestBody MarketingEventRequest request) {
        return ApiResponse.ok(campaignService.recordMarketingEvent(request));
    }
}

package com.fenglin.cloud.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 会员与营销接口数据传输对象：字段与 ecosystem/contracts/openapi/crm.yaml 一一对应。
 */
public final class CrmMarketingDtos {

    private CrmMarketingDtos() {
    }

    // ---------------------------------------------------------------- 会员与等级

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record MemberRequest(@NotBlank String name, String mobile, String email, String gender,
                                String birthday, String accountId, String status, List<String> tags,
                                String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Member(String id, String memberNo, String name, String mobile, String email,
                         String gender, String birthday, String accountId, String accountName,
                         String levelCode, String levelName, BigDecimal discountRate,
                         int pointsBalance, int totalPoints, String status, String statusLabel,
                         String joinDate, List<String> tags, String remark, String createdAt,
                         String updatedAt) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record MemberPage(List<Member> items, int total, int page, int size,
                             Map<String, Integer> levelCounts) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record MemberLevel(String id, String code, String name, int minPoints,
                              BigDecimal discountRate, int sortOrder, String description) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record PointsRequest(String changeType, Integer points, String source,
                                String businessNo, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record PointsLedgerEntry(String id, String memberId, String changeType, int points,
                                    int balanceAfter, String source, String businessNo,
                                    String remark, String operator, String occurredAt,
                                    String createdAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record LevelRequest(@NotBlank String levelCode, String reason) {
    }

    // ---------------------------------------------------------------- 优惠券

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CouponRequest(String couponCode, @NotBlank String name, String type, BigDecimal faceValue,
                                BigDecimal discountRate, BigDecimal minAmount, String memberId,
                                String campaignId, String validFrom, String validTo,
                                String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Coupon(String id, String couponCode, String name, String type, String typeLabel,
                         BigDecimal faceValue, BigDecimal discountRate, BigDecimal minAmount,
                         String memberId, String campaignId, String status, String statusLabel,
                         String validFrom, String validTo, String issuedAt, String usedAt,
                         String remark, String createdAt) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record CouponPage(List<Coupon> items, int total, int page, int size) {
    }

    // ---------------------------------------------------------------- 客群分群

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record SegmentRequest(@NotBlank String name, String criteria, Integer memberCount, String status) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Segment(String id, String segmentNo, String name, String criteria,
                          int memberCount, String status, String createdAt, String updatedAt) {
    }

    // ---------------------------------------------------------------- 营销活动与 ROI

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CampaignRequest(@NotBlank String name, String type, String channel, String segmentId,
                                  BigDecimal budget, String startDate, String endDate, Integer goal,
                                  String description) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Campaign(String id, String campaignNo, String name, String type,
                           String typeLabel, String channel, String segmentId, String status,
                           String statusLabel, BigDecimal budget, String startDate,
                           String endDate, Integer goal, String description, String launchedAt,
                           String launchedBy, int memberCount, String createdAt,
                           String updatedAt) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record CampaignPage(List<Campaign> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CampaignMemberRequest(@NotBlank String memberId, String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record CampaignMember(String id, String campaignId, String memberId, String memberNo,
                                 String memberName, String status, String statusLabel,
                                 String joinedAt, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record MetricRequest(String metricDate, Integer impressions, Integer clicks,
                                Integer leads, Integer conversions, BigDecimal cost,
                                BigDecimal revenue) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record CampaignMetric(String id, String metricDate, int impressions, int clicks,
                                 int leads, int conversions, BigDecimal cost, BigDecimal revenue) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record CampaignRoi(String campaignId, String campaignNo, String name, String status,
                              String statusLabel, BigDecimal budget, int memberCount,
                              BigDecimal cost, BigDecimal revenue, BigDecimal roi, int impressions,
                              int clicks, int leads, int conversions,
                              List<CampaignMetric> metrics) {
    }

    /**
     * 营销请求体，字段与契约 schema 一一对应。
     */
    public record MarketingEventRequest(String memberId, String campaignId, @NotBlank String eventType,
                                        String channel, String occurredAt, String payload) {
    }

    /**
     * 营销记录，作为客户关系域内部传递的数据载体。
     */
    public record MarketingEvent(String id, String memberId, String campaignId, String eventType,
                                 String channel, String occurredAt, String payload,
                                 String createdAt) {
    }
}

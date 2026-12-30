package com.fenglin.cloud.crm.dao;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;

import org.springframework.jdbc.core.RowMapper;

/**
 * 会员与营销持久化行模型与结果集映射：字段与 V4__order_member.sql 一一对应。
 */
public final class CrmMarketingRepository {

    private CrmMarketingRepository() {
    }

    /**
     * MemberLevelRow 行模型。
     */
    public record MemberLevelRow(String id, String code, String name, int minPoints,
                                 BigDecimal discountRate, int sortOrder, String description) {
    }

    /**
     * MemberRow 行模型。
     */
    public record MemberRow(String id, String memberNo, String name, String mobile, String email,
                            String gender, LocalDate birthday, String accountId, String accountName,
                            String levelCode, int pointsBalance, int totalPoints, String status,
                            LocalDate joinDate, String tags, String remark, String createdBy,
                            Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * PointsRow 行模型。
     */
    public record PointsRow(String id, String memberId, String changeType, int points, int balanceAfter,
                            String source, String businessNo, String remark, String operator,
                            Timestamp occurredAt, Timestamp createdAt) {
    }

    /**
     * CouponRow 行模型。
     */
    public record CouponRow(String id, String couponCode, String name, String type, BigDecimal faceValue,
                            BigDecimal discountRate, BigDecimal minAmount, String memberId,
                            String campaignId, String status, LocalDate validFrom, LocalDate validTo,
                            Timestamp issuedAt, Timestamp usedAt, String remark,
                            Timestamp createdAt) {
    }

    /**
     * SegmentRow 行模型。
     */
    public record SegmentRow(String id, String segmentNo, String name, String criteria, int memberCount,
                             String status, String createdBy, Timestamp createdAt,
                             Timestamp updatedAt) {
    }

    /**
     * CampaignRow 行模型。
     */
    public record CampaignRow(String id, String campaignNo, String name, String type, String channel,
                              String segmentId, String status, BigDecimal budget, LocalDate startDate,
                              LocalDate endDate, Integer goal, String description,
                              Timestamp launchedAt, String launchedBy, String createdBy,
                              Timestamp createdAt, Timestamp updatedAt) {
    }

    /**
     * CampaignMemberRow 行模型。
     */
    public record CampaignMemberRow(String id, String campaignId, String memberId, String memberNo,
                                    String memberName, String status, Timestamp joinedAt,
                                    String remark) {
    }

    /**
     * MetricRow 行模型。
     */
    public record MetricRow(String id, String campaignId, LocalDate metricDate, int impressions,
                            int clicks, int leads, int conversions, BigDecimal cost, BigDecimal revenue) {
    }

    /**
     * MarketingEventRow 行模型。
     */
    public record MarketingEventRow(String id, String memberId, String campaignId, String eventType,
                                    String channel, Timestamp occurredAt, String payload,
                                    Timestamp createdAt) {
    }

    public static final RowMapper<MemberLevelRow> LEVEL_MAPPER = (rs, i) -> new MemberLevelRow(
            rs.getString("id"), rs.getString("code"), rs.getString("name"),
            rs.getInt("min_points"), rs.getBigDecimal("discount_rate"),
            rs.getInt("sort_order"), rs.getString("description"));

    public static final RowMapper<MemberRow> MEMBER_MAPPER = (rs, i) -> new MemberRow(
            rs.getString("id"), rs.getString("member_no"), rs.getString("name"),
            rs.getString("mobile"), rs.getString("email"), rs.getString("gender"),
            localDate(rs, "birthday"), rs.getString("account_id"), rs.getString("account_name"),
            rs.getString("level_code"), rs.getInt("points_balance"), rs.getInt("total_points"),
            rs.getString("status"), localDate(rs, "join_date"), rs.getString("tags"),
            rs.getString("remark"), rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<PointsRow> POINTS_MAPPER = (rs, i) -> new PointsRow(
            rs.getString("id"), rs.getString("member_id"), rs.getString("change_type"),
            rs.getInt("points"), rs.getInt("balance_after"), rs.getString("source"),
            rs.getString("business_no"), rs.getString("remark"), rs.getString("operator"),
            rs.getTimestamp("occurred_at"), rs.getTimestamp("created_at"));

    public static final RowMapper<CouponRow> COUPON_MAPPER = (rs, i) -> new CouponRow(
            rs.getString("id"), rs.getString("coupon_code"), rs.getString("name"),
            rs.getString("type"), rs.getBigDecimal("face_value"),
            rs.getBigDecimal("discount_rate"), rs.getBigDecimal("min_amount"),
            rs.getString("member_id"), rs.getString("campaign_id"), rs.getString("status"),
            localDate(rs, "valid_from"), localDate(rs, "valid_to"),
            rs.getTimestamp("issued_at"), rs.getTimestamp("used_at"), rs.getString("remark"),
            rs.getTimestamp("created_at"));

    public static final RowMapper<SegmentRow> SEGMENT_MAPPER = (rs, i) -> new SegmentRow(
            rs.getString("id"), rs.getString("segment_no"), rs.getString("name"),
            rs.getString("criteria"), rs.getInt("member_count"), rs.getString("status"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<CampaignRow> CAMPAIGN_MAPPER = (rs, i) -> new CampaignRow(
            rs.getString("id"), rs.getString("campaign_no"), rs.getString("name"),
            rs.getString("type"), rs.getString("channel"), rs.getString("segment_id"),
            rs.getString("status"), rs.getBigDecimal("budget"), localDate(rs, "start_date"),
            localDate(rs, "end_date"), integer(rs, "goal"), rs.getString("description"),
            rs.getTimestamp("launched_at"), rs.getString("launched_by"),
            rs.getString("created_by"), rs.getTimestamp("created_at"),
            rs.getTimestamp("updated_at"));

    public static final RowMapper<CampaignMemberRow> CAMPAIGN_MEMBER_MAPPER = (rs, i) ->
            new CampaignMemberRow(rs.getString("id"), rs.getString("campaign_id"),
                    rs.getString("member_id"), rs.getString("member_no"),
                    rs.getString("member_name"), rs.getString("status"),
                    rs.getTimestamp("joined_at"), rs.getString("remark"));

    public static final RowMapper<MetricRow> METRIC_MAPPER = (rs, i) -> new MetricRow(
            rs.getString("id"), rs.getString("campaign_id"), localDate(rs, "metric_date"),
            rs.getInt("impressions"), rs.getInt("clicks"), rs.getInt("leads"),
            rs.getInt("conversions"), rs.getBigDecimal("cost"), rs.getBigDecimal("revenue"));

    public static final RowMapper<MarketingEventRow> MARKETING_EVENT_MAPPER = (rs, i) ->
            new MarketingEventRow(rs.getString("id"), rs.getString("member_id"),
                    rs.getString("campaign_id"), rs.getString("event_type"),
                    rs.getString("channel"), rs.getTimestamp("occurred_at"),
                    rs.getString("payload"), rs.getTimestamp("created_at"));

    private static LocalDate localDate(ResultSet rs, String column) throws SQLException {
        Date date = rs.getDate(column);
        return date == null ? null : date.toLocalDate();
    }

    private static Integer integer(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}

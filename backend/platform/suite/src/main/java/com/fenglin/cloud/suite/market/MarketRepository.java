package com.fenglin.cloud.suite.market;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

/**
 * 市场条目与评审记录仓储。
 */
@Repository
public class MarketRepository {

    private final JdbcTemplate jdbc;

    public MarketRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 套件记录，作为套件域内部传递的数据载体。
     */
    public record EntryRow(String entryId, String suiteCode, String version, String title,
                           String industryCode, String pricing, String priceBookCode,
                           boolean certified, String visibility, String status, int installCount,
                           Double rating, Instant listedAt, Instant createdAt, Instant updatedAt) {
    }

    /**
     * 审阅记录，作为套件域内部传递的数据载体。
     */
    public record ReviewRow(String reviewId, String entryId, String suiteCode, String version,
                            String stage, String status, String reviewerId, String reviewerName,
                            String checklistJson, String comment, Instant createdAt,
                            Instant decidedAt) {
    }

    /**
     * 写入相关数据，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertEntry(EntryRow row) {
        jdbc.update("""
                INSERT INTO suite_market_entry (entry_id, suite_code, version, title, industry_code,
                    pricing, price_book_code, certified, visibility, status, install_count, rating,
                    listed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.entryId(), row.suiteCode(), row.version(), row.title(),
                row.industryCode(), row.pricing(), row.priceBookCode(), row.certified(),
                row.visibility(), row.status(), row.installCount(), row.rating(),
                timestamp(row.listedAt()), timestamp(row.createdAt()),
                timestamp(row.updatedAt()));
    }

    /**
     * 查询相关数据，入参依次为entryId 入参。
     *
     * @param entryId entryId 入参
     *
     * @return 相关数据
     */
    public Optional<EntryRow> findEntry(String entryId) {
        return jdbc.query("""
                        SELECT entry_id, suite_code, version, title, industry_code, pricing,
                               price_book_code, certified, visibility, status, install_count,
                               rating, listed_at, created_at, updated_at
                          FROM suite_market_entry WHERE entry_id = ?
                        """, entryMapper(), entryId).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为套件编码、版本号。
     *
     * @param suiteCode 套件编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Optional<EntryRow> findEntry(String suiteCode, String version) {
        return jdbc.query("""
                        SELECT entry_id, suite_code, version, title, industry_code, pricing,
                               price_book_code, certified, visibility, status, install_count,
                               rating, listed_at, created_at, updated_at
                          FROM suite_market_entry WHERE suite_code = ? AND version = ?
                        """, entryMapper(), suiteCode, version).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为编码、pricing 入参。
     *
     * @param industryCode 编码
     *
     * @param pricing pricing 入参
     *
     * @return 相关数据
     */
    public List<EntryRow> listEntries(String industryCode, String pricing) {
        StringBuilder sql = new StringBuilder("""
                SELECT entry_id, suite_code, version, title, industry_code, pricing,
                       price_book_code, certified, visibility, status, install_count, rating,
                       listed_at, created_at, updated_at
                  FROM suite_market_entry WHERE 1 = 1
                """);
        List<Object> args = new ArrayList<>();
        if (industryCode != null && !industryCode.isBlank()) {
            sql.append(" AND industry_code = ?");
            args.add(industryCode.trim());
        }
        if (pricing != null && !pricing.isBlank()) {
            sql.append(" AND pricing = ?");
            args.add(pricing.trim());
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), entryMapper(), args.toArray());
    }

    public void updateEntryStatus(String entryId, String status, String visibility,
                                  Instant listedAt) {
        jdbc.update("""
                UPDATE suite_market_entry
                   SET status = ?, visibility = ?, listed_at = COALESCE(?, listed_at), updated_at = ?
                 WHERE entry_id = ?
                """, status, visibility, timestamp(listedAt),
                Timestamp.from(Instant.now()), entryId);
    }

    // ---------------------------------------------------------------- 评审

    /**
     * 写入审阅，入参依次为row 入参。
     *
     * @param row row 入参
     */
    public void insertReview(ReviewRow row) {
        jdbc.update("""
                INSERT INTO suite_review (review_id, entry_id, suite_code, version, stage, status,
                    reviewer_id, reviewer_name, checklist_json, comment, created_at, decided_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.reviewId(), row.entryId(), row.suiteCode(), row.version(), row.stage(),
                row.status(), row.reviewerId(), row.reviewerName(), row.checklistJson(),
                row.comment(), timestamp(row.createdAt()), timestamp(row.decidedAt()));
    }

    public void updateReview(String reviewId, String status, String checklistJson, String comment,
                             Instant decidedAt) {
        jdbc.update("""
                UPDATE suite_review SET status = ?, checklist_json = ?, comment = ?, decided_at = ?
                 WHERE review_id = ?
                """, status, checklistJson, comment, timestamp(decidedAt), reviewId);
    }

    /**
     * 查询审阅，入参依次为审阅。
     *
     * @param reviewId 审阅
     *
     * @return 审阅
     */
    public Optional<ReviewRow> findReview(String reviewId) {
        return jdbc.query("""
                        SELECT review_id, entry_id, suite_code, version, stage, status,
                               reviewer_id, reviewer_name, checklist_json, comment, created_at,
                               decided_at
                          FROM suite_review WHERE review_id = ?
                        """, reviewMapper(), reviewId).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为entryId 入参。
     *
     * @param entryId entryId 入参
     *
     * @return 相关数据
     */
    public List<ReviewRow> listReviews(String entryId) {
        return jdbc.query("""
                SELECT review_id, entry_id, suite_code, version, stage, status, reviewer_id,
                       reviewer_name, checklist_json, comment, created_at, decided_at
                  FROM suite_review WHERE entry_id = ? ORDER BY created_at
                """, reviewMapper(), entryId);
    }

    /**
     * 判断相关数据，入参依次为entryId 入参、stage 入参。
     *
     * @param entryId entryId 入参
     *
     * @param stage stage 入参
     *
     * @return 相关数据
     */
    public boolean hasApprovedStage(String entryId, String stage) {
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM suite_review
                 WHERE entry_id = ? AND stage = ? AND status = 'APPROVED'
                """, Integer.class, entryId, stage);
        return count != null && count > 0;
    }

    /** 召回后重新发布需要「召回之后」的安全评审通过记录。 */
    public boolean hasApprovedStageAfter(String entryId, String stage, Instant after) {
        if (after == null) {
            return hasApprovedStage(entryId, stage);
        }
        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM suite_review
                 WHERE entry_id = ? AND stage = ? AND status = 'APPROVED' AND decided_at >= ?
                """, Integer.class, entryId, stage, timestamp(after));
        return count != null && count > 0;
    }

    private static RowMapper<EntryRow> entryMapper() {
        return (rs, i) -> new EntryRow(rs.getString("entry_id"), rs.getString("suite_code"),
                rs.getString("version"), rs.getString("title"), rs.getString("industry_code"),
                rs.getString("pricing"), rs.getString("price_book_code"), rs.getBoolean("certified"),
                rs.getString("visibility"), rs.getString("status"), rs.getInt("install_count"),
                rs.getObject("rating") == null ? null : rs.getDouble("rating"),
                instant(rs, "listed_at"), instant(rs, "created_at"), instant(rs, "updated_at"));
    }

    private static RowMapper<ReviewRow> reviewMapper() {
        return (rs, i) -> new ReviewRow(rs.getString("review_id"), rs.getString("entry_id"),
                rs.getString("suite_code"), rs.getString("version"), rs.getString("stage"),
                rs.getString("status"), rs.getString("reviewer_id"), rs.getString("reviewer_name"),
                rs.getString("checklist_json"), rs.getString("comment"),
                instant(rs, "created_at"), instant(rs, "decided_at"));
    }

    private static Instant instant(ResultSet rs, String column)
            throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static Timestamp timestamp(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }
}

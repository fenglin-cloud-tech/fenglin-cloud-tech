package com.fenglin.cloud.billing.repository;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 套餐目录仓储：product / plan / plan_version / plan_meter / plan_unit / plan_entitlement。
 * 版本发布后只读；改价必须发新版本。
 */
@Repository
public class PlanRepository {

    private final JdbcTemplate jdbc;

    public PlanRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record PlanRow(String planCode, String productCode, String planName, String edition,
                          String status, int latestVersion, String description) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record VersionRow(String planCode, int version, String billingCycle, String currency,
                             BigDecimal basePrice, int minSeats, int maxSeats, String quotaJson,
                             String entitlementJson, Instant effectiveFrom, Instant effectiveTo,
                             String status, String checksum, Instant publishedAt) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record MeterRow(String meterCode, BigDecimal includedQty, BigDecimal overagePrice,
                           String aggregation, String resetPeriod, String enforcement,
                           String tiersJson) {
    }

    /**
     * 计费记录，作为计费域内部传递的数据载体。
     */
    public record UnitRow(String unitCode, boolean included, BigDecimal addonPrice, Integer defaultSeats) {
    }

    /**
     * 查询列表相关数据。
     *
     * @return 相关数据
     */
    public List<PlanRow> listPlans() {
        return jdbc.query("""
                SELECT plan_code, product_code, plan_name, edition, status, latest_version, description
                FROM plan ORDER BY plan_code
                """, (rs, i) -> mapPlan(rs));
    }

    /**
     * 查询相关数据，入参依次为编码。
     *
     * @param planCode 编码
     *
     * @return 相关数据
     */
    public Optional<PlanRow> findPlan(String planCode) {
        return jdbc.query("""
                        SELECT plan_code, product_code, plan_name, edition, status, latest_version, description
                        FROM plan WHERE plan_code = ?
                        """, (rs, i) -> mapPlan(rs), planCode).stream().findFirst();
    }

    /**
     * 查询列表相关数据，入参依次为编码。
     *
     * @param planCode 编码
     *
     * @return 相关数据
     */
    public List<VersionRow> listVersions(String planCode) {
        return jdbc.query("""
                SELECT plan_code, version, billing_cycle, currency, base_price, min_seats, max_seats,
                       quota_json, entitlement_json, effective_from, effective_to, status, checksum, published_at
                FROM plan_version WHERE plan_code = ? ORDER BY version DESC
                """, (rs, i) -> mapVersion(rs), planCode);
    }

    /**
     * 查询相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Optional<VersionRow> findVersion(String planCode, int version) {
        return jdbc.query("""
                        SELECT plan_code, version, billing_cycle, currency, base_price, min_seats, max_seats,
                               quota_json, entitlement_json, effective_from, effective_to,
                               status, checksum, published_at
                        FROM plan_version WHERE plan_code = ? AND version = ?
                        """, (rs, i) -> mapVersion(rs), planCode, version).stream().findFirst();
    }

    /**
     * 查询相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public Optional<VersionRow> findPublishedVersion(String planCode, int version) {
        return findVersion(planCode, version).filter(v -> "PUBLISHED".equals(v.status()));
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public List<MeterRow> meters(String planCode, int version) {
        return jdbc.query("""
                SELECT meter_code, included_qty, overage_price, aggregation, reset_period, enforcement,
                       tiers_json
                FROM plan_meter WHERE plan_code = ? AND version = ? ORDER BY meter_code
                """, (rs, i) -> new MeterRow(rs.getString("meter_code"),
                rs.getBigDecimal("included_qty"), rs.getBigDecimal("overage_price"),
                rs.getString("aggregation"), rs.getString("reset_period"),
                rs.getString("enforcement"), rs.getString("tiers_json")), planCode, version);
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public List<UnitRow> units(String planCode, int version) {
        return jdbc.query("""
                SELECT unit_code, included, addon_price, default_seats
                FROM plan_unit WHERE plan_code = ? AND version = ? ORDER BY unit_code
                """, (rs, i) -> new UnitRow(rs.getString("unit_code"), rs.getBoolean("included"),
                rs.getBigDecimal("addon_price"), (Integer) rs.getObject("default_seats")),
                planCode, version);
    }

    /**
     * 查询相关数据，入参依次为编码、版本号、编码。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @param unitCode 编码
     *
     * @return 相关数据
     */
    public Optional<UnitRow> findUnit(String planCode, int version, String unitCode) {
        return jdbc.query("""
                        SELECT unit_code, included, addon_price, default_seats
                        FROM plan_unit WHERE plan_code = ? AND version = ? AND unit_code = ?
                        """, (rs, i) -> new UnitRow(rs.getString("unit_code"), rs.getBoolean("included"),
                        rs.getBigDecimal("addon_price"), (Integer) rs.getObject("default_seats")),
                planCode, version, unitCode).stream().findFirst();
    }

    /**
     * 处理权益，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 权益
     */
    public List<String> entitlementKeys(String planCode, int version) {
        return jdbc.queryForList("""
                SELECT entitlement_key FROM plan_entitlement
                WHERE plan_code = ? AND version = ? ORDER BY entitlement_key
                """, String.class, planCode, version);
    }

    /**
     * 处理相关数据，入参依次为编码、版本号。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @return 相关数据
     */
    public List<String[]> entitlements(String planCode, int version) {
        return jdbc.query("""
                        SELECT entitlement_key, value_json FROM plan_entitlement
                        WHERE plan_code = ? AND version = ? ORDER BY entitlement_key
                        """, (rs, i) -> new String[]{rs.getString("entitlement_key"),
                        rs.getString("value_json")}, planCode, version);
    }

    /** 套餐配额：apiQps / storageGb / exportRows / eventPushes，单位见 quota_unit。 */
    public Map<String, Long> quotas(String planCode, int version) {
        Map<String, Long> result = new LinkedHashMap<>();
        jdbc.query("""
                        SELECT quota_key, quota_value FROM plan_quota
                        WHERE plan_code = ? AND version = ? ORDER BY quota_key
                        """, (rs, i) -> new String[]{rs.getString("quota_key"),
                        String.valueOf(rs.getLong("quota_value"))}, planCode, version)
                .forEach(row -> result.put(row[0], Long.parseLong(row[1])));
        return result;
    }

    public void insertQuota(String planCode, int version, String quotaKey, long value,
                            String unit) {
        jdbc.update("""
                INSERT INTO plan_quota (plan_code, version, quota_key, quota_value, quota_unit)
                VALUES (?, ?, ?, ?, ?)
                """, planCode, version, quotaKey, value, unit);
    }

    /**
     * 写入相关数据，入参依次为row 入参、now 入参。
     *
     * @param row row 入参
     *
     * @param now now 入参
     */
    public void insertPlan(PlanRow row, Instant now) {
        jdbc.update("""
                INSERT INTO plan (plan_code, product_code, plan_name, edition, status,
                    latest_version, description, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.planCode(), row.productCode(), row.planName(), row.edition(), row.status(),
                row.latestVersion(), row.description(), Timestamp.from(now), Timestamp.from(now));
    }

    /**
     * 处理相关数据，入参依次为编码。
     *
     * @param planCode 编码
     *
     * @return 相关数据
     */
    public int nextVersion(String planCode) {
        Integer max = jdbc.queryForObject(
                "SELECT COALESCE(MAX(version), 0) FROM plan_version WHERE plan_code = ?",
                Integer.class, planCode);
        return (max == null ? 0 : max) + 1;
    }

    public void insertVersion(VersionRow row, List<MeterRow> meters, List<UnitRow> units,
                              List<String[]> entitlements) {
        jdbc.update("""
                INSERT INTO plan_version (plan_code, version, billing_cycle, currency, base_price,
                    min_seats, max_seats, quota_json, entitlement_json, effective_from, effective_to,
                    status, checksum, published_at, created_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.planCode(), row.version(), row.billingCycle(), row.currency(), row.basePrice(),
                row.minSeats(), row.maxSeats(), row.quotaJson(), row.entitlementJson(),
                Timestamp.from(row.effectiveFrom()),
                row.effectiveTo() == null ? null : Timestamp.from(row.effectiveTo()),
                row.status(), row.checksum(),
                row.publishedAt() == null ? null : Timestamp.from(row.publishedAt()),
                Timestamp.from(row.effectiveFrom()));
        for (MeterRow meter : meters) {
            jdbc.update("""
                    INSERT INTO plan_meter (plan_code, version, meter_code, included_qty,
                        overage_price, aggregation, reset_period, enforcement, tiers_json)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """, row.planCode(), row.version(), meter.meterCode(), meter.includedQty(),
                    meter.overagePrice(), meter.aggregation(), meter.resetPeriod(), meter.enforcement(),
                    meter.tiersJson());
        }
        for (UnitRow unit : units) {
            jdbc.update("""
                    INSERT INTO plan_unit (plan_code, version, unit_code, included, addon_price, default_seats)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """, row.planCode(), row.version(), unit.unitCode(), unit.included(),
                    unit.addonPrice(), unit.defaultSeats());
        }
        for (String[] entitlement : entitlements) {
            jdbc.update("""
                    INSERT INTO plan_entitlement (plan_code, version, entitlement_key, value_json, value_type)
                    VALUES (?, ?, ?, ?, ?)
                    """, row.planCode(), row.version(), entitlement[0], entitlement[1],
                    inferType(entitlement[1]));
        }
    }

    /**
     * 发布相关数据，入参依次为编码、版本号、now 入参。
     *
     * @param planCode 编码
     *
     * @param version 版本号
     *
     * @param now now 入参
     */
    public void publish(String planCode, int version, Instant now) {
        jdbc.update("""
                UPDATE plan_version SET status = 'PUBLISHED', published_at = ?
                WHERE plan_code = ? AND version = ? AND status = 'DRAFT'
                """, Timestamp.from(now), planCode, version);
        jdbc.update("""
                UPDATE plan SET latest_version = ?, updated_at = ?
                WHERE plan_code = ? AND latest_version < ?
                """, version, Timestamp.from(now), planCode, version);
    }

    private static String inferType(String json) {
        if (json == null) {
            return "STRING";
        }
        String trimmed = json.trim();
        if ("true".equals(trimmed) || "false".equals(trimmed)) {
            return "BOOLEAN";
        }
        if (trimmed.startsWith("\"")) {
            return "STRING";
        }
        return "NUMBER";
    }

    private static PlanRow mapPlan(ResultSet rs) throws SQLException {
        return new PlanRow(rs.getString("plan_code"), rs.getString("product_code"),
                rs.getString("plan_name"), rs.getString("edition"), rs.getString("status"),
                rs.getInt("latest_version"), rs.getString("description"));
    }

    private static VersionRow mapVersion(ResultSet rs) throws SQLException {
        return new VersionRow(rs.getString("plan_code"), rs.getInt("version"),
                rs.getString("billing_cycle"), rs.getString("currency"), rs.getBigDecimal("base_price"),
                rs.getInt("min_seats"), rs.getInt("max_seats"), rs.getString("quota_json"),
                rs.getString("entitlement_json"), instant(rs, "effective_from"), instant(rs, "effective_to"),
                rs.getString("status"), rs.getString("checksum"), instant(rs, "published_at"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp ts = rs.getTimestamp(column);
        return ts == null ? null : ts.toInstant();
    }
}

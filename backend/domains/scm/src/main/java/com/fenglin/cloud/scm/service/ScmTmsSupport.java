package com.fenglin.cloud.scm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 物流运输闭环（TMS）通用工具：FL23 错误码、数据范围校验、单据号、地理计算与时间解析。
 *
 * <p>数据范围：网关按 PLT-V02 下发 {@code X-FL-Site-Scope}（网点）与 {@code X-FL-Legal-Scope}（法人）。
 * 缺省视为单网点/单法人租户，不做额外限制；多网点客户必须由网关携带范围头，否则不得上线
 * （见 03-logistics README §8 风险与降级）。</p>
 */
public final class ScmTmsSupport {

    static final String SITE_SCOPE_HEADER = "X-FL-Site-Scope";
    static final String LEGAL_SCOPE_HEADER = "X-FL-Legal-Scope";

    static final String ERR_FIELD_INVALID = "FL230101";
    static final String ERR_TIME_INVALID = "FL230102";
    static final String ERR_GOODS_INVALID = "FL230103";
    static final String ERR_ORDER_STATUS = "FL230201";
    static final String ERR_SOURCE_DUP = "FL230202";
    static final String ERR_LOCKED_FIELD = "FL230203";
    static final String ERR_ORDER_VERSION = "FL230301";
    static final String ERR_ORDER_FORBIDDEN = "FL230401";
    static final String ERR_ORDER_NOT_FOUND = "FL230501";
    static final String ERR_REF_NOT_FOUND = "FL230502";
    static final String ERR_ADDRESS = "FL230601";
    static final String ERR_ORDER_DEPENDENCY = "FL230701";
    static final String ERR_ORDER_RATE_LIMIT = "FL230801";

    static final String ERR_DISPATCH_PARAM = "FL230111";
    static final String ERR_SHIFT_INVALID = "FL230112";
    static final String ERR_ROUTE_INVALID = "FL230113";
    static final String ERR_OCCUPIED = "FL230211";
    static final String ERR_DISPATCH_STATUS = "FL230212";
    static final String ERR_QUALIFICATION = "FL230213";
    static final String ERR_CAPACITY = "FL230214";
    static final String ERR_DISPATCH_VERSION = "FL230311";
    static final String ERR_DISPATCH_FORBIDDEN = "FL230411";
    static final String ERR_DISPATCH_NOT_FOUND = "FL230511";
    static final String ERR_SHIFT_REQUIRED = "FL230611";
    static final String ERR_DISPATCH_DEPENDENCY = "FL230711";
    static final String ERR_DISPATCH_RATE_LIMIT = "FL230811";

    static final String ERR_TELEMETRY_INVALID = "FL230121";
    static final String ERR_TELEMETRY_TIME = "FL230122";
    static final String ERR_GEOFENCE_GEOMETRY = "FL230123";
    static final String ERR_ALERT_ARCHIVED = "FL230222";
    static final String ERR_GEOFENCE_VERSION = "FL230321";
    static final String ERR_TRACK_FORBIDDEN = "FL230421";
    static final String ERR_TRACK_NOT_FOUND = "FL230521";
    public static final String ERR_TRACK_PRECONDITION = "FL230621";
    static final String ERR_CONNECTOR_DOWN = "FL230721";
    static final String ERR_TELEMETRY_RATE_LIMIT = "FL230821";

    static final String ERR_FREIGHT_PARAM = "FL230131";
    static final String ERR_RULE_INVALID = "FL230132";
    static final String ERR_FREIGHT_STATUS = "FL230231";
    static final String ERR_RULE_CONFLICT = "FL230232";
    static final String ERR_RECON_STATUS = "FL230233";
    static final String ERR_RECON_OPEN = "FL230234";
    static final String ERR_FREIGHT_VERSION = "FL230331";
    static final String ERR_FREIGHT_FORBIDDEN = "FL230431";
    static final String ERR_FREIGHT_NOT_FOUND = "FL230531";
    static final String ERR_RULE_NOT_MATCHED = "FL230631";
    static final String ERR_FIN_DOWN = "FL230731";
    static final String ERR_FREIGHT_RATE_LIMIT = "FL230831";

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("yyyyMMdd");

    private ScmTmsSupport() {
    }

    static ApiException error(String code, String message, HttpStatus status) {
        return new ApiException(code, message, status);
    }

    static ApiException badRequest(String code, String message) {
        return error(code, message, HttpStatus.BAD_REQUEST);
    }

    static ApiException conflict(String code, String message) {
        return error(code, message, HttpStatus.CONFLICT);
    }

    static ApiException forbidden(String code, String message) {
        return error(code, message, HttpStatus.FORBIDDEN);
    }

    static ApiException notFound(String code, String message) {
        return error(code, message, HttpStatus.NOT_FOUND);
    }

    static ApiException unprocessable(String code, String message) {
        return error(code, message, HttpStatus.UNPROCESSABLE_ENTITY);
    }

    static ApiException unavailable(String code, String message) {
        return error(code, message, HttpStatus.SERVICE_UNAVAILABLE);
    }

    static ApiException tooMany(String code, String message) {
        return error(code, message, HttpStatus.TOO_MANY_REQUESTS);
    }

    // ---------------------------------------------------------------- 数据范围

    private static Set<String> scope(String header) {
        ServletRequestAttributes attributes =
                (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return Set.of();
        }
        String value = attributes.getRequest().getHeader(header);
        if (value == null || value.isBlank()) {
            return Set.of();
        }
        Set<String> scopes = new LinkedHashSet<>();
        Arrays.stream(value.split(",")).map(String::trim).filter(item -> !item.isEmpty())
                .forEach(scopes::add);
        return scopes;
    }

    static boolean siteAllowed(String siteId) {
        Set<String> scopes = scope(SITE_SCOPE_HEADER);
        return scopes.isEmpty() || (siteId != null && scopes.contains(siteId));
    }

    static Set<String> sites() {
        return scope(SITE_SCOPE_HEADER);
    }

    static Set<String> legalEntities() {
        return scope(LEGAL_SCOPE_HEADER);
    }

    static void requireSite(String siteId, String code) {
        if (!siteAllowed(siteId)) {
            throw forbidden(code, "数据范围外：无权访问网点 " + siteId);
        }
    }

    static void requireLegalEntity(String legalEntityId) {
        Set<String> scopes = scope(LEGAL_SCOPE_HEADER);
        if (!scopes.isEmpty() && (legalEntityId == null || !scopes.contains(legalEntityId))) {
            throw forbidden(ERR_FREIGHT_FORBIDDEN, "数据范围外：无权访问法人 " + legalEntityId);
        }
    }

    /** 司机端「仅本人任务」：DRIVER 且非车队主管/租户管理员时，目标司机必须等于当前用户。 */
    static void requireDriverSelf(String driverId) {
        Set<String> roles = TenantContext.roles();
        boolean driverOnly = roles.contains("DRIVER") && !roles.contains("FLEET_MANAGER")
                && !roles.contains("TENANT_ADMIN");
        if (driverOnly && !operatorId().equals(driverId)) {
            throw forbidden(ERR_DISPATCH_FORBIDDEN, "司机只能访问本人任务");
        }
    }

    // ---------------------------------------------------------------- 单据号与解析

    /**
     * 业务单据号 {@code {前缀}{yyyyMMdd}{6 位序列}}，租户级递增；数据库唯一键兜底。
     */
    static String nextDocNo(JdbcTemplate jdbc, String tenantId, String table, String column,
                            String prefix) {
        String datePart = LocalDate.now().format(DAY);
        String like = prefix + datePart + "%";
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                        + " WHERE tenant_id = ? AND " + column + " LIKE ?", Integer.class,
                tenantId, like);
        int sequence = (total == null ? 0 : total) + 1;
        for (int guard = 0; guard < 500; guard++, sequence++) {
            String candidate = prefix + datePart + String.format("%06d", sequence);
            Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM " + table
                            + " WHERE tenant_id = ? AND " + column + " = ?", Integer.class,
                    tenantId, candidate);
            if (exists == null || exists == 0) {
                return candidate;
            }
        }
        throw ScmTmsSupport.conflict(ERR_ORDER_VERSION, "单据号生成冲突，请重试");
    }

    /**
     * 时间解析：兼容三类 ISO-8601 写法。
     * <ul>
     *   <li>{@code 2026-12-22T01:00:00Z}：UTC（前端统一提交的形式）</li>
     *   <li>{@code 2026-12-22T09:00:00+08:00}：带偏移量，按偏移量换算到 UTC</li>
     *   <li>{@code 2026-12-22T09:00:00}：无时区，按租户默认时区解释
     *       （{@code -Dfl.scm.tenant-zone} 或 {@code FL_SCM_TENANT_ZONE}，缺省 JVM 时区）</li>
     * </ul>
     */
    public static Timestamp timestamp(String value, String field, String code, Timestamp fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        String text = value.trim();
        try {
            return Timestamp.from(OffsetDateTime.parse(text).toInstant());
        } catch (DateTimeParseException ignored) {
            // 不带时区，继续按租户时区解释
        }
        try {
            return Timestamp.from(LocalDateTime.parse(text).atZone(tenantZone()).toInstant());
        } catch (DateTimeParseException ex) {
            throw badRequest(code, field + " 必须为 ISO-8601 时间（如 2026-12-22T09:00:00Z、"
                    + "2026-12-22T17:00:00+08:00，或省略时区按租户时区 2026-12-22T09:00:00）：" + value);
        }
    }

    /** 租户默认时区：部署侧可通过 {@code -Dfl.scm.tenant-zone=Asia/Shanghai} 显式指定。 */
    static ZoneId tenantZone() {
        String configured = System.getProperty("fl.scm.tenant-zone");
        if (configured == null || configured.isBlank()) {
            configured = System.getenv("FL_SCM_TENANT_ZONE");
        }
        if (configured != null && !configured.isBlank()) {
            try {
                return ZoneId.of(configured.trim());
            } catch (RuntimeException ignored) {
                // 配置非法时回落 JVM 时区，避免因时区拼写错误阻断建单
            }
        }
        return ZoneId.systemDefault();
    }

    static LocalDate date(String value, String field, String code, LocalDate fallback) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException ex) {
            throw badRequest(code, field + " 必须为 yyyy-MM-dd 格式：" + value);
        }
    }

    static BigDecimal decimal(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal amount(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal nonNegative(BigDecimal value, String field, String code) {
        if (value != null && value.signum() < 0) {
            throw badRequest(code, field + "不能为负数");
        }
        return decimal(value);
    }

    static String json(Object value) {
        try {
            return MAPPER.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("JSON 序列化失败", ex);
        }
    }

    static List<double[]> polygon(String json) {
        try {
            List<List<Double>> raw = MAPPER.readValue(json, new com.fasterxml.jackson.core.type
                    .TypeReference<List<List<Double>>>() {
            });
            List<double[]> points = new ArrayList<>();
            for (List<Double> item : raw) {
                if (item == null || item.size() < 2 || item.get(0) == null || item.get(1) == null) {
                    throw badRequest(ERR_GEOFENCE_GEOMETRY, "围栏顶点必须为 [纬度, 经度]");
                }
                points.add(new double[]{item.get(0), item.get(1)});
            }
            return points;
        } catch (ApiException ex) {
            throw ex;
        } catch (JsonProcessingException ex) {
            throw badRequest(ERR_GEOFENCE_GEOMETRY, "围栏多边形 JSON 非法");
        }
    }

    static String dayOf(Timestamp timestamp) {
        return timestamp == null ? null
                : timestamp.toInstant().atOffset(ZoneOffset.UTC).toLocalDate().toString();
    }

    static Timestamp startOfDay(LocalDate date) {
        return Timestamp.from(date.atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    static Timestamp endOfDay(LocalDate date) {
        return Timestamp.from(date.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC));
    }

    static Timestamp now() {
        return Timestamp.from(Instant.now());
    }

    // ---------------------------------------------------------------- 地理计算

    private static final double EARTH_RADIUS_KM = 6371.0088;

    static double distanceKm(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 2 * EARTH_RADIUS_KM * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    static boolean inCircle(double lat, double lng, double centerLat, double centerLng,
                            int radiusM) {
        return distanceKm(lat, lng, centerLat, centerLng) * 1000.0 <= radiusM;
    }

    static boolean inPolygon(double lat, double lng, List<double[]> polygon) {
        boolean inside = false;
        for (int i = 0, j = polygon.size() - 1; i < polygon.size(); j = i++) {
            double[] a = polygon.get(i);
            double[] b = polygon.get(j);
            boolean intersects = ((a[0] > lat) != (b[0] > lat))
                    && (lng < (b[1] - a[1]) * (lat - a[0]) / (b[0] - a[0]) + a[1]);
            if (intersects) {
                inside = !inside;
            }
        }
        return inside;
    }

    /** 点到折线的最短距离（km），用于偏航阈值判定（MVP 近似平面计算）。 */
    static double distanceToPolylineKm(double lat, double lng, List<double[]> path) {
        if (path == null || path.isEmpty()) {
            return 0;
        }
        if (path.size() == 1) {
            return distanceKm(lat, lng, path.get(0)[0], path.get(0)[1]);
        }
        double best = Double.MAX_VALUE;
        for (int i = 1; i < path.size(); i++) {
            best = Math.min(best, distanceToSegmentKm(lat, lng, path.get(i - 1), path.get(i)));
        }
        return best;
    }

    private static double distanceToSegmentKm(double lat, double lng, double[] a, double[] b) {
        double meanLat = Math.toRadians((a[0] + b[0]) / 2.0);
        double kx = Math.cos(meanLat) * 111.320;
        double ky = 110.574;
        double ax = a[1] * kx;
        double ay = a[0] * ky;
        double bx = b[1] * kx;
        double by = b[0] * ky;
        double px = lng * kx;
        double py = lat * ky;
        double dx = bx - ax;
        double dy = by - ay;
        double lengthSquared = dx * dx + dy * dy;
        double t = lengthSquared == 0 ? 0
                : Math.max(0, Math.min(1, ((px - ax) * dx + (py - ay) * dy) / lengthSquared));
        double cx = ax + t * dx;
        double cy = ay + t * dy;
        return Math.hypot(px - cx, py - cy);
    }

    static boolean polygonSelfIntersects(List<double[]> polygon) {
        int n = polygon.size();
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (Math.abs(i - j) <= 1 || Math.abs(i - j) == n - 1) {
                    continue;
                }
                if (segmentsIntersect(polygon.get(i), polygon.get((i + 1) % n),
                        polygon.get(j), polygon.get((j + 1) % n))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean segmentsIntersect(double[] a, double[] b, double[] c, double[] d) {
        double d1 = cross(c, d, a);
        double d2 = cross(c, d, b);
        double d3 = cross(a, b, c);
        double d4 = cross(a, b, d);
        return ((d1 > 0 && d2 < 0) || (d1 < 0 && d2 > 0))
                && ((d3 > 0 && d4 < 0) || (d3 < 0 && d4 > 0));
    }

    private static double cross(double[] a, double[] b, double[] c) {
        return (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]);
    }

    static String operatorId() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "system" : userId;
    }

    static String operatorName() {
        String name = TenantContext.userName();
        return name == null || name.isBlank() ? operatorId() : name;
    }

    static int minutesBetween(Timestamp from, Timestamp to) {
        if (from == null || to == null) {
            return 0;
        }
        LocalDateTime start = from.toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime();
        LocalDateTime end = to.toInstant().atOffset(ZoneOffset.UTC).toLocalDateTime();
        long minutes = Duration.between(start, end).toMinutes();
        return (int) Math.max(0, Math.min(Integer.MAX_VALUE, minutes));
    }
}

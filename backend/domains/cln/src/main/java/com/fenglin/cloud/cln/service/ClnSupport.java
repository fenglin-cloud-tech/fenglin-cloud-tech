package com.fenglin.cloud.cln.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 临床域通用校验与取值口径：枚举、金额精度、分页、数据范围（院区）与操作人。
 */
public final class ClnSupport {

    static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "UNKNOWN");
    static final Set<String> ID_TYPES = Set.of("ID_CARD", "PASSPORT", "HK_MACAO", "TAIWAN",
            "MILITARY", "OTHER", "MEDICAL_CARD", "INSURANCE");
    static final Set<String> INSURANCE_TYPES = Set.of("URBAN_EMPLOYEE", "URBAN_RESIDENT", "RURAL",
            "COMMERCIAL", "SELF_PAY", "MILITARY");
    static final Set<String> PATIENT_STATUSES = Set.of("ACTIVE", "MERGED", "INACTIVE", "DECEASED");

    static final Set<String> PERIODS = Set.of("AM", "PM", "NIGHT");
    static final Set<String> REG_TYPES = Set.of("NORMAL", "EXPERT", "EMERGENCY", "FOLLOW_UP");
    static final Set<String> SLOT_STATUSES = Set.of("DRAFT", "PUBLISHED", "FULL", "CLOSED");
    static final Set<String> CHANNELS = Set.of("WINDOW", "SELF_KIOSK", "APP", "PHONE", "HIS");
    static final Set<String> REG_STATUSES = Set.of("PENDING_PAYMENT", "REGISTERED", "CHECKED_IN",
            "IN_VISIT", "COMPLETED", "CANCELLED", "NO_SHOW");
    static final Set<String> PAYMENT_STATUSES = Set.of("UNPAID", "PAID", "REFUND_PENDING", "REFUNDED");

    static final Set<String> VISIT_STATUSES = Set.of("WAITING", "IN_PROGRESS", "FINISHED",
            "TRANSFERRED", "CANCELLED");
    static final Set<String> VISIT_TYPES = Set.of("OUTPATIENT", "EMERGENCY", "FOLLOW_UP");
    static final Set<String> QUEUE_STATUSES = Set.of("WAITING", "CALLED", "SERVING", "DONE",
            "SKIPPED", "NO_SHOW", "VOID");
    static final List<String> TRIAGE_LEVELS = List.of("LEVEL_1", "LEVEL_2", "LEVEL_3", "LEVEL_4");

    static final Set<String> ORDER_TYPES = Set.of("LAB", "EXAM", "PROCEDURE", "TREATMENT",
            "PRESCRIPTION");
    static final Set<String> ORDER_STATUSES = Set.of("DRAFT", "SUBMITTED", "EXECUTING", "EXECUTED",
            "STOPPED", "CANCELLED");
    static final Set<String> PRIORITIES = Set.of("STAT", "URGENT", "ROUTINE");
    static final Set<String> EMR_STATUSES = Set.of("DRAFT", "SIGNED", "AMENDED", "ARCHIVED");
    static final Set<String> RX_STATUSES = Set.of("PENDING_SIGN", "ISSUED", "VERIFIED", "DISPENSED",
            "REJECTED", "CANCELLED", "RETURNED");

    static final Set<String> CHARGE_STATUSES = Set.of("DRAFT", "PENDING_PAYMENT", "PAYING", "PAID",
            "PARTIALLY_REFUNDED", "REFUNDED", "CANCELLED");
    static final Set<String> REFUND_STATUSES = Set.of("PENDING_APPROVAL", "REFUNDED", "REJECTED");
    static final Set<String> PAYMENT_METHODS = Set.of("CASH", "WECHAT", "ALIPAY", "BANK_CARD",
            "INSURANCE_ACCOUNT");
    static final Set<String> ITEM_CATEGORIES = Set.of("REGISTRATION", "EXAM", "LAB", "TREATMENT",
            "DRUG", "MATERIAL", "OTHER");
    static final Set<String> INSURANCE_GRADES = Set.of("A", "B", "C", "SELF");

    static final Set<String> SETTLEMENT_STATUSES = Set.of("DRAFT", "CONFIRMED", "FAILED", "CLAIMED",
            "RECONCILED", "VOIDED");
    static final Set<String> CLAIM_STATUSES = Set.of("DRAFT", "SUBMITTED", "ACCEPTED", "REJECTED",
            "RECONCILED", "CANCELLED");

    /** 全院区数据范围角色：院区校验直接放行。 */
    private static final Set<String> ALL_CAMPUS_ROLES = Set.of("TENANT_ADMIN", "PLATFORM_ADMIN",
            "CLN_DATA_STEWARD", "FINANCE_MANAGER", "FINANCE_AUDITOR", "CLN_INSURANCE_OFFICER",
            "CLN_MEDICAL_DIRECTOR");

    private ClnSupport() {
    }

    static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalStateException("tenant context missing");
        }
        return tenantId;
    }

    static String operatorId() {
        String userId = TenantContext.userId();
        return userId == null || userId.isBlank() ? "system" : userId;
    }

    static String operatorName() {
        String name = TenantContext.userName();
        return name == null || name.isBlank() ? operatorId() : name;
    }

    static String id(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }

    static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    static String requireText(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return trimmed;
    }

    static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    static BigDecimal amount(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal quantity(BigDecimal value, String field) {
        BigDecimal resolved = (value == null ? BigDecimal.ONE : value).setScale(4, RoundingMode.HALF_UP);
        if (resolved.signum() <= 0) {
            throw ApiException.badRequest(field + "必须大于 0");
        }
        return resolved;
    }

    static BigDecimal nonNegative(BigDecimal value, String field) {
        BigDecimal resolved = (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
        if (resolved.signum() < 0) {
            throw ApiException.badRequest(field + "不能为负数");
        }
        return resolved;
    }

    static String enumValue(String value, Set<String> allowed, String field, String fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            if (fallback == null) {
                throw ApiException.badRequest(field + "不能为空");
            }
            return fallback;
        }
        String resolved = trimmed.toUpperCase();
        if (!allowed.contains(resolved)) {
            throw ApiException.badRequest(field + " 取值非法：" + value);
        }
        return resolved;
    }

    static String optionalEnumValue(String value, Set<String> allowed, String field) {
        String trimmed = trimToNull(value);
        return trimmed == null ? null : enumValue(trimmed, allowed, field, null);
    }

    static LocalDate date(String value, String field, LocalDate fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-dd 格式：" + value);
        }
    }

    static Instant instant(String value, String field, Instant fallback) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 时间：" + value);
        }
    }

    static int intValue(Integer value, int fallback, String field, int min, int max) {
        int resolved = value == null ? fallback : value;
        if (resolved < min || resolved > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return resolved;
    }

    static int page(String value) {
        int page = parseInt(value, 1, "page");
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    static int size(String value) {
        int size = parseInt(value, 20, "size");
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    private static int parseInt(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
    }

    static Timestamp ts(Instant instant) {
        return instant == null ? null : Timestamp.from(instant);
    }

    static Timestamp now() {
        return Timestamp.from(Instant.now());
    }

    static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    static String isoDate(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    static String jsonList(List<String> values) {
        return values == null ? "[]" : "[\"" + String.join("\",\"", values) + "\"]";
    }

    /** 写接口要求 Idempotency-Key（契约 required: true）。 */
    public static String idempotencyKey(String headerValue) {
        String trimmed = trimToNull(headerValue);
        if (trimmed == null) {
            throw ApiException.badRequest("缺少 Idempotency-Key 幂等键");
        }
        if (trimmed.length() > 80) {
            throw ApiException.badRequest("Idempotency-Key 长度不能超过 80");
        }
        return trimmed;
    }

    /**
     * 院区数据范围校验（PLT-V02 退化实现）：非全院区角色必须携带 X-FL-Campus/X-FL-Campuses，
     * 且目标院区在范围内；越权一律 403 且不泄露资源是否存在。
     */
    static void assertCampus(String campusId, String forbiddenCode) {
        if (campusId == null || campusId.isBlank()) {
            return;
        }
        Set<String> roles = TenantContext.roles();
        if (roles.stream().anyMatch(ALL_CAMPUS_ROLES::contains)) {
            return;
        }
        if (!allowedCampuses().contains(campusId)) {
            throw new ApiException(forbiddenCode, "无权访问该院区数据", HttpStatus.FORBIDDEN);
        }
    }

    static Set<String> allowedCampuses() {
        Set<String> campuses = new LinkedHashSet<>();
        HttpServletRequest request = currentRequest();
        if (request != null) {
            String single = request.getHeader("X-FL-Campus");
            if (single != null && !single.isBlank()) {
                campuses.add(single.trim());
            }
            String multiple = request.getHeader("X-FL-Campuses");
            if (multiple != null && !multiple.isBlank()) {
                Arrays.stream(multiple.split(","))
                        .map(String::trim)
                        .filter(s -> !s.isEmpty())
                        .forEach(campuses::add);
            }
        }
        return campuses;
    }

    static boolean allCampus() {
        return TenantContext.roles().stream().anyMatch(ALL_CAMPUS_ROLES::contains);
    }

    /**
     * 查询用院区数据范围片段：返回空串表示全院区可见，否则追加 {@code AND column IN (?,?)} 并把
     * 允许院区写入参数列表；受限角色未携带院区头一律 403（与写路径 assertCampus 口径一致）。
     */
    static String campusScope(String column, List<Object> args, String forbiddenCode) {
        if (allCampus()) {
            return "";
        }
        Set<String> campuses = allowedCampuses();
        if (campuses.isEmpty()) {
            throw new ApiException(forbiddenCode, "无权访问该院区数据", HttpStatus.FORBIDDEN);
        }
        args.addAll(campuses);
        return " AND " + column + " IN ("
                + String.join(",", Collections.nCopies(campuses.size(), "?")) + ")";
    }

    /** 当前登录人是否具备某权限（用于明文/导出等二次判断）。 */
    static boolean hasPermission(String permission) {
        return TenantContext.hasPermission(permission);
    }

    static String departmentScope() {
        HttpServletRequest request = currentRequest();
        return request == null ? null : trimToNull(request.getHeader("X-FL-Department"));
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }

    static String maskIdNo(String idNo) {
        if (idNo == null || idNo.length() < 7) {
            return idNo == null ? null : "****";
        }
        return idNo.substring(0, 3) + "*".repeat(idNo.length() - 7) + idNo.substring(idNo.length() - 4);
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone == null ? null : "****";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    static String dateTimeText(Timestamp timestamp) {
        if (timestamp == null) {
            return null;
        }
        return LocalDateTime.ofInstant(timestamp.toInstant(), ZONE).toString();
    }
}

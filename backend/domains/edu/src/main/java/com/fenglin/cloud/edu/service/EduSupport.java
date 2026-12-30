package com.fenglin.cloud.edu.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;

/**
 * 教育域通用口径：枚举、金额精度、学期编码、周次展开、数据范围（校区）与脱敏。
 */
public final class EduSupport {

    public static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");

    static final String TERM_REGEX = "\\d{4}-\\d{4}-[12]";
    static final Pattern TERM_PATTERN = Pattern.compile(TERM_REGEX);
    static final Pattern SCHOOL_YEAR_PATTERN = Pattern.compile("\\d{4}-\\d{4}");

    static final Set<String> GENDERS = Set.of("MALE", "FEMALE", "UNKNOWN");
    static final Set<String> LEVELS = Set.of("SECONDARY_VOCATIONAL", "HIGHER_VOCATIONAL",
            "UNDERGRADUATE", "TRAINING");
    static final Set<String> STUDY_FORMS = Set.of("FULL_TIME", "PART_TIME", "ONLINE");
    static final Set<String> BATCH_CODES = Set.of("SPRING", "FALL", "EARLY", "TRANSFER");

    static final Set<String> PLAN_STATUSES = Set.of("DRAFT", "PUBLISHED", "CLOSED", "ARCHIVED");
    static final Set<String> APPLICATION_STATUSES = Set.of("SUBMITTED", "UNDER_REVIEW", "RETURNED",
            "REVIEW_PASSED", "EXAM_SCHEDULED", "REVIEW_REJECTED", "OFFERED", "CONFIRMED",
            "CHECKED_IN", "WAITLISTED", "CANCELLED");
    static final Set<String> APPLICATION_CHANNELS = Set.of("ONLINE", "ONSITE", "PARTNER", "CRM_LEAD");
    static final Set<String> OFFER_STATUSES = Set.of("ISSUED", "ACCEPTED", "DECLINED", "EXPIRED",
            "REVOKED");
    static final Set<String> ENROLLMENT_STATUSES = Set.of("PENDING", "CHECKED_IN", "DEFERRED",
            "CANCELLED");
    static final Set<String> PAYMENT_SNAPSHOTS = Set.of("UNPAID", "PAID", "REFUND_PENDING",
            "REFUNDED");

    static final Set<String> STUDENT_STATUSES = Set.of("PRE_ENROLLED", "ENROLLED", "SUSPENDED",
            "WITHDRAWN", "GRADUATED", "COMPLETED", "INCOMPLETE");
    static final Set<String> TERMINAL_STUDENT_STATUSES = Set.of("WITHDRAWN", "GRADUATED",
            "COMPLETED", "INCOMPLETE");
    static final Set<String> REGISTRATION_STATUSES = Set.of("UNREGISTERED", "REGISTERED",
            "DEFERRED", "EXEMPT");
    static final Set<String> FEE_STATUSES = Set.of("CLEAR", "PARTIAL", "ARREARS");
    static final Set<String> CHANGE_TYPES = Set.of("MAJOR_TRANSFER", "CLASS_ADJUST", "SUSPEND",
            "RESUME", "WITHDRAW", "EXTEND", "TRANSFER_IN", "TRANSFER_OUT", "STATUS_CORRECT");
    static final Set<String> APPROVAL_STATUSES = Set.of("DRAFT", "PENDING", "APPROVED", "REJECTED",
            "EFFECTIVE", "CANCELLED");
    static final Set<String> WITHDRAW_REASONS = Set.of("PERSONAL", "TRANSFER_OUT", "ACADEMIC",
            "DISCIPLINE", "OTHER");

    static final Set<String> COURSE_TYPES = Set.of("PUBLIC", "REQUIRED", "ELECTIVE", "PRACTICE");
    static final Set<String> ASSESSMENT_TYPES = Set.of("EXAM", "CHECK", "THESIS");
    static final Set<String> TEACHING_PLAN_STATUSES = Set.of("DRAFT", "PENDING", "APPROVED",
            "ACTIVE", "CLOSED");
    static final Set<String> CLASS_TYPES = Set.of("ADMIN", "TEACHING");
    static final Set<String> CLASS_STATUSES = Set.of("DRAFT", "OPEN", "PUBLISHED", "CLOSED");
    static final Set<String> SCHEDULE_STATUSES = Set.of("DRAFT", "PUBLISHED", "ADJUSTED",
            "CANCELLED");
    static final Set<String> CONFLICT_STATUSES = Set.of("NONE", "DETECTED", "RESOLVED",
            "SKIPPED_EAM_UNAVAILABLE");
    static final Set<String> WEEK_PATTERNS = Set.of("ALL", "ODD", "EVEN", "CUSTOM");
    static final Set<String> EXAM_TYPES = Set.of("MIDTERM", "FINAL", "MAKEUP", "RETAKE");
    static final Set<String> ADMISSION_EXAM_TYPES = Set.of("WRITTEN", "INTERVIEW", "PRACTICAL");
    static final Set<String> EXAM_STATUSES = Set.of("PLANNED", "PUBLISHED", "FINISHED", "CANCELLED");

    static final Set<String> FEE_TYPES = Set.of("TUITION", "ACCOMMODATION", "MISC", "BOOK", "EXAM",
            "OTHER");
    static final Set<String> BILL_TYPES = Set.of("TERM", "ONE_TIME", "SUPPLEMENT");
    static final Set<String> BILL_STATUSES = Set.of("DRAFT", "ISSUED", "PARTIALLY_PAID", "PAID",
            "OVERDUE", "REFUNDING", "PARTIALLY_REFUNDED", "REFUNDED", "CANCELLED");
    static final Set<String> BILL_PAYMENT_STATUSES = Set.of("UNPAID", "PARTIALLY_PAID", "PAID",
            "OVERDUE", "REFUND_PENDING", "PARTIALLY_REFUNDED", "REFUNDED");
    static final Set<String> PAYMENT_CHANNELS = Set.of("CASH", "POS", "BANK_TRANSFER", "AGGREGATE",
            "BATCH_DEDUCT", "OTHER");
    static final Set<String> PAYMENT_STATUSES = Set.of("PENDING", "SUCCESS", "FAILED", "CLOSED",
            "REVERSED");
    static final Set<String> RECEIPT_STATUSES = Set.of("NONE", "ISSUED", "MANUAL", "RED_FLUSHED",
            "RED_FLUSH_FAILED");
    static final Set<String> REFUND_TYPES = Set.of("WITHDRAW", "SUSPEND", "TRANSFER", "COURSE_DROP",
            "OVERPAY", "SCHOOL_FAULT", "OTHER");
    static final Set<String> CALC_MODES = Set.of("BY_COURSE_HOURS", "BY_TERM_RATIO", "FULL", "CUSTOM");
    static final Set<String> REFUND_STATUSES = Set.of("DRAFT", "PENDING_APPROVAL", "APPROVED", "PAID",
            "FAILED", "REJECTED", "CANCELLED");
    static final Set<String> REDUCTION_TYPES = Set.of("SCHOLARSHIP", "GRANT", "EXEMPTION", "DEFER");
    static final Set<String> REDUCTION_STATUSES = Set.of("DRAFT", "PENDING_APPROVAL", "APPROVED",
            "APPLIED", "DEFERRED", "REJECTED");
    static final Set<String> INVOICE_TYPES = Set.of("FINANCIAL_RECEIPT", "VAT_INVOICE", "NONE");
    static final Set<String> INVOICE_ACTIONS = Set.of("NONE", "RED_FLUSH", "MANUAL");

    /** 全校/全校区数据范围角色：校区校验直接放行。 */
    private static final Set<String> ALL_CAMPUS_ROLES = Set.of("TENANT_ADMIN", "PLATFORM_ADMIN",
            "FINANCE_MANAGER", "FINANCE_VIEWER", "EDU_ADMISSION_MANAGER", "EDU_ACADEMIC_MANAGER");

    private EduSupport() {
    }

    /**
     * 校验并返回相关数据。
     * @return 处理结果
     */
    public static String requireTenant() {
        String tenantId = TenantContext.tenantId();
        if (tenantId == null || tenantId.isBlank()) {
            throw new IllegalStateException("tenant context missing");
        }
        return tenantId;
    }

    public static String operatorId() {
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

    static BigDecimal amount(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(4, RoundingMode.HALF_UP);
    }

    static BigDecimal nonNegative(BigDecimal value, String field) {
        BigDecimal resolved = amount(value);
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

    static LocalDate requireDate(String value, String field) {
        return requireDate(value, field, field);
    }

    /** 带中文标签的必填日期校验：提示语同时给出可读字段名与契约字段名。 */
    static LocalDate requireDate(String value, String field, String label) {
        LocalDate parsed = date(value, field, null);
        if (parsed == null) {
            throw ApiException.badRequest(label + "不能为空（字段 " + field + "）");
        }
        return parsed;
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

    static Instant requireInstant(String value, String field) {
        Instant parsed = instant(value, field, null);
        if (parsed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        return parsed;
    }

    static int intValue(Integer value, int fallback, String field, int min, int max) {
        int resolved = value == null ? fallback : value;
        if (resolved < min || resolved > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return resolved;
    }

    static String term(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        if (!TERM_PATTERN.matcher(trimmed).matches()) {
            throw ApiException.badRequest(field + " 必须为 {yyyy}-{yyyy}-{1|2}：" + value);
        }
        return trimmed;
    }

    static String schoolYear(String value, String field) {
        String trimmed = trimToNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(field + "不能为空");
        }
        if (!SCHOOL_YEAR_PATTERN.matcher(trimmed).matches()) {
            throw ApiException.badRequest(field + " 必须为 {yyyy}-{yyyy}：" + value);
        }
        String[] parts = trimmed.split("-");
        if (Integer.parseInt(parts[1]) != Integer.parseInt(parts[0]) + 1) {
            throw ApiException.badRequest(field + " 学年必须连续：" + value);
        }
        return trimmed;
    }

    public static String schoolYearOfTerm(String term) {
        String[] parts = term.split("-");
        return parts[0] + "-" + parts[1];
    }

    /** 业务日期归属学期：8 月-次年 1 月为第 1 学期，2-7 月为第 2 学期。 */
    public static String termOf(LocalDate date) {
        int year = date.getYear();
        int month = date.getMonthValue();
        if (month >= 8) {
            return year + "-" + (year + 1) + "-1";
        }
        if (month == 1) {
            return (year - 1) + "-" + year + "-1";
        }
        return (year - 1) + "-" + year + "-2";
    }

    static LocalDate termStartDate(String term) {
        String[] parts = term.split("-");
        int startYear = Integer.parseInt(parts[0]);
        boolean first = "1".equals(parts[2]);
        return LocalDate.of(first ? startYear : startYear + 1, first ? 8 : 2, 1);
    }

    static int page(String value) {
        int page = parseInt(value, 1, "page");
        if (page < 1) {
            throw ApiException.badRequest("page 必须大于等于 1");
        }
        return page;
    }

    static int size(String value, int defaultSize) {
        int size = parseInt(value, defaultSize, "size");
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("size 取值范围为 1-100");
        }
        return size;
    }

    static int size(String value) {
        return size(value, 20);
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

    public static String iso(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toInstant().toString();
    }

    public static String isoDate(LocalDate date) {
        return date == null ? null : date.toString();
    }

    static LocalDate today() {
        return LocalDate.now(ZONE);
    }

    /** 周次集合展开：ALL/ODD/EVEN/CUSTOM 统一成显式周次，避免 ODD 与 EVEN 误报冲突。 */
    static List<Integer> expandWeeks(Integer weekStart, Integer weekEnd, String pattern,
                                    List<Integer> weeks) {
        int start = weekStart == null ? 1 : weekStart;
        int end = weekEnd == null ? 25 : weekEnd;
        if (start > end) {
            throw ApiException.badRequest("weekStart 不能大于 weekEnd");
        }
        String resolved = pattern == null ? "ALL" : pattern.toUpperCase();
        List<Integer> result = new ArrayList<>();
        if ("CUSTOM".equals(resolved)) {
            if (weeks == null || weeks.isEmpty()) {
                throw ApiException.badRequest("weekPattern=CUSTOM 时必须提供 weeks");
            }
            for (Integer week : weeks) {
                if (week == null || week < start || week > end) {
                    throw ApiException.badRequest("weeks 必须落在 weekStart-weekEnd 内");
                }
                if (!result.contains(week)) {
                    result.add(week);
                }
            }
            result.sort(Integer::compareTo);
            return result;
        }
        for (int week = start; week <= end; week++) {
            if ("ODD".equals(resolved) && week % 2 == 0) {
                continue;
            }
            if ("EVEN".equals(resolved) && week % 2 == 1) {
                continue;
            }
            result.add(week);
        }
        return result;
    }

    static String weekSetText(List<Integer> weeks) {
        return weeks == null ? "" : String.join(",", weeks.stream().map(String::valueOf).toList());
    }

    static List<Integer> parseWeekSet(String text) {
        List<Integer> result = new ArrayList<>();
        String trimmed = trimToNull(text);
        if (trimmed == null) {
            return result;
        }
        for (String part : trimmed.split(",")) {
            try {
                result.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // 脏数据跳过，不阻断查询
            }
        }
        return result;
    }

    static String jsonList(List<String> values) {
        if (values == null || values.isEmpty()) {
            return "[]";
        }
        StringBuilder builder = new StringBuilder("[");
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                builder.append(',');
            }
            builder.append('"').append(values.get(i).replace("\"", "\\\"")).append('"');
        }
        return builder.append(']').toString();
    }

    /**
     * 处理相关数据。
     *
     * @param headerValue headerValue 入参
     * @return 处理结果
     */
    public static String idempotencyKey(String headerValue) {
        String trimmed = trimToNull(headerValue);
        if (trimmed == null) {
            throw ApiException.badRequest("缺少 Idempotency-Key 幂等键");
        }
        if (trimmed.length() > 120) {
            throw ApiException.badRequest("Idempotency-Key 长度不能超过 120");
        }
        return trimmed;
    }

    /**
     * 校区数据范围（PLT-V02 退化实现）：非全校角色必须携带 X-FL-Campus/X-FL-Campuses，
     * 且目标校区在范围内；越权一律 403 且不泄露资源是否存在。
     */
    static void assertCampus(String campusId, String forbiddenCode) {
        if (campusId == null || campusId.isBlank()) {
            return;
        }
        if (TenantContext.roles().stream().anyMatch(ALL_CAMPUS_ROLES::contains)) {
            return;
        }
        if (!allowedCampuses().contains(campusId)) {
            throw new ApiException(forbiddenCode, "无权访问该校区数据", HttpStatus.FORBIDDEN);
        }
    }

    /** 列表查询的校区下推：非全校角色限定到请求声明的校区集合。 */
    static boolean campusScopeAll() {
        return TenantContext.roles().stream().anyMatch(ALL_CAMPUS_ROLES::contains);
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
                Arrays.stream(multiple.split(",")).map(String::trim)
                        .filter(s -> !s.isEmpty()).forEach(campuses::add);
            }
        }
        return campuses;
    }

    static boolean hasPermission(String permission) {
        return TenantContext.hasPermission(permission);
    }

    static String maskIdNo(String idNo) {
        if (idNo == null || idNo.length() < 7) {
            return idNo == null ? null : "****";
        }
        return idNo.substring(0, 4) + "*".repeat(idNo.length() - 8) + idNo.substring(idNo.length() - 4);
    }

    static Map<String, Object> page(List<Map<String, Object>> items, int total, int page, int size) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("items", items);
        result.put("total", total);
        result.put("page", page);
        result.put("size", size);
        result.put("pages", size <= 0 ? 0 : (total + size - 1) / size);
        return result;
    }

    static String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone == null ? null : "****";
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    static String maskName(String name) {
        if (name == null || name.isEmpty()) {
            return name;
        }
        return name.charAt(0) + "*";
    }

    private static HttpServletRequest currentRequest() {
        if (RequestContextHolder.getRequestAttributes()
                instanceof ServletRequestAttributes attributes) {
            return attributes.getRequest();
        }
        return null;
    }
}

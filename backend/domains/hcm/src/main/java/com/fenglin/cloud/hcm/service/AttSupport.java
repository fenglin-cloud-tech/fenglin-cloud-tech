package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;

import org.springframework.http.HttpStatus;

import com.fenglin.cloud.common.api.ApiException;
import com.fenglin.cloud.common.tenant.TenantContext;
import com.fenglin.cloud.hcm.dao.HcmRepository;

/**
 * 考勤与排班通用解析与数据范围校验：员工本人、经理本团队、HR 管理员三级范围。
 */
final class AttSupport {

    static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private AttSupport() {
    }

    static String requireTenant() {
        return HcmSupport.requireTenant();
    }

    static Optional<HcmRepository.EmployeeRow> currentEmployee(HcmRepository repository,
                                                               String tenantId) {
        return repository.findEmployeeByIamUser(tenantId, TenantContext.userId());
    }

    static HcmRepository.EmployeeRow requireEmployee(HcmRepository repository, String tenantId,
                                                     String employeeId) {
        return repository.findEmployee(tenantId, employeeId)
                .orElseThrow(() -> ApiException.notFound("员工不存在：" + employeeId));
    }

    /**
     * 解析目标员工：未指定员工时取当前登录账号绑定的员工；指定时校验数据范围。
     */
    static HcmRepository.EmployeeRow targetEmployee(HcmRepository repository, HcmScope scope,
                                                    String tenantId, String employeeId) {
        String resolved = HcmSupport.trimToNull(employeeId);
        if (resolved == null) {
            return currentEmployee(repository, tenantId)
                    .orElseThrow(() -> ApiException.notFound("当前账号未绑定员工档案，无法操作考勤"));
        }
        HcmRepository.EmployeeRow row = requireEmployee(repository, tenantId, resolved);
        if (!scope.canView(row)) {
            throw ApiException.forbidden("无权访问该员工的考勤数据");
        }
        return row;
    }

    /**
     * 审批、异常处理与排班维护要求具备团队及以上数据范围。
     */
    static void requireTeamScope(HcmScope scope, String action) {
        if (scope.level() == HcmScope.Level.SELF) {
            throw ApiException.forbidden("当前账号无权" + action + "，请联系直属上级或 HR");
        }
    }

    /**
     * 按数据范围与部门过滤返回可见在职员工，供排班、团队看板与月报使用。
     */
    static List<HcmRepository.EmployeeRow> visibleEmployees(HcmRepository repository, HcmScope scope,
                                                            String tenantId, String departmentId) {
        String level = scope.level().name();
        return repository.findEmployees(tenantId, level, scope.departmentPath(), scope.iamUserId(),
                null, departmentId, "EMPLOYED", 500, 0);
    }

    static String requireText(String value, String field) {
        return HcmSupport.requireText(value, field);
    }

    static String textOrNull(String value) {
        return HcmSupport.trimToNull(value);
    }

    static LocalDate parseDate(String value, String field) {
        return HcmSupport.parseDate(value, field);
    }

    static LocalDate parseDate(String value, String field, LocalDate fallback) {
        return HcmSupport.parseDate(value, field, fallback);
    }

    static LocalTime parseTime(String value, String field) {
        String trimmed = requireText(value, field);
        try {
            return LocalTime.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 HH:mm 或 HH:mm:ss 格式：" + value);
        }
    }

    static LocalDateTime parseDateTime(String value, String field, LocalDateTime fallback) {
        String trimmed = textOrNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return LocalDateTime.parse(trimmed.replace(' ', 'T'));
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-ddTHH:mm:ss 格式：" + value);
        }
    }

    static YearMonth parseMonth(String value, String field, YearMonth fallback) {
        String trimmed = textOrNull(value);
        if (trimmed == null) {
            return fallback;
        }
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 格式：" + value);
        }
    }

    static int intValue(Integer value, int fallback, String field, int min, int max) {
        int resolved = value == null ? fallback : value;
        if (resolved < min || resolved > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return resolved;
    }

    static BigDecimal decimal(BigDecimal value, BigDecimal fallback) {
        BigDecimal resolved = value == null ? fallback : value;
        return resolved.setScale(2, RoundingMode.HALF_UP);
    }

    static String time(LocalTime value) {
        return value == null ? null : (value.getSecond() == 0 && value.getNano() == 0
                ? String.format("%02d:%02d", value.getHour(), value.getMinute())
                : value.toString());
    }

    public static String iso(LocalDateTime value) {
        return value == null ? null : value.withNano(0).toString();
    }

    public static String iso(Instant value) {
        return value == null ? null : value.toString();
    }

    static String currentActor() {
        return HcmSupport.operator();
    }

    static ApiException conflict(String message) {
        return new ApiException("FL100409", message, HttpStatus.CONFLICT);
    }

    static ApiException unprocessable(String message) {
        return ApiException.unprocessable(message);
    }
}

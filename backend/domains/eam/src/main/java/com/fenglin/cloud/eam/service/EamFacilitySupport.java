package com.fenglin.cloud.eam.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 设施与空间通用校验与展示工具：日期时间/时间点解析、文本长度、金额精度与枚举标签。
 * 租户、操作人等基础能力复用 {@link EamSupport}。
 */
final class EamFacilitySupport {

    private EamFacilitySupport() {
    }

    static LocalDate dateOrNull(String value, String field) {
        String trimmed = EamSupport.trimToNull(value);
        if (trimmed == null) {
            return null;
        }
        try {
            return LocalDate.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-dd 格式：" + value);
        }
    }

    static YearMonth period(String value, String field) {
        String trimmed = EamSupport.requireText(value, field);
        try {
            return YearMonth.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM 格式：" + value);
        }
    }

    static LocalTime time(String value, String field) {
        String trimmed = EamSupport.requireText(value, field);
        try {
            return LocalTime.parse(trimmed);
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 HH:mm 或 HH:mm:ss 格式：" + value);
        }
    }

    static LocalTime timeOrNull(String value, String field) {
        String trimmed = EamSupport.trimToNull(value);
        return trimmed == null ? null : time(trimmed, field);
    }

    static LocalDateTime dateTime(String value, String field) {
        String trimmed = EamSupport.requireText(value, field);
        try {
            return LocalDateTime.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            // 继续尝试带时区偏移的 ISO-8601 写法
        }
        try {
            return OffsetDateTime.parse(trimmed).toLocalDateTime();
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 ISO-8601 日期时间：" + value);
        }
    }

    static String optionalText(String value, int maxLength, String field) {
        String trimmed = EamSupport.trimToNull(value);
        if (trimmed != null && trimmed.length() > maxLength) {
            throw ApiException.badRequest(field + " 长度不能超过 " + maxLength + " 个字符");
        }
        return trimmed;
    }

    static BigDecimal decimal(BigDecimal value, int scale) {
        return value == null ? EamSupport.ZERO : value.setScale(scale, RoundingMode.HALF_UP);
    }

    static BigDecimal ratio(int part, int total) {
        if (total <= 0) {
            return EamSupport.ZERO;
        }
        return BigDecimal.valueOf(part).divide(BigDecimal.valueOf(total), 4, RoundingMode.HALF_UP);
    }

    static String timeText(LocalTime value) {
        return value == null ? null : value.toString();
    }

    static String dateText(LocalDate value) {
        return value == null ? null : value.toString();
    }

    static String dateTimeText(Timestamp value) {
        return value == null ? null : value.toLocalDateTime().toString();
    }

    static String roomTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "OFFICE" -> "办公区";
            case "MEETING" -> "会议区";
            case "PANTRY" -> "茶水间";
            case "SERVER" -> "机房";
            case "STORAGE" -> "库房";
            default -> type;
        };
    }

    static String seatTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "FIXED" -> "固定工位";
            case "FLEX" -> "弹性工位";
            case "HOT_DESK" -> "热桌工位";
            default -> type;
        };
    }

    static String seatStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "VACANT" -> "空置";
            case "OCCUPIED" -> "在用";
            case "RESERVED" -> "预留";
            case "MAINTENANCE" -> "维护中";
            default -> status;
        };
    }

    static String bookingStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "BOOKED" -> "已预约";
            case "CANCELLED" -> "已取消";
            case "FINISHED" -> "已结束";
            default -> status;
        };
    }

    static String visitorStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "PENDING" -> "待登记";
            case "REGISTERED" -> "已登记";
            case "CHECKED_IN" -> "已放行";
            case "CHECKED_OUT" -> "已离场";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String accessResultLabel(String result) {
        return switch (result == null ? "" : result) {
            case "ALLOWED" -> "放行";
            case "DENIED" -> "拒绝";
            default -> result;
        };
    }

    static String accessDirectionLabel(String direction) {
        return switch (direction == null ? "" : direction) {
            case "IN" -> "进入";
            case "OUT" -> "离开";
            default -> direction;
        };
    }

    static String energyTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "ELECTRICITY" -> "电";
            case "WATER" -> "水";
            case "GAS" -> "燃气";
            default -> type;
        };
    }

    static String allocationBasisLabel(String basis) {
        return switch (basis == null ? "" : basis) {
            case "AREA" -> "按面积分摊";
            case "HEADCOUNT" -> "按在岗人数分摊";
            default -> basis;
        };
    }

    static String workOrderTypeLabel(String type) {
        return switch (type == null ? "" : type) {
            case "REPAIR" -> "报修";
            case "CLEANING" -> "保洁";
            case "SECURITY" -> "安保";
            default -> type;
        };
    }

    static String workOrderStatusLabel(String status) {
        return switch (status == null ? "" : status) {
            case "SUBMITTED" -> "待受理";
            case "ACCEPTED" -> "已受理";
            case "IN_PROGRESS" -> "处理中";
            case "COMPLETED" -> "已完工";
            case "CLOSED" -> "已闭环";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    static String priorityLabel(String priority) {
        return switch (priority == null ? "" : priority) {
            case "LOW" -> "低";
            case "NORMAL" -> "普通";
            case "HIGH" -> "高";
            case "URGENT" -> "紧急";
            default -> priority;
        };
    }
}

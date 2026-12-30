package com.fenglin.cloud.hcm.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

/**
 * 打卡判定规则：结合班次上下班时间、休息、弹性与迟到/早退宽限计算迟到与早退分钟数。
 * 纯函数实现，便于单元测试；跨天班次按 24 小时顺延处理。
 */
final class AttClockRules {

    static final String NORMAL = "NORMAL";
    static final String LATE = "LATE";
    static final String EARLY_LEAVE = "EARLY_LEAVE";

    private AttClockRules() {
    }

    record DayEvaluation(int lateMinutes, int earlyMinutes, String inStatus, String outStatus) {
    }

    static DayEvaluation evaluate(LocalTime shiftStart, LocalTime shiftEnd, int flexMinutes,
                                  int lateGraceMinutes, int earlyGraceMinutes,
                                  LocalDate workDate, LocalDateTime clockIn,
                                  LocalDateTime clockOut) {
        int startMinute = minuteOfDay(shiftStart);
        int endMinute = minuteOfDay(shiftEnd);
        if (endMinute <= startMinute) {
            endMinute += 24 * 60;
        }
        int arrive = clockIn == null ? -1 : minutesFrom(workDate, clockIn);
        int leave = clockOut == null ? -1 : minutesFrom(workDate, clockOut);

        int flex = Math.max(flexMinutes, 0);
        int lateGrace = Math.max(lateGraceMinutes, 0);
        int earlyGrace = Math.max(earlyGraceMinutes, 0);

        int lateMinutes = 0;
        int flexUsed = 0;
        if (arrive >= 0) {
            flexUsed = Math.min(Math.max(arrive - startMinute, 0), flex);
            int allowedArrive = startMinute + flex + lateGrace;
            lateMinutes = Math.max(0, arrive - allowedArrive);
        }
        int earlyMinutes = 0;
        if (leave >= 0) {
            int requiredEnd = endMinute + flexUsed;
            int allowedLeave = requiredEnd - earlyGrace;
            earlyMinutes = Math.max(0, allowedLeave - leave);
        }
        return new DayEvaluation(lateMinutes, earlyMinutes,
                lateMinutes > 0 ? LATE : NORMAL, earlyMinutes > 0 ? EARLY_LEAVE : NORMAL);
    }

    /**
     * 请假天数按自然日起止区间内的周一至周五计算，半天假请显式拆分为两张申请。
     */
    static BigDecimal businessDays(LocalDate start, LocalDate end) {
        if (start == null || end == null || end.isBefore(start)) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        int count = 0;
        LocalDate cursor = start;
        while (!cursor.isAfter(end)) {
            DayOfWeek dayOfWeek = cursor.getDayOfWeek();
            if (dayOfWeek != DayOfWeek.SATURDAY && dayOfWeek != DayOfWeek.SUNDAY) {
                count++;
            }
            cursor = cursor.plusDays(1);
        }
        return BigDecimal.valueOf(count).setScale(2, RoundingMode.HALF_UP);
    }

    static BigDecimal overlapBusinessDays(LocalDate start, LocalDate end, LocalDate rangeStart,
                                          LocalDate rangeEnd) {
        LocalDate from = start.isAfter(rangeStart) ? start : rangeStart;
        LocalDate to = end.isBefore(rangeEnd) ? end : rangeEnd;
        return businessDays(from, to);
    }

    static double workHours(LocalTime start, LocalTime end, int breakMinutes) {
        int minutes = minuteOfDay(end) - minuteOfDay(start);
        if (minutes <= 0) {
            minutes += 24 * 60;
        }
        return Math.max(0, minutes - Math.max(breakMinutes, 0)) / 60.0;
    }

    private static int minutesFrom(LocalDate workDate, LocalDateTime value) {
        int minutes = minuteOfDay(value.toLocalTime());
        long days = ChronoUnit.DAYS.between(workDate, value.toLocalDate());
        return minutes + (int) days * 24 * 60;
    }

    private static int minuteOfDay(LocalTime time) {
        return time.getHour() * 60 + time.getMinute();
    }
}

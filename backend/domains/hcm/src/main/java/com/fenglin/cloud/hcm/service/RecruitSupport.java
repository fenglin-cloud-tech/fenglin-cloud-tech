package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 招聘与人才状态机与通用校验：需求 DRAFT/OPEN/PAUSED/CLOSED、
 * 候选人 NEW/SCREENING/INTERVIEW/OFFER/HIRED/REJECTED、Offer 审批与接受/拒绝。
 */
public final class RecruitSupport {

    static final Set<String> REQUISITION_STATUSES =
            Set.of("DRAFT", "OPEN", "PAUSED", "CLOSED");
    static final Set<String> CANDIDATE_STAGES =
            Set.of("NEW", "SCREENING", "INTERVIEW", "OFFER", "HIRED", "REJECTED");
    static final Set<String> CANDIDATE_SOURCES =
            Set.of("JOB_BOARD", "REFERRAL", "HEADHUNTER", "CAMPUS", "INTERNAL");
    static final Set<String> INTERVIEW_MODES = Set.of("ONSITE", "VIDEO", "PHONE");
    static final Set<String> OFFER_STATUSES =
            Set.of("PENDING_APPROVAL", "APPROVED", "REJECTED", "ACCEPTED", "DECLINED");

    /**
     * 招聘需求状态流转：草稿可开放或关闭，开放可暂停或关闭，暂停可恢复或关闭，关闭为终态。
     */
    private static final Map<String, Set<String>> REQUISITION_TRANSITIONS = Map.of(
            "DRAFT", Set.of("OPEN", "CLOSED"),
            "OPEN", Set.of("PAUSED", "CLOSED"),
            "PAUSED", Set.of("OPEN", "CLOSED"),
            "CLOSED", Set.of());

    /**
     * 候选人阶段流转：逐级推进，任一进行中阶段可淘汰；转员工仅允许从 OFFER 通过入职接口完成。
     */
    private static final Map<String, Set<String>> CANDIDATE_TRANSITIONS = Map.of(
            "NEW", Set.of("SCREENING", "REJECTED"),
            "SCREENING", Set.of("INTERVIEW", "REJECTED"),
            "INTERVIEW", Set.of("OFFER", "REJECTED"),
            "OFFER", Set.of("REJECTED"),
            "HIRED", Set.of(),
            "REJECTED", Set.of());

    private RecruitSupport() {
    }

    static void checkRequisitionTransition(String from, String to) {
        if (!REQUISITION_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw HcmSupport.conflict("招聘需求状态不允许从 " + from + " 变更为 " + to);
        }
    }

    static void checkCandidateTransition(String from, String to) {
        if (!CANDIDATE_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            if ("HIRED".equals(to)) {
                throw HcmSupport.conflict("候选人转员工请通过入职接口办理，不能直接流转为 HIRED");
            }
            throw HcmSupport.conflict("候选人阶段不允许从 " + from + " 变更为 " + to);
        }
    }

    /**
     * Offer 状态机：待审批 → 通过/驳回；已通过 → 接受/拒绝；其余为终态。
     */
    static void checkOfferTransition(String from, String to) {
        boolean allowed = switch (from) {
            case "PENDING_APPROVAL" -> "APPROVED".equals(to) || "REJECTED".equals(to);
            case "APPROVED" -> "ACCEPTED".equals(to) || "DECLINED".equals(to);
            default -> false;
        };
        if (!allowed) {
            throw HcmSupport.conflict("Offer 状态不允许从 " + from + " 变更为 " + to);
        }
    }

    static String requireEnum(String value, Set<String> allowed, String field, String fallback) {
        return HcmSupport.requireEnum(value, allowed, field, fallback);
    }

    static LocalDateTime parseDateTime(String value, String field) {
        String trimmed = HcmSupport.requireText(value, field);
        try {
            return LocalDateTime.parse(trimmed.replace(' ', 'T'));
        } catch (DateTimeParseException ex) {
            throw ApiException.badRequest(field + " 必须为 yyyy-MM-ddTHH:mm:ss 格式：" + value);
        }
    }

    static LocalDate parseDate(String value, String field, LocalDate fallback) {
        return HcmSupport.parseDate(value, field, fallback);
    }

    static String textOrNull(String value) {
        return HcmSupport.trimToNull(value);
    }

    public static String iso(LocalDateTime value) {
        return value == null ? null : value.toString();
    }

    public static String iso(Instant value) {
        return value == null ? null : value.toString();
    }

    public static String iso(LocalDate value) {
        return value == null ? null : value.toString();
    }

    static int page(String value) {
        return intValue(value, 1, "page", 1, 10000);
    }

    static int size(String value) {
        return intValue(value, 20, "size", 1, 100);
    }

    static int intValue(String value, int fallback, String field, int min, int max) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        int parsed;
        try {
            parsed = Integer.parseInt(value.trim());
        } catch (NumberFormatException ex) {
            throw ApiException.badRequest(field + " 必须为整数：" + value);
        }
        if (parsed < min || parsed > max) {
            throw ApiException.badRequest(field + " 取值范围为 " + min + "-" + max);
        }
        return parsed;
    }
}

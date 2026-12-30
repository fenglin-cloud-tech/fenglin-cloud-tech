package com.fenglin.cloud.hcm.service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.Map;
import java.util.Set;

import com.fenglin.cloud.common.api.ApiException;

/**
 * 培训与学习状态机与通用校验：课程发布/归档、计划审批、班次排课、报名审批、
 * 考试发布与证书有效期规则。
 */
public final class TrainingSupport {

    static final Set<String> COURSE_CATEGORIES =
            Set.of("COMPLIANCE", "ONBOARDING", "TECHNICAL", "LEADERSHIP", "GENERAL");
    static final Set<String> DELIVERY_MODES = Set.of("ONSITE", "ONLINE", "BLENDED", "SELF_PACED");
    static final Set<String> PROVIDERS = Set.of("INTERNAL", "EXTERNAL");
    static final Set<String> COURSE_STATUSES = Set.of("DRAFT", "PUBLISHED", "ARCHIVED");
    static final Set<String> MATERIAL_TYPES = Set.of("SLIDE", "VIDEO", "DOC", "LINK");
    static final Set<String> INSTRUCTOR_TYPES = Set.of("INTERNAL", "EXTERNAL");
    static final Set<String> INSTRUCTOR_STATUSES = Set.of("ACTIVE", "INACTIVE");
    static final Set<String> PLAN_STATUSES =
            Set.of("DRAFT", "SUBMITTED", "APPROVED", "REJECTED", "CLOSED");
    static final Set<String> SESSION_STATUSES =
            Set.of("DRAFT", "OPEN", "ONGOING", "COMPLETED", "CANCELLED");
    static final Set<String> ENROLLMENT_STATUSES =
            Set.of("PENDING", "APPROVED", "REJECTED", "CANCELLED", "COMPLETED");
    static final Set<String> ENROLLMENT_SOURCES = Set.of("SELF", "ASSIGNED");
    static final Set<String> ATTENDANCE_STATUSES = Set.of("PRESENT", "LATE", "ABSENT", "LEAVE");
    static final Set<String> QUESTION_TYPES = Set.of("SINGLE", "MULTIPLE", "TRUE_FALSE");
    static final Set<String> DIFFICULTIES = Set.of("EASY", "MEDIUM", "HARD");
    static final Set<String> EXAM_TYPES = Set.of("QUIZ", "EXAM");
    static final Set<String> EXAM_STATUSES = Set.of("DRAFT", "PUBLISHED", "CLOSED");
    static final Set<String> CERTIFICATE_STATUSES = Set.of("ISSUED", "EXPIRED", "REVOKED");
    static final Set<String> COMPLETION_STATUSES = Set.of("COMPLETED", "INCOMPLETE", "ABSENT");
    static final Set<String> COMPLIANCE_TARGETS = Set.of("ALL", "DEPARTMENT");

    private static final Map<String, Set<String>> COURSE_TRANSITIONS = Map.of(
            "DRAFT", Set.of("PUBLISHED"),
            "PUBLISHED", Set.of("ARCHIVED"),
            "ARCHIVED", Set.of());

    private static final Map<String, Set<String>> PLAN_TRANSITIONS = Map.of(
            "DRAFT", Set.of("SUBMITTED"),
            "SUBMITTED", Set.of("APPROVED", "REJECTED"),
            "REJECTED", Set.of("SUBMITTED"),
            "APPROVED", Set.of("CLOSED"),
            "CLOSED", Set.of());

    private static final Map<String, Set<String>> SESSION_TRANSITIONS = Map.of(
            "DRAFT", Set.of("OPEN", "CANCELLED"),
            "OPEN", Set.of("ONGOING", "CANCELLED"),
            "ONGOING", Set.of("COMPLETED", "CANCELLED"),
            "COMPLETED", Set.of(),
            "CANCELLED", Set.of());

    private static final Map<String, Set<String>> ENROLLMENT_TRANSITIONS = Map.of(
            "PENDING", Set.of("APPROVED", "REJECTED", "CANCELLED"),
            "APPROVED", Set.of("COMPLETED", "CANCELLED"),
            "REJECTED", Set.of(),
            "CANCELLED", Set.of(),
            "COMPLETED", Set.of());

    private static final Map<String, Set<String>> EXAM_TRANSITIONS = Map.of(
            "DRAFT", Set.of("PUBLISHED"),
            "PUBLISHED", Set.of("CLOSED"),
            "CLOSED", Set.of());

    private TrainingSupport() {
    }

    static void checkCourseTransition(String from, String to) {
        requireTransition(COURSE_TRANSITIONS, from, to, "课程");
    }

    static void checkPlanTransition(String from, String to) {
        requireTransition(PLAN_TRANSITIONS, from, to, "培训计划");
    }

    static void checkSessionTransition(String from, String to) {
        requireTransition(SESSION_TRANSITIONS, from, to, "培训班次");
    }

    static void checkEnrollmentTransition(String from, String to) {
        requireTransition(ENROLLMENT_TRANSITIONS, from, to, "报名");
    }

    static void checkExamTransition(String from, String to) {
        requireTransition(EXAM_TRANSITIONS, from, to, "考试");
    }

    private static void requireTransition(Map<String, Set<String>> transitions, String from,
                                          String to, String label) {
        if (!transitions.getOrDefault(from, Set.of()).contains(to)) {
            throw HcmSupport.conflict(label + "状态不允许从 " + from + " 变更为 " + to);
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

    static LocalDateTime parseDateTime(String value, String field, LocalDateTime fallback) {
        String trimmed = HcmSupport.trimToNull(value);
        return trimmed == null ? fallback : parseDateTime(trimmed, field);
    }

    static int page(String value) {
        return RecruitSupport.page(value);
    }

    static int size(String value) {
        return RecruitSupport.size(value);
    }

    static int intValue(String value, int fallback, String field, int min, int max) {
        return RecruitSupport.intValue(value, fallback, field, min, max);
    }

    public static String iso(LocalDateTime value) {
        return value == null ? null : value.toString();
    }

    public static String iso(Instant value) {
        return value == null ? null : value.toString();
    }
}

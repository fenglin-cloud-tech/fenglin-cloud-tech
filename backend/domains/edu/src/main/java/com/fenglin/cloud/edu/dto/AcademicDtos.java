package com.fenglin.cloud.edu.dto;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 教务排课与考务（EDU-V01）请求体。
 */
public final class AcademicDtos {

    private AcademicDtos() {
    }

    /**
     * CourseRequest 类型。
     */
    public record CourseRequest(@NotBlank String courseCode, @NotBlank String name, BigDecimal credits,
                                Integer totalHours,
                                Integer theoryHours, Integer practiceHours, String courseType,
                                String assessmentType, @NotBlank String departmentId, Boolean isActive,
                                String remark, Integer version) {
    }

    /**
     * TeachingPlanRequest 类型。
     */
    public record TeachingPlanRequest(String term, @NotBlank String courseId, @NotBlank String departmentId,
                                      @NotBlank String majorCode, @NotBlank String grade, BigDecimal credits,
                                      Integer totalHours, BigDecimal weeklyHours, Integer startWeek, Integer endWeek,
                                      String weekPattern, String assessmentType, String teacherId) {
    }

    /**
     * ApproveRequest 类型。
     */
    public record ApproveRequest(String decision, String comment) {
    }

    /**
     * ClassRequest 类型。
     */
    public record ClassRequest(String classType, String classNo, @NotBlank String className, String term,
                               String courseId, String teachingPlanId, String teacherId,
                               @NotBlank String campusId, @NotBlank String departmentId, String majorCode, String grade,
                               Integer capacity, String headTeacherId) {
    }

    /**
     * ClassUpdateRequest 类型。
     */
    public record ClassUpdateRequest(@NotBlank String teacherId, Integer capacity, String headTeacherId,
                                     String status, Integer version) {
    }

    /**
     * ClassMemberRequest 类型。
     */
    public record ClassMemberRequest(String action, List<String> studentIds) {
    }

    /**
     * ScheduleRequest 类型。
     */
    public record ScheduleRequest(String term, @NotBlank String classId, @NotBlank String teacherId, String roomId,
                                  String roomText, Integer roomCapacity, Integer weekday,
                                  Integer periodStart, Integer periodEnd, Integer weekStart,
                                  Integer weekEnd, String weekPattern, List<Integer> weeks) {
    }

    /**
     * ConflictCheckRequest 类型。
     */
    public record ConflictCheckRequest(String term, @NotBlank String classId, @NotBlank String teacherId, String roomId,
                                       String roomText, Integer roomCapacity, String excludeScheduleId,
                                       Integer weekday, Integer periodStart, Integer periodEnd,
                                       Integer weekStart, Integer weekEnd, String weekPattern,
                                       List<Integer> weeks) {
    }

    /**
     * ScheduleBatchRequest 类型。
     */
    public record ScheduleBatchRequest(String term, Boolean dryRun, List<ScheduleRequest> items) {
    }

    /**
     * ScheduleAdjustRequest 类型。
     */
    public record ScheduleAdjustRequest(Integer weekday, Integer periodStart, Integer periodEnd,
                                        Integer weekStart, Integer weekEnd, String weekPattern,
                                        String roomId, String roomText, Integer roomCapacity,
                                        String reason) {
    }

    /**
     * ScheduleSubstituteRequest 类型。
     */
    public record ScheduleSubstituteRequest(@NotBlank String teacherId, @NotBlank String reason) {
    }

    /**
     * SchedulePublishRequest 类型。
     */
    public record SchedulePublishRequest(String term, List<String> classIds, String campusId,
                                         Boolean force) {
    }

    /**
     * ExamRequest 类型。
     */
    public record ExamRequest(String term, @NotBlank String classId, @NotBlank String courseId,
                              @NotBlank String examType,
                              @NotBlank String examDate, @NotBlank String startTime, @NotBlank String endTime,
                              String roomId,
                              @NotBlank String roomText, List<String> invigilatorIds, Integer studentCount) {
    }

    /**
     * CancelRequest 类型。
     */
    public record CancelRequest(@NotBlank String reason) {
    }
}

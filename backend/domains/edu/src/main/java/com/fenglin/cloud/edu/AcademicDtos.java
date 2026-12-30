package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 教务排课与考务（EDU-V01）请求体。
 */
final class AcademicDtos {

    private AcademicDtos() {
    }

    record CourseRequest(@NotBlank String courseCode, @NotBlank String name, BigDecimal credits, Integer totalHours,
                         Integer theoryHours, Integer practiceHours, String courseType,
                         String assessmentType, @NotBlank String departmentId, Boolean isActive,
                         String remark, Integer version) {
    }

    record TeachingPlanRequest(String term, @NotBlank String courseId, @NotBlank String departmentId,
                               @NotBlank String majorCode, @NotBlank String grade, BigDecimal credits,
                               Integer totalHours, BigDecimal weeklyHours, Integer startWeek, Integer endWeek,
                               String weekPattern, String assessmentType, String teacherId) {
    }

    record ApproveRequest(String decision, String comment) {
    }

    record ClassRequest(String classType, String classNo, @NotBlank String className, String term,
                        @NotBlank String courseId, @NotBlank String teachingPlanId, String teacherId,
                        @NotBlank String campusId, @NotBlank String departmentId, String majorCode, String grade,
                        Integer capacity, String headTeacherId) {
    }

    record ClassUpdateRequest(@NotBlank String teacherId, Integer capacity, String headTeacherId,
                              String status, Integer version) {
    }

    record ClassMemberRequest(String action, List<String> studentIds) {
    }

    record ScheduleRequest(String term, @NotBlank String classId, @NotBlank String teacherId, String roomId,
                           String roomText, Integer roomCapacity, Integer weekday,
                           Integer periodStart, Integer periodEnd, Integer weekStart,
                           Integer weekEnd, String weekPattern, List<Integer> weeks) {
    }

    record ConflictCheckRequest(String term, @NotBlank String classId, @NotBlank String teacherId, String roomId,
                                String roomText, Integer roomCapacity, String excludeScheduleId,
                                Integer weekday, Integer periodStart, Integer periodEnd,
                                Integer weekStart, Integer weekEnd, String weekPattern,
                                List<Integer> weeks) {
    }

    record ScheduleBatchRequest(String term, Boolean dryRun, List<ScheduleRequest> items) {
    }

    record ScheduleAdjustRequest(Integer weekday, Integer periodStart, Integer periodEnd,
                                 Integer weekStart, Integer weekEnd, String weekPattern,
                                 String roomId, String roomText, Integer roomCapacity,
                                 String reason) {
    }

    record ScheduleSubstituteRequest(@NotBlank String teacherId, @NotBlank String reason) {
    }

    record SchedulePublishRequest(String term, List<String> classIds, String campusId,
                                  Boolean force) {
    }

    record ExamRequest(String term, @NotBlank String classId, @NotBlank String courseId, @NotBlank String examType,
                       @NotBlank String examDate, @NotBlank String startTime, @NotBlank String endTime, String roomId,
                       @NotBlank String roomText, List<String> invigilatorIds, Integer studentCount) {
    }

    record CancelRequest(@NotBlank String reason) {
    }
}

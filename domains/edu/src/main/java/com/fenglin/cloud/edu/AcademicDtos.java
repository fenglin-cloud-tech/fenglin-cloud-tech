package com.fenglin.cloud.edu;

import java.math.BigDecimal;
import java.util.List;

/**
 * 教务排课与考务（EDU-V01）请求体。
 */
final class AcademicDtos {

    private AcademicDtos() {
    }

    record CourseRequest(String courseCode, String name, BigDecimal credits, Integer totalHours,
                         Integer theoryHours, Integer practiceHours, String courseType,
                         String assessmentType, String departmentId, Boolean isActive,
                         String remark, Integer version) {
    }

    record TeachingPlanRequest(String term, String courseId, String departmentId, String majorCode,
                               String grade, BigDecimal credits, Integer totalHours,
                               BigDecimal weeklyHours, Integer startWeek, Integer endWeek,
                               String weekPattern, String assessmentType, String teacherId) {
    }

    record ApproveRequest(String decision, String comment) {
    }

    record ClassRequest(String classType, String classNo, String className, String term,
                        String courseId, String teachingPlanId, String teacherId, String campusId,
                        String departmentId, String majorCode, String grade, Integer capacity,
                        String headTeacherId) {
    }

    record ClassUpdateRequest(String teacherId, Integer capacity, String headTeacherId,
                              String status, Integer version) {
    }

    record ClassMemberRequest(String action, List<String> studentIds) {
    }

    record ScheduleRequest(String term, String classId, String teacherId, String roomId,
                           String roomText, Integer roomCapacity, Integer weekday,
                           Integer periodStart, Integer periodEnd, Integer weekStart,
                           Integer weekEnd, String weekPattern, List<Integer> weeks) {
    }

    record ConflictCheckRequest(String term, String classId, String teacherId, String roomId,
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

    record ScheduleSubstituteRequest(String teacherId, String reason) {
    }

    record SchedulePublishRequest(String term, List<String> classIds, String campusId,
                                  Boolean force) {
    }

    record ExamRequest(String term, String classId, String courseId, String examType,
                       String examDate, String startTime, String endTime, String roomId,
                       String roomText, List<String> invigilatorIds, Integer studentCount) {
    }

    record CancelRequest(String reason) {
    }
}

package com.fenglin.cloud.hcm;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

import com.fenglin.cloud.hcm.HcmDtos.Attachment;
import com.fenglin.cloud.hcm.HcmDtos.Option;

/**
 * 培训与学习接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的 training schema 一一对应。
 */
public final class TrainingDtos {

    private TrainingDtos() {
    }

    // ---------------------------------------------------------------- 课程与课件

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record CourseMaterial(String id, String title, String materialType, String articleId,
                                 Attachment file, Integer durationMinutes, int sortOrder) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Course(String id, String courseNo, String title, String category,
                         String deliveryMode, String provider, BigDecimal creditHours,
                         boolean compliance, String status, String description,
                         String targetAudience, String coverArticleId, String ownerEmployeeId,
                         String ownerName, int materialCount, String createdAt) {
    }

    /**
     * 明细记录，作为人力资源域内部传递的数据载体。
     */
    public record CourseDetail(Course course, List<CourseMaterial> materials) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record CoursePage(List<Course> items, int total, int page, int size) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CourseRequest(@NotBlank String courseNo, @NotBlank String title, @NotBlank String category,
                                @NotBlank String deliveryMode, @NotBlank String provider, BigDecimal creditHours,
                                Boolean compliance, String description, String targetAudience,
                                String coverArticleId, String ownerEmployeeId) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record MaterialRequest(@NotBlank String title, @NotBlank String materialType, String articleId,
                                  Attachment file, Integer durationMinutes, Integer sortOrder) {
    }

    // ---------------------------------------------------------------- 讲师

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Instructor(String id, String instructorNo, String name, String instructorType,
                             String employeeId, String employeeName, String organization,
                             String title, String mobile, String email, String expertise,
                             String status, String createdAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record InstructorRequest(@NotBlank String instructorNo, @NotBlank String name,
                                    @NotBlank String instructorType, String employeeId, String organization,
                                    String title, String mobile, String email, String expertise,
                                    @NotBlank String status) {
    }

    // ---------------------------------------------------------------- 计划与预算

    /**
     * 培训记录，作为人力资源域内部传递的数据载体。
     */
    public record TrainingPlan(String id, String planNo, String name, int year, String periodStart,
                               String periodEnd, String departmentId, String departmentName,
                               String ownerEmployeeId, String ownerName, BigDecimal budgetAmount,
                               BigDecimal usedAmount, String currency, double budgetUsageRate,
                               String status, String approvalComment, String approvedBy,
                               String approvedAt, String createdBy, String createdAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record PlanPage(List<TrainingPlan> items, int total, int page, int size) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record PlanRequest(@NotBlank String planNo, @NotBlank String name, Integer year, String periodStart,
                              String periodEnd, @NotBlank String departmentId, String ownerEmployeeId,
                              BigDecimal budgetAmount, @NotBlank String currency) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record PlanStatusRequest(@NotBlank String status, String comment) {
    }

    // ---------------------------------------------------------------- 班次与排课

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Session(String id, String sessionNo, String planId, String planNo,
                          String courseId, String courseTitle, String instructorId,
                          String instructorName, String title, String startAt, String endAt,
                          String location, String deliveryMode, int capacity, int enrolledCount,
                          BigDecimal costAmount, String status, String scheduleNote,
                          String createdBy, String createdAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record SessionPage(List<Session> items, int total, int page, int size) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record SessionRequest(@NotBlank String sessionNo, @NotBlank String planId, @NotBlank String courseId,
                                 String instructorId, @NotBlank String title, String startAt, String endAt,
                                 String location, @NotBlank String deliveryMode, Integer capacity,
                                 BigDecimal costAmount, String scheduleNote) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record SessionStatusRequest(@NotBlank String status, String note) {
    }

    /**
     * 明细记录，作为人力资源域内部传递的数据载体。
     */
    public record SessionDetail(Session session, List<Enrollment> enrollments,
                                List<Attendance> attendances) {
    }

    // ---------------------------------------------------------------- 报名与审批

    /**
     * 入学记录，作为人力资源域内部传递的数据载体。
     */
    public record Enrollment(String id, String sessionId, String sessionNo, String employeeId,
                             String employeeName, String status, String source,
                             String approvalComment, String approvedBy, String approvedAt,
                             String enrolledAt, String createdAt) {
    }

    /**
     * 入学分页记录，作为人力资源域内部传递的数据载体。
     */
    public record EnrollmentPage(List<Enrollment> items, int total, int page, int size) {
    }

    /**
     * 入学请求体，字段与契约 schema 一一对应。
     */
    public record EnrollmentRequest(@NotBlank String sessionId, @NotBlank String employeeId) {
    }

    /**
     * 入学请求体，字段与契约 schema 一一对应。
     */
    public record EnrollmentApprovalRequest(String comment) {
    }

    // ---------------------------------------------------------------- 签到与学时

    /**
     * 考勤记录，作为人力资源域内部传递的数据载体。
     */
    public record Attendance(String id, String sessionId, String employeeId, String employeeName,
                             String checkInAt, String checkOutAt, String status,
                             BigDecimal earnedHours, String remark) {
    }

    /**
     * 考勤请求体，字段与契约 schema 一一对应。
     */
    public record AttendanceRequest(String employeeId, String checkInAt, String checkOutAt,
                                    @NotBlank String status, BigDecimal earnedHours, String remark) {
    }

    // ---------------------------------------------------------------- 考试与题库

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Question(String id, String courseId, String questionType, String stem,
                           String optionsJson, String answer, int score, String difficulty) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record QuestionRequest(String questionId, @NotBlank String questionType, @NotBlank String stem,
                                  String optionsJson, @NotBlank String answer, Integer score,
                                  @NotBlank String difficulty) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Exam(String id, String courseId, String courseTitle, String sessionId,
                       String title, String examType, int passScore, int durationMinutes,
                       int questionCount, int totalScore, String status, String publishedAt,
                       String createdAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record ExamRequest(@NotBlank String courseId, String sessionId, @NotBlank String title,
                              @NotBlank String examType, Integer passScore, Integer durationMinutes) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ExamAttempt(String id, String examId, String employeeId, String employeeName,
                              int attemptNo, BigDecimal score, boolean passed, String status,
                              String startedAt, String submittedAt) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record AttemptRequest(String employeeId, BigDecimal score, String enrollmentId,
                                 String startedAt) {
    }

    // ---------------------------------------------------------------- 证书

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Certificate(String id, String certificateNo, String employeeId,
                              String employeeName, String courseId, String courseTitle,
                              String sessionId, String attemptId, String title, String issuer,
                              String issuedAt, String expiresOn, String status, int reminderDays,
                              Integer daysToExpire, String lastRemindedAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record CertificatePage(List<Certificate> items, int total, int page, int size) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CertificateRequest(@NotBlank String attemptId, String issuer, String expiresOn,
                                     Integer reminderDays) {
    }

    // ---------------------------------------------------------------- 档案、学时与合规

    /**
     * 培训记录，作为人力资源域内部传递的数据载体。
     */
    public record TrainingRecord(String id, String employeeId, String employeeName,
                                 String courseId, String courseTitle, String sessionId,
                                 String planId, String completionStatus, BigDecimal earnedHours,
                                 BigDecimal finalScore, Boolean passed, String certificateId,
                                 String completedAt) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record RecordPage(List<TrainingRecord> items, int total, int page, int size) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record HourStat(String employeeId, String employeeName, BigDecimal totalHours,
                           int completedCourses, int certificates, int sessions) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record HoursSummary(List<HourStat> items, BigDecimal totalHours, int employeeCount,
                               String from, String to) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ComplianceRow(String id, String name, String courseId, String courseTitle,
                                String targetType, String targetId, String targetName,
                                String requiredBy, int targetCount, int completedCount,
                                double completionRate, String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record ComplianceReport(List<ComplianceRow> items, double overallRate,
                                   int requirementCount) {
    }

    /**
     * 培训元数据记录，作为人力资源域内部传递的数据载体。
     */
    public record TrainingMeta(List<Option> categories, List<Option> deliveryModes,
                               List<Option> providers, List<Option> courseStatuses,
                               List<Option> instructorTypes, List<Option> planStatuses,
                               List<Option> sessionStatuses, List<Option> enrollmentStatuses,
                               List<Option> attendanceStatuses, List<Option> questionTypes,
                               List<Option> examTypes, List<Option> examStatuses,
                               List<Option> completionStatuses, List<Option> certificateStatuses) {
    }
}

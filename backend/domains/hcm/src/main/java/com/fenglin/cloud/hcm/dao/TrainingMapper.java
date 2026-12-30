package com.fenglin.cloud.hcm.dao;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.fenglin.cloud.hcm.dto.HcmDtos.Attachment;
import com.fenglin.cloud.hcm.dto.HcmDtos.Option;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Attendance;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Certificate;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ComplianceRow;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Course;
import com.fenglin.cloud.hcm.dto.TrainingDtos.CourseMaterial;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Enrollment;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Exam;
import com.fenglin.cloud.hcm.dto.TrainingDtos.ExamAttempt;
import com.fenglin.cloud.hcm.dto.TrainingDtos.HourStat;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Instructor;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Question;
import com.fenglin.cloud.hcm.dto.TrainingDtos.Session;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingMeta;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingPlan;
import com.fenglin.cloud.hcm.dto.TrainingDtos.TrainingRecord;
import com.fenglin.cloud.hcm.service.HcmLookup;
import com.fenglin.cloud.hcm.service.TrainingSupport;

/**
 * 培训与学习行记录到接口出参的统一映射，保证 OpenAPI 契约字段稳定。
 */
public final class TrainingMapper {

    private TrainingMapper() {
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Course course(TrainingRepository.CourseRow row, HcmLookup.Snapshot lookup) {
        return new Course(row.id(), row.courseNo(), row.title(), row.category(),
                row.deliveryMode(), row.provider(), row.creditHours(), row.compliance(),
                row.status(), row.description(), row.targetAudience(), row.coverArticleId(),
                row.ownerEmployeeId(), employeeName(row.ownerEmployeeId(), lookup),
                row.materialCount(), TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static CourseMaterial material(TrainingRepository.MaterialRow row) {
        Attachment file = row.fileName() == null ? null : new Attachment(row.fileName(),
                row.contentType(), row.sizeBytes(), row.storageKey());
        return new CourseMaterial(row.id(), row.title(), row.materialType(), row.articleId(), file,
                row.durationMinutes(), row.sortOrder());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Instructor instructor(TrainingRepository.InstructorRow row,
                                 HcmLookup.Snapshot lookup) {
        return new Instructor(row.id(), row.instructorNo(), row.name(), row.instructorType(),
                row.employeeId(), employeeName(row.employeeId(), lookup), row.organization(),
                row.title(), row.mobile(), row.email(), row.expertise(), row.status(),
                TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static TrainingPlan plan(TrainingRepository.PlanRow row, HcmLookup.Snapshot lookup) {
        return new TrainingPlan(row.id(), row.planNo(), row.name(), row.year(),
                HcmMapper.text(row.periodStart()), HcmMapper.text(row.periodEnd()),
                row.departmentId(), row.departmentName(), row.ownerEmployeeId(),
                employeeName(row.ownerEmployeeId(), lookup), row.budgetAmount(), row.usedAmount(),
                row.currency(), usageRate(row.usedAmount(), row.budgetAmount()), row.status(),
                row.approvalComment(), row.approvedBy(), TrainingSupport.iso(row.approvedAt()),
                row.createdBy(), TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Session session(TrainingRepository.SessionRow row) {
        return new Session(row.id(), row.sessionNo(), row.planId(), row.planNo(), row.courseId(),
                row.courseTitle(), row.instructorId(), row.instructorName(), row.title(),
                TrainingSupport.iso(row.startAt()), TrainingSupport.iso(row.endAt()),
                row.location(), row.deliveryMode(), row.capacity(), row.enrolledCount(),
                row.costAmount(), row.status(), row.scheduleNote(), row.createdBy(),
                TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Enrollment enrollment(TrainingRepository.EnrollmentRow row) {
        return new Enrollment(row.id(), row.sessionId(), row.sessionNo(), row.employeeId(),
                row.employeeName(), row.status(), row.source(), row.approvalComment(),
                row.approvedBy(), TrainingSupport.iso(row.approvedAt()),
                TrainingSupport.iso(row.enrolledAt()), TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Attendance attendance(TrainingRepository.AttendanceRow row) {
        return new Attendance(row.id(), row.sessionId(), row.employeeId(), row.employeeName(),
                TrainingSupport.iso(row.checkInAt()), TrainingSupport.iso(row.checkOutAt()),
                row.status(), row.earnedHours(), row.remark());
    }

    public static Question question(TrainingRepository.QuestionRow row) {
        return new Question(row.id(), row.courseId(), row.questionType(), row.stem(),
                row.optionsJson(), row.answer(), row.score(), row.difficulty());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Exam exam(TrainingRepository.ExamRow row) {
        return new Exam(row.id(), row.courseId(), row.courseTitle(), row.sessionId(), row.title(),
                row.examType(), row.passScore(), row.durationMinutes(), row.questionCount(),
                row.totalScore(), row.status(), TrainingSupport.iso(row.publishedAt()),
                TrainingSupport.iso(row.createdAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static ExamAttempt attempt(TrainingRepository.AttemptRow row) {
        return new ExamAttempt(row.id(), row.examId(), row.employeeId(), row.employeeName(),
                row.attemptNo(), row.score(), row.passed(), row.status(),
                TrainingSupport.iso(row.startedAt()), TrainingSupport.iso(row.submittedAt()));
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Certificate certificate(TrainingRepository.CertificateRow row) {
        Integer days = row.expiresOn() == null ? null
                : (int) ChronoUnit.DAYS.between(LocalDate.now(), row.expiresOn());
        return new Certificate(row.id(), row.certificateNo(), row.employeeId(), row.employeeName(),
                row.courseId(), row.courseTitle(), row.sessionId(), row.attemptId(), row.title(),
                row.issuer(), TrainingSupport.iso(row.issuedAt()), HcmMapper.text(row.expiresOn()),
                row.status(), row.reminderDays(), days,
                TrainingSupport.iso(row.lastRemindedAt()));
    }

    /**
     * 记录相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static TrainingRecord record(TrainingRepository.RecordRow row) {
        return new TrainingRecord(row.id(), row.employeeId(), row.employeeName(), row.courseId(),
                row.courseTitle(), row.sessionId(), row.planId(), row.completionStatus(),
                row.earnedHours(), row.finalScore(), row.passed(), row.certificateId(),
                TrainingSupport.iso(row.completedAt()));
    }

    public static HourStat hourStat(TrainingRepository.HourStatRow row, int certificates) {
        return new HourStat(row.employeeId(), row.employeeName(), row.totalHours(),
                row.completedCourses(), certificates, row.sessions());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param targetCount targetCount 入参
     * @param completedCount completedCount 入参
     * @return 处理结果
     */
    public static ComplianceRow compliance(TrainingRepository.ComplianceRow row, int targetCount,
                                    int completedCount) {
        double rate = targetCount == 0 ? 0.0
                : BigDecimal.valueOf(completedCount * 100.0 / targetCount)
                .setScale(1, RoundingMode.HALF_UP).doubleValue();
        return new ComplianceRow(row.id(), row.name(), row.courseId(), row.courseTitle(),
                row.targetType(), row.targetId(), row.targetName(),
                HcmMapper.text(row.requiredBy()), targetCount, completedCount, rate,
                row.status());
    }

    /**
     * 处理相关数据。
     * @return 处理结果
     */
    public static TrainingMeta meta() {
        return new TrainingMeta(
                options("COMPLIANCE", "合规", "ONBOARDING", "入职", "TECHNICAL", "技术",
                        "LEADERSHIP", "领导力", "GENERAL", "通用"),
                options("ONSITE", "线下", "ONLINE", "线上", "BLENDED", "混合", "SELF_PACED", "自学"),
                options("INTERNAL", "内部", "EXTERNAL", "外部"),
                options("DRAFT", "草稿", "PUBLISHED", "已发布", "ARCHIVED", "已归档"),
                options("INTERNAL", "内部讲师", "EXTERNAL", "外部讲师"),
                options("DRAFT", "草稿", "SUBMITTED", "待审批", "APPROVED", "已通过",
                        "REJECTED", "已驳回", "CLOSED", "已关闭"),
                options("DRAFT", "草稿", "OPEN", "开放报名", "ONGOING", "进行中",
                        "COMPLETED", "已完成", "CANCELLED", "已取消"),
                options("PENDING", "待审批", "APPROVED", "已通过", "REJECTED", "已驳回",
                        "CANCELLED", "已取消", "COMPLETED", "已完成"),
                options("PRESENT", "出勤", "LATE", "迟到", "ABSENT", "缺勤", "LEAVE", "请假"),
                options("SINGLE", "单选", "MULTIPLE", "多选", "TRUE_FALSE", "判断"),
                options("QUIZ", "测验", "EXAM", "考试"),
                options("DRAFT", "草稿", "PUBLISHED", "已发布", "CLOSED", "已关闭"),
                options("COMPLETED", "已完成", "INCOMPLETE", "未完成", "ABSENT", "缺勤"),
                options("ISSUED", "有效", "EXPIRED", "已过期", "REVOKED", "已吊销"));
    }

    private static List<Option> options(String... codeLabelPairs) {
        List<Option> options = new ArrayList<>();
        for (int index = 0; index + 1 < codeLabelPairs.length; index += 2) {
            options.add(new Option(codeLabelPairs[index], codeLabelPairs[index + 1]));
        }
        return options;
    }

    private static double usageRate(BigDecimal used, BigDecimal budget) {
        if (budget == null || budget.signum() == 0) {
            return 0.0;
        }
        BigDecimal usedValue = used == null ? BigDecimal.ZERO : used;
        return usedValue.multiply(BigDecimal.valueOf(100))
                .divide(budget, 1, RoundingMode.HALF_UP).doubleValue();
    }

    private static String employeeName(String employeeId, HcmLookup.Snapshot lookup) {
        if (employeeId == null) {
            return null;
        }
        HcmRepository.EmployeeNameRow row = lookup.employees().get(employeeId);
        return row == null ? null : row.name();
    }
}

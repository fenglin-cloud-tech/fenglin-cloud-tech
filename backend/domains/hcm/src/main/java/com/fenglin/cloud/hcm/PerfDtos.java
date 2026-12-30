package com.fenglin.cloud.hcm;

import java.math.BigDecimal;
import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 绩效与目标接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的 performance schema 一一对应。
 */
public final class PerfDtos {

    private PerfDtos() {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Cycle(String id, String code, String name, String periodType, String periodStart,
                        String periodEnd, String scopeType, String scopeDepartmentId,
                        String scopeDepartmentName, String status, String selfReviewDue,
                        String managerReviewDue, String closedAt, String closedBy, int goalCount,
                        int reviewCount, String createdAt) {
    }

    /**
     * 密钥记录，作为人力资源域内部传递的数据载体。
     */
    public record KeyResult(String id, String title, BigDecimal targetValue, BigDecimal currentValue,
                            String unit, BigDecimal weight, BigDecimal progress) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Goal(String id, String cycleId, String employeeId, String employeeName,
                       String objective, String category, BigDecimal weight, BigDecimal progress,
                       String status, List<KeyResult> keyResults, String createdAt) {
    }

    /**
     * 审阅记录，作为人力资源域内部传递的数据载体。
     */
    public record Review(String id, String cycleId, String employeeId, String employeeName,
                         String reviewerEmployeeId, String reviewerName, String reviewType,
                         BigDecimal score, String grade, String comment, String status,
                         String submittedAt, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Calibration(String id, String cycleId, String employeeId, String employeeName,
                              String calibratedBy, BigDecimal originalScore,
                              BigDecimal calibratedScore, String originalGrade, String grade,
                              String comment, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Result(String employeeId, String employeeName, BigDecimal selfScore,
                         BigDecimal managerScore, BigDecimal finalScore, String grade, String bucket,
                         String createdAt) {
    }

    /**
     * 明细记录，作为人力资源域内部传递的数据载体。
     */
    public record CycleDetail(Cycle cycle, List<Goal> goals, List<Review> reviews,
                              List<Calibration> calibrations, List<Result> results) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record CyclePage(List<Cycle> items, long total, int page, int size) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CycleRequest(@NotBlank String code, @NotBlank String name, @NotBlank String periodType,
                               String periodStart, String periodEnd, @NotBlank String scopeType,
                               String scopeDepartmentId, String selfReviewDue, String managerReviewDue) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CycleStatusRequest(@NotBlank String status, String comment) {
    }

    /**
     * 密钥请求体，字段与契约 schema 一一对应。
     */
    public record KeyResultRequest(String title, BigDecimal targetValue, BigDecimal currentValue,
                                   String unit, BigDecimal weight, BigDecimal progress) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record GoalRequest(@NotBlank String employeeId, @NotBlank String objective, String category,
                              BigDecimal weight, BigDecimal progress, @NotBlank String status,
                              List<KeyResultRequest> keyResults) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record GoalProgressRequest(BigDecimal progress, @NotBlank String status,
                                      List<KeyResultRequest> keyResults) {
    }

    /**
     * 审阅请求体，字段与契约 schema 一一对应。
     */
    public record ReviewRequest(@NotBlank String employeeId, String reviewerEmployeeId, @NotBlank String reviewType,
                                BigDecimal score, String grade, String comment, Boolean submit) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CalibrationRequest(@NotBlank String employeeId, BigDecimal calibratedScore, String grade,
                                     String comment) {
    }
}

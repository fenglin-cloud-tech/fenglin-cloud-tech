package com.fenglin.cloud.crm.dto;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 售后服务与工单接口数据传输对象：字段与 ecosystem/contracts/openapi/crm.yaml 一一对应。
 * 金额使用 BigDecimal（DECIMAL(20,2)），数量与单价使用 BigDecimal（DECIMAL(20,4)）。
 */
public final class CrmServiceDtos {

    private CrmServiceDtos() {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record EngineerRequest(String engineerNo, @NotBlank String name, String phone, String email,
                                  String skillTags, String region, String level, String status) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record Engineer(String id, String engineerNo, String name, String phone, String email,
                           List<String> skills, String region, String level, String levelLabel,
                           String status, String statusLabel, int openRequests,
                           String createdAt, String updatedAt) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
    public record ServiceContractRequest(String contractNo, @NotBlank String name, @NotBlank String accountId,
                                         String salesContractId, String serviceLevel,
                                         String startDate, String endDate, BigDecimal amount,
                                         Integer responseMinutes, Integer resolveMinutes,
                                         String status, String ownerId, String ownerName,
                                         String remark) {
    }

    /**
     * 合同记录，作为客户关系域内部传递的数据载体。
     */
    public record ServiceContract(String id, String contractNo, String name, String accountId,
                                  String accountName, String salesContractId, String serviceLevel,
                                  String startDate, String endDate, BigDecimal amount,
                                  String currency, int responseMinutes, int resolveMinutes,
                                  String status, String statusLabel, String signedAt,
                                  String ownerId, String ownerName, String remark,
                                  String createdAt, String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record MaintenancePlanRequest(String planNo, @NotBlank String name, @NotBlank String serviceContractId,
                                         @NotBlank String equipmentName, String equipmentCode,
                                         String cycleType, Integer cycleDays,
                                         String lastServiceDate, String nextServiceDate,
                                         String status, String ownerId, String ownerName,
                                         String remark) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record MaintenancePlan(String id, String planNo, String name, String serviceContractId,
                                  String accountId, String accountName, String equipmentName,
                                  String equipmentCode, String cycleType, String cycleTypeLabel,
                                  int cycleDays, String lastServiceDate, String nextServiceDate,
                                  String status, String statusLabel, String ownerId,
                                  String ownerName, String remark, String createdAt,
                                  String updatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CreateRequest(@NotBlank String title, String description, @NotBlank String accountId,
                                String contactName, String contactPhone, String serviceType,
                                String priority, String serviceContractId,
                                String maintenancePlanId, String reportedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record DispatchRequest(@NotBlank String engineerId, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CompleteRequest(String completionSummary, String remark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record FollowUpRequest(String method, String contactedName, String result,
                                  Integer satisfactionScore, String comment, String followedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CloseRequest(String closeRemark) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record CancelRequest(@NotBlank String reason) {
    }

    /**
     * 用量请求体，字段与契约 schema 一一对应。
     */
    public record PartUsageRequest(@NotBlank String materialCode, @NotBlank String materialName, BigDecimal quantity,
                                   String unit, String warehouseId, String stockRef,
                                   BigDecimal unitPrice, String remark) {
    }

    /**
     * 用量记录，作为客户关系域内部传递的数据载体。
     */
    public record PartUsage(String id, String requestId, String materialCode, String materialName,
                            BigDecimal quantity, String unit, String warehouseId, String stockRef,
                            BigDecimal unitPrice, BigDecimal amount, String status,
                            String statusLabel, String issuedAt, String remark, String createdAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record FollowUp(String id, String requestId, String method, String methodLabel,
                           String contactedName, String result, int satisfactionScore,
                           String comment, String followedAt, String operator, String createdAt) {
    }

    /**
     * 客户关系记录，作为客户关系域内部传递的数据载体。
     */
    public record RequestLog(String id, String requestId, String action, String detail,
                             String operator, String occurredAt) {
    }

    /**
     * 客户关系视图对象，仅承载对外展示字段。
     */
    public record SlaView(String requestId, String requestNo, String status, String priority,
                          int responseMinutes, int resolveMinutes, String responseDueAt,
                          String resolveDueAt, Long responseRemainingMinutes,
                          Long resolveRemainingMinutes, boolean responseBreached,
                          boolean resolveBreached, String slaStatus, String slaStatusLabel,
                          int escalationLevel, String escalatedAt) {
    }

    /**
     * 客户关系请求体，字段与契约 schema 一一对应。
     */
    public record ServiceRequest(String id, String requestNo, String title, String description,
                                 String accountId, String accountName, String contactName,
                                 String contactPhone, String serviceType, String serviceTypeLabel,
                                 String priority, String priorityLabel, String status,
                                 String statusLabel, String serviceContractId,
                                 String maintenancePlanId, String engineerId, String engineerName,
                                 String reportedAt, String assignedAt, String startedAt,
                                 String completedAt, String followUpAt, String closedAt,
                                 int responseMinutes, int resolveMinutes, String responseDueAt,
                                 String resolveDueAt, boolean responseBreached,
                                 boolean resolveBreached, String slaStatus, String slaStatusLabel,
                                 int escalationLevel, String escalatedAt,
                                 Integer satisfactionScore, String satisfactionComment,
                                 String completionSummary, String closeRemark, String cancelReason,
                                 String createdBy, String createdAt, String updatedAt,
                                 List<PartUsage> parts, List<FollowUp> followUps,
                                 List<RequestLog> logs) {
    }

    /**
     * 分页记录，作为客户关系域内部传递的数据载体。
     */
    public record ServiceRequestPage(List<ServiceRequest> items, int total, int page, int size,
                                     Map<String, Integer> statusCounts) {
    }
}

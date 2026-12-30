package com.fenglin.cloud.grc;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.NotBlank;

/**
 * 丰麟云合同·合同全生命周期接口出参/入参：与 ecosystem/contracts/openapi/grc.yaml 的 schema 一一对应。
 */
public final class GrcDtos {

    private GrcDtos() {
    }

    /** 枚举型下拉项。 */
    public record Option(String code, String name) {
    }

    /** 基础资料引用项。 */
    public record NamedRef(String id, String code, String name) {
    }

    // ---------------------------------------------------------------- 合同类型

    /**
     * 合同记录，作为治理合规域内部传递的数据载体。
     */
    public record ContractType(String id, String code, String name, String category,
                               String categoryLabel, int defaultTermMonths, String description,
                               String status, int sortOrder) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
    public record ContractTypeRequest(@NotBlank String code, @NotBlank String name, String category,
                                      Integer defaultTermMonths, String description, String status,
                                      Integer sortOrder) {
    }

    // ---------------------------------------------------------------- 条款库与模板

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Clause(String id, String code, String name, String category, String riskLevel,
                         String riskLevelLabel, String content, String status) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ClauseRequest(@NotBlank String code, @NotBlank String name, String category, String riskLevel,
                                @NotBlank String content, String status) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Template(String id, String code, String name, String typeId, String typeCode,
                           String typeName, String version, String status, String content,
                           String remark, List<Clause> clauses, String createdAt,
                           String updatedAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record TemplateRequest(@NotBlank String code, @NotBlank String name, String typeId, String version,
                                  String status, String content, String remark,
                                  List<String> clauseIds) {
    }

    // ---------------------------------------------------------------- 相对方

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Counterparty(String id, String code, String name, String type,
                               String typeLabel, String creditCode, String contact, String phone,
                               String email, String address, String status, String remark,
                               int contractCount) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record CounterpartyRequest(@NotBlank String code, @NotBlank String name, String type, String creditCode,
                                      String contact, String phone, String email, String address,
                                      String status, String remark) {
    }

    // ---------------------------------------------------------------- 合同主档

    /**
     * 合同记录，作为治理合规域内部传递的数据载体。
     */
    public record Contract(String id, String contractNo, String name, String typeId,
                           String typeCode, String typeName, String counterpartyId,
                           String counterpartyName, String counterpartyType,
                           String counterpartyTypeLabel, BigDecimal amount, String currency,
                           String startDate, String endDate, String ownerId, String ownerName,
                           String departmentId, String departmentName, String status,
                           String statusLabel, String previousContractId, String signedAt,
                           String terminatedAt, String archivedAt, String remark,
                           int milestoneCount, int pendingMilestoneCount, String createdAt,
                           String updatedAt) {
    }

    /**
     * 合同分页记录，作为治理合规域内部传递的数据载体。
     */
    public record ContractPage(List<Contract> items, int total, int page, int size,
                               Map<String, Integer> statusCounts) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
    public record CreateContractRequest(String contractNo, @NotBlank String name, String typeId,
                                        String counterpartyId, BigDecimal amount, String currency,
                                        @NotBlank String startDate, @NotBlank String endDate, String ownerId,
                                        String ownerName, String departmentId, String departmentName,
                                        String remark) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
    public record UpdateContractRequest(String name, String typeId, String counterpartyId,
                                        BigDecimal amount, String currency, @NotBlank String startDate,
                                        @NotBlank String endDate, String ownerId, String ownerName,
                                        String departmentId, String departmentName, String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record SubmitRequest(String comment) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ApprovalRequest(String decision, String comment) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record ApprovalRecord(String id, String contractId, String action, String decision,
                                 String approverId, String approverName, String comment,
                                 String createdAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record SignRequest(String signType, String signerId, String signerName, String signedAt,
                              String fileName, String fileRef, String fileHash, String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record SignatureRecord(String id, String contractId, String signType,
                                  String signTypeLabel, String signerId, String signerName,
                                  String signedAt, String fileName, String fileRef, String fileHash,
                                  String remark, String createdAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ChangeRequest(String changeType, String title, String description,
                                BigDecimal amountDelta, String effectiveDate, String endDate,
                                String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record ChangeRecord(String id, String contractId, String changeNo, String changeType,
                               String changeTypeLabel, String title, String description,
                               BigDecimal amountDelta, String effectiveDate, String status,
                               String operator, String createdAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record RenewRequest(String newStartDate, String newEndDate, BigDecimal amount,
                               String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record RenewalRecord(String id, String contractId, String newContractId, String renewalNo,
                                String oldEndDate, String newStartDate, String newEndDate,
                                BigDecimal amount, String remark, String operator,
                                String createdAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record TerminateRequest(String reason, String terminatedAt) {
    }

    /**
     * 档案请求体，字段与契约 schema 一一对应。
     */
    public record ArchiveRequest(String remark) {
    }

    /**
     * 项目记录，作为治理合规域内部传递的数据载体。
     */
    public record TimelineItem(String id, String at, String type, String title, String operator,
                               String detail) {
    }

    /**
     * 合同明细记录，作为治理合规域内部传递的数据载体。
     */
    public record ContractDetail(Contract contract, List<ApprovalRecord> approvals,
                                 List<SignatureRecord> signatures, List<ChangeRecord> changes,
                                 List<RenewalRecord> renewals, List<Milestone> milestones,
                                 List<Reminder> reminders, List<TimelineItem> timeline) {
    }

    // ---------------------------------------------------------------- 合同看板

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record OverviewTotals(int count, int activeCount, int pendingApprovalCount,
                                 int expiringCount, BigDecimal amount, int signPendingCount,
                                 int archivedCount) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record OverviewType(String type, String name, int count, BigDecimal amount, double ratio) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record OverviewStatus(String status, String name, int count, double ratio) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record OverviewActivity(String contractId, String contractNo, String contractName,
                                   String at, String type, String title, String operator,
                                   String detail) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record GrcOverview(OverviewTotals totals, List<OverviewType> byType,
                              List<OverviewStatus> byStatus, List<Contract> expiringContracts,
                              List<OverviewActivity> recentActivities) {
    }

    // ---------------------------------------------------------------- 履约里程碑与提醒

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Milestone(String id, String contractId, String name, int sequence,
                            String dueDate, String status, String statusLabel, String owner,
                            BigDecimal amount, String completedAt, String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record MilestoneRequest(@NotBlank String name, Integer sequence, @NotBlank String dueDate, String owner,
                                   BigDecimal amount, String remark) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record MilestoneCompleteRequest(String completedAt, String remark) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record Reminder(String id, String contractId, String contractNo, String contractName,
                           String counterpartyName, String ownerName, BigDecimal amount,
                           String reminderType, String reminderTypeLabel, String dueDate,
                           String remindAt, String status, String statusLabel, String message,
                           String eventId, String createdAt) {
    }

    /**
     * 治理合规请求体，字段与契约 schema 一一对应。
     */
    public record ReminderScanRequest(Integer withinDays) {
    }

    /**
     * 治理合规记录，作为治理合规域内部传递的数据载体。
     */
    public record ReminderScanResult(int withinDays, int contractCount, int generated,
                                     List<Reminder> reminders) {
    }

    // ---------------------------------------------------------------- 元数据

    /**
     * 元数据记录，作为治理合规域内部传递的数据载体。
     */
    public record MetaOptions(List<ContractType> types, List<Counterparty> counterparties,
                              List<Option> contractStatuses, List<Option> typeCategories,
                              List<Option> counterpartyTypes, List<Option> changeTypes,
                              List<Option> signTypes, List<Option> milestoneStatuses,
                              List<Option> reminderTypes, List<Option> reminderStatuses,
                              List<Option> riskLevels, List<String> currencies) {
    }
}

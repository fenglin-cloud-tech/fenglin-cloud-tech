package com.fenglin.talent.web.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/**
 * 云才 C1 组织与人事主链 DTO 集合。JSON 字段由全局 SNAKE_CASE 策略转换。
 */
public final class TalentDtos {

    private TalentDtos() {
    }

    public record NameRef(Long id, String name) {
    }

    // ---------- 组织 ----------

    public record OrgNode(Long id, String orgCode, String orgName, Long parentId, int level, String orgType,
                          Long leaderId, List<OrgNode> children) {
    }

    public record OrgDetail(Long id, String orgCode, String orgName, Long parentId, String path, int level,
                            String orgType, NameRef leader, long employeeCount, String status) {
    }

    public record OrgCreateRequest(Long parentId, String orgCode, String orgName, String orgType, Long leaderId,
                                   Integer sortNo) {
    }

    public record OrgCreateResult(Long id, String orgCode, String path, int level) {
    }

    public record OrgUpdateRequest(String orgName, Long leaderId, Integer sortNo, String status, Integer version) {
    }

    public record OrgUpdateResult(Long id, Instant updatedAt) {
    }

    public record OrgMoveRequest(Long targetParentId) {
    }

    public record OrgMoveResult(Long id, String path, int level) {
    }

    public record OrgDeleteResult(Long id, String status) {
    }

    // ---------- 员工 ----------

    public record EmployeeCreateRequest(String empNo, String name, String gender, LocalDate birthDate, String phone,
                                        String idCard, String email, Long orgId, Long positionId, Long gradeId,
                                        Long managerId, String employmentType, LocalDate hireDate,
                                        String workLocation) {
    }

    public record EmployeeCreateResult(Long id, String empNo, String empStatus) {
    }

    public record EmployeeUpdateRequest(String name, String email, Long orgId, Long positionId, Long gradeId,
                                        Long managerId, String workLocation, Integer version) {
    }

    public record EmployeeUpdateResult(Long id, Instant updatedAt) {
    }

    public record EmployeeListItem(Long id, String empNo, String name, NameRef org, String position, String grade,
                                   String empStatus, LocalDate hireDate, String maskedPhone, String piiStatus) {
    }

    public record EmployeeDetail(Long id, String empNo, String name, String gender, LocalDate birthDate,
                                 String maskedPhone, String maskedIdCard, String email, NameRef org, NameRef position,
                                 NameRef grade, NameRef manager, String employmentType, LocalDate hireDate,
                                 LocalDate formalDate, String empStatus, String workLocation, Integer version,
                                 String piiStatus) {
    }

    // ---------- 岗位 / 职级 / 编制 ----------

    public record PositionCreateRequest(String positionCode, String positionName, Long orgId, String jobFamily,
                                        String jobSequence, Integer headcount, String description) {
    }

    public record PositionCreateResult(Long id, String positionCode) {
    }

    public record PositionView(Long id, String positionCode, String positionName, String jobFamily,
                               String jobSequence, int headcount, Long orgId, String status) {
    }

    public record GradeView(Long id, String gradeCode, String gradeName, String sequence, int gradeLevel,
                            BigDecimal bandMin, BigDecimal bandMax) {
    }

    public record HeadcountPlanCreateRequest(Integer planYear, Long orgId, Long positionId, Integer budgetHeadcount) {
    }

    public record HeadcountPlanCreateResult(Long id, String status) {
    }

    // ---------- 招聘 ----------

    public record RequisitionCreateRequest(Long positionId, Long orgId, Integer headcount, BigDecimal salaryMin,
                                           BigDecimal salaryMax, String urgency, String reasonType, Long ownerId,
                                           LocalDate expectDate, String description, String requirements) {
    }

    public record RequisitionCreateResult(Long id, String reqNo, String reqStatus) {
    }

    public record RequisitionListItem(Long id, String reqNo, String positionName, String orgName, int headcount,
                                      String reqStatus, NameRef owner, Instant createdAt) {
    }

    public record RequisitionSubmitResult(Long id, String reqStatus, String processInstanceId) {
    }

    public record CandidateCreateRequest(String name, String phone, String idCard, String email, String gender,
                                         LocalDate birthDate, String source, BigDecimal experienceYears,
                                         String currentCompany, BigDecimal expectedSalary, Object tags) {
    }

    public record CandidateCreateResult(Long id, String candStatus, boolean referralHint) {
    }

    public record CandidateListItem(Long id, String name, String source, String candStatus, BigDecimal experienceYears,
                                    String currentCompany, String maskedPhone, Instant createdAt) {
    }

    /** TAL-11：候选人已使用标签的只读聚合项（标签 + 使用次数）。 */
    public record CandidateTagCount(String tag, long count) {
    }

    /** TAL-11：候选人标签字典项（平台内置 + 租户自维护）。 */
    public record CandidateTagView(Long id, String code, String name, String color, String category,
                                   String scope, String status, int sortNo, long usageCount) {
    }

    public record CandidateTagCreateRequest(String code, String name, String color, String category,
                                            Integer sortNo) {
    }

    public record CandidateTagUpdateRequest(String name, String color, String category, Integer sortNo,
                                            String status) {
    }

    public record CandidateTagResult(Long id, String code, String scope) {
    }

    public record ApplicationCreateRequest(Long candidateId, Long requisitionId, String stage) {
    }

    public record ApplicationCreateResult(Long id, String appStatus) {
    }

    public record ApplicationListItem(Long id, Long candidateId, String candidateName, Long requisitionId,
                                      String reqNo, String positionName, String stage, String appStatus,
                                      Instant createdAt) {
    }

    public record InterviewCreateRequest(Long applicationId, Integer roundNo, Long interviewerId,
                                         OffsetDateTime scheduledAt, Integer durationMin, String mode,
                                         String location) {
    }

    public record InterviewCreateResult(Long id, String intStatus) {
    }

    public record InterviewEvaluateRequest(BigDecimal score, String evaluation, String result, Integer version) {
    }

    public record InterviewEvaluateResult(Long id, String intStatus, String result) {
    }

    public record MyInterviewItem(Long id, String candidateName, String positionName, int roundNo,
                                  Instant scheduledAt, String mode, String intStatus) {
    }

    public record InterviewListItem(Long id, Long applicationId, String candidateName, String positionName,
                                    int roundNo, Long interviewerId, String interviewerName, Instant scheduledAt,
                                    Integer durationMin, String mode, String intStatus, String result) {
    }

    public record OfferCreateRequest(Long candidateId, Long requisitionId, Long positionId, Long gradeId,
                                     BigDecimal baseSalary, BigDecimal bonus, LocalDate offerDate,
                                     LocalDate expectJoinDate) {
    }

    public record OfferStatusResult(Long id, String offerStatus) {
    }

    /** Offer 列表项：供管理端办理发送/接受，并为入职办理提供可选 Offer。 */
    public record OfferListItem(Long id, Long candidateId, String candidateName, Long requisitionId,
                                String reqNo, String positionName, BigDecimal baseSalary, BigDecimal bonus,
                                LocalDate offerDate, LocalDate expectJoinDate, String offerStatus,
                                Instant createdAt) {
    }

    // ---------- 入转调离 ----------

    public record OnboardingCreateRequest(Long offerId, Long employeeId, LocalDate onboardDate, Long mentorId,
                                          Object checklist) {
    }

    public record OnboardingCreateResult(Long id, String obStatus) {
    }

    public record OnboardingCompleteResult(Long id, String obStatus, String employeeStatus) {
    }

    public record ProbationEvaluateRequest(String evaluation, String result, Integer extendMonths) {
    }

    public record ProbationEvaluateResult(Long id, String probStatus) {
    }

    public record TransferAfter(Long orgId, Long positionId, Long gradeId, BigDecimal salary) {
    }

    public record TransferCreateRequest(Long employeeId, String transferType, TransferAfter after,
                                        LocalDate effectiveDate, String reason) {
    }

    public record TransferCreateResult(Long id, String tfStatus, String processInstanceId) {
    }

    public record TransferEmployee(Long orgId, Long positionId, Long gradeId) {
    }

    public record TransferEffectiveResult(Long id, String tfStatus, TransferEmployee employee) {
    }

    public record ResignationCreateRequest(Long employeeId, String resignType, LocalDate applyDate,
                                           LocalDate lastWorkDate, String reasonCategory) {
    }

    public record ResignationApproveRequest(Boolean approved, String opinion) {
    }

    public record ResignationStatusResult(Long id, String rsStatus) {
    }

    // ---------- 考勤 ----------

    public record AttendanceClockRequest(String clockType, String source) {
    }

    public record AttendanceRecordView(Long id, Long employeeId, LocalDate workDate, Instant clockInAt,
                                       Instant clockOutAt, String source, String attStatus, int workMinutes,
                                       int lateMinutes, int earlyMinutes, String exceptionNote,
                                       Long shiftId, Long ruleId, Instant scheduledStart, Instant scheduledEnd,
                                       Integer version) {
    }

    public record AttendanceHandleRequest(String status, String note) {
    }

    public record WorkShiftRequest(String code, String name, String workStart, String workEnd, Boolean crossDay,
                                   Integer breakMinutes, Integer lateGraceMinutes, Integer earlyGraceMinutes,
                                   String status, Integer version) {
    }

    public record WorkShiftView(Long id, String code, String name, String workStart, String workEnd,
                                boolean crossDay, int breakMinutes, int lateGraceMinutes, int earlyGraceMinutes,
                                String status, Integer version) {
    }

    public record ShiftAssignmentRequest(Long employeeId, Long shiftId, LocalDate scheduleDate, Long deptId,
                                         String status, String remark, Integer version) {
    }

    public record ShiftAssignmentView(Long id, Long employeeId, String employeeName, Long shiftId,
                                      String shiftCode, String shiftName, LocalDate scheduleDate, Long deptId,
                                      String status, String remark, Integer version) {
    }

    public record AttendanceRuleRequest(String code, String name, Integer standardWorkMinutes,
                                        Integer lateGraceMinutes, Integer earlyGraceMinutes,
                                        String missingCardPolicy, Integer makeupLimitMonthly,
                                        LocalDate effectiveFrom, LocalDate effectiveTo, String status,
                                        Integer version) {
    }

    public record AttendanceRuleView(Long id, String code, String name, int standardWorkMinutes,
                                     int lateGraceMinutes, int earlyGraceMinutes, String missingCardPolicy,
                                     int makeupLimitMonthly, LocalDate effectiveFrom, LocalDate effectiveTo,
                                     String status, Integer version) {
    }

    public record AttendanceSummaryView(long normalDays, long lateDays, long earlyDays, long lateEarlyDays,
                                        long missingDays, long absentDays, long workMinutes, long lateMinutes,
                                        long earlyMinutes) {
    }

    // ---------- 假期 ----------

    public record LeaveTypeView(Long id, String typeCode, String typeName, BigDecimal annualQuotaDays,
                                boolean paid) {
    }

    public record LeaveBalanceView(Long id, Long leaveTypeId, String typeCode, String typeName, int year,
                                   BigDecimal totalDays, BigDecimal usedDays, BigDecimal availableDays,
                                   Integer version) {
    }

    public record LeaveRequestCreateRequest(Long employeeId, Long leaveTypeId, LocalDate startDate,
                                            LocalDate endDate, BigDecimal days, String reason,
                                            String idempotencyKey) {
    }

    public record LeaveRequestResult(Long id, String requestNo, String lrStatus, String processInstanceId,
                                     BigDecimal usedDays) {
    }

    public record LeaveRequestView(Long id, String requestNo, Long employeeId, String employeeName,
                                   String leaveTypeName, LocalDate startDate, LocalDate endDate, BigDecimal days,
                                   String lrStatus, String approveOpinion, Instant createdAt) {
    }

    public record LeaveApprovalRequest(Boolean approved, String opinion) {
    }

    // ---------- 薪酬 ----------

    public record PayItemCreateRequest(String itemCode, String itemName, String itemType, String calcType,
                                       BigDecimal amount, Boolean taxable, Integer sortNo, String remark) {
    }

    public record PayItemView(Long id, String itemCode, String itemName, String itemType, String calcType,
                              BigDecimal amount, boolean taxable, int sortNo, String itemStatus,
                              int version, boolean amountMasked) {
    }

    public record PayPeriodCreateRequest(String periodCode, LocalDate startDate, LocalDate endDate,
                                         LocalDate payDate) {
    }

    public record PayPeriodView(Long id, String periodCode, LocalDate startDate, LocalDate endDate,
                                LocalDate payDate, String periodStatus, int employeeCount,
                                BigDecimal grossTotal, BigDecimal netTotal, int version,
                                boolean amountMasked) {
    }

    public record PayrollRecordView(Long id, Long periodId, Long employeeId, String employeeName,
                                    BigDecimal baseSalary, BigDecimal earningTotal, BigDecimal deductionTotal,
                                    BigDecimal grossPay, BigDecimal netPay, BigDecimal taxAmount, String recStatus,
                                    boolean amountMasked) {
    }

    public record PayslipSubmitResult(Long id, String slipNo, String slipStatus, Long periodId,
                                      String processInstanceId, int employeeCount, BigDecimal netTotal,
                                      boolean amountMasked) {
    }

    public record PayslipView(Long id, String slipNo, Long periodId, String periodCode, int employeeCount,
                              BigDecimal grossTotal, BigDecimal netTotal, String slipStatus,
                              String processInstanceId, String approveOpinion, Instant createdAt,
                              boolean amountMasked) {
    }

    /** 员工自助薪资单：服务端按登录用户收敛，employeeId 只来自令牌上下文。 */
    public record MyPayslipView(Long id, Long periodId, String periodCode, LocalDate payDate,
                                Long employeeId, String employeeName, BigDecimal baseSalary,
                                BigDecimal earningTotal, BigDecimal deductionTotal, BigDecimal grossPay,
                                BigDecimal netPay, BigDecimal taxAmount, String recStatus,
                                boolean amountMasked) {
    }

    public record MyPayslipPeriodView(Long id, String periodCode, LocalDate startDate, LocalDate endDate,
                                      LocalDate payDate) {
    }

    // ---------- 薪酬发放批次（TAL-14） ----------

    public record BankAccountUpsertRequest(Long employeeId, String accountName, String bankName,
                                           String accountNo) {
    }

    public record BankAccountView(Long id, Long employeeId, String employeeName, String accountName,
                                  String bankName, String accountNoMasked, String status) {
    }

    public record PayBatchCreateRequest(Long slipId, String bankCode, String remark) {
    }

    public record PayBatchItemView(Long id, Long employeeId, String employeeName, String bankName,
                                   String accountNoMasked, BigDecimal grossPay, BigDecimal taxAmount,
                                   BigDecimal otherDeduction, BigDecimal netPay, String itemStatus,
                                   String failureReason) {
    }

    public record PayBatchView(Long id, String batchNo, Long slipId, Long periodId, String periodCode,
                               String batchStatus, int employeeCount, BigDecimal grossTotal,
                               BigDecimal taxTotal, BigDecimal otherDeductionTotal, BigDecimal netTotal,
                               String bankCode, String fileName, String fileSha256, Long voucherId,
                               String voucherStatus, String receiptRef, LocalDate receiptDate,
                               List<PayBatchItemView> items, boolean amountMasked) {
    }

    public record PayBatchReceiptRequest(String receiptRef, LocalDate receiptDate,
                                         List<PayBatchFailure> failures) {
    }

    public record PayBatchFailure(Long employeeId, String reason) {
    }

    public record PayBatchReceiptResult(Long id, String batchStatus, int successCount, int failedCount) {
    }

    public record VoucherDraftResult(Long batchId, Long voucherId, String voucherNo, String voucherStatus) {
    }

    // ---------- 绩效 ----------

    public record PerfCycleCreateRequest(String cycleCode, String cycleName, String cycleType,
                                         LocalDate startDate, LocalDate endDate) {
    }

    public record PerfCycleView(Long id, String cycleCode, String cycleName, String cycleType,
                                LocalDate startDate, LocalDate endDate, String cycleStatus,
                                int evaluationCount, BigDecimal avgScore, int version) {
    }

    public record PerfGoalCreateRequest(Long cycleId, Long employeeId, String goalName, String goalDesc,
                                        BigDecimal weight, String measureType, String targetValue) {
    }

    /** 员工自助目标：员工固定为当前登录账号绑定的员工，不允许指定他人。 */
    public record PerfSelfGoalCreateRequest(Long cycleId, String goalName, String goalDesc,
                                           BigDecimal weight, String measureType, String targetValue) {
    }

    public record PerfGoalView(Long id, Long cycleId, Long employeeId, String employeeName, String goalName,
                               String goalDesc, BigDecimal weight, String measureType, String targetValue,
                               String goalStatus, String approveOpinion, Instant createdAt) {
    }

    public record PerfEvaluationCreateRequest(Long cycleId, Long employeeId, Long evaluatorId, String reviewType,
                                              BigDecimal score, String summary) {
    }

    public record PerfEvaluationView(Long id, Long cycleId, Long employeeId, String employeeName,
                                     Long evaluatorId, String reviewType, BigDecimal score, String grade,
                                     String evalStatus, String processInstanceId, String approveOpinion,
                                     Instant createdAt) {
    }

    public record PerfEvaluationSubmitResult(Long id, String evalStatus, Long cycleId, String processInstanceId,
                                             BigDecimal score, String grade) {
    }

    public record PerfResultView(Long id, Long cycleId, Long employeeId, String employeeName,
                                 BigDecimal finalScore, String grade, int rankNo, BigDecimal bonusCoefficient,
                                 String resultStatus, Instant publishedAt) {
    }

    /** 员工自助绩效：只含本人目标、评估与已发布结果。 */
    public record PerfMyView(Long employeeId, PerfCycleView cycle, List<PerfGoalView> goals,
                             List<PerfEvaluationView> evaluations, List<PerfResultView> results) {
    }

    // ---------- 入转调离列表 ----------

    public record OnboardingView(Long id, Long employeeId, String employeeName, Long offerId,
                                 LocalDate onboardDate, String obStatus, String checklist, Long mentorId,
                                 Instant createdAt) {
    }

    public record TransferView(Long id, Long employeeId, String employeeName, String transferType,
                               String beforeJson, String afterJson, LocalDate effectiveDate, String reason,
                               String tfStatus, Instant createdAt) {
    }

    public record ResignationView(Long id, Long employeeId, String employeeName, String resignType,
                                  LocalDate applyDate, LocalDate lastWorkDate, String reasonCategory,
                                  String handoverStatus, String rsStatus, Instant createdAt) {
    }

    public record ProbationView(Long id, Long employeeId, String employeeName, String empNo,
                                LocalDate endDate, String probStatus, String evaluation, int version) {
    }

    public record GradeUpsertRequest(String gradeCode, String gradeName, String sequence, Integer gradeLevel,
                                     BigDecimal bandMin, BigDecimal bandMax) {
    }

    public record GradeResult(Long id, String gradeCode) {
    }

    // ---------- 收口补充 ----------

    public record EmployeeImportRow(String empNo, String name, String gender, LocalDate birthDate, String phone,
                                    String idCard, String email, Long orgId, Long positionId, Long gradeId,
                                    Long managerId, String employmentType, LocalDate hireDate,
                                    String workLocation) {
    }

    public record EmployeeImportRequest(List<EmployeeImportRow> rows) {
    }

    public record EmployeeImportError(int index, String empNo, String code, String message) {
    }

    public record EmployeeImportResult(int total, int success, int failed, List<EmployeeImportError> errors) {
    }

    public record ResumeParseRequest(String resumeText) {
    }

    public record ParsedResume(String name, String phone, String email, BigDecimal experienceYears) {
    }

    public record ResumeParseResult(Long candidateId, ParsedResume parsed, boolean applied) {
    }

    public record ApprovalRequest(Boolean approved, String opinion) {
    }

    public record RequisitionApprovalResult(Long id, String reqStatus) {
    }

    public record TransferApprovalResult(Long id, String tfStatus, TransferEmployee employee) {
    }

    public record OrgHeadcount(Long orgId, String orgName, long count) {
    }

    public record HeadcountReport(long total, Map<String, Long> byStatus, List<OrgHeadcount> byOrg,
                                  Map<String, Long> byEmploymentType, BigDecimal avgTenureMonths) {
    }
}

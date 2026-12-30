package com.fenglin.cloud.hcm;

import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 组织人事接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的 schema 一一对应。
 */
public final class HcmDtos {

    private HcmDtos() {
    }

    public record Ref(String id, String name, String code) {
    }

    public record EmployeeRef(String id, String name, String employeeNo) {
    }

    public record IamAccount(String userId, String username, String status) {
    }

    public record Employee(String id, String employeeNo, String name, String gender, String mobile,
                           String email, String idCardMasked, String birthDate, Ref legalEntity,
                           Ref department, Ref position, EmployeeRef manager, String employmentType,
                           String status, String hireDate, String probationEndDate,
                           String regularizationDate, String leaveDate, String leaveReason,
                           IamAccount iamAccount, String createdAt) {
    }

    public record EmployeePage(List<Employee> items, int total, int page, int size) {
    }

    public record EmployeeDetail(Employee employee, List<EmployeeRef> directReports,
                                 List<Contract> contracts) {
    }

    public record DirectoryEntry(String employeeId, String employeeNo, String name,
                                 String departmentName, String positionName, String managerName,
                                 String mobile, String email) {
    }

    public record DirectoryPage(List<DirectoryEntry> items, int total, int page, int size) {
    }

    public record TimelineEntry(String id, String eventType, String eventLabel, String effectiveDate,
                                Ref fromDepartment, Ref toDepartment, Ref fromPosition,
                                Ref toPosition, String remark, String operator, String createdAt) {
    }

    public record Timeline(List<TimelineEntry> items) {
    }

    public record Attachment(String fileName, String contentType, Long sizeBytes, String storageKey) {
    }

    public record Contract(String id, String contractNo, String contractType, String startDate,
                           String endDate, String status, Attachment attachment, String createdAt) {
    }

    public record Department(String id, String code, String name, String parentId, String parentName,
                             String legalEntityId, String legalEntityName, int level, String managerId,
                             String managerName, String status, int sortOrder, String costCenter,
                             long employeeCount) {
    }

    public record Position(String id, String code, String name, String jobFamily, String jobLevel,
                           String status, long employeeCount) {
    }

    public record Headcount(String departmentId, String departmentName, String positionId,
                            String positionName, int plannedCount, long filledCount) {
    }

    public record LegalEntity(String id, String name, String shortName, String creditCode,
                              String status) {
    }

    public record DeptNode(String id, String code, String name, String parentId, int level,
                           String managerId, String managerName, long employeeCount,
                           List<DeptNode> children) {
    }

    public record LegalEntityNode(String id, String name, String shortName,
                                  List<DeptNode> departments) {
    }

    public record OrgTree(String tenantId, List<LegalEntityNode> legalEntities,
                          int departmentCount, int employeeCount) {
    }

    public record Option(String code, String label) {
    }

    public record MetaOptions(List<Option> genders, List<Option> employmentTypes,
                              List<Option> employeeStatuses, List<Option> contractTypes,
                              List<Option> eventTypes, List<LegalEntity> legalEntities,
                              List<Ref> departments, List<Ref> positions) {
    }

    public record CreateDepartmentRequest(@NotBlank String code, @NotBlank String name, String parentId,
                                          String legalEntityId, String managerEmployeeId,
                                          Integer sortOrder, String costCenter) {
    }

    public record UpdateDepartmentRequest(String name, String managerEmployeeId, Integer sortOrder,
                                          @NotBlank String status, String costCenter) {
    }

    public record CreatePositionRequest(@NotBlank String code, @NotBlank String name, String jobFamily,
                                        String jobLevel) {
    }

    public record UpdatePositionRequest(String name, String jobFamily, String jobLevel, @NotBlank String status) {
    }

    public record HeadcountRequest(@NotBlank String departmentId, @NotBlank String positionId, Integer plannedCount) {
    }

    public record OnboardRequest(@NotBlank String employeeNo, @NotBlank String name, @NotBlank String gender,
                                 String mobile, String email, String idCardNo, String birthDate,
                                 String legalEntityId, @NotBlank String departmentId, @NotBlank String positionId,
                                 String managerId, @NotBlank String employmentType, String hireDate,
                                 Integer probationMonths, String username) {
    }

    public record RegularizeRequest(String effectiveDate, String remark) {
    }

    public record TransferRequest(@NotBlank String departmentId, @NotBlank String positionId, String managerId,
                                  String effectiveDate, String remark) {
    }

    public record OffboardRequest(String leaveDate, String reason) {
    }

    public record ContractRequest(@NotBlank String contractNo, @NotBlank String contractType, String startDate,
                                  String endDate, Attachment attachment) {
    }

    /**
     * 服务间员工组织投影：供费用域启动/按需同步员工部门、成本中心、直属上级与在职状态。
     */
    public record EmployeeOrgProjection(String tenantId, String employeeId, String employeeNo,
                                        String name, String iamUserId, String status,
                                        String departmentId, String departmentName,
                                        String costCenter, String managerId, String managerName,
                                        String managerIamUserId, String managerStatus) {
    }
}

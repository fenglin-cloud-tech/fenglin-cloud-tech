package com.fenglin.cloud.hcm;

import java.util.List;

import jakarta.validation.constraints.NotBlank;

/**
 * 组织人事接口出参/入参：与 ecosystem/contracts/openapi/hcm.yaml 的 schema 一一对应。
 */
public final class HcmDtos {

    private HcmDtos() {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Ref(String id, String name, String code) {
    }

    /**
     * 员工记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeeRef(String id, String name, String employeeNo) {
    }

    /**
     * 身份账号记录，作为人力资源域内部传递的数据载体。
     */
    public record IamAccount(String userId, String username, String status) {
    }

    /**
     * 员工记录，作为人力资源域内部传递的数据载体。
     */
    public record Employee(String id, String employeeNo, String name, String gender, String mobile,
                           String email, String idCardMasked, String birthDate, Ref legalEntity,
                           Ref department, Ref position, EmployeeRef manager, String employmentType,
                           String status, String hireDate, String probationEndDate,
                           String regularizationDate, String leaveDate, String leaveReason,
                           IamAccount iamAccount, String createdAt) {
    }

    /**
     * 员工分页记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeePage(List<Employee> items, int total, int page, int size) {
    }

    /**
     * 员工明细记录，作为人力资源域内部传递的数据载体。
     */
    public record EmployeeDetail(Employee employee, List<EmployeeRef> directReports,
                                 List<Contract> contracts) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record DirectoryEntry(String employeeId, String employeeNo, String name,
                                 String departmentName, String positionName, String managerName,
                                 String mobile, String email) {
    }

    /**
     * 分页记录，作为人力资源域内部传递的数据载体。
     */
    public record DirectoryPage(List<DirectoryEntry> items, int total, int page, int size) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record TimelineEntry(String id, String eventType, String eventLabel, String effectiveDate,
                                Ref fromDepartment, Ref toDepartment, Ref fromPosition,
                                Ref toPosition, String remark, String operator, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Timeline(List<TimelineEntry> items) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Attachment(String fileName, String contentType, Long sizeBytes, String storageKey) {
    }

    /**
     * 合同记录，作为人力资源域内部传递的数据载体。
     */
    public record Contract(String id, String contractNo, String contractType, String startDate,
                           String endDate, String status, Attachment attachment, String createdAt) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Department(String id, String code, String name, String parentId, String parentName,
                             String legalEntityId, String legalEntityName, int level, String managerId,
                             String managerName, String status, int sortOrder, String costCenter,
                             long employeeCount) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Position(String id, String code, String name, String jobFamily, String jobLevel,
                           String status, long employeeCount) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record Headcount(String departmentId, String departmentName, String positionId,
                            String positionName, int plannedCount, long filledCount) {
    }

    /**
     * 法务记录，作为人力资源域内部传递的数据载体。
     */
    public record LegalEntity(String id, String name, String shortName, String creditCode,
                              String status) {
    }

    /**
     * 人力资源记录，作为人力资源域内部传递的数据载体。
     */
    public record DeptNode(String id, String code, String name, String parentId, int level,
                           String managerId, String managerName, long employeeCount,
                           List<DeptNode> children) {
    }

    /**
     * 法务记录，作为人力资源域内部传递的数据载体。
     */
    public record LegalEntityNode(String id, String name, String shortName,
                                  List<DeptNode> departments) {
    }

    /**
     * 组织记录，作为人力资源域内部传递的数据载体。
     */
    public record OrgTree(String tenantId, List<LegalEntityNode> legalEntities,
                          int departmentCount, int employeeCount) {
    }

    /**
     * 选项记录，作为人力资源域内部传递的数据载体。
     */
    public record Option(String code, String label) {
    }

    /**
     * 元数据记录，作为人力资源域内部传递的数据载体。
     */
    public record MetaOptions(List<Option> genders, List<Option> employmentTypes,
                              List<Option> employeeStatuses, List<Option> contractTypes,
                              List<Option> eventTypes, List<LegalEntity> legalEntities,
                              List<Ref> departments, List<Ref> positions) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CreateDepartmentRequest(@NotBlank String code, @NotBlank String name, String parentId,
                                          String legalEntityId, String managerEmployeeId,
                                          Integer sortOrder, String costCenter) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record UpdateDepartmentRequest(String name, String managerEmployeeId, Integer sortOrder,
                                          @NotBlank String status, String costCenter) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record CreatePositionRequest(@NotBlank String code, @NotBlank String name, String jobFamily,
                                        String jobLevel) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record UpdatePositionRequest(String name, String jobFamily, String jobLevel, @NotBlank String status) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record HeadcountRequest(@NotBlank String departmentId, @NotBlank String positionId, Integer plannedCount) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OnboardRequest(@NotBlank String employeeNo, @NotBlank String name, @NotBlank String gender,
                                 String mobile, String email, String idCardNo, String birthDate,
                                 String legalEntityId, @NotBlank String departmentId, @NotBlank String positionId,
                                 String managerId, @NotBlank String employmentType, String hireDate,
                                 Integer probationMonths, String username) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record RegularizeRequest(String effectiveDate, String remark) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record TransferRequest(@NotBlank String departmentId, @NotBlank String positionId, String managerId,
                                  String effectiveDate, String remark) {
    }

    /**
     * 人力资源请求体，字段与契约 schema 一一对应。
     */
    public record OffboardRequest(String leaveDate, String reason) {
    }

    /**
     * 合同请求体，字段与契约 schema 一一对应。
     */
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

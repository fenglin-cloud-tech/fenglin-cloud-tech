package com.fenglin.cloud.hcm.dao;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Map;

import com.fenglin.cloud.hcm.dto.HcmDtos;
import com.fenglin.cloud.hcm.dto.HcmDtos.Contract;
import com.fenglin.cloud.hcm.dto.HcmDtos.Department;
import com.fenglin.cloud.hcm.dto.HcmDtos.Employee;
import com.fenglin.cloud.hcm.dto.HcmDtos.EmployeeRef;
import com.fenglin.cloud.hcm.dto.HcmDtos.IamAccount;
import com.fenglin.cloud.hcm.dto.HcmDtos.Position;
import com.fenglin.cloud.hcm.dto.HcmDtos.Ref;
import com.fenglin.cloud.hcm.dto.HcmDtos.TimelineEntry;
import com.fenglin.cloud.hcm.service.HcmLookup;

/**
 * 行记录到接口出参的统一映射，保证 OpenAPI 契约字段稳定。
 */
public final class HcmMapper {

    public static final DateTimeFormatter DATE = DateTimeFormatter.ISO_LOCAL_DATE;

    private HcmMapper() {
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Employee employee(HcmRepository.EmployeeRow row, HcmLookup.Snapshot lookup) {
        return new Employee(row.id(), row.employeeNo(), row.name(), row.gender(), row.mobile(),
                row.email(), row.idCardMasked(), text(row.birthDate()),
                legalEntityRef(row.legalEntityId(), lookup),
                departmentRef(row.departmentId(), lookup),
                positionRef(row.positionId(), lookup),
                employeeRef(row.managerId(), lookup),
                row.employmentType(), row.status(), text(row.hireDate()),
                text(row.probationEndDate()), text(row.regularizationDate()), text(row.leaveDate()),
                row.leaveReason(),
                row.iamUserId() == null ? null
                        : new IamAccount(row.iamUserId(), row.iamUsername(), row.iamStatus()),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @return 处理结果
     */
    public static Contract contract(HcmRepository.ContractRow row) {
        HcmDtos.Attachment attachment = row.attachmentFileName() == null ? null
                : new HcmDtos.Attachment(row.attachmentFileName(), row.attachmentContentType(),
                row.attachmentSizeBytes(), row.attachmentStorageKey());
        return new Contract(row.id(), row.contractNo(), row.contractType(), text(row.startDate()),
                text(row.endDate()), row.status(), attachment,
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static TimelineEntry timeline(HcmRepository.EventRow row, HcmLookup.Snapshot lookup) {
        return new TimelineEntry(row.id(), row.eventType(), eventLabel(row.eventType()),
                text(row.effectiveDate()), departmentRef(row.fromDepartmentId(), lookup),
                departmentRef(row.toDepartmentId(), lookup), positionRef(row.fromPositionId(), lookup),
                positionRef(row.toPositionId(), lookup), row.remark(), row.operator(),
                row.createdAt() == null ? null : row.createdAt().toString());
    }

    /**
     * 处理相关数据。
     *
     * @param row row 入参
     * @param lookup lookup 入参
     * @param employeeCounts employeeCounts 入参
     * @return 处理结果
     */
    public static Department department(HcmRepository.DepartmentRow row, HcmLookup.Snapshot lookup,
                                 Map<String, Long> employeeCounts) {
        HcmRepository.DepartmentRow parent = row.parentId() == null
                ? null : lookup.departments().get(row.parentId());
        HcmRepository.LegalEntityRow entity = lookup.legalEntities().get(row.legalEntityId());
        HcmRepository.EmployeeNameRow manager = row.managerEmployeeId() == null
                ? null : lookup.employees().get(row.managerEmployeeId());
        return new Department(row.id(), row.code(), row.name(), row.parentId(),
                parent == null ? null : parent.name(), row.legalEntityId(),
                entity == null ? null : entity.name(), row.level(), row.managerEmployeeId(),
                manager == null ? null : manager.name(), row.status(), row.sortOrder(),
                row.costCenter(), employeeCounts.getOrDefault(row.id(), 0L));
    }

    public static Position position(HcmRepository.PositionRow row, Map<String, Long> employeeCounts) {
        return new Position(row.id(), row.code(), row.name(), row.jobFamily(), row.jobLevel(),
                row.status(), employeeCounts.getOrDefault(row.id(), 0L));
    }

    /**
     * 处理相关数据。
     *
     * @param id id 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Ref departmentRef(String id, HcmLookup.Snapshot lookup) {
        if (id == null) {
            return null;
        }
        HcmRepository.DepartmentRow row = lookup.departments().get(id);
        return row == null ? new Ref(id, null, null) : new Ref(row.id(), row.name(), row.code());
    }

    /**
     * 处理相关数据。
     *
     * @param id id 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static Ref positionRef(String id, HcmLookup.Snapshot lookup) {
        if (id == null) {
            return null;
        }
        HcmRepository.PositionRow row = lookup.positions().get(id);
        return row == null ? new Ref(id, null, null) : new Ref(row.id(), row.name(), row.code());
    }

    /**
     * 处理相关数据。
     *
     * @param id id 入参
     * @param lookup lookup 入参
     * @return 处理结果
     */
    public static EmployeeRef employeeRef(String id, HcmLookup.Snapshot lookup) {
        if (id == null) {
            return null;
        }
        HcmRepository.EmployeeNameRow row = lookup.employees().get(id);
        return row == null ? new EmployeeRef(id, null, null)
                : new EmployeeRef(row.id(), row.name(), row.employeeNo());
    }

    private static Ref legalEntityRef(String id, HcmLookup.Snapshot lookup) {
        if (id == null) {
            return null;
        }
        HcmRepository.LegalEntityRow row = lookup.legalEntities().get(id);
        return row == null ? new Ref(id, null, null)
                : new Ref(row.id(), row.name(), row.shortName());
    }

    public static String text(LocalDate date) {
        return date == null ? null : DATE.format(date);
    }

    /**
     * 处理相关数据。
     *
     * @param eventType eventType 入参
     * @return 处理结果
     */
    public static String eventLabel(String eventType) {
        return switch (eventType) {
            case "ONBOARDED" -> "入职";
            case "REGULARIZED" -> "转正";
            case "TRANSFERRED" -> "调岗";
            case "OFFBOARDED" -> "离职";
            default -> eventType;
        };
    }
}
